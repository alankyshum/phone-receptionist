package local.jiexian.phone;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import org.json.JSONObject;

final class VoicePreview implements VoiceEngine.Events {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> queue=new ArrayDeque<>();
    private final Consumer<String> result;
    private final String instruction,voice,target;
    private final VoiceEngine engine;
    private static final int MAX_PCM_BYTES=24000*2*20;
    private long accepted;
    private volatile long playedBytes;
    private volatile boolean generated,closed;
    private final Runnable timeout=()->finish(accepted>0?"Preview did not finish playing (timed out)":"Preview timed out");

    VoicePreview(Config config,String text,VoiceEngine.Selection selection,Consumer<String> result){
        this.target=text;this.instruction="Read aloud only this sentence: "+JSONObject.quote(text);
        this.voice=selection.voice();this.result=result;
        engine=VoiceEngine.create(config,this,"Voice preview",selection);
    }
    static String sample(String greeting){
        String hello=greeting.trim();
        if(hello.isEmpty())hello=CallLanguage.ENGLISH.render(CallLanguage.ENGLISH.defaultGreeting,"");
        if(!Config.validGreeting(hello))return null;
        return hello+" They can't take the call right now, but you can tell me and I'll pass it on.";
    }
    void start(String temporaryKey){
        start(temporaryKey,null,null,null);
    }
    void start(String temporaryKey,String temporaryBaseUrl,String temporaryAppId,String temporaryResourceId){
        new Thread(this::playback,"voice-preview").start();
        main.postDelayed(timeout,20_000);
        engine.open(12_000,temporaryKey,temporaryBaseUrl,temporaryAppId,temporaryResourceId);
    }
    public boolean preview(){return true;}
    public String previewTarget(){return target;}
    public void ready(){if(!closed)engine.speak(instruction);}
    public void failed(String why){finish(why);}
    public void play(byte[] pcm){
        if(closed || generated || pcm.length==0)return;
        if(!fits(accepted-playedBytes,pcm.length)){finish("Preview audio exceeded the buffer limit");return;}
        synchronized(queue){accepted+=pcm.length;queue.add(pcm);queue.notifyAll();}
    }
    static boolean fits(long unplayed,int incoming){return incoming<=MAX_PCM_BYTES-unplayed;}
    public void audioDone(){
        if(closed || generated)return;
        generated=true;engine.close();
        synchronized(queue){queue.notifyAll();}
    }
    private AudioTrack newTrack(){
        AudioFormat format=new AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
        int min=AudioTrack.getMinBufferSize(24000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
        return new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(format)
                .setBufferSizeInBytes(Math.max(4800,min)).setTransferMode(AudioTrack.MODE_STREAM).build();
    }
    private void playback(){
        AudioTrack track=null;
        try{
            while(!closed){
                byte[] chunk;
                synchronized(queue){
                    while(!closed && queue.isEmpty() && !generated && playedBytes==accepted)queue.wait();
                    if(closed)return;
                    chunk=queue.poll();
                    if(chunk==null && generated && playedBytes>=accepted){
                        if(track==null)report("The model returned no preview audio");
                        else{
                            Log.i("ReceptionistPreview","played PCM frames="+playedBytes/2+" rate=24000");
                            report("Preview finished ("+voice+")");
                        }
                        return;
                    }
                }
                if(chunk!=null){
                    if(track==null){track=newTrack();track.setStartThresholdInFrames(1);track.play();}
                    for(int offset=0;offset<chunk.length && !closed;){
                        int n=track.write(chunk,offset,Math.min(1920,chunk.length-offset),AudioTrack.WRITE_NON_BLOCKING);
                        if(n<0){report("Could not write preview audio ("+n+")");return;}
                        offset+=n;
                        playedBytes=2*Integer.toUnsignedLong(track.getPlaybackHeadPosition());
                        if(n==0)Thread.sleep(8);
                    }
                }else Thread.sleep(8);
                if(track!=null)playedBytes=2*Integer.toUnsignedLong(track.getPlaybackHeadPosition());
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(RuntimeException e){report("Could not play the preview · "+e.getClass().getSimpleName());}
        finally{
            if(track!=null){
                try{if(track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING){track.pause();track.flush();}}
                finally{track.release();}
            }
        }
    }
    private void report(String status){main.post(()->finish(status));}
    private void finish(String status){if(!closed){close();result.accept(status);}}
    void close(){
        if(closed)return;
        closed=true;main.removeCallbacks(timeout);
        if(!generated)engine.close();
        synchronized(queue){queue.clear();queue.notifyAll();}
    }
}
