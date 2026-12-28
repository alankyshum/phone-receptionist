package local.jiexian.phone;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import static local.jiexian.phone.CallLanguage.CANTONESE;
import static local.jiexian.phone.CallLanguage.ENGLISH;

public class CallLanguageTest {
    private static final LanguageRules SHIPPED=LanguageRules.saved(null,null);
    private static CallLanguage of(String number,boolean hidden,String region){return CallLanguage.of(number,hidden,region,SHIPPED);}
    private static CallLanguage of(ContactsHelper.Identity caller,String region){return CallLanguage.of(caller,region,SHIPPED);}
    @Test public void hongKongNumbersInEveryDialledFormGetCantonese(){
        for(String number:List.of("+85291234567","+852 9123 4567","85291234567","0085291234567","01185291234567")){
            assertEquals(number,CANTONESE,of(number,false,"US"));
            assertEquals(number,CANTONESE,of(number,false,"HK"));
        }
    }

    @Test public void bareEightDigitsNeedAHongKongLine(){
        assertEquals(CANTONESE,of("91234567",false,"HK"));
        assertEquals(ENGLISH,of("91234567",false,"US"));
        assertEquals(ENGLISH,of("91234567",false,""));
    }

    @Test public void everyOtherNumberGetsEnglish(){
        for(String number:List.of("+14155550123","14155550123","4155550123","(852) 555-0123","+18525550123",
                "8525550123","+8613800138000","+85312345678","",  "anonymous")){
            assertEquals(number,ENGLISH,of(number,false,"US"));
        }
        assertEquals(ENGLISH,of("+85291234567",true,"HK"));
        assertEquals(ENGLISH,of((String)null,false,"HK"));
        assertEquals(ENGLISH,of((ContactsHelper.Identity)null,"HK"));
        assertEquals(ENGLISH,of(new ContactsHelper.Identity("91234567",1,"sip"),"HK"));
    }

    private static VoiceEngine.Events events(){
        return (VoiceEngine.Events)Proxy.newProxyInstance(VoiceEngine.Events.class.getClassLoader(),
                new Class<?>[]{VoiceEngine.Events.class},(proxy,method,args)->{
                    Class<?> type=method.getReturnType();
                    if(type==boolean.class)return false;
                    if(type==int.class)return 0;
                    if(type==long.class)return 0L;
                    if(type==String.class)return "";
                    return null;
                });
    }
    private static VoiceEngine.Selection selection(String provider){
        return new VoiceEngine.Selection(provider,"model","voice");
    }
    private static <T extends SocketVoiceEngine> T call(T engine,CallLanguage language){
        engine.callSettings=new VoiceEngine.CallSettings(engine.selected,"","rules",
                language.render(language.defaultGreeting,"Sam"),
                "unknown caller","","","","medium",false,language);
        engine.ready=true;
        return engine;
    }
    private static void invoke(Object engine,Class<?> owner,String name)throws Exception{
        Method method=owner.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(engine);
    }
    /** The language rule leads the system and opening prompts and is repeated wherever the model may speak. */
    private static void assertCommonPrompts(SocketVoiceEngine engine,CallLanguage language){
        String directive=language.directive();
        assertTrue(engine.instructions().startsWith(directive));
        assertTrue(engine.openingRequest().startsWith(directive));
        assertTrue(engine.openingRequest().contains(JSONObject.quote(engine.greeting())));
        assertTrue(engine.toolResult(true).contains(directive));
        assertTrue(engine.toolResult(false).contains(directive));
    }
    /** Looks for the directive in the decoded string values, not the escaped JSON text. */
    private static boolean carries(Object json,String directive)throws Exception{
        if(json instanceof String text)return text.contains(directive);
        if(json instanceof JSONObject object){
            for(var keys=object.keys();keys.hasNext();)if(carries(object.get((String)keys.next()),directive))return true;
        }
        if(json instanceof org.json.JSONArray array){
            for(int i=0;i<array.length();i++)if(carries(array.get(i),directive))return true;
        }
        return false;
    }
    private static boolean anyCarries(List<JSONObject> sent,String directive)throws Exception{
        for(JSONObject event:sent)if(carries(event,directive))return true;
        return false;
    }

    @Test public void geminiPrompts()throws Exception{
        for(CallLanguage language:CallLanguage.values()){
            var sent=new ArrayList<JSONObject>();
            var engine=call(new GeminiLiveEngine(null,events(),"",selection(Config.GEMINI)){
                @Override boolean send(JSONObject event){sent.add(event);return true;}
            },language);
            assertCommonPrompts(engine,language);
            assertTrue(carries(GeminiLiveEngine.setup("m","v",engine.instructions()),language.directive()));
            assertTrue(engine.promptSilence(1));
            assertTrue(anyCarries(sent,language.directive()));
            sent.clear();assertTrue(engine.guide("Ask who it is"));
            assertTrue(anyCarries(sent,language.directive()));
        }
    }

    @Test public void openAiRealtimePromptsAndTranscriptionHint()throws Exception{
        for(CallLanguage language:CallLanguage.values()){
            var sent=new ArrayList<JSONObject>();
            var engine=call(new OpenAiRealtimeEngine(null,events(),"",selection(Config.OPENAI)){
                @Override boolean send(JSONObject event){sent.add(event);return true;}
            },language);
            assertCommonPrompts(engine,language);
            invoke(engine,OpenAiRealtimeEngine.class,"configure");
            JSONObject session=sent.get(0).getJSONObject("session");
            assertTrue(session.getString("instructions").startsWith(language.directive()));
            JSONObject transcription=session.getJSONObject("audio").getJSONObject("input").getJSONObject("transcription");
            assertEquals(language==ENGLISH?"en":"",transcription.optString("language"));
            sent.clear();assertTrue(engine.promptSilence(1));
            assertTrue(anyCarries(sent,language.directive()));
            sent.clear();assertTrue(engine.guide("Ask who it is"));
            assertTrue(anyCarries(sent,language.directive()));
        }
    }

    @Test public void openAiLivePrompts()throws Exception{
        for(CallLanguage language:CallLanguage.values()){
            var sent=new ArrayList<JSONObject>();
            var engine=call(new OpenAiLiveEngine(null,events(),"",selection(Config.OPENAI)){
                @Override boolean send(JSONObject event){sent.add(event);return true;}
            },language);
            assertCommonPrompts(engine,language);
            JSONObject session=engine.start("rules").getJSONObject("session");
            assertTrue(session.getString("instructions").startsWith(language.directive()));
            assertTrue(session.getJSONObject("delegation").getJSONObject("responses").getString("instructions").startsWith(language.directive()));
            assertTrue(engine.promptSilence(1));
            assertTrue(anyCarries(sent,language.directive()));
        }
    }

    @Test public void qwenPrompts()throws Exception{
        for(CallLanguage language:CallLanguage.values()){
            var sent=new ArrayList<JSONObject>();
            var engine=call(new QwenRealtimeEngine(null,events(),"",selection(Config.QWEN)){
                @Override boolean send(JSONObject event){sent.add(event);return true;}
            },language);
            assertCommonPrompts(engine,language);
            invoke(engine,QwenRealtimeEngine.class,"configure");
            assertTrue(sent.get(0).getJSONObject("session").getString("instructions").startsWith(language.directive()));
            sent.clear();assertTrue(engine.promptSilence(1));
            assertTrue(anyCarries(sent,language.directive()));
            var guided=call(new QwenRealtimeEngine(null,events(),"",selection(Config.QWEN)){
                @Override boolean send(JSONObject event){sent.add(event);return true;}
            },language);
            sent.clear();assertTrue(guided.guide("Ask who it is"));
            assertTrue(anyCarries(sent,language.directive()));
        }
    }

    // MiMo and Doubao speak the greeting and silence lines verbatim through TTS, so the words
    // themselves carry the language; their chat/system prompts carry the directive.
    @Test public void mimoAndDoubaoPrompts()throws Exception{
        for(CallLanguage language:CallLanguage.values()){
            var mimo=call(new MimoVoiceEngine(null,events(),"",selection(Config.MIMO)),language);
            assertCommonPrompts(mimo,language);
            assertTrue(mimo.buildChatMessages().getJSONObject(0).getString("content").startsWith(language.directive()));
            assertCommonPrompts(call(new DoubaoLiveEngine(null,events(),"",selection(Config.DOUBAO)),language),language);
        }
    }

    @Test public void silenceLinesAndGreetingsAreInTheCallLanguage(){
        var han=java.util.regex.Pattern.compile("\\p{IsHan}");
        for(int attempt=1;attempt<=2;attempt++){
            assertTrue(han.matcher(CANTONESE.silenceWords(attempt)).find());
            assertFalse(han.matcher(ENGLISH.silenceWords(attempt)).find());
            assertTrue(SocketVoiceEngine.silencePrompt(attempt,CANTONESE).startsWith(CANTONESE.directive()));
        }
        assertEquals("Hi, this is an AI assistant answering for Sam. Who's calling, and what is it about?",
                ENGLISH.render(ENGLISH.defaultGreeting,"Sam"));
        assertEquals("Hi, this is an AI assistant answering the phone. Who's calling, and what is it about?",
                ENGLISH.render(ENGLISH.defaultGreeting," "));
        assertEquals("喂，你好，我係幫手接電話嘅AI助理。請問你係邊位，有咩事呢？",
                CANTONESE.render(CANTONESE.defaultGreeting,""));
        assertTrue(Config.validGreeting(ENGLISH.defaultGreeting));
        assertTrue(Config.validGreeting(CANTONESE.defaultGreeting));
    }
}
