package local.jiexian.phone;

import java.util.*;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import org.json.*;

/** The primary Live socket carries continuous audio and multiplexed Responses tool events. */
class OpenAiLiveEngine extends SocketVoiceEngine {
    private static final String HANDOFF="Saying no thanks, goodbye or I'll hang up does not disconnect the phone. As soon as you identify a robocall, sales pitch, scam or debt collection, immediately delegate so the backend calls finish_call directly, without a goodbye; record_intent alone is not enough."
            +"After you have heard and recorded a delivery (including automated delivery notices) or real business from a person, say a short goodbye and then immediately delegate a finish_call. Never say tool names aloud.";
    private static final byte[] QUIET=new byte[1920];
    private final Map<String,Long> delegations=new HashMap<>();
    private final Set<String> executed=new HashSet<>();
    private final Map<String,List<JSONObject>> calls=new HashMap<>();
    private final Set<String> stale=new HashSet<>();
    private record PendingGuide(int sequence,String text,Set<String> knownDelegations){}
    private final Map<String,PendingGuide> pendingGuides=new HashMap<>();
    private record Batch(String id,List<JSONObject> items){}
    private final List<Batch> waiting=new ArrayList<>();
    private final StringBuilder captions=new StringBuilder(),caller=new StringBuilder();
    private int[] previewTarget,previewMatches;
    private static final int FRAME_SAMPLES=480;
    private final byte[] outputFrame=new byte[FRAME_SAMPLES*2];
    private int frameBytes;
    long voicedSamples;
    private String lastRole="",guideError="";
    private int guideNumber,quietSamples=4800;
    private static final int MAX_RECONNECT_AUDIO_BYTES=240_000;
    private final Object reconnectAudioLock=new Object();
    private final ArrayDeque<byte[]> reconnectAudioBuffer=new ArrayDeque<>();
    private int reconnectAudioBytes;
    private long guideEnd=-1,callerEnd=-1,finishStarted,lastVoice;
    private boolean previewClose,stopping,audioDelegationActive,audioDelegationDowngraded,awaitingCallAudio;
    private volatile boolean reconnecting,captureReconnectAudio;
    private String activeRules="",savedOpeningInstruction;
    private volatile boolean media;
    private final Runnable abort=this::closeTimedOut;
    void closeTimedOut(){
        if(closed)return;
        if(stopping){android.util.Log.i("ReceptionistVoice","Live close acknowledgement timed out");dispose(false);}
        else fail("Preview did not finish: no close confirmation");
    }
    private final Runnable previewTail=this::closePreview;
    private final Runnable silenceClock=new Runnable(){
        public void run(){
            if(!media || previewClose || closed)return;
            input(QUIET,QUIET.length);main.postDelayed(this,40);
        }
    };

    OpenAiLiveEngine(Config config,Events events,String context,Selection selected){super(config,events,selected,context);}
    @Override Request request(String key){
        String base=resolvedBaseUrl("wss://api.openai.com/v1/live/sessions");
        return new Request.Builder().url(base).header("Authorization","Bearer "+key).build();
    }
    String resolvedSpeechEagerness(){
        if(callSettings!=null)return Config.normalizedSpeechEagerness(callSettings.speechEagerness());
        return config==null?Config.DEFAULT_SPEECH_EAGERNESS:config.speechEagerness();
    }
    boolean resolvedIncludeInputAudio(){
        if(callSettings!=null)return callSettings.includeInputAudio();
        return config==null || config.includeInputAudio();
    }
    private String buildPolicy(String rules){
        return instructions()+(events.preview()?"":"\n"+HANDOFF+"\nOwner's preferences: "+rules);
    }
    private JSONObject buildDelegation(String policy,boolean withCallerAudio)throws JSONException{
        JSONArray tools=tools(false);
        for(int i=0;i<tools.length();i++)tools.getJSONObject(i).put("strict",false);
        JSONObject responses=obj("model",withCallerAudio?Config.LIVE_DELEGATION_AUDIO_MODEL:Config.LIVE_DELEGATION_TEXT_MODEL,
                "instructions",policy+"\nWhen the call should end, call finish_call directly; recording or saying so is not enough. Do not repeat the call after the result returns.",
                "tools",tools,"parallel_tool_calls",false);
        if(withCallerAudio)responses.put("include_input_audio",true);
        return obj("type","responses","responses",responses);
    }
    JSONObject start(String rules)throws JSONException{
        activeRules=rules==null?"":rules;
        String policy=buildPolicy(activeRules);
        String modelId=Config.canonicalOpenAiModel(selected.model());
        boolean live12=Config.supportsLive12Features(modelId);
        String safeVoice=Config.compatibleVoice(Config.OPENAI,modelId,selected.voice());
        JSONObject session=obj("model",modelId,"instructions",policy+"\nWait for the opening instruction before speaking.",
                "store",false,"audio",obj("format",obj("type","audio/pcm","rate",24000),"output",obj("voice",safeVoice)));
        if(!events.preview()){
            if(live12)session.put("speech_eagerness",resolvedSpeechEagerness());
            boolean withCallerAudio=live12 && resolvedIncludeInputAudio() && !audioDelegationDowngraded;
            audioDelegationActive=withCallerAudio;
            session.put("delegation",buildDelegation(policy,withCallerAudio));
        }
        return obj("type","session.start","session",session);
    }
    @Override public void onOpen(WebSocket ws,Response response){
        onMain(()->{
            synchronized(reconnectAudioLock){
                if(closed || !isCurrentSocket(ws))return;
                try{send(start(events.preview()?"":rules()));}
                catch(JSONException e){fail("Could not configure GPT-Live");}
            }
        });
    }
    boolean reopenSession(){
        return replaceSocket(4000);
    }
    private boolean reconnectWithoutAudioDelegation()throws JSONException{
        audioDelegationActive=false;
        audioDelegationDowngraded=true;
        boolean hadMedia;
        boolean reopened;
        synchronized(reconnectAudioLock){
            hadMedia=media;
            reconnecting=true;
            captureReconnectAudio=hadMedia || savedOpeningInstruction!=null;
            reconnectAudioBuffer.clear();
            reconnectAudioBytes=0;
            media=false;
            quietSamples=4800;
            reopened=reopenSession();
            if(!reopened){
                reconnecting=false;
                captureReconnectAudio=false;
            }
        }
        main.removeCallbacks(silenceClock);
        if(hadMedia){
            try{events.interrupt();}catch(Exception ignored){}
            events.newOutputStream();
        }
        if(silenceNumber>0)events.silenceReceipt("silence-"+silenceNumber,false);
        delegations.clear();calls.clear();stale.clear();waiting.clear();
        for(String gid:new ArrayList<>(pendingGuides.keySet())){
            resolveGuidance(gid,null,"The session delegate was switched automatically. Please resend your guidance");
        }
        guideEnd=-1;callerEnd=-1;frameBytes=0;lastRole="";
        return reopened;
    }
    private boolean instruct(String text,String id)throws JSONException{
        return send(obj("type","session.instructions.append","delegation_id",JSONObject.NULL,"event_id",id,"content",text));
    }
    @Override String openingRequest(){
        return language().directive()+"\nContact check: "+currentCallerContext()+"\nNow say only this opening line, then listen to the caller: "+JSONObject.quote(greeting());
    }
    void onMain(Runnable action){main.post(action);}
    private boolean sendOpening(String instruction){
        try{
            if(!instruct(instruction,"opening"))return false;
            media=true;
            if(events.preview()){
                previewTarget=normalized(events.previewTarget()).codePoints().toArray();
                previewMatches=new int[previewTarget.length+1];
                silenceClock.run();
            }
            return true;
        }catch(JSONException e){
            fail("Could not send the opening instruction");
            return false;
        }
    }
    public void speak(String instruction){
        synchronized(reconnectAudioLock){
            if(!events.preview())savedOpeningInstruction=instruction;
            if(reconnecting){
                if(!events.preview())captureReconnectAudio=true;
                return;
            }
            sendOpening(instruction);
        }
    }
    // Live advances on input samples. Bridge the accepted call to its real capture clock.
    public void awaitCallAudio(boolean waiting){
        awaitingCallAudio=waiting;
        if(waiting){if(!reconnecting)silenceClock.run();}
        else main.removeCallbacks(silenceClock);
    }
    private int silenceNumber;
    @Override public String silenceCommand(){return "silence-"+silenceNumber;}
    @Override public boolean promptSilence(int attempt){
        if(!ready || reconnecting || closed || stopping || ending)return false;
        try{return instruct(silencePrompt(attempt,language()),"silence-"+(++silenceNumber));}
        catch(JSONException e){return false;}
    }
    public boolean guide(String text){
        guideError="";
        if(reconnecting){guideError="Reconnecting the delegate session. Try again shortly";return false;}
        if(text.codePointCount(0,text.length())>200){guideError="Keep each instruction within 200 characters";return false;}
        PendingGuide pending=new PendingGuide(++guideNumber,text,Set.copyOf(delegations.keySet()));
        String id="guide-"+pending.sequence();
        try{if(!instruct(guidePrompt(text,language()),id))return false;}
        catch(JSONException e){return false;}
        pendingGuides.put(id,pending);return true;
    }
    public boolean awaitingGuideAck(){return !pendingGuides.isEmpty();}
    @Override public boolean silencePausedForGuide(){return reconnecting || awaitingGuideAck();}
    public String guideFailure(){return guideError.isEmpty()?super.guideFailure():guideError;}
    private static boolean voiced(byte[] pcm,int n){
        long energy=0;
        for(int i=0;i+1<n;i+=2)energy+=Math.abs((short)((pcm[i]&255)|(pcm[i+1]<<8)));
        return energy>135L*(n/2);
    }
    public void input(byte[] pcm,int count){input(pcm,count,true);}
    @Override public void input(byte[] pcm,int count,boolean live){
        if(closed || count<=0)return;
        synchronized(reconnectAudioLock){
            if(reconnecting){
                if(captureReconnectAudio && !events.preview()){
                    byte[] copy=Arrays.copyOf(pcm,count);
                    while(!reconnectAudioBuffer.isEmpty() && reconnectAudioBytes+copy.length>MAX_RECONNECT_AUDIO_BYTES){
                        byte[] dropped=reconnectAudioBuffer.removeFirst();
                        reconnectAudioBytes-=dropped.length;
                    }
                    if(copy.length<=MAX_RECONNECT_AUDIO_BYTES){
                        reconnectAudioBuffer.addLast(copy);
                        reconnectAudioBytes+=copy.length;
                    }
                }
                return;
            }
            if(!media)return;
            sendInputAudioLocked(pcm,count,live);
        }
    }
    private void sendInputAudioLocked(byte[] pcm,int count,boolean live){
        if(!media || closed || count<=0)return;
        try{
            send(obj("type","session.input_audio.append","audio",Base64.getEncoder().encodeToString(
                    count==pcm.length?pcm:Arrays.copyOf(pcm,count))));
            if(!events.preview()){
                if(voiced(pcm,count)){
                    if(live && quietSamples>=4800)onMain(()->{
                        if(!media || closed || ending)return;
                        try{events.interrupt();}catch(Exception e){fail("Could not interrupt phone playback");}
                    });
                    quietSamples=0;
                }else quietSamples=Math.min(4800,quietSamples+count/2);
            }
        }catch(JSONException e){main.post(()->fail("Could not send phone audio"));}
    }
    private void append(String role,String delta){
        if(delta.isEmpty())return;
        boolean segment=!lastRole.equals(role)||role.equals("You");
        if(segment){
            if(captions.length()>0)captions.append('\n');
            captions.append(role).append("\u3000");lastRole=role;
        }
        captions.append(delta);
        if(role.equals("Caller"))caller.append(delta);
        if(!delta.isBlank() && !role.equals("You"))events.transcriptActivity(role.equals("Caller"));
        events.captions(captions.toString(),caller.toString());
    }
    private void callerDelta(JSONObject e)throws JSONException{
        String words=e.getString("delta");
        if(words.isEmpty())return;
        long start=e.optLong("start_ms",e.optLong("elapsed_ms",-1)),end=e.optLong("end_ms",start);
        if(callerEnd>=0 && start-callerEnd>1200){
            caller.setLength(0);
            if(lastRole.equals("Caller"))lastRole="";
        }
        callerEnd=Math.max(callerEnd,end);
        append("Caller",words);
    }
    private static String normalized(String s){
        return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replace('您','你').replaceAll("[^\\p{L}\\p{N}]","");
    }
    private void previewTranscript(String delta){
        if(previewTarget==null)return;
        // Keep the LCS row across fragments; storage is bounded by the sample text.
        normalized(delta).codePoints().forEach(word->{
            int diagonal=0;
            for(int i=1;i<previewMatches.length;i++){
                int previous=previewMatches[i];
                previewMatches[i]=word==previewTarget[i-1]?diagonal+1:Math.max(previous,previewMatches[i-1]);
                diagonal=previous;
            }
        });
        armPreviewTail();
    }
    private boolean previewComplete(){
        if(previewTarget==null || previewTarget.length==0)return false;
        int length=previewTarget.length;
        // 85% in order implies a match within both the first and last 20% of the target.
        return previewMatches[length]*100L>=length*85L
                && voicedSamples>=Math.max(12000,Math.min(36000,length*900L));
    }
    private void armPreviewTail(){
        if(!previewClose && previewComplete()){
            main.removeCallbacks(previewTail);main.postDelayed(previewTail,700);
        }
    }
    void closePreview(){
        if(closed || stopping || previewClose || !previewComplete())return;
        try{previewClose=send(obj("type","session.close"));if(previewClose)main.postDelayed(abort,2000);}
        catch(JSONException e){fail("Could not end the preview");}
    }
    private void audio(byte[] pcm)throws Exception{
        if(!media || pcm.length==0 || (ending && !finishingSpeech()))return;
        boolean preview=events.preview();
        if(!preview)events.play(pcm);
        boolean heardVoice=false;
        for(int offset=0;offset<pcm.length;){
            int count=Math.min(pcm.length-offset,outputFrame.length-frameBytes);
            System.arraycopy(pcm,offset,outputFrame,frameBytes,count);
            offset+=count;
            frameBytes+=count;
            if(frameBytes<outputFrame.length)continue;
            frameBytes=0;
            if(voiced(outputFrame,outputFrame.length)){
                voicedSamples+=FRAME_SAMPLES;
                heardVoice=true;
            }
            if(preview && voicedSamples>0)events.play(outputFrame.clone());
        }
        if(heardVoice){
            if(ending)lastVoice=android.os.SystemClock.elapsedRealtime();
            if(preview)armPreviewTail();
        }
    }
    private void delegate(JSONObject outer)throws JSONException{
        String id=outer.optString("delegation_id");
        JSONObject event=outer.getJSONObject("event");
        switch(event.getString("type")){
            case "response.output_item.done" -> {
                JSONObject item=event.getJSONObject("item");
                if(item.optString("type").equals("function_call") && item.optString("status","completed").equals("completed"))
                    calls.computeIfAbsent(id,k->new ArrayList<>()).add(item);
            }
            case "response.failed","response.incomplete","response.cancelled" -> {
                calls.remove(id);delegations.remove(id);stale.remove(id);
                waiting.removeIf(batch->batch.id().equals(id));
            }
            case "response.completed" -> {
                List<JSONObject> batch=calls.remove(id);
                if(batch==null)return;
                if(awaitingGuideAck() && !stale.contains(id))
                    waiting.add(new Batch(id,batch));
                else submit(id,batch);
            }
        }
    }
    private void submit(String id,List<JSONObject> items)throws JSONException{
        boolean submitted=false;
        for(JSONObject item:items){
            String call=item.getString("call_id"),name=item.getString("name");
            if(!executed.add(call))continue;
            String result="Invalid or replaced by newer guidance";
            Long offset=delegations.get(id);
            if(offset!=null && !stale.contains(id) && offset>=guideEnd){
                try{
                    boolean applied=dispatch(call,name,new JSONObject(item.getString("arguments")));
                    result=toolResult(applied);
                    if(applied && name.equals("finish_call"))finishStarted=lastVoice=android.os.SystemClock.elapsedRealtime();
                }
                catch(JSONException invalid){ /* Return rejection to the delegate. */ }
            }
            if(!closed && !stopping)submitted|=send(obj("type","response.item.create","item",
                    obj("type","function_call_output","call_id",call,"output",result)));
        }
        if(submitted && !stopping)send(obj("type","response.create"));
    }
    private void resolveGuidance(String command,JSONObject ack,String rejection)throws JSONException{
        PendingGuide pending=pendingGuides.remove(command);
        if(pending==null)return;
        if(ack!=null){
            guideEnd=Math.max(guideEnd,ack.getLong("end_ms"));
            stale.addAll(pending.knownDelegations());
            resumeConversation();
            append("You",pending.text());
            events.guideAccepted(pending.text());
        }else events.guideRejected(rejection,pending.text());
        if(!awaitingGuideAck()){
            for(Batch batch:waiting)submit(batch.id(),batch.items());
            waiting.clear();
        }
    }
    @Override void handle(JSONObject e)throws Exception{
        if(closed)return;
        String type=e.getString("type");
        if(type.equals("session.closed")){
            boolean requested="close_requested".equals(e.optString("reason"));
            if(stopping){dispose(requested);return;}
            if(previewClose && requested && previewComplete()){
                // Play the final complete PCM16 samples without counting a partial analysis frame.
                int remaining=frameBytes-frameBytes%2;
                if(remaining>0)events.play(Arrays.copyOf(outputFrame,remaining));
                dispose(true);events.audioDone();
            }
            else fail(events.preview()?"Preview did not finish":"GPT-Live session ended early");
            return;
        }
        if(stopping)return;
        switch(type){
            case "session.started" -> {
                if(reconnecting){
                    if(!checkConnectDeadline())return;
                    if(!ready)connected();
                    boolean startClock=false;
                    synchronized(reconnectAudioLock){
                        if(closed || !reconnecting)return;
                        if(savedOpeningInstruction!=null){
                            if(!sendOpening(savedOpeningInstruction))return;
                        }
                        while(!closed && !reconnectAudioBuffer.isEmpty()){
                            byte[] chunk=reconnectAudioBuffer.removeFirst();
                            reconnectAudioBytes-=chunk.length;
                            if(media)sendInputAudioLocked(chunk,chunk.length,false);
                        }
                        reconnectAudioBytes=0;
                        reconnecting=false;
                        captureReconnectAudio=false;
                        startClock=awaitingCallAudio && media;
                    }
                    if(startClock)silenceClock.run();
                }else{
                    connected();
                }
            }
            case "session.instructions.appended" -> {
                String command=e.optString("client_event_id");
                if(command.startsWith("silence-"))events.silenceReceipt(command,true);
                else resolveGuidance(command,e,null);
            }
            case "session.output_audio.delta" -> audio(Base64.getDecoder().decode(e.getString("delta")));
            case "session.input_transcript.delta" -> callerDelta(e);
            case "session.output_transcript.delta" -> {
                String delta=e.getString("delta");append("Assistant",delta);
                if(events.preview() && !delta.isEmpty())previewTranscript(delta);
            }
            case "session.delegation.created" -> {
                JSONObject d=e.getJSONObject("delegation");
                if(!events.preview() && "responses".equals(d.optString("target"))){
                    long offset=e.getLong("offset_ms");
                    delegations.putIfAbsent(d.getString("id"),offset);
                }
            }
            case "response.event" -> {if(!events.preview())delegate(e);}
            case "error" -> {
                JSONObject error=e.getJSONObject("error");
                String code=error.optString("code"),command=error.optString("client_event_id",e.optString("client_event_id"));
                String reason=code.matches("[A-Za-z0-9_.-]{1,90}")?code:"session_error";
                if("responses_validation_failed".equals(code) && audioDelegationActive && !audioDelegationDowngraded
                        && !events.preview() && !stopping && !ending){
                    if(reconnectWithoutAudioDelegation())return;
                }
                if(ready && command.startsWith("silence-")){events.silenceReceipt(command,false);return;}
                if(ready && (command.startsWith("guide-") || command.equals("opening"))){
                    String why=(command.equals("opening")?"Opening instruction":"You")+" not delivered · "+reason;
                    if(command.startsWith("guide-"))resolveGuidance(command,null,why);
                    else if(events.preview())fail(why);
                    else events.commandRejected(why);
                }else fail("GPT-Live · "+reason);
            }
        }
    }
    public boolean finishingSpeech(){
        long now=android.os.SystemClock.elapsedRealtime();
        return ending && now-lastVoice<900 && now-finishStarted<8000;
    }
    private void dispose(boolean graceful){
        synchronized(reconnectAudioLock){
            reconnecting=false;
            captureReconnectAudio=false;
            reconnectAudioBuffer.clear();
            reconnectAudioBytes=0;
        }
        media=false;main.removeCallbacks(silenceClock);main.removeCallbacks(previewTail);main.removeCallbacks(abort);finishSocket(graceful);
    }
    @Override void fail(String why){
        if(closed)return;
        dispose(false);if(!stopping)events.failed(why);
    }
    @Override public void close(){
        if(closed || stopping)return;
        media=false;main.removeCallbacks(silenceClock);
        if(ready && !reconnecting){
            try{if(previewClose || send(obj("type","session.close"))){
                stopping=true;main.postDelayed(abort,2000);return;
            }}catch(JSONException ignored){}
        }
        dispose(false);
    }
}
