package local.jiexian.phone;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The owner's language routing: a default language and "country code -> language" overrides.
 * The longest matching code wins. Codes are stored as bare digits ("852").
 */
record LanguageRules(CallLanguage fallback,Map<String,CallLanguage> overrides) {
    /** Seeded only while nothing has ever been saved; a saved empty list stays empty. */
    static final String DEFAULT_OVERRIDES="852=CANTONESE";

    static LanguageRules saved(String fallback,String overrides){
        LinkedHashMap<String,CallLanguage> map=new LinkedHashMap<>();
        for(String entry:(overrides==null?DEFAULT_OVERRIDES:overrides).split(";")){
            String[] parts=entry.split("=",2);
            CallLanguage language=parts.length==2?language(parts[1]):null;
            String code=parts.length==2?code(parts[0]):null;
            if(code!=null && language!=null)map.put(code,language);
        }
        CallLanguage chosen=language(fallback);
        return new LanguageRules(chosen==null?CallLanguage.ENGLISH:chosen,map);
    }
    static String serialize(Map<String,CallLanguage> overrides){
        StringBuilder out=new StringBuilder();
        overrides.forEach((code,language)->out.append(out.length()==0?"":";").append(code).append('=').append(language.name()));
        return out.toString();
    }
    private static CallLanguage language(String name){
        for(CallLanguage language:CallLanguage.values())if(language.name().equals(name))return language;
        return null;
    }
    /** A typed country code ("+852", "00852", "011852", "852") as bare digits, or null when invalid. */
    static String code(String typed){
        String value=ContactsHelper.compact(typed);
        if(value.startsWith("+"))value=value.substring(1);
        else if(value.startsWith("00"))value=value.substring(2);
        else if(value.startsWith("011"))value=value.substring(3);
        return value.matches("[1-9][0-9]{0,14}")?value:null;
    }
    /**
     * The caller's number as "+digits", or "" when its country cannot be told. Numbers written
     * without a country code are resolved only as far as the receiving line allows.
     */
    static String international(String number,String lineRegion){
        String compact=ContactsHelper.compact(number);
        String region=lineRegion==null?"":lineRegion.toLowerCase(java.util.Locale.ROOT);
        boolean northAmerica="us".equals(region) || "ca".equals(region);
        // 011 is the North American exit code; elsewhere it can begin an area code (UK 0113).
        if(compact.startsWith("011852") || (compact.startsWith("011") && northAmerica))compact="+"+compact.substring(3);
        if(compact.startsWith("00"))compact="+"+compact.substring(2);
        if(compact.startsWith("+"))return compact.matches("\\+[1-9][0-9]+")?compact:"";
        if(northAmerica && compact.matches("[2-9][0-9]{9}"))return "+1"+compact;
        // An 11-digit number starting with 1 is North American unless the line or prefix says China.
        if(compact.matches("1[2-9][0-9]{9}") && !"cn".equals(region))return "+"+compact;
        // candidates() adds +852 to a bare 8-digit number only on a Hong Kong line, +86 to
        // Chinese forms, and the Macau, Taiwan and Singapore codes on their own lines.
        for(String candidate:ContactsHelper.candidates(compact,region)){
            if(candidate.startsWith("+"))return candidate;
        }
        return "";
    }
    CallLanguage match(String international){
        if(international.startsWith("+")){
            for(int end=Math.min(international.length(),16);end>1;end--){
                CallLanguage language=overrides.get(international.substring(1,end));
                if(language!=null)return language;
            }
        }
        return fallback;
    }
}
