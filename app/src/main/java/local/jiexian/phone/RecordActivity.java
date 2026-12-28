package local.jiexian.phone;

import android.app.AlertDialog;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.text.DateFormat;
import java.util.Date;

public final class RecordActivity extends Screen {
    private MediaPlayer player;
    private long revision;
    private boolean ended;
    private File pendingAudio;
    private TextView categoryBadge,callbackBadge,summary,statusLine;
    private final LineAccess.Listener updates=()->refreshSummary();
    private void refreshSummary(){
        Records records=Records.get(this);
        boolean audioReady=pendingAudio!=null && finalizedAudio(pendingAudio);
        if(summary==null || (revision==records.summaryRevision && !audioReady))return;
        revision=records.summaryRevision;
        Records.Entry row=records.entry(getIntent().getStringExtra("id"));
        if(row==null){finish();return;}
        if(ended!=(row.ended()>0) || audioReady){render(row);return;}
        showMeta(row);
    }
    private void showMeta(Records.Entry e){
        String category=e.category().isEmpty()?"Call notes":e.category();
        int[] colors=categoryColors(category);
        restyle(categoryBadge,SocketVoiceEngine.categoryLabel(category),colors[0],colors[1]);
        callbackBadge.setVisibility(e.callback()?View.VISIBLE:View.GONE);
        summary.setText(e.note().isEmpty()?e.status():e.note());
        statusLine.setText(e.status());
        statusLine.setVisibility(e.note().isEmpty()?View.GONE:View.VISIBLE);
    }
    @Override protected void onStart(){super.onStart();LineAccess.watch(updates);refreshSummary();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        header("Call details",true);
        revision=Records.get(this).summaryRevision;
        String id=getIntent().getStringExtra("id");Records.Entry e=Records.get(this).entry(id);
        if(e==null){finish();return;}
        render(e);
    }
    private void render(Records.Entry e){
        stop();body.removeAllViews();ended=e.ended()>0;
        String id=e.id();

        LinearLayout head=card(body);
        LinearLayout badges=row(head);
        categoryBadge=badge(badges,"",SLATE,SLATE_SOFT);
        gap(badges,6);
        callbackBadge=badge(badges,"Call back",Color.WHITE,AMBER);
        if(!ended){gap(badges,6);badge(badges,"● In call",GREEN,GREEN_SOFT);}
        TextView number=text(e.number().isBlank()?"Unknown number":e.number(),26,INK,true);
        number.setPadding(0,dp(14),0,dp(4));number.setTextIsSelectable(!e.number().isBlank());head.addView(number,wide());
        head.addView(text(DateFormat.getDateTimeInstance(DateFormat.FULL,DateFormat.SHORT).format(new Date(e.started())),13.5f,MUTED,false),wide());
        if(!e.number().isBlank()){
            LinearLayout actions=row(head);((LinearLayout.LayoutParams)actions.getLayoutParams()).topMargin=dp(14);
            Button dial=button(null,"Call back",Tone.PRIMARY,()->{
                try{startActivity(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",e.number(),null)));}
                catch(ActivityNotFoundException ex){message("No dialer app found. Copy the number to call");}
            });
            actions.addView(dial,weight(1));gap(actions,10);
            Button copy=button(null,"Copy number",Tone.TONAL,()->{
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Caller number",e.number()));
                message("Number copied");
            });
            actions.addView(copy,weight(1));
        }

        LinearLayout notes=section("Key points");
        summary=text("",18,INK,false);summary.setLineSpacing(dp(5),1);summary.setTextIsSelectable(true);
        summary.setPadding(0,dp(8),0,0);notes.addView(summary,wide());
        statusLine=text("",13,MUTED,false);statusLine.setPadding(0,dp(12),0,0);notes.addView(statusLine,wide());
        showMeta(e);

        File audio=Records.audio(this,id);
        boolean playable=ended && finalizedAudio(audio);
        pendingAudio=ended && !playable?audio:null;
        if(playable){
            LinearLayout recording=section("Two-channel recording on this phone");
            note(recording,"Left channel is the caller, right is the assistant · stored only on this phone");
            Button play=button(recording,"▶ Play recording",Tone.TONAL,()->{});
            play.setOnClickListener(v->{
                if(player!=null){stop();idle(play);return;}
                try{
                    player=new MediaPlayer();player.setDataSource(audio.getAbsolutePath());player.prepare();
                    player.setOnCompletionListener(p->{stop();idle(play);});player.start();
                    play.setText("■ Stop");paint(play,Tone.WARN_SOLID);
                }catch(Exception ex){stop();idle(play);message("Can't play this recording");}
            });
        }

        LinearLayout words=section("Call captions");
        var turns=turns(e.transcript());
        if(turns.isEmpty())note(words,"No captions to show");
        else{LinearLayout box=column();words.addView(box,wide());showTurns(box,turns);}

        if(e.ended()>0){
            Button delete=button(body,"Delete this record",Tone.DANGER,()->new AlertDialog.Builder(this).setMessage("Delete this call's notes, captions and recording from this phone?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{stop();Records.get(this).remove(this,id);ResultNotice.cancel(this,id);finish();}).show());
            ((LinearLayout.LayoutParams)delete.getLayoutParams()).topMargin=dp(18);
        }
    }
    static boolean finalizedAudio(File audio){
        if(audio.length()<=44)return false;
        try(RandomAccessFile file=new RandomAccessFile(audio,"r")){
            file.seek(40);
            return Integer.toUnsignedLong(Integer.reverseBytes(file.readInt()))>0;
        }catch(IOException unreadable){return false;}
    }
    private void idle(Button play){play.setText("▶ Play recording");paint(play,Tone.TONAL);}
    private void stop(){if(player!=null){player.release();player=null;}}
    @Override protected void onStop(){LineAccess.unwatch(updates);stop();super.onStop();}
}
