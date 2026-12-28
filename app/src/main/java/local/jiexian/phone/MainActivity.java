package local.jiexian.phone;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Screen {
    private TextView engineBadge,audioPill,contactsPill,keyPill,overlayPill,lineStatus,autoSubtitle,armNote;
    private TextView callBadge,callText,captionsEmpty;
    private Button contacts,lineRegion,grant,keyButton,overlayGrant,arm,manual,rejectBtn,answerSelf,take,mic,sendGuide;
    private LinearLayout permissionBox,callCard,ringRow,actionRow,coaching,captionBox,history;
    private String renderedCallId="",setupNotice="";
    private CaptionScroll captionScroll;
    private EditText guideText;
    private String draftCall="";
    private Switch auto;
    private boolean drawing;
    private String historyKey="",callState="",captionsShown="";
    private Boolean micOpen,armShown;
    private final LineAccess.Listener updates=this::render;
    private final Runnable expiry=this::render;
    private final Runnable chipRetry=this::render;
    private final ChipRow chips=new ChipRow(chipRetry);

    @Override public void onCreate(Bundle b){
        super.onCreate(b);LineAccess.init(this);
        buildHeader();
        buildCallCard();
        buildOverview();
        buildHistory();
        if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                && !config.prefs.getBoolean("askedNotifications",false)){
            config.prefs.edit().putBoolean("askedNotifications",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);
        }
    }

    private void buildHeader(){
        top.setVisibility(View.VISIBLE);top.setPadding(dp(20),dp(14),dp(16),dp(6));
        LinearLayout r=row(top);
        LinearLayout titles=column();
        titles.addView(text("Phone Receptionist",27,p.INK,true),wide());
        LinearLayout sub=row(titles);sub.setPadding(0,dp(8),0,0);
        engineBadge=badge(sub,"",p.TEAL,p.TEAL_SOFT);
        r.addView(titles,weight(1));
        Button settings=small(r,"Settings and voices",Tone.OUTLINE,()->startActivity(new Intent(this,SettingsActivity.class)));
        settings.setMinHeight(dp(42));settings.setMinimumHeight(dp(42));
    }

    private void buildCallCard(){
        callCard=card(body);callCard.setVisibility(View.GONE);
        LinearLayout head=row(callCard);
        callBadge=badge(head,"",p.AMBER,p.AMBER_SOFT);
        spacer(head);
        callText=text("",17,p.INK,true);callText.setPadding(0,dp(12),0,dp(2));callCard.addView(callText,wide());

        captionScroll=new CaptionScroll(this,dp(300));captionScroll.setVerticalScrollBarEnabled(false);
        captionScroll.setNestedScrollingEnabled(true);
        captionBox=column();captionBox.setPadding(0,0,0,dp(4));
        captionScroll.addView(captionBox,new FrameLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=wide();lp.topMargin=dp(6);callCard.addView(captionScroll,lp);
        captionsEmpty=note(callCard,"Live captions appear here");captionsEmpty.setVisibility(View.GONE);

        coaching=column();coaching.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp=wide();clp.topMargin=dp(14);callCard.addView(coaching,clp);
        coaching.setBackground(round(p.FIELD,16,p.LINE));coaching.setPadding(dp(12),dp(10),dp(12),dp(12));
        TextView title=text("Live text guidance",13.5f,p.BODY,true);title.setPadding(0,dp(2),0,0);coaching.addView(title,wide());
        Flow quick=flow(coaching,8,8);
        for(int i=0;i<3;i++){
            TextView chip=chip(quick,"",()->{});
            chips.bind(chip,choice->{
                PhoneService service=PhoneService.current;
                if(service!=null && service.matches(choice.callId()) && !service.quickGuide(choice.chip().prompt()))
                    message(service.guideFailure());
            });
        }
        LinearLayout send=row(coaching);((LinearLayout.LayoutParams)send.getLayoutParams()).topMargin=dp(10);
        guideText=input(null,"Type what the assistant should ask…","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        guideText.setMaxLines(4);
        guideText.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                PhoneService service=PhoneService.current;
                if(!drawing && service!=null && draftCall.equals(service.activeRecordId()))service.editGuide(s.toString());
            }
            public void afterTextChanged(android.text.Editable s){}
        });
        send.addView(guideText,weight(1));gap(send,8);
        sendGuide=button(null,"Send",Tone.PRIMARY,this::sendGuide);
        send.addView(sendGuide,new LinearLayout.LayoutParams(-2,-2));

        // Ringing fallback (overlay not permitted): hero AI button on top, left-reject / right-answer below.
        ringRow=column();
        LinearLayout.LayoutParams rlp=wide();rlp.topMargin=dp(12);callCard.addView(ringRow,rlp);
        manual=button(null,"Let AI answer now",Tone.PRIMARY,()->{});
        bindAction(manual,"answer");
        manual.setMinHeight(dp(54));manual.setTextSize(16.5f);manual.setSingleLine(true);
        ringRow.addView(manual,wide());
        LinearLayout bottomRing=row(null);
        LinearLayout.LayoutParams brlp=wide();brlp.topMargin=dp(10);ringRow.addView(bottomRing,brlp);
        rejectBtn=button(null,"Decline",Tone.DANGER_SOLID,()->{});
        bindAction(rejectBtn,"reject");
        rejectBtn.setMinHeight(dp(50));rejectBtn.setTextSize(15.5f);rejectBtn.setSingleLine(true);
        bottomRing.addView(rejectBtn,new LinearLayout.LayoutParams(0,-2,1));gap(bottomRing,10);
        answerSelf=button(null,"I'll answer",Tone.GO,()->{});
        bindAction(answerSelf,"self");
        answerSelf.setMinHeight(dp(50));answerSelf.setTextSize(15.5f);answerSelf.setSingleLine(true);
        bottomRing.addView(answerSelf,new LinearLayout.LayoutParams(0,-2,1));
        actionRow=row(callCard);((LinearLayout.LayoutParams)actionRow.getLayoutParams()).topMargin=dp(12);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        mic=button(null,"",Tone.NEUTRAL,()->{if(PhoneService.current!=null)PhoneService.current.toggleMicMute();});
        mic.setTextSize(13.5f);mic.setMaxLines(2);
        actionRow.addView(mic,new LinearLayout.LayoutParams(0,-2,1.45f));gap(actionRow,10);
        take=button(null,"Take over",Tone.PRIMARY,()->{});
        bindAction(take,"take");
        take.setMinHeight(dp(54));take.setTextSize(16);
        actionRow.addView(take,new LinearLayout.LayoutParams(0,-2,1));
    }

    private void bindAction(Button button,String command){
        new TapBinding<>(()->renderedCallId,(String expected)->{
            PhoneService service=PhoneService.current;
            if(service!=null)service.action(command,expected);
        }).bind(button);
    }
    private void sendGuide(){
        PhoneService service=PhoneService.current;
        String words=guideText.getText().toString();
        if(words.isBlank()){guideText.requestFocus();return;}
        if(service==null || !service.guide(words))message(service==null?"Can't send right now. Try again when the assistant resumes":service.guideFailure());
    }

    private void buildOverview(){
        LinearLayout box=section("Status");
        Flow pills=flow(box,8,8);
        audioPill=badge(null,"",p.GREEN,p.GREEN_SOFT);pills.addView(audioPill);
        contactsPill=badge(null,"",p.GREEN,p.GREEN_SOFT);pills.addView(contactsPill);
        keyPill=badge(null,"",p.GREEN,p.GREEN_SOFT);pills.addView(keyPill);
        overlayPill=badge(null,"",p.GREEN,p.GREEN_SOFT);pills.addView(overlayPill);
        lineStatus=note(box,"");lineStatus.setPadding(0,dp(10),0,0);
        permissionBox=column();box.addView(permissionBox,wide());
        grant=button(permissionBox,"Allow phone audio",Tone.WARN,LineAccess::request);
        contacts=button(permissionBox,"Allow contacts access",Tone.WARN,()->requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},42));
        lineRegion=button(permissionBox,"Allow caller SIM region detection",Tone.WARN,()->requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE},43));
        keyButton=button(permissionBox,"Enter engine key",Tone.WARN,()->startActivity(new Intent(this,SettingsActivity.class)));
        overlayGrant=button(permissionBox,"Turn on call overlay",Tone.WARN,this::openOverlaySettings);
        LinearLayout quickTools=row(box);((LinearLayout.LayoutParams)quickTools.getLayoutParams()).topMargin=dp(10);
        Button oneTap=small(null,"⚡ Set up battery allowlist and overlay",Tone.TONAL,()->{
            setupNotice="Configuring system permissions through Shizuku / root…";
            lineStatus.setText(setupNotice);
            LineAccess.oneTapSetup(this,msg->{setupNotice=msg;render();});
        });
        quickTools.addView(oneTap,weight(1));gap(quickTools,8);
        Button diag=small(null,"Line self-test",Tone.OUTLINE,()->LineAccess.runDiagnostics(info->{
            if(!isDestroyed())new android.app.AlertDialog.Builder(this).setTitle("Device and line self-test").setMessage(info).setPositiveButton("OK",null).show();
        }));
        quickTools.addView(diag,new LinearLayout.LayoutParams(-2,-2));
        divider(box);
        TextView[] sub=new TextView[1];
        auto=switchRow(box,"Auto-answer unknown callers","",sub);autoSubtitle=sub[0];
        auto.setOnCheckedChangeListener((v,yes)->{
            if(drawing)return;
            if(yes && (!ContactsHelper.allowed(this) || !config.hasCredentials(config.engine()) || LineAccess.line==null)){
                message("Allow contacts and phone audio, and enter the key for the selected engine first");render();return;
            }
            config.auto(yes);
            if(yes && PhoneService.current!=null)PhoneService.current.reevaluateAutoAnswer();
            render();
        });
        divider(box);
        LinearLayout armRow=row(box);
        LinearLayout armText=column();
        armText.addView(text("Audio playback test",14.5f,p.INK,true),wide());
        TextView armSub=text("The next unknown call is answered and plays your voice back",12.5f,p.MUTED,false);armSub.setPadding(0,dp(4),0,0);armText.addView(armSub,wide());
        armRow.addView(armText,weight(1));gap(armRow,10);
        arm=small(armRow,"Test playback",Tone.OUTLINE,()->{
            boolean enable=!PhoneService.armed();PhoneService.arm(enable);
            LineAccess.main.removeCallbacks(expiry);
            if(enable)LineAccess.main.postDelayed(expiry,120050);
            render();
        });
        armNote=text("The first unknown call in the next two minutes can be answered automatically. After the tone, say a sentence and pause to hear it played back.",13,p.AMBER,false);
        armNote.setBackground(round(p.AMBER_SOFT,12,0));armNote.setPadding(dp(12),dp(10),dp(12),dp(10));
        LinearLayout.LayoutParams alp=wide();alp.topMargin=dp(10);box.addView(armNote,alp);armNote.setVisibility(View.GONE);
    }

    private void openOverlaySettings(){
        Uri pkg=Uri.parse("package:"+getPackageName());
        try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,pkg));}
        catch(RuntimeException e){
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,pkg));}
            catch(RuntimeException again){message("Allow Phone Receptionist to display over other apps in system settings");}
        }
    }

    private void buildHistory(){
        LinearLayout head=row(body);head.setPadding(dp(4),dp(22),dp(4),dp(2));
        head.addView(text("Call history",17,p.INK,true));
        history=column();body.addView(history,wide());
    }

    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);
        if(request==42 || request==43)render();
    }
    // The call overlay is the single in-call surface whenever it is showing; the home card only fills in without it.
    @Override protected void onResume(){super.onResume();render();}
    @Override protected void onStart(){super.onStart();LineAccess.watch(updates);LineAccess.connect();historyKey="";render();}
    @Override protected void onStop(){LineAccess.unwatch(updates);LineAccess.main.removeCallbacks(chipRetry);super.onStop();}
    @Override protected void onDestroy(){LineAccess.main.removeCallbacks(expiry);LineAccess.main.removeCallbacks(chipRetry);super.onDestroy();}

    private void render(){
        drawing=true;
        boolean permitted=ContactsHelper.allowed(this);
        boolean simRegion=checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED;
        boolean lineReady=LineAccess.line!=null;
        String engine=config.engine();
        boolean keyed=config.hasCredentials(engine);
        String name=Config.providerDisplayName(engine);
        engineBadge.setText(name+" · "+config.model(engine));
        restyle(audioPill,lineReady?"● Phone audio · ready":"● Phone audio · not ready",lineReady?p.GREEN:p.AMBER,lineReady?p.GREEN_SOFT:p.AMBER_SOFT);
        restyle(contactsPill,permitted?"● Contacts · allowed":"● Contacts · not allowed",permitted?p.GREEN:p.AMBER,permitted?p.GREEN_SOFT:p.AMBER_SOFT);
        restyle(keyPill,"● "+name+" · "+(keyed?"saved":"missing"),keyed?p.GREEN:p.AMBER,keyed?p.GREEN_SOFT:p.AMBER_SOFT);
        String baseStatus=setupNotice.isEmpty()?LineAccess.status:(LineAccess.status+" · "+setupNotice);
        lineStatus.setText(baseStatus+(permitted?"":" · without contacts access you can only hand calls over manually"));
        lineStatus.setTextColor(lineReady?p.MUTED:p.AMBER);
        grant.setVisibility(lineReady?View.GONE:View.VISIBLE);
        contacts.setVisibility(permitted?View.GONE:View.VISIBLE);
        lineRegion.setVisibility(simRegion?View.GONE:View.VISIBLE);
        keyButton.setVisibility(keyed?View.GONE:View.VISIBLE);
        boolean overlay=CallOverlay.allowed(this);
        restyle(overlayPill,overlay?"● Call overlay · on":"● Call overlay · off",overlay?p.GREEN:p.AMBER,overlay?p.GREEN_SOFT:p.AMBER_SOFT);
        overlayGrant.setVisibility(overlay?View.GONE:View.VISIBLE);
        permissionBox.setVisibility(lineReady && permitted && simRegion && keyed && overlay?View.GONE:View.VISIBLE);
        autoSubtitle.setText("Answers after "+config.ringDelaySec()+" seconds of ringing · saved contacts are never picked up");
        auto.setChecked(permitted && config.auto());

        boolean armed=PhoneService.armed();
        arm.setEnabled(permitted && lineReady);
        if(armShown==null || armShown!=armed){
            armShown=armed;arm.setText(armed?"Cancel playback test":"Test playback");paint(arm,armed?Tone.WARN_SOLID:Tone.OUTLINE);
        }
        armNote.setVisibility(armed?View.VISIBLE:View.GONE);

        PhoneService service=PhoneService.current;
        boolean ringing=service!=null && service.ringing(),running=service!=null && service.running();
        String phase=service==null?"":service.phase();
        boolean live=!phase.isEmpty();
        if(phase.isEmpty())phase=PhoneService.lastStatus;
        String callId=service==null?"":service.activeRecordId();
        renderedCallId=callId;
        if(!draftCall.isEmpty() && !draftCall.equals(callId)){
            // The call this draft belonged to has ended: only now may the draft and keyboard go.
            if(guideText.hasFocus()){hideKeyboard(guideText);guideText.clearFocus();}
            guideText.setText("");draftCall="";
        }
        boolean available=service!=null && service.coachingAvailable();
        if(available)draftCall=callId;
        if(!draftCall.isEmpty() && !TextUtils.equals(guideText.getText(),service.guideDraft())){
            guideText.setText(service.guideDraft());caretToEnd(guideText);
        }
        String words=service==null?"":service.captions();

        // One in-call surface at a time: while the overlay is up, the home card steps aside.
        boolean showCall=!CallOverlay.showing() && (ringing || running || !phase.isEmpty() || !draftCall.isEmpty() || !words.isEmpty());
        callCard.setVisibility(showCall?View.VISIBLE:View.GONE);
        if(showCall){
            String state=ringing && !running?"ring":running?(available?"talk":"connect"):live?"live":"ended";
            if(!state.equals(callState)){
                callState=state;
                switch(state){
                    case "ring" -> {restyle(callBadge,"● Incoming call",p.AMBER,p.AMBER_SOFT);callCard.setBackground(round(p.CARD,20,p.AMBER_LINE));}
                    case "talk" -> {restyle(callBadge,"● Assistant on the call",p.GREEN,p.GREEN_SOFT);callCard.setBackground(round(p.CARD,20,p.GREEN_LINE));}
                    case "connect","live" -> {restyle(callBadge,"● Handling call",p.TEAL,p.TEAL_SOFT);callCard.setBackground(round(p.CARD,20,p.TEAL_LINE));}
                    default -> {restyle(callBadge,"Last handled call",p.SLATE,p.SLATE_SOFT);callCard.setBackground(round(p.CARD,20,p.LINE));}
                }
            }
            callText.setText(phase.isEmpty()?"Handling call":phase);
            callText.setTextColor("ended".equals(state)?p.BODY:p.INK);
        }
        ringRow.setVisibility(ringing && !running?View.VISIBLE:View.GONE);
        boolean coachingVisible=!draftCall.isEmpty();
        coaching.setVisibility(coachingVisible?View.VISIBLE:View.GONE);
        boolean micEnabled=service!=null && service.micToggleAvailable();
        boolean micVisible=service!=null && service.micVisible();
        mic.setVisibility(micVisible?View.VISIBLE:View.GONE);
        take.setVisibility(running?View.VISIBLE:View.GONE);
        actionRow.setVisibility(coachingVisible || running?View.VISIBLE:View.GONE);
        boolean waiting=service!=null && service.guidePending();
        mic.setEnabled(micEnabled);sendGuide.setEnabled(available && !waiting);
        sendGuide.setText(waiting?"Sending":"Send");
        chips.render(callId,service==null?QuickChips.DEFAULTS:service.quickChips(),available && !waiting);
        if(micVisible){
            boolean open=!service.isMicMuted();
            if(micOpen==null || micOpen!=open){
                micOpen=open;
                mic.setText(open?"🎙 Mic on, you can speak":"🔇 Mic muted");
                paint(mic,open?Tone.WARN_SOLID:Tone.NEUTRAL);
            }
        }else micOpen=null;
        showCaptions(words,running);

        String currentHistory=phase+"|"+PhoneService.lastStatus+"|"+Records.get(this).summaryRevision;
        if(!currentHistory.equals(historyKey)){historyKey=currentHistory;listHistory();}
        drawing=false;
    }

    private void showCaptions(String words,boolean running){
        if(words.equals(captionsShown))return;
        captionsShown=words;
        boolean follow=captionScroll.atBottom(dp(32));
        showTurns(captionBox,turns(words));
        captionScroll.setVisibility(words.isEmpty()?View.GONE:View.VISIBLE);
        captionsEmpty.setVisibility(words.isEmpty() && running?View.VISIBLE:View.GONE);
        if(follow)captionScroll.toBottom();
    }

    private void listHistory(){
        history.removeAllViews();
        var entries=Records.get(this).recent();
        if(entries.isEmpty()){
            LinearLayout empty=card(history);empty.setGravity(Gravity.CENTER_HORIZONTAL);empty.setPadding(dp(20),dp(30),dp(20),dp(30));
            TextView icon=text("☎",30,p.TEAL,false);icon.setGravity(Gravity.CENTER);
            icon.setBackground(round(p.TEAL_WASH,999,0));
            empty.addView(icon,new LinearLayout.LayoutParams(dp(60),dp(60)));
            TextView t=text("No calls yet",16,p.INK,true);t.setGravity(Gravity.CENTER);t.setPadding(0,dp(14),0,0);empty.addView(t,wide());
            TextView s=text("Summaries and captions of handled calls appear here",13.5f,p.MUTED,false);s.setGravity(Gravity.CENTER);s.setPadding(0,dp(6),0,0);
            empty.addView(s,wide());
            return;
        }
        for(Records.Recent e:entries){
            LinearLayout item=column();
            item.setBackground(pressable(round(p.CARD,18,p.LINE),18,Palette.alpha(p.TEAL,0x22)));
            item.setPadding(dp(16),dp(14),dp(16),dp(15));
            LinearLayout.LayoutParams lp=wide();lp.topMargin=dp(10);history.addView(item,lp);
            LinearLayout first=row(item);
            String category=e.category().isBlank()?"Phone Receptionist":e.category();
            int[] colors=categoryColors(category);
            badge(first,SocketVoiceEngine.categoryLabel(category),colors[0],colors[1]);
            if(e.callback()){gap(first,6);badge(first,"Call back",p.ON,p.AMBER);}
            gap(first,10);
            TextView number=text(e.displayNumber(),16,p.INK,true);number.setSingleLine(true);number.setEllipsize(TextUtils.TruncateAt.END);
            first.addView(number,weight(1));gap(first,8);
            first.addView(text(stamp(e.started()),12.5f,p.MUTED,false));
            TextView summary=text(e.summary(),14.5f,p.BODY,false);summary.setMaxLines(2);summary.setEllipsize(TextUtils.TruncateAt.END);
            summary.setPadding(0,dp(10),0,0);item.addView(summary,wide());
            item.setOnClickListener(v->startActivity(new Intent(this,RecordActivity.class).putExtra("id",e.id())));
        }
    }

    static String stamp(long time){
        Calendar now=Calendar.getInstance(),then=Calendar.getInstance();then.setTimeInMillis(time);
        Date date=new Date(time);
        if(now.get(Calendar.YEAR)==then.get(Calendar.YEAR)){
            int days=now.get(Calendar.DAY_OF_YEAR)-then.get(Calendar.DAY_OF_YEAR);
            if(days==0)return new SimpleDateFormat("HH:mm",Locale.US).format(date);
            if(days==1)return "Yesterday "+new SimpleDateFormat("HH:mm",Locale.US).format(date);
            return new SimpleDateFormat("MMM d, HH:mm",Locale.US).format(date);
        }
        return new SimpleDateFormat("yyyy/M/d",Locale.US).format(date);
    }
}
