package local.jiexian.phone;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static local.jiexian.phone.SocketVoiceEngine.obj;

public class DeepSeekSummaryTest {
    @Test public void migrationOnlyTouchesOldDeepSeekDefault(){
        assertEquals("deepseek-flash",Config.migratedModel(Config.DEEPSEEK,"deepseek-chat"));
        assertEquals("custom-model",Config.migratedModel(Config.DEEPSEEK,"custom-model"));
        assertEquals("deepseek-chat",Config.migratedModel(Config.OPENAI,"deepseek-chat"));
    }
    @Test public void realTimeRedLineClassificationsCannotBeReplaced(){
        for(String category:SocketVoiceEngine.CATEGORIES)
            assertEquals(category.equals("collection") || category.equals("spam")?category:"contact",Records.summaryCategory(category,"contact"));
    }
    @Test public void diagnosticsDistinguishAuthenticationAndModelErrors(){
        for(int status:new int[]{401,403})assertTrue(DeepSeekSummary.httpFailure(status).contains("Authentication"));
        for(int status:new int[]{400,404})assertTrue(DeepSeekSummary.httpFailure(status).contains("Model"));
    }
    private String reply(JSONObject summary)throws Exception{
        return obj("choices",new JSONArray().put(obj("message",obj("content",summary.toString())))).toString();
    }
    @Test public void successfulSummarySeparatesCallbackFromNote()throws Exception{
        var result=DeepSeekSummary.parse(reply(obj("category","other","note","明天下午再联系","callback",true)));
        assertEquals(new DeepSeekSummary.Summary("other","明天下午再联系",true),result);
    }
    @Test public void invalidOutputsPreserveOriginal()throws Exception{
        for(String invalid:new String[]{"bad","{}","{\"choices\":[]}",reply(obj("category","营销","note","x","callback",true)),
            reply(obj("category","delivery","note"," ","callback",false)),reply(obj("category","delivery","note","x","callback","false"))})
                assertNull(DeepSeekSummary.parse(invalid));
    }
}
