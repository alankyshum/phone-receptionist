package local.jiexian.phone;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class SettingsActivity extends Screen {
    private static final String[] LIVE_PROVIDERS={Config.OPENAI,Config.QWEN,Config.DOUBAO,Config.MIMO,Config.GEMINI};
    private Config config;
    private final List<TextView> engineTabs=new ArrayList<>();
    private final List<ProviderFields> liveFields=new ArrayList<>();
    private ProviderFields openAi,qwen,doubao,mimo,gemini,deepSeek;
    private int selectedIndex;
    private EditText ownerName,greeting,greetingCantonese,rules;
    private int callLimit;
    private final List<TextView> limitChips=new ArrayList<>();
    private int delaySec;
    private TextView delayValue;
    private SeekBar delayBar;
    private Switch recording,summary;
    private TextView realtimeStatus,summaryStatus;
    private VoiceEngine probe;
    private VoicePreview preview;
    private ProviderFields previewFields;

    /** Display text for a voice chip. Only the label carries the note; the stored value stays the bare id. */
    static String voiceLabel(String provider,String id){
        if(Config.OPENAI.equals(provider)){
            if("bailin".equals(id))return "bailin · Mandarin female";
            if("tanyang".equals(id))return "tanyang · Mandarin male";
            if("marin".equals(id))return "marin · female (recommended)";
            if("cedar".equals(id))return "cedar · male (recommended)";
            if("stone".equals(id))return "stone · steady male";
            if("pearl".equals(id))return "pearl · bright, soft female";
            if("willow".equals(id))return "willow · relaxed female";
            if("vesper".equals(id))return "vesper · deep male";
            if("senda".equals(id))return "senda · Spanish female";
            if("lino".equals(id))return "lino · Spanish male";
            if("aabha".equals(id))return "aabha · Indian English female";
            if("sandeul".equals(id))return "sandeul · Korean";
            if("yaz".equals(id))return "yaz · Turkish female";
            if("orkun".equals(id))return "orkun · Turkish male";
            if("yomna".equals(id))return "yomna · Arabic female";
            if("nader".equals(id))return "nader · Arabic male";
        }else if(Config.QWEN.equals(provider)){
            if("Cherry".equals(id))return "Cherry · gentle female";
            if("Serena".equals(id))return "Serena · warm female";
            if("Ethan".equals(id))return "Ethan · natural male";
            if("Chelsie".equals(id))return "Chelsie · sweet, lively female";
            if("Tina".equals(id))return "Tina · crisp female";
        }else if(Config.DOUBAO.equals(provider)){
            if("zh_female_vv_jupiter_bigtts".equals(id))return "VV · lively female";
            if("zh_female_xiaohe_jupiter_bigtts".equals(id))return "Xiaohe · friendly female";
            if("zh_male_yunzhou_jupiter_bigtts".equals(id))return "Yunzhou · steady male";
            if("zh_male_xiaotian_jupiter_bigtts".equals(id))return "Xiaotian · bright male";
        }else if(Config.MIMO.equals(provider)){
            if("mimo_default".equals(id))return "mimo_default · MiMo default";
            if("default_zh".equals(id))return "default_zh · Chinese female";
            if("Chloe".equals(id))return "Chloe · lively female";
            if("default_en".equals(id))return "default_en · English female";
        }
        return id;
    }

    private final class ProviderFields {
        final String provider;
        final LinearLayout box;
        final EditText secret,model,baseUrl,appId,resourceId;
        final Button clear;
        final List<TextView> voiceChips=new ArrayList<>();
        final List<String[]> presets=new ArrayList<>();
        final List<TextView> presetChips=new ArrayList<>();
        final LinearLayout live12Box;
        final List<TextView> eagernessChips=new ArrayList<>();
        final Switch includeAudio;
        String voice,eagerness;
        Button listen;
        ProviderFields(LinearLayout parent,String provider,boolean live){
            this.provider=provider;
            box=column();parent.addView(box,wide());

            if(Config.DOUBAO.equals(provider)){
                fieldTitle(box,"App ID (from the Volcano Engine console)");
                appId=input(box,"Enter the App ID",config.appId(provider),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                fieldTitle(box,"Access Key / Token");
            }else{
                appId=null;
                fieldTitle(box,"API Key");
            }

            LinearLayout keyRow=row(box);
            secret=input(null,"","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            secret.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
            secret.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            keyRow.addView(secret,weight(1));gap(keyRow,6);
            clear=small(keyRow,"Clear key",Tone.GHOST,this::confirmForget);clear.setTextColor(RED);
            keyHint();

            if(Config.DOUBAO.equals(provider)){
                fieldTitle(box,"Resource ID (usually keep the default)");
                resourceId=input(box,Config.DOUBAO_RESOURCE_ID,config.resourceId(provider),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            }else resourceId=null;

            fieldTitle(box,"Model");
            model=input(box,"Model name",config.model(provider),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            switch(provider){
                case Config.OPENAI -> {
                    presets.add(new String[]{"Full-duplex flagship "+Config.DEFAULT_MODEL,Config.DEFAULT_MODEL});
                    presets.add(new String[]{"Stable "+Config.LIVE_11_MODEL,Config.LIVE_11_MODEL});
                    presets.add(new String[]{"Legacy compatible "+Config.REALTIME_MODEL,Config.REALTIME_MODEL});
                }
                case Config.QWEN -> {
                    presets.add(new String[]{"Qwen3.8 Omni Flash",Config.QWEN_MODEL});
                    presets.add(new String[]{"Qwen Omni Turbo","qwen-omni-turbo-realtime-latest"});
                }
                case Config.DOUBAO -> {
                    presets.add(new String[]{"Doubao end-to-end 1.2.1.1",Config.DOUBAO_MODEL});
                }
                case Config.MIMO -> {
                    presets.add(new String[]{"MiMo-V2.6 Flash",Config.MIMO_MODEL});
                    presets.add(new String[]{"MiMo-V2.6 Pro","mimo-v2.6-pro"});
                }
                case Config.GEMINI -> presets.add(new String[]{"Restore default model",Config.GEMINI_MODEL});
            }
            if(!presets.isEmpty()){
                Flow chips=flow(box,8,8);
                for(String[] preset:presets)presetChips.add(chip(chips,preset[0],()->{
                    stopPreview();model.setText(preset[1]);caretToEnd(model);
                }));
                model.addTextChangedListener(new TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                    public void onTextChanged(CharSequence s,int a,int b,int c){}
                    public void afterTextChanged(Editable s){
                        if(previewFields==ProviderFields.this)stopPreview();
                        markPresets();markVoices();
                    }
                });
                markPresets();
            }

            if(live){
                String savedUrl=config.baseUrl(provider);
                LinearLayout urlWrap=column();
                TextView urlToggle=small(box,savedUrl.isEmpty()?"▸ Custom endpoint / relay (optional)":"▾ Custom endpoint (set)",Tone.GHOST,null);
                ((LinearLayout.LayoutParams)urlToggle.getLayoutParams()).topMargin=dp(10);
                String urlHint=switch(provider){
                    case Config.QWEN -> "Official by default; or wss://<WorkspaceId>.cn-beijing.maas.aliyuncs.com/api-ws/v1/realtime";
                    case Config.DOUBAO -> "Default wss://openspeech.bytedance.com/api/v3/realtime/dialogue";
                    case Config.MIMO -> "Default https://api.xiaomimimo.com/v1";
                    case Config.GEMINI -> "Official by default: wss://generativelanguage.googleapis.com/...";
                    default -> "Official wss://... by default; a compatible relay URL also works";
                };
                baseUrl=input(urlWrap,urlHint,savedUrl,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
                urlWrap.setVisibility(savedUrl.isEmpty()?View.GONE:View.VISIBLE);
                urlToggle.setOnClickListener(v->{
                    boolean show=urlWrap.getVisibility()!=View.VISIBLE;
                    urlWrap.setVisibility(show?View.VISIBLE:View.GONE);
                    urlToggle.setText(show?"▾ Hide custom endpoint":"▸ Custom endpoint / relay (optional)");
                });
                box.addView(urlWrap,wide());

                fieldTitle(box,"Voice");
                if(Config.OPENAI.equals(provider))note(box,"marin and cedar are recommended. Preview a voice before using it.");
                String[] options=Config.voices(provider);
                String saved=config.voice(provider);
                voice=Arrays.asList(options).contains(saved)?saved:options[0];
                Flow chips=flow(box,8,8);
                for(String id:options){
                    TextView chip=chip(chips,voiceLabel(provider,id),()->{
                        if(previewFields==this)stopPreview();
                        voice=id;markVoices();
                    });
                    chip.setTag(id);voiceChips.add(chip);
                }
                if(Config.OPENAI.equals(provider)){
                    live12Box=column();
                    fieldTitle(live12Box,"Reply eagerness (gpt-live-1.2 only)");
                    eagerness=config.speechEagerness();
                    Flow eagerFlow=flow(live12Box,8,8);
                    String[][] eagerOpts={
                            {"low","Patient · low"},
                            {"medium","Balanced · medium"},
                            {"high","Quick · high"}
                    };
                    for(String[] opt:eagerOpts){
                        String val=opt[0];
                        TextView c=chip(eagerFlow,opt[1],()->{
                            eagerness=val;
                            markEagerness();
                        });
                        c.setTag(val);
                        eagernessChips.add(c);
                    }
                    markEagerness();
                    note(live12Box,"For pickup codes or long numbers choose Patient or Balanced, so the assistant doesn't jump in during pauses.");
                    includeAudio=switchRow(live12Box,"Send caller audio to the delegate (1.2 only)",
                            "Sends the caller's audio to the delegate model to better recognise robocalls and collection tone",null);
                    includeAudio.setChecked(config.includeInputAudio());
                    box.addView(live12Box,wide());
                }else{
                    live12Box=null;
                    includeAudio=null;
                }
                markVoices();
                LinearLayout actions=row(box);((LinearLayout.LayoutParams)actions.getLayoutParams()).topMargin=dp(16);
                listen=button(null,"▶ Preview this voice",Tone.TONAL,()->togglePreview(this));
                actions.addView(listen,weight(1));gap(actions,10);
                Button test=button(null,"Save and test connection",Tone.PRIMARY,SettingsActivity.this::testVoice);
                actions.addView(test,weight(1));
            }else{
                baseUrl=null;
                voice=null;
                live12Box=null;
                includeAudio=null;
            }
        }
        void markEagerness(){
            for(TextView c:eagernessChips)chip(c,c.getTag().equals(eagerness));
        }
        void markPresets(){
            String raw=model.getText().toString().trim();
            String current=Config.OPENAI.equals(provider)?Config.canonicalOpenAiModel(raw):raw;
            for(int i=0;i<presets.size();i++)chip(presetChips.get(i),presets.get(i)[1].equals(current));
        }
        void markVoices(){
            if(Config.OPENAI.equals(provider)){
                String currentModel=model.getText().toString().trim();
                boolean live12=Config.supportsLive12Features(currentModel);
                if(live12Box!=null)live12Box.setVisibility(live12?View.VISIBLE:View.GONE);
                var allowed=Arrays.asList(Config.allowedOpenAiVoices(currentModel));
                voice=Config.compatibleVoice(provider,currentModel,voice);
                for(TextView chip:voiceChips){
                    chip.setVisibility(allowed.contains(chip.getTag())?View.VISIBLE:View.GONE);
                    chip(chip,chip.getTag().equals(voice));
                }
                return;
            }
            for(TextView chip:voiceChips){
                chip.setVisibility(View.VISIBLE);
                chip(chip,chip.getTag().equals(voice));
            }
        }
        void confirmForget(){
            new AlertDialog.Builder(SettingsActivity.this).setTitle("Clear key")
                    .setMessage("Remove the encrypted "+Config.providerDisplayName(provider)+" key saved on this phone? You will need to enter it again.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove",(d,w)->{
                        config.forgetKey(provider);secret.setText("");keyHint();
                        if(provider.equals(Config.DEEPSEEK) && !config.summaryEnabled())summary.setChecked(false);
                    }).show();
        }
        void keyHint(){
            boolean saved=config.hasKey(provider);
            secret.setHint(saved?"Saved and encrypted · type a new key to replace it":"Paste your key here");
            clear.setVisibility(saved?View.VISIBLE:View.GONE);
        }
        boolean valid(){
            if(Config.DOUBAO.equals(provider) && appId!=null && appId.getText().toString().isBlank()){
                appId.setError("Enter the Doubao App ID");return false;
            }
            if(baseUrl!=null){
                String rawUrl=baseUrl.getText().toString().trim();
                if(!rawUrl.isEmpty() && !Config.isValidUrl(rawUrl)){
                    baseUrl.setError("Enter a valid https:// or wss:// URL");return false;
                }
            }
            if(!model.getText().toString().isBlank())return true;
            model.setError("Enter a model name");return false;
        }
        boolean hasKey(){return config.hasKey(provider) || !secret.getText().toString().isBlank();}
        boolean hasCredentials(){
            if(!hasKey())return false;
            return !Config.DOUBAO.equals(provider) || (appId!=null && !appId.getText().toString().isBlank());
        }
        boolean stage(SharedPreferences.Editor edit){
            String key=secret.getText().toString().trim();
            if(!key.isEmpty()){
                try{config.stageKey(edit,provider,key);}catch(Exception error){secret.setError("Could not save the key");return false;}
            }
            edit.putString(Config.field(provider,"model"),Config.migratedModel(provider,model.getText().toString().trim()));
            if(voice!=null)edit.putString(Config.field(provider,"voice"),voice);
            if(baseUrl!=null)edit.putString(Config.field(provider,"baseUrl"),baseUrl.getText().toString().trim());
            if(appId!=null)edit.putString(Config.field(provider,"appId"),appId.getText().toString().trim());
            if(resourceId!=null){
                String rid=resourceId.getText().toString().trim();
                edit.putString(Config.field(provider,"resourceId"),rid.isEmpty()?Config.DOUBAO_RESOURCE_ID:rid);
            }
            if(Config.OPENAI.equals(provider) && eagerness!=null){
                edit.putString(Config.field(provider,"speechEagerness"),Config.normalizedSpeechEagerness(eagerness));
            }
            if(Config.OPENAI.equals(provider) && includeAudio!=null){
                edit.putBoolean(Config.field(provider,"includeInputAudio"),includeAudio.isChecked());
            }
            return true;
        }
    }

    @Override public void onCreate(Bundle state){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);super.onCreate(state);
        config=new Config(this);body.setFocusableInTouchMode(true);
        header("Model and answering rules",true);

        LinearLayout live=section("Live voice engine");
        note(live,"All keys are stored only on this phone, encrypted with AndroidKeyStore.");
        Flow tabFlow=flow(live,8,8);
        String activeEngine=config.engine();
        for(int i=0;i<LIVE_PROVIDERS.length;i++){
            final int idx=i;
            String p=LIVE_PROVIDERS[i];
            if(p.equals(activeEngine))selectedIndex=i;
            engineTabs.add(chip(tabFlow,Config.providerDisplayName(p),()->{
                if(selectedIndex==idx)return;
                stopPreview();stopProbe();strip(realtimeStatus,"");
                showEngine(idx);
            }));
        }
        openAi=new ProviderFields(live,Config.OPENAI,true);
        qwen=new ProviderFields(live,Config.QWEN,true);
        doubao=new ProviderFields(live,Config.DOUBAO,true);
        mimo=new ProviderFields(live,Config.MIMO,true);
        gemini=new ProviderFields(live,Config.GEMINI,true);
        liveFields.addAll(List.of(openAi,qwen,doubao,mimo,gemini));
        realtimeStatus=statusStrip(live);
        showEngine(selectedIndex);

        LinearLayout policy=section("Answering and greeting");
        fieldTitle(policy,"Ring time before answering unknown callers");
        delaySec=config.ringDelaySec();
        delayValue=text("",20,TEAL_DARK,true);policy.addView(delayValue,wide());
        LinearLayout stepper=row(policy);((LinearLayout.LayoutParams)stepper.getLayoutParams()).topMargin=dp(8);
        Button minus=small(stepper,"−",Tone.OUTLINE,()->delayBar.setProgress(delayBar.getProgress()-1));
        minus.setTextSize(20);minus.setLayoutParams(new LinearLayout.LayoutParams(dp(46),dp(46)));minus.setPadding(0,0,0,0);
        delayBar=new SeekBar(this);delayBar.setMax(13);delayBar.setProgress(delaySec-2);
        delayBar.setProgressTintList(ColorStateList.valueOf(TEAL));delayBar.setThumbTintList(ColorStateList.valueOf(TEAL));
        delayBar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFCBD5E1));
        delayBar.setContentDescription("Ring time before answering unknown callers");
        stepper.addView(delayBar,weight(1));
        Button plus=small(stepper,"+",Tone.OUTLINE,()->delayBar.setProgress(delayBar.getProgress()+1));
        plus.setTextSize(20);plus.setLayoutParams(new LinearLayout.LayoutParams(dp(46),dp(46)));plus.setPadding(0,0,0,0);
        delayBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){delaySec=progress+2;showDelay();}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        showDelay();
        note(policy,"Adjustable from 2 to 15 seconds. Saved contacts are never auto-answered.");
        fieldTitle(policy,"Your name (optional, used where the greetings say {name})");
        ownerName=input(policy,"Your name",config.ownerName(),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        fieldTitle(policy,"English greeting");
        greeting=input(policy,Config.DEFAULT_GREETING,config.greetingTemplate(CallLanguage.ENGLISH),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        fieldTitle(policy,"Cantonese greeting (Hong Kong numbers)");
        greetingCantonese=input(policy,Config.DEFAULT_GREETING_CANTONESE,config.greetingTemplate(CallLanguage.CANTONESE),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        fieldTitle(policy,"Maximum call length");
        callLimit=config.maxCallMinutes();
        Flow limits=flow(policy,8,8);
        for(int minutes:Config.CALL_LIMIT_MINUTES){
            TextView limit=chip(limits,minutes+" min",()->{callLimit=minutes;markLimits();});
            limit.setTag(minutes);limitChips.add(limit);
        }
        markLimits();
        LinearLayout rulesHead=row(policy);rulesHead.setPadding(0,dp(10),0,dp(4));
        rulesHead.addView(text("Answering rules and presets",13.5f,BODY,true),weight(1));
        small(rulesHead,"Restore default",Tone.GHOST,()->{greeting.setText(Config.DEFAULT_GREETING);greetingCantonese.setText(Config.DEFAULT_GREETING_CANTONESE);rules.setText(config.defaultRules());});
        Flow presets=flow(policy,8,8);
        chip(presets,"Everyday deliveries",()->rules.setText(Config.RULE_PRESET_DAILY));
        chip(presets,"Strict spam blocking",()->rules.setText(Config.RULE_PRESET_STRICT));
        chip(presets,"Polite business",()->rules.setText(Config.RULE_PRESET_BUSINESS));
        rules=input(policy,"",config.rules(),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        rules.setMinLines(6);rules.setMaxLines(14);rules.setTextSize(15);rules.setLineSpacing(dp(6),1);
        ((LinearLayout.LayoutParams)rules.getLayoutParams()).topMargin=dp(8);

        LinearLayout post=section("");
        summary=switchRow(post,"Smart summary after calls","Optional · uses DeepSeek if you add a DeepSeek key; otherwise reuses Model Studio/MiMo/OpenAI",null);
        summary.setChecked(config.summaryEnabled());
        deepSeek=new ProviderFields(post,Config.DEEPSEEK,false);
        summaryStatus=statusStrip(post);
        button(post,"Save and test summary connection",Tone.TONAL,()->{
            if(!save(Scope.SUMMARY))return;
            strip(summaryStatus,"Testing…");
            DeepSeekSummary.test(config,s->{if(!isDestroyed())strip(summaryStatus,s);});
        });

        LinearLayout audio=section("");
        recording=switchRow(audio,"Two-channel recording on this phone","Call audio and captions are stored only in this app's private storage",null);
        recording.setChecked(config.recording());

        showFooter();
        Button saveAll=button(footer,"Save all settings",Tone.PRIMARY,()->{if(save(Scope.ALL)){message("Settings saved");finish();}});
        ((LinearLayout.LayoutParams)saveAll.getLayoutParams()).topMargin=0;
        saveAll.setMinHeight(dp(52));saveAll.setTextSize(16.5f);
        body.requestFocus();
    }

    private void showEngine(int position){
        selectedIndex=position;
        for(int i=0;i<engineTabs.size();i++)chip(engineTabs.get(i),i==position);
        for(int i=0;i<liveFields.size();i++)liveFields.get(i).box.setVisibility(i==position?View.VISIBLE:View.GONE);
    }

    private void markLimits(){for(TextView c:limitChips)chip(c,(Integer)c.getTag()==callLimit);}
    private void showDelay(){delayValue.setText("Answers after "+delaySec+" seconds");delayValue.setError(null);}

    private enum Scope { ALL, LIVE, SUMMARY }
    private boolean save(Scope scope){
        ProviderFields selected=liveFields.get(selectedIndex);
        List<ProviderFields> fields=switch(scope){
            case ALL -> {
                var list=new ArrayList<>(liveFields);
                list.add(deepSeek);
                yield list;
            }
            case LIVE -> List.of(selected);
            case SUMMARY -> List.of(deepSeek);
        };
        for(ProviderFields field:fields){
            if(scope==Scope.ALL && field!=selected && !field.hasKey())continue;
            if(!field.valid()){
                if(scope==Scope.ALL){
                    int idx=liveFields.indexOf(field);
                    if(idx>=0)showEngine(idx);
                    field.model.requestFocus();message("Enter the "+Config.providerDisplayName(field.provider)+" required field");
                }
                return false;
            }
        }
        if(scope==Scope.LIVE && !selected.hasCredentials()){
            if(Config.DOUBAO.equals(selected.provider) && selected.appId!=null && selected.appId.getText().toString().isBlank()){
                selected.appId.setError("Enter the Doubao App ID");
            }else selected.secret.setError("Enter the live voice key");
            return false;
        }
        SharedPreferences.Editor edit=config.prefs.edit();
        if(scope==Scope.ALL && !stagePolicy(edit))return false;
        for(ProviderFields field:fields)if(!field.stage(edit))return false;
        if(scope!=Scope.SUMMARY){
            edit.putString("engine",selected.provider);
            if(!selected.hasCredentials())edit.putBoolean("auto",false);
        }
        if(scope!=Scope.LIVE)edit.putBoolean("summary",summary.isChecked());
        edit.apply();
        for(ProviderFields field:fields){field.secret.setText("");field.keyHint();}
        return true;
    }

    private boolean stagePolicy(SharedPreferences.Editor edit){
        int seconds=delaySec;
        if(seconds<2 || seconds>15){delayValue.setError("Choose 2 to 15 seconds");return false;}
        String hello=greeting.getText().toString().trim(),policy=rules.getText().toString().trim();
        String cantonese=greetingCantonese.getText().toString().trim();
        if(!Config.validGreeting(hello)){greeting.setError("The greeting must not claim to be the owner");return false;}
        if(!Config.validGreeting(cantonese)){greetingCantonese.setError("The greeting must not claim to be the owner");return false;}
        if(policy.isEmpty()){rules.setError("Enter the answering rules");return false;}
        edit.putString("ownerName",ownerName.getText().toString().trim()).putInt("maxCallMinutes",callLimit)
                .putString("greetingCantonese",cantonese).putString("greeting",hello).putString("rules",policy).putInt("ringDelay",seconds)
                .putBoolean("recording",recording.isChecked());return true;
    }

    private void stopProbe(){if(probe!=null){probe.close();probe=null;}}
    private void stopPreview(){
        if(preview==null)return;
        preview.close();preview=null;
        previewFields.listen.setText("▶ Preview this voice");paint(previewFields.listen,Tone.TONAL);
        previewFields=null;strip(realtimeStatus,"");
    }

    /** Plays the voice from the unsaved form values only; nothing is written to SharedPreferences. */
    private void togglePreview(ProviderFields fields){
        if(preview!=null){stopPreview();return;}
        stopProbe();
        String text=VoicePreview.sample(Config.render(greeting.getText().toString(),ownerName.getText().toString(),CallLanguage.ENGLISH));
        if(text==null){greeting.setError("The greeting must not claim to be the owner");return;}
        if(!fields.valid())return;
        if(!fields.hasCredentials()){fields.secret.setError("Enter the live voice credentials");return;}
        String voice=fields.voice;
        var selection=new VoiceEngine.Selection(fields.provider,fields.model.getText().toString().trim(),voice);
        previewFields=fields;fields.listen.setText("■ Stop preview");paint(fields.listen,Tone.WARN_SOLID);
        strip(realtimeStatus,"Generating preview speech ("+voice+")…");
        preview=new VoicePreview(config,text,selection,status->{stopPreview();strip(realtimeStatus,status);});
        preview.start(
                fields.secret.getText().toString().trim(),
                fields.baseUrl==null?null:fields.baseUrl.getText().toString().trim(),
                fields.appId==null?null:fields.appId.getText().toString().trim(),
                fields.resourceId==null?null:fields.resourceId.getText().toString().trim()
        );
    }

    private void testVoice(){
        stopPreview();stopProbe();
        if(!save(Scope.LIVE))return;
        strip(realtimeStatus,"Opening a live voice session…");
        probe=VoiceEngine.create(config,new VoiceEngine.Events(){
            public void ready(){strip(realtimeStatus,Config.providerDisplayName(config.engine())+" model connected");stopProbe();}
            public void failed(String why){strip(realtimeStatus,why);probe=null;}
        },"Settings page test");probe.open(12000);
    }
    @Override protected void onStop(){stopPreview();stopProbe();super.onStop();}
    @Override protected void onDestroy(){
        stopPreview();stopProbe();
        super.onDestroy();
    }
}
