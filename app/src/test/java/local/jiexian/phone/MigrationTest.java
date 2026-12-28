package local.jiexian.phone;

import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class MigrationTest {
    @Test public void theSeparateDeepSeekSettingsAreDroppedAndTheSummaryStaysOn(){
        FakePrefs prefs=new FakePrefs();
        prefs.values.putAll(Map.of("engine","gemini","summary",true,"gemini.key","voice-cipher","gemini.iv","voice-iv",
                "deepseek.key","old-cipher","deepseek.iv","old-iv","deepseek.model","deepseek-chat",
                "deepseek.chipsDeniedFingerprint","old"));
        Config config=prefs.config();
        config.migrate();config.migrate();
        assertTrue(prefs.values.keySet().stream().noneMatch(name->name.startsWith("deepseek")));
        assertEquals("voice-cipher",prefs.values.get("gemini.key"));
        assertTrue(config.summaryEnabled());
        assertEquals("gemini-3.5-flash-lite",config.summaryModel(config.engine()));
    }

    @Test public void theSwitchNeedsNothingButItsOwnSetting(){
        FakePrefs prefs=new FakePrefs();
        assertFalse(prefs.config().summaryEnabled());
        prefs.values.put("summary",true);
        assertTrue(prefs.config().summaryEnabled());
    }

    @Test public void settingsOfTheEarlierVersionKeepTheirMeaning(){
        FakePrefs prefs=new FakePrefs();
        prefs.values.put("greeting","Hello from before");
        prefs.values.put("greetingCantonese","custom");
        Config config=prefs.config();
        assertEquals("Hello from before",config.greetingTemplate(CallLanguage.ENGLISH));
        assertEquals("custom",config.greetingTemplate(CallLanguage.CANTONESE));
        assertEquals(Theme.SYSTEM,config.theme());
    }
}
