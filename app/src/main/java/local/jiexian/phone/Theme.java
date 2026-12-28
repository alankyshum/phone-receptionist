package local.jiexian.phone;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;

/** The owner's System / Light / Dark choice, and what it resolves to right now. */
final class Theme {
    static final String SYSTEM="system", LIGHT="light", DARK="dark";
    static final String[] SETTINGS={SYSTEM,LIGHT,DARK};
    static final String[] LABELS={"System","Light","Dark"};

    static boolean dark(String setting,int uiMode){
        if(DARK.equals(setting))return true;
        if(LIGHT.equals(setting))return false;
        return (uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    static int uiMode(Context context){
        Configuration configuration=context.getResources().getConfiguration();
        return configuration==null?0:configuration.uiMode;
    }
    /** Resources overlaid on a service's window context, so its theme does not depend on any activity. */
    static Configuration override(boolean dark){
        Configuration configuration=new Configuration();
        configuration.uiMode=dark?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO;
        return configuration;
    }
    /** Tells the system, so activities, dialogs and the launch window follow the choice. */
    static void apply(Context context,String setting){
        UiModeManager modes=context.getSystemService(UiModeManager.class);
        if(modes==null)return;
        modes.setApplicationNightMode(DARK.equals(setting)?UiModeManager.MODE_NIGHT_YES
                :LIGHT.equals(setting)?UiModeManager.MODE_NIGHT_NO:UiModeManager.MODE_NIGHT_AUTO);
    }
}
