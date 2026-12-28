package local.jiexian.phone;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class Config {
    static final String DEFAULT_MODEL="gpt-live-1.2", LIVE_11_MODEL="gpt-live-1.1", REALTIME_MODEL="gpt-realtime-2.1", MINI_MODEL="gpt-realtime-2.1-mini";
    static final String LIVE_DELEGATION_TEXT_MODEL="gpt-6-luna", LIVE_DELEGATION_AUDIO_MODEL="gpt-6.3-astra";
    static final String DEFAULT_SPEECH_EAGERNESS="medium";
    static final String[] SPEECH_EAGERNESS_OPTIONS={"low","medium","high"};
    static final String GEMINI_MODEL="gemini-2.5-flash-native-audio-preview-12-2025";
    static final String QWEN_MODEL="qwen3.8-omni-flash-realtime", QWEN_CHAT_MODEL="qwen-turbo-latest";
    static final String DOUBAO_MODEL="1.2.1.1", DOUBAO_RESOURCE_ID="volc.speech.dialog", DOUBAO_APP_KEY="PlgvMymc7f3tQnJ6";
    static final String MIMO_MODEL="mimo-v2.6-flash", MIMO_ASR_MODEL="mimo-v2.5-asr", MIMO_TTS_MODEL="mimo-v2.5-tts";
    static final String[] REALTIME_VOICES={"marin","cedar","ash","ballad","coral","sage","verse","alloy","echo","shimmer"};
    static final String[] LIVE_11_VOICES={"marin","cedar","stone","pearl","willow","vesper","quartz","ripple","beacon","halo",
            "gleam","meridian","tempo","coral","sage","ash","ballad","verse","alloy","echo","shimmer"};
    static final String[] VOICES={"marin","cedar","stone","pearl","willow","vesper","quartz","ripple","beacon","halo",
            "gleam","meridian","tempo","senda","lino","yaz","orkun","sandeul","aabha","yomna","nader","bailin","tanyang",
            "coral","sage","ash","ballad","verse","alloy","echo","shimmer"};
    static final String OPENAI="openai", GEMINI="gemini", DEEPSEEK="deepseek", QWEN="qwen", DOUBAO="doubao", MIMO="mimo";
    static final String DEFAULT_GREETING="Hi, this is an AI assistant answering for {name}. Who's calling, and what is it about?";
    static final String DEFAULT_GREETING_CANTONESE="喂，你好，我係幫{name}接電話嘅AI助理。請問你係邊位，有咩事呢？";
    static final int[] CALL_LIMIT_MINUTES={3,5,10};
    static final int DEFAULT_CALL_LIMIT_MINUTES=10;
    static final String[] GEMINI_VOICES={"Aoede","Puck","Charon","Kore","Fenrir","Leda","Zephyr"};
    static final String[] QWEN_VOICES={"Cherry","Serena","Ethan","Chelsie","Tina"};
    static final String[] DOUBAO_VOICES={"zh_female_vv_jupiter_bigtts","zh_female_xiaohe_jupiter_bigtts",
            "zh_male_yunzhou_jupiter_bigtts","zh_male_xiaotian_jupiter_bigtts"};
    static final String[] MIMO_VOICES={"default_en","Chloe","mimo_default","default_zh"};
    static final String RULE_PRESET_DAILY="Answer like a friend picking up for someone, relaxed and natural. For deliveries say to leave it at the front door or in the parcel locker, note the location or pickup code, then end as delivery. For sales, loans, cards, insurance, robocalls and scams, end the call as soon as it is clear (category spam, or collection for debt collectors), without small talk. For people with real business, take their name, company, reason and callback number.";
    static final String RULE_PRESET_STRICT="Block spam first. For any clear sales pitch, loan or card offer, insurance or investment pitch, home improvement, course, carrier marketing, robocall or scam, call finish_call to hang up right away and never confirm any personal or account detail. Only confirm where deliveries should go. Briefly record real business and pass it on.";
    static final String RULE_PRESET_BUSINESS="Be polite and concise. Say the owner is not available, and ask for the caller's name, company, reason and callback number. After recording them, say a polite goodbye and end as contact or other. Politely decline and end obvious advertising or press-a-number calls.";
    final SharedPreferences prefs;
    final Context app;
    private boolean modelsChecked;
    Config(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }
    private synchronized void migrateModels(){
        if(modelsChecked)return;
        String customUrl=prefs.getString(field(OPENAI,"baseUrl"),"").trim();
        if(!prefs.getBoolean("migratedGptLive11",false)){
            var edit=prefs.edit();
            String key=field(OPENAI,"model"),old=canonicalOpenAiModel(prefs.getString(key,null));
            if(REALTIME_MODEL.equals(old)||MINI_MODEL.equals(old)){
                edit.putString(key,customUrl.isEmpty()?DEFAULT_MODEL:LIVE_11_MODEL);
            }
            edit.putBoolean("migratedGptLive11",true).apply();
        }
        if(!prefs.getBoolean("migratedGptLive12",false)){
            var edit=prefs.edit();
            String key=field(OPENAI,"model"),old=canonicalOpenAiModel(prefs.getString(key,null));
            if(customUrl.isEmpty() && LIVE_11_MODEL.equals(old)){
                edit.putString(key,DEFAULT_MODEL);
            }
            edit.putBoolean("migratedGptLive12",true).apply();
        }
        String field=field(DEEPSEEK,"model");
        String saved=prefs.getString(field,null);
        if("deepseek-chat".equals(saved))prefs.edit().putString(field,migratedModel(DEEPSEEK,saved)).apply();
        modelsChecked=true;
    }
    String defaultRules() {
        try (InputStream in = app.getAssets().open("rules.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) { throw new IllegalStateException("Could not read the answering rules", e); }
    }
    String rules() {
        return migratedRules(prefs.getString("rules",null),this::defaultRules);
    }
    static String migratedRules(String saved,java.util.function.Supplier<String> current){
        if(saved==null)return current.get();
        // The previous settings page also saved the unedited bundled prompt.
        try {
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(saved.trim().replace("\r\n","\n").getBytes(StandardCharsets.UTF_8));
            String digest=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,hash));
            if(digest.equals("aeaa89ce5b2222e2943ede9edd58d20964acb787ec6a1f53212207e0e28fc961") || digest.equals("9f5fe7c91b48c6dfa785140f41367d526224cbb6b7c0c114ba130c613dfedd34")
                    || digest.equals("4426197099f625afd806921481001278e3e8bdf86cca08e4b0a780f7893ea45c"))return current.get();
        }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
        return saved;
    }
    String engine(){return prefs.getString("engine",OPENAI);}
    /** Rejects only wording that claims to be the owner; saying it is an AI is fine. */
    static boolean validGreeting(String message){
        String normal=java.text.Normalizer.normalize(message,java.text.Normalizer.Form.NFKC).toLowerCase(java.util.Locale.ROOT).replace('\u2019','\'');
        String compact=normal.replaceAll("[^\\p{L}\\p{N}]","");
        return !compact.isEmpty()
                && !normal.matches("(?s).*\\b(i am|i'm|this is) the (owner|person you('re| are)? call(ed|ing)).*")
                && !compact.matches(".*([机機]主本人|我(就|正)?(是|係)(这部手机的?|這部手機的?)?([机機]主|本人)|[机機]主(就)?是我).*");
    }
    String ownerName(){return prefs.getString("ownerName","").trim();}
    static String greetingKey(CallLanguage language){return language==CallLanguage.CANTONESE?"greetingCantonese":"greeting";}
    static String defaultGreeting(CallLanguage language){return language==CallLanguage.CANTONESE?DEFAULT_GREETING_CANTONESE:DEFAULT_GREETING;}
    /** The saved greeting with {name} still in it. */
    String greetingTemplate(CallLanguage language){
        String saved=prefs.getString(greetingKey(language),defaultGreeting(language));
        return validGreeting(saved)?saved:defaultGreeting(language);
    }
    static String render(String template,String name,CallLanguage language){
        String clean=name==null?"":name.trim();
        if(!clean.isEmpty())return template.replace("{name}",clean);
        if(language==CallLanguage.CANTONESE)return template.replace("幫{name}接電話","幫手接電話").replace("{name}","機主");
        return template.replace("answering for {name}","answering the phone").replace("{name}","the person you called");
    }
    String greeting(CallLanguage language){return render(greetingTemplate(language),ownerName(),language);}
    int maxCallMinutes(){
        int saved=prefs.getInt("maxCallMinutes",DEFAULT_CALL_LIMIT_MINUTES);
        for(int allowed:CALL_LIMIT_MINUTES)if(allowed==saved)return saved;
        return DEFAULT_CALL_LIMIT_MINUTES;
    }
    int ringDelaySec(){return Math.max(2,Math.min(15,prefs.getInt("ringDelay",5)));}
    static String field(String provider,String name){return OPENAI.equals(provider)?name:provider+"."+name;}
    String model(String provider){
        migrateModels();
        String fallback=switch(provider){
            case GEMINI -> GEMINI_MODEL;
            case QWEN -> QWEN_MODEL;
            case DOUBAO -> DOUBAO_MODEL;
            case MIMO -> MIMO_MODEL;
            case DEEPSEEK -> "deepseek-flash";
            default -> DEFAULT_MODEL;
        };
        String saved=prefs.getString(field(provider,"model"),fallback);
        return migratedModel(provider,saved);
    }
    private static final java.util.Set<String> OFFICIAL_OPENAI_MODELS=java.util.Set.of(
            "gpt-live-1.2","gpt-live-1.1","gpt-live-1","gpt-live-1.0",
            "gpt-realtime-2.1","gpt-realtime-2.1-mini","gpt-realtime","gpt-realtime-mini",
            "gpt-4o-realtime-preview","gpt-4o-mini-realtime-preview"
    );
    static String canonicalOpenAiModel(String model){
        if(model==null)return "";
        String trimmed=model.trim();
        String lower=trimmed.toLowerCase(java.util.Locale.ROOT);
        if(OFFICIAL_OPENAI_MODELS.contains(lower))return lower;
        if(lower.length()>11 && lower.substring(lower.length()-11).matches("-[0-9]{4}-[0-9]{2}-[0-9]{2}")){
            String base=lower.substring(0,lower.length()-11);
            if(OFFICIAL_OPENAI_MODELS.contains(base))return lower;
        }
        return trimmed;
    }
    static boolean isOpenAiLiveModel(String model){
        return model!=null && model.trim().toLowerCase(java.util.Locale.ROOT).startsWith("gpt-live");
    }
    static String migratedModel(String provider,String saved){
        if(DEEPSEEK.equals(provider) && "deepseek-chat".equals(saved))return "deepseek-flash";
        if(OPENAI.equals(provider) && saved!=null)return canonicalOpenAiModel(saved);
        return saved;
    }
    static boolean supportsLive12Features(String model){
        if(model==null)return false;
        String m=model.trim().toLowerCase(java.util.Locale.ROOT);
        if(!m.startsWith("gpt-live-"))return false;
        String rest=m.substring("gpt-live-".length());
        if(rest.isEmpty())return false;
        int dash=rest.indexOf('-');
        String ver=dash>=0?rest.substring(0,dash):rest;
        String[] parts=ver.split("\\.",-1);
        if(parts.length==0)return false;
        for(String part:parts){
            if(part.isEmpty())return false;
            for(int i=0;i<part.length();i++){
                char ch=part.charAt(i);
                if(ch<'0' || ch>'9')return false;
            }
        }
        try{
            int major=Integer.parseInt(parts[0]);
            if(major>1)return true;
            if(major<1 || parts.length<2)return false;
            return Integer.parseInt(parts[1])>=2;
        }catch(NumberFormatException e){
            return false;
        }
    }
    static String[] allowedOpenAiVoices(String model){
        if(supportsLive12Features(model))return VOICES;
        if(isOpenAiLiveModel(model))return LIVE_11_VOICES;
        return REALTIME_VOICES;
    }
    static String defaultVoiceFor(String provider,String model){
        if(OPENAI.equals(provider))return "marin";
        return voices(provider)[0];
    }
    static String compatibleVoice(String provider,String model,String requestedVoice){
        if(!OPENAI.equals(provider)){
            return requestedVoice==null || requestedVoice.isBlank()?voices(provider)[0]:requestedVoice;
        }
        String[] allowed=allowedOpenAiVoices(model);
        if(requestedVoice!=null){
            for(String v:allowed)if(v.equals(requestedVoice))return requestedVoice;
        }
        return "marin";
    }
    static String normalizedSpeechEagerness(String value){
        if(value==null)return DEFAULT_SPEECH_EAGERNESS;
        String norm=value.trim().toLowerCase(java.util.Locale.ROOT);
        for(String opt:SPEECH_EAGERNESS_OPTIONS)if(opt.equals(norm))return opt;
        return DEFAULT_SPEECH_EAGERNESS;
    }
    String speechEagerness(){
        return normalizedSpeechEagerness(prefs.getString(field(OPENAI,"speechEagerness"),DEFAULT_SPEECH_EAGERNESS));
    }
    boolean includeInputAudio(){
        return prefs.getBoolean(field(OPENAI,"includeInputAudio"),true);
    }
    static String[] voices(String provider){
        return switch(provider){
            case GEMINI -> GEMINI_VOICES;
            case QWEN -> QWEN_VOICES;
            case DOUBAO -> DOUBAO_VOICES;
            case MIMO -> MIMO_VOICES;
            default -> VOICES;
        };
    }
    String voice(String provider){
        String m=model(provider);
        String saved=prefs.getString(field(provider,"voice"),defaultVoiceFor(provider,m));
        return compatibleVoice(provider,m,saved);
    }
    String baseUrl(String provider){return prefs.getString(field(provider,"baseUrl"),"").trim();}
    static boolean isValidUrl(String custom){
        if(custom==null)return false;
        String trimmed=custom.trim();
        while(trimmed.endsWith("/"))trimmed=trimmed.substring(0,trimmed.length()-1);
        if(trimmed.isEmpty())return false;
        String lower=trimmed.toLowerCase(java.util.Locale.ROOT);
        if(!lower.startsWith("https://") && !lower.startsWith("wss://"))return false;
        String httpEquiv=lower.startsWith("wss://")?"https://"+trimmed.substring(6):trimmed;
        okhttp3.HttpUrl parsed=okhttp3.HttpUrl.parse(httpEquiv);
        return parsed!=null && !parsed.host().isEmpty();
    }
    static String normalizedUrl(String custom,String fallback){
        if(!isValidUrl(custom))return fallback;
        String trimmed=custom.trim();
        while(trimmed.endsWith("/"))trimmed=trimmed.substring(0,trimmed.length()-1);
        return trimmed;
    }
    String appId(String provider){return prefs.getString(field(provider,"appId"),"").trim();}
    String resourceId(String provider){
        String saved=prefs.getString(field(provider,"resourceId"),"").trim();
        return saved.isEmpty()?DOUBAO_RESOURCE_ID:saved;
    }
    String appKey(String provider){
        String saved=prefs.getString(field(provider,"appKey"),"").trim();
        return saved.isEmpty()?DOUBAO_APP_KEY:saved;
    }
    static String providerDisplayName(String provider){
        return switch(provider){
            case QWEN -> "Alibaba Cloud Model Studio";
            case DOUBAO -> "ByteDance Doubao";
            case MIMO -> "Xiaomi MiMo";
            case GEMINI -> "Gemini Live";
            case DEEPSEEK -> "DeepSeek";
            default -> "OpenAI";
        };
    }
    boolean hasKey(String provider){return prefs.contains(field(provider,"key"));}
    boolean hasCredentials(String provider){
        if(DOUBAO.equals(provider))return hasKey(DOUBAO) && !appId(DOUBAO).isBlank();
        return hasKey(provider);
    }
    String summaryProvider(){
        if(hasKey(DEEPSEEK))return DEEPSEEK;
        String active=engine();
        if((QWEN.equals(active) || MIMO.equals(active) || OPENAI.equals(active)) && hasKey(active))return active;
        return null;
    }
    boolean summaryEnabled(){return prefs.getBoolean("summary",false) && summaryProvider()!=null;}
    boolean auto() { return prefs.getBoolean("auto", false); }
    boolean recording() { return prefs.getBoolean("recording", false); }
    void auto(boolean value) { prefs.edit().putBoolean("auto", value).apply(); }
    /**
     * Remembered vertical offset (px) of the in-call overlay, shared by the card and the side capsule.
     * 0.8.0 uses a new key so the old top-of-screen position is dropped for the mid-screen default.
     */
    int overlayY(int fallback){return prefs.getInt("overlayYMid",fallback);}
    void saveOverlayY(int y){prefs.edit().putInt("overlayYMid",y).apply();}
    void markMicMutedByApp(boolean originalMuted,String callKey,long timestampMs){
        if(callKey==null || callKey.isEmpty())return;
        prefs.edit().putBoolean("micMutedByApp",true).putBoolean("micOriginalMuted",originalMuted)
                .putString("micCallKey",callKey).putLong("micMutedAtMs",timestampMs).apply();
    }
    void clearMicMutedByApp(){
        if(prefs.getBoolean("micMutedByApp",false)){
            prefs.edit().remove("micMutedByApp").remove("micOriginalMuted")
                    .remove("micCallKey").remove("micMutedAtMs").apply();
        }
    }
    boolean micMutedByApp(){return prefs.getBoolean("micMutedByApp",false);}
    boolean micOriginalMuted(){return prefs.getBoolean("micOriginalMuted",false);}
    String micCallKey(){return prefs.getString("micCallKey","");}
    long micMutedAtMs(){return prefs.getLong("micMutedAtMs",0L);}

    private SecretKey secret(String provider, boolean create) throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey k = (SecretKey) ks.getKey("jiexian-"+provider, null);
        if (k != null) return k;
        if (!create) throw new GeneralSecurityException("Please enter the API key again");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder("jiexian-"+provider, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    void stageKey(SharedPreferences.Editor edit,String provider,String key) throws GeneralSecurityException, IOException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, secret(provider,true));
        byte[] encrypted = c.doFinal(key.getBytes(StandardCharsets.UTF_8));
        edit.putString(field(provider,"iv"), Base64.encodeToString(c.getIV(), Base64.NO_WRAP))
                .putString(field(provider,"key"), Base64.encodeToString(encrypted, Base64.NO_WRAP));
    }
    String key(String provider) throws GeneralSecurityException, IOException {
        var stored=prefs.getAll();
        String ciphertext=(String)stored.get(field(provider,"key"));
        return ciphertext==null?"":decryptKey(provider,(String)stored.get(field(provider,"iv")),ciphertext);
    }
    String decryptKey(String provider,String iv,String ciphertext) throws GeneralSecurityException, IOException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, secret(provider,false), new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
    void forgetKey(String provider){
        var edit=prefs.edit().remove(field(provider,"key")).remove(field(provider,"iv"));
        if(provider.equals(engine()))edit.putBoolean("auto",false);
        if(provider.equals(DEEPSEEK))edit.putBoolean("summary",false);
        edit.apply();
    }
}
