package local.jiexian.phone;

import okhttp3.Request;
import okio.Buffer;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static local.jiexian.phone.SocketVoiceEngine.obj;

public class CallSummaryTest {
    private static Request request(String provider,String model,String baseUrl)throws Exception{
        return CallSummary.request(provider,model,"test-key",baseUrl,"delivery","a courier","Caller: hello");
    }
    private static JSONObject body(Request request)throws Exception{
        Buffer buffer=new Buffer();request.body().writeTo(buffer);
        return new JSONObject(buffer.readUtf8());
    }

    @Test public void eachProviderHasItsOwnDefaultAndRememberedModel(){
        FakePrefs prefs=new FakePrefs();
        Config config=prefs.config();
        assertEquals("gpt-6-luna",config.summaryModel(Config.OPENAI));
        assertEquals("gemini-3.5-flash-lite",config.summaryModel(Config.GEMINI));
        assertEquals("qwen-flash",config.summaryModel(Config.QWEN));
        assertEquals("mimo-v2.6-flash",config.summaryModel(Config.MIMO));
        assertEquals("",config.summaryModel(Config.DOUBAO));
        prefs.values.put("summaryModel"," my-openai-model ");
        assertEquals("my-openai-model",config.summaryModel(Config.OPENAI));
        assertEquals("gemini-3.5-flash-lite",config.summaryModel(Config.GEMINI));
        prefs.values.put("gemini.summaryModel","my-gemini-model");
        assertEquals("my-gemini-model",config.summaryModel(Config.GEMINI));
        prefs.values.put("summaryModel","  ");
        assertEquals("gpt-6-luna",config.summaryModel(Config.OPENAI));
    }

    @Test public void openAiUsesChatCompletionsWithLunaSafeParameters()throws Exception{
        Request request=request(Config.OPENAI,"gpt-6-luna","");
        assertEquals("https://api.openai.com/v1/chat/completions",request.url().toString());
        assertEquals("Bearer test-key",request.header("Authorization"));
        JSONObject body=body(request);
        assertEquals("gpt-6-luna",body.getString("model"));
        assertEquals("none",body.getString("reasoning_effort"));
        assertEquals("json_object",body.getJSONObject("response_format").getString("type"));
        assertFalse(body.getBoolean("store"));
        assertFalse(body.has("temperature"));
        assertFalse(body.has("max_tokens"));
        JSONArray messages=body.getJSONArray("messages");
        assertTrue(messages.getJSONObject(0).getString("content").contains("JSON"));
        assertTrue(messages.getJSONObject(0).getString("content").contains("in English"));
        assertTrue(messages.getJSONObject(1).getString("content").contains("Caller: hello"));
        assertFalse(body(request(Config.OPENAI,"another-model","")).has("reasoning_effort"));
    }

    @Test public void geminiUsesGenerateContentWithTheKeyInAHeader()throws Exception{
        Request request=request(Config.GEMINI,"gemini-3.5-flash-lite","");
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",request.url().toString());
        assertEquals("test-key",request.header("x-goog-api-key"));
        assertNull(request.header("Authorization"));
        JSONObject body=body(request);
        assertEquals("application/json",body.getJSONObject("generationConfig").getString("responseMimeType"));
        assertTrue(body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text").contains("in English"));
        assertTrue(body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text").contains("Caller: hello"));
        assertFalse(body.has("model"));
        assertEquals(request.url(),request(Config.GEMINI,"models/gemini-3.5-flash-lite","").url());
    }

    @Test public void customEndpointsAreFollowedOrRefusedNeverBypassed()throws Exception{
        assertEquals("https://relay.example/v1/chat/completions",request(Config.OPENAI,"m","wss://relay.example/v1/realtime").url().toString());
        assertEquals("https://relay.example/v1beta/models/m:generateContent",
                request(Config.GEMINI,"m","wss://relay.example/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent").url().toString());
        assertEquals("https://relay.example/v1beta/models/m:generateContent",request(Config.GEMINI,"m","https://relay.example").url().toString());
        assertNull(CallSummary.geminiEndpoint("https://relay.example/something/else","m"));
        assertThrows(CallSummary.Failure.class,()->request(Config.GEMINI,"m","https://relay.example/something/else"));
        assertThrows(CallSummary.Failure.class,()->request(Config.DOUBAO,"",""));
    }

    @Test public void errorsNameTheCauseWithoutExposingTheKey(){
        for(int status:new int[]{401,403}){
            String message=CallSummary.httpFailure(status,"{\"error\":{\"message\":\"bad key sk-abc\"}}","sk-abc");
            assertTrue(message.contains("Authentication"));
            assertFalse(message.contains("sk-abc"));
        }
        assertTrue(CallSummary.httpFailure(400,"{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\"}}","k").startsWith("Authentication"));
        String missing=CallSummary.httpFailure(404,"{\"error\":{\"message\":\"The model `nope` does not exist\"}}","sk-abc");
        assertTrue(missing.contains("Model"));
        assertTrue(missing.contains("`nope` does not exist"));
        assertFalse(CallSummary.httpFailure(400,"{\"error\":{\"message\":\"echo sk-abc\"}}","sk-abc").contains("sk-abc"));
        assertTrue(CallSummary.httpFailure(500,"<html>","sk-abc").contains("HTTP 500"));
    }

    private static String openAiReply(String content)throws Exception{
        return obj("choices",new JSONArray().put(obj("message",obj("content",content)))).toString();
    }
    private static String geminiReply(String content)throws Exception{
        return obj("candidates",new JSONArray().put(obj("content",obj("parts",new JSONArray().put(obj("text",content)))))).toString();
    }

    @Test public void bothReplyShapesAreParsed()throws Exception{
        String summary=obj("category","other","note","Call back tomorrow afternoon","callback",true).toString();
        var expected=new CallSummary.Summary("other","Call back tomorrow afternoon",true);
        assertEquals(expected,CallSummary.parse(Config.OPENAI,openAiReply(summary)));
        assertEquals(expected,CallSummary.parse(Config.GEMINI,geminiReply(summary)));
        assertEquals(expected,CallSummary.parse(Config.QWEN,openAiReply("```json\n"+summary+"\n```")));
    }

    @Test public void invalidOutputsPreserveOriginal()throws Exception{
        for(String invalid:new String[]{"bad","{}","{\"choices\":[]}",
                openAiReply(obj("category","marketing","note","x","callback",true).toString()),
                openAiReply(obj("category","delivery","note"," ","callback",false).toString()),
                openAiReply(obj("category","delivery","note","x","callback","false").toString())})
            assertNull(CallSummary.parse(Config.OPENAI,invalid));
        assertNull(CallSummary.parse(Config.GEMINI,"{\"candidates\":[]}"));
    }

    @Test public void realTimeRedLineClassificationsCannotBeReplaced(){
        for(String category:SocketVoiceEngine.CATEGORIES)
            assertEquals(category.equals("collection") || category.equals("spam")?category:"contact",Records.summaryCategory(category,"contact"));
    }
}
