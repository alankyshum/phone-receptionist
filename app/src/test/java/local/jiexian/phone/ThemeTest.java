package local.jiexian.phone;

import android.content.res.Configuration;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThemeTest {
    @Test public void systemFollowsThePhoneAndAnExplicitChoiceWins(){
        int night=Configuration.UI_MODE_NIGHT_YES|Configuration.UI_MODE_TYPE_NORMAL;
        int day=Configuration.UI_MODE_NIGHT_NO|Configuration.UI_MODE_TYPE_NORMAL;
        assertTrue(Theme.dark(Theme.SYSTEM,night));
        assertFalse(Theme.dark(Theme.SYSTEM,day));
        assertTrue(Theme.dark(Theme.DARK,day));
        assertFalse(Theme.dark(Theme.LIGHT,night));
        assertFalse(Theme.dark(Theme.SYSTEM,0));
    }

    private static double luminance(int color){
        double sum=0;
        double[] weight={0.2126,0.7152,0.0722};
        for(int i=0;i<3;i++){
            double channel=((color>>(16-8*i))&0xFF)/255.0;
            sum+=weight[i]*(channel<=0.03928?channel/12.92:Math.pow((channel+0.055)/1.055,2.4));
        }
        return sum;
    }
    private static void readable(String what,int text,int fill){
        double a=luminance(text),b=luminance(fill),ratio=(Math.max(a,b)+0.05)/(Math.min(a,b)+0.05);
        assertTrue(what+" "+Integer.toHexString(text)+" on "+Integer.toHexString(fill)+" = "+ratio,ratio>=4.5);
    }

    @Test public void bodyTextIsReadableInBothThemes(){
        for(Palette p:new Palette[]{Palette.LIGHT,Palette.DARK}){
            String theme=p.dark?"dark":"light";
            for(int fill:new int[]{p.PAGE,p.CARD,p.FIELD,p.SLATE_SOFT,p.TEAL_WASH,p.AMBER_SOFT}){
                readable(theme+" ink",p.INK,fill);readable(theme+" body",p.BODY,fill);
            }
            readable(theme+" muted",p.MUTED,p.CARD);readable(theme+" muted",p.MUTED,p.FIELD);
            readable(theme+" guidance",p.USER_INK,p.AMBER_SOFT);
            readable(theme+" status",p.TEAL_DARK,p.TEAL_WASH);
            readable(theme+" badge",p.TEAL,p.TEAL_SOFT);readable(theme+" badge",p.AMBER,p.AMBER_SOFT);
            readable(theme+" badge",p.GREEN,p.GREEN_SOFT);readable(theme+" badge",p.RED,p.RED_SOFT);
            readable(theme+" badge",p.SKY,p.SKY_SOFT);readable(theme+" badge",p.SLATE,p.SLATE_SOFT);
            for(Screen.Tone tone:Screen.Tone.values())
                if(tone!=Screen.Tone.GHOST)readable(theme+" button "+tone,tone.text(p),tone.fill(p));
            readable(theme+" ghost button",Screen.Tone.GHOST.text(p),p.CARD);
        }
    }
}
