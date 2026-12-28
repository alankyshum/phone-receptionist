package local.jiexian.phone;

/**
 * The spoken language of one call. It is decided in code from the caller's number, never by the
 * owner's rules or the model: Hong Kong numbers get Cantonese, everything else gets English.
 */
enum CallLanguage {
    ENGLISH,
    CANTONESE;

    /** Highest-priority instruction; repeated in every prompt that can make the model speak. */
    String directive(){
        return this==CANTONESE
                ?"LANGUAGE RULE (highest priority, overrides every other instruction): this is a Hong Kong caller. "
                        +"Open and converse in spoken Hong Kong Cantonese (廣東話口語, using words such as 係、唔、嘅、佢、喺、咩), written in Traditional Chinese. "
                        +"If the caller speaks English, you may answer in English. Never speak Mandarin, even if the caller does."
                :"LANGUAGE RULE (highest priority, overrides every other instruction): speak English only. "
                        +"Always reply in English, even if the caller speaks Mandarin, Cantonese or any other language, or asks you to switch.";
    }

    /** ISO-639-1 hint for input transcription, or empty to let the provider detect the language. */
    String transcriptionHint(){return this==CANTONESE?"":"en";}

    /**
     * @param lineRegion ISO country of the receiving SIM/line, used only for bare 8-digit numbers.
     */
    static CallLanguage of(String number,boolean hidden,String lineRegion){
        if(hidden || number==null)return ENGLISH;
        String compact=ContactsHelper.compact(number);
        // Hong Kong dialled from North America.
        if(compact.startsWith("011852"))compact="+852"+compact.substring(6);
        // candidates() turns 00-prefixed and bare 852 forms into +852, and adds +852 to a bare
        // 8-digit number only when the receiving line is in Hong Kong.
        for(String candidate:ContactsHelper.candidates(compact,lineRegion)){
            if(candidate.matches("\\+852[2-9][0-9]{7}"))return CANTONESE;
        }
        return ENGLISH;
    }

    static CallLanguage of(ContactsHelper.Identity caller,String lineRegion){
        if(caller==null || !caller.phoneNumber())return ENGLISH;
        return of(caller.number(),caller.hidden(),lineRegion);
    }
}
