package local.jiexian.phone;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;
import static local.jiexian.phone.CallLanguage.CANTONESE;
import static local.jiexian.phone.CallLanguage.ENGLISH;

public class LanguageRulesTest {
    private static CallLanguage of(LanguageRules rules,String number,String region){
        return CallLanguage.of(number,false,region,rules);
    }

    @Test public void anUnsavedListIsEnglishExceptHongKong(){
        LanguageRules rules=new FakePrefs().config().languageRules();
        assertEquals(ENGLISH,rules.fallback());
        assertEquals(Map.of("852",CANTONESE),rules.overrides());
    }

    @Test public void theDefaultLanguageAppliesToUnmatchedAndHiddenNumbers(){
        LanguageRules rules=LanguageRules.saved("CANTONESE","44=ENGLISH");
        assertEquals(CANTONESE,of(rules,"+14155550123","US"));
        assertEquals(CANTONESE,of(rules,"","US"));
        assertEquals(CANTONESE,CallLanguage.of("+442079460000",true,"US",rules));
        assertEquals(CANTONESE,CallLanguage.of((ContactsHelper.Identity)null,"US",rules));
        assertEquals(ENGLISH,of(rules,"+442079460000","US"));
    }

    @Test public void theLongestCodeWinsWhateverTheOrder(){
        for(String saved:new String[]{"1=CANTONESE;1415=ENGLISH","1415=ENGLISH;1=CANTONESE"}){
            LanguageRules rules=LanguageRules.saved("ENGLISH",saved);
            assertEquals(ENGLISH,of(rules,"+14155550123","US"));
            assertEquals(CANTONESE,of(rules,"+12125550123","US"));
        }
    }

    @Test public void addingEditingAndRemovingAnOverrideChangesTheResultAndARemovedOneStaysRemoved(){
        FakePrefs prefs=new FakePrefs();
        Config config=prefs.config();
        Map<String,CallLanguage> list=new LinkedHashMap<>(config.languageRules().overrides());
        assertEquals(ENGLISH,of(config.languageRules(),"+442079460000","US"));
        list.put("44",CANTONESE);
        prefs.values.put("languageOverrides",LanguageRules.serialize(list));
        assertEquals(CANTONESE,of(config.languageRules(),"+442079460000","US"));
        list.put("44",ENGLISH);
        prefs.values.put("languageOverrides",LanguageRules.serialize(list));
        assertEquals(ENGLISH,of(config.languageRules(),"+442079460000","US"));
        list.clear();
        prefs.values.put("languageOverrides",LanguageRules.serialize(list));
        assertTrue(prefs.config().languageRules().overrides().isEmpty());
        assertEquals(ENGLISH,of(prefs.config().languageRules(),"+85291234567","HK"));
    }

    @Test public void typedCodesAreNormalisedAndValidated(){
        for(String typed:new String[]{"852","+852","00852","011852"," +852 ","00 852"})
            assertEquals(typed,"852",LanguageRules.code(typed));
        for(String typed:new String[]{"","+","00","0","852a","+0852","++852","1234567890123456","hk"})
            assertNull(typed,LanguageRules.code(typed));
    }

    @Test public void eightDigitNumbersAreHongKongOnlyOnAHongKongLine(){
        LanguageRules rules=LanguageRules.saved(null,null);
        assertEquals("+85291234567",LanguageRules.international("9123 4567","HK"));
        assertEquals(CANTONESE,of(rules,"91234567","hk"));
        assertEquals(ENGLISH,of(rules,"91234567","US"));
        assertEquals(ENGLISH,of(rules,"91234567",""));
    }

    @Test public void northAmericanNumbersNeverMatchHongKong(){
        LanguageRules rules=LanguageRules.saved(null,null);
        for(String number:new String[]{"+18525550123","18525550123","8525550123","(852) 555-0123","0118525550123"}){
            assertEquals(number,number.startsWith("011")?CANTONESE:ENGLISH,of(rules,number,"US"));
        }
        // A Canadian or US number written without +1 still matches a "1" rule.
        assertEquals(CANTONESE,of(LanguageRules.saved(null,"1=CANTONESE"),"4155550123","US"));
    }
}
