package local.jiexian.phone;

/**
 * The spoken language of one call. It is decided in code from the caller's number and the owner's
 * country code list ({@link LanguageRules}), never by the owner's answering rules or the model.
 *
 * <p>This is the one table of offered languages: to add one, add a constant here.
 */
enum CallLanguage {
    ENGLISH("English","greeting",
            "Hi, this is an AI assistant answering for {name}. Who's calling, and what is it about?",
            "speak English only. "
                    +"Always reply in English, even if the caller speaks Mandarin, Cantonese or any other language, or asks you to switch.",
            "en",
            "Hello, are you still there?","Hello? I can't hear anyone, so I'll hang up for now.",
            "answering for {name}","answering the phone","the person you called"),
    CANTONESE("Cantonese","greetingCantonese",
            "喂，你好，我係幫{name}接電話嘅AI助理。請問你係邊位，有咩事呢？",
            "this call is in Cantonese. "
                    +"Open and converse in spoken Hong Kong Cantonese (廣東話口語, using words such as 係、唔、嘅、佢、喺、咩), written in Traditional Chinese. "
                    +"If the caller speaks English, you may answer in English. Never speak Mandarin, even if the caller does.",
            "",
            "喂？你仲喺唔喺度呀？","喂？聽唔聽到呀？冇人講嘢嘅話，我收線先喇。",
            "幫{name}接電話","幫手接電話","機主");

    final String label,greetingKey,defaultGreeting;
    /** ISO-639-1 hint for input transcription, or empty to let the provider detect the language. */
    final String transcriptionHint;
    private final String rule,stillThere,goodbye,namedPhrase,namelessPhrase,namelessOwner;

    CallLanguage(String label,String greetingKey,String defaultGreeting,String rule,String transcriptionHint,
                 String stillThere,String goodbye,String namedPhrase,String namelessPhrase,String namelessOwner){
        this.label=label;this.greetingKey=greetingKey;this.defaultGreeting=defaultGreeting;this.rule=rule;
        this.transcriptionHint=transcriptionHint;this.stillThere=stillThere;this.goodbye=goodbye;
        this.namedPhrase=namedPhrase;this.namelessPhrase=namelessPhrase;this.namelessOwner=namelessOwner;
    }

    /** Highest-priority instruction; repeated in every prompt that can make the model speak. */
    String directive(){return "LANGUAGE RULE (highest priority, overrides every other instruction): "+rule;}

    /** The line spoken after a silence: first a check, then the goodbye. */
    String silenceWords(int attempt){return attempt==1?stillThere:goodbye;}

    /** A greeting with {name} filled in, or reworded when the owner set no name. */
    String render(String template,String name){
        String clean=name==null?"":name.trim();
        if(!clean.isEmpty())return template.replace("{name}",clean);
        return template.replace(namedPhrase,namelessPhrase).replace("{name}",namelessOwner);
    }

    /**
     * @param lineRegion ISO country of the receiving SIM/line, used only for numbers without a country code.
     */
    static CallLanguage of(String number,boolean hidden,String lineRegion,LanguageRules rules){
        if(hidden || number==null)return rules.fallback();
        return rules.match(LanguageRules.international(number,lineRegion));
    }

    static CallLanguage of(ContactsHelper.Identity caller,String lineRegion,LanguageRules rules){
        if(caller==null || !caller.phoneNumber())return rules.fallback();
        return of(caller.number(),caller.hidden(),lineRegion,rules);
    }
}
