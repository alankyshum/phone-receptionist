package local.jiexian.phone;

import android.app.AppOpsManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.ArrayList;
import rikka.shizuku.Shizuku;

final class LineAccess {
    interface Listener { void changed(); }
    static final Handler main=new Handler(Looper.getMainLooper());
    private static final ArrayList<Listener> listeners=new ArrayList<>();
    static volatile ILineAudio line;
    static String status="Checking Shizuku";
    private static boolean initialized;
    private static ServiceConnection connection;
    private static IBinder server;
    private static Shizuku.UserServiceArgs args;
    private static IBinder.DeathRecipient death;
    private static final BindingState state=new BindingState();
    static final class BindingState {
        long generation;
        private IBinder binder;
        long advance(IBinder current){binder=current;return ++generation;}
        boolean current(long ticket,IBinder expected){return generation==ticket && binder==expected;}
    }
    static boolean alive(){
        return currentBinder()!=null;
    }
    static ILineAudio currentBinder(){
        ILineAudio snapshot=line;
        try{return snapshot!=null && snapshot.asBinder().isBinderAlive() && Shizuku.pingBinder()?snapshot:null;}
        catch(RuntimeException e){return null;}
    }
    private static Context app;
    static void watch(Listener listener){listeners.add(listener);}
    static void unwatch(Listener listener){listeners.remove(listener);}
    static void refresh(){for(Listener l:new ArrayList<>(listeners))l.changed();}
    static boolean granted() {
        return Shizuku.pingBinder() && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;
    }
    @SuppressWarnings("deprecation") // The three-argument unsafeCheckOpNoThrow also supports Android 14. 
    static boolean telecomAllowed() {
        return app.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow("android:manage_ongoing_calls",
                android.os.Process.myUid(),app.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    static void init(Context context) {
        if(initialized)return;
        initialized=true;app=context.getApplicationContext();
        Shizuku.addBinderReceivedListenerSticky(()->main.post(()->{
            IBinder now=Shizuku.getBinder();
            if(server!=null && now!=server)lost("Shizuku reconnected");
            server=now;connect();
        }));
        Shizuku.addBinderDeadListener(()->main.post(()->{if(!Shizuku.pingBinder())lost("Shizuku stopped. Please restart it");}));
        Shizuku.addRequestPermissionResultListener((request,grant)->main.post(LineAccess::connect));
        if(Shizuku.getBinder()==null)status="Start the wireless debugging service in Shizuku first";
    }
    static void request() {
        if(!Shizuku.pingBinder()){status="Open Shizuku and start the service first";refresh();return;}
        if(!granted()){Shizuku.requestPermission(61);return;}
        connect();
    }
    private static void lost(String why){
        ServiceConnection old=connection;
        connection=null;line=null;
        unlinkDeath();state.advance(null);
        if(old!=null && server==Shizuku.getBinder() && Shizuku.pingBinder()){
            try{Shizuku.unbindUserService(args,old,false);}
            catch(RuntimeException e){android.util.Log.w("ReceptionistAudio","unbind failed",e);}
        }
        status=why;refresh();
    }
    private static void unlinkDeath(){
        if(death==null)return;
        try{state.binder.unlinkToDeath(death,0);}
        catch(java.util.NoSuchElementException ignored){}
        death=null;
    }
    static void connect() {
        if(connection!=null)return;
        if(!granted()){lost(Shizuku.pingBinder()?"Phone audio permission needed":"Start Shizuku first");return;}
        state.advance(null);
        connection=new ServiceConnection(){
            public void onServiceConnected(ComponentName name,IBinder binder){
                if(connection!=this)return;
                unlinkDeath();
                long ticket=state.advance(binder);
                line=null;
                if(binder==null || !binder.isBinderAlive()){lost("Phone audio service not started");return;}
                refresh();
                ILineAudio helper=ILineAudio.Stub.asInterface(binder);
                death=()->main.post(()->{
                    if(state.current(ticket,binder))lost("Phone audio service disconnected");
                });
                try{binder.linkToDeath(death,0);}catch(RemoteException dead){death=null;lost("Phone audio service disconnected");return;}
                new Thread(()->{
                    String result;
                    boolean usable=false;
                    try{
                        String error=telecomAllowed()?"":helper.grantCallAccess();
                        boolean busyCall=PhoneService.hasActiveCall();
                        result=error.isEmpty()?(busyCall?"Phone audio service ready":helper.capability()):error;
                        usable=error.isEmpty() && telecomAllowed() && !result.startsWith("Unavailable");
                    }catch(RemoteException | RuntimeException e){result="Phone audio service connection failed";}
                    final String message=result;
                    final boolean allowed=usable;
                    main.post(()->{
                        if(!state.current(ticket,binder))return;
                        if(!allowed || !binder.isBinderAlive()){lost(message);return;}
                        line=helper;status=message;refresh();
                    });
                },"line-permission").start();
            }
            public void onServiceDisconnected(ComponentName name){
                if(connection==this)lost("Phone audio service disconnected");
            }
            public void onBindingDied(ComponentName name){if(connection==this)lost("Phone audio binding is no longer valid");}
            public void onNullBinding(ComponentName name){if(connection==this)lost("Phone audio service not started");}
        };
        status="Connecting phone audio";refresh();
        args=new Shizuku.UserServiceArgs(new ComponentName(app,AudioUserService.class))
                .daemon(false).processNameSuffix("line").version(8);
        try{Shizuku.bindUserService(args,connection);}
        catch(RuntimeException e){lost("Could not start the phone audio service");}
    }
    static void oneTapSetup(Context context,java.util.function.Consumer<String> done){
        new Thread(()->{
            String msg;
            ILineAudio snapshot=line;
            if(snapshot!=null && snapshot.asBinder().isBinderAlive() && Shizuku.pingBinder()){
                try{msg="Shizuku setup: "+snapshot.setupSystemPermissions();}
                catch(RemoteException | RuntimeException e){msg="Shizuku permission failed. Please retry";}
            }else{
                msg=runRootSetup();
            }
            final String out=msg;
            main.post(()->{refresh();done.accept(out);});
        },"one-tap-setup").start();
    }
    static String buildRootSetupScript(String pkg){
        return "cmd appops set --uid "+pkg+" MANAGE_ONGOING_CALLS allow && "
                +"(cmd appops set --uid "+pkg+" SYSTEM_ALERT_WINDOW allow || cmd appops set "+pkg+" SYSTEM_ALERT_WINDOW allow) && "
                +"cmd appops set "+pkg+" RUN_IN_BACKGROUND allow && "
                +"cmd appops set "+pkg+" RUN_ANY_IN_BACKGROUND allow && "
                +"dumpsys deviceidle whitelist +"+pkg+" && "
                +"(am set-standby-bucket "+pkg+" active || true) && "
                +"for op in 10008 10017 10020 10021 10033; do cmd appops set "+pkg+" \"MIUIOP($op)\" allow 2>/dev/null || true; done";
    }
    private static String runRootSetup(){
        String script=buildRootSetupScript(BuildConfig.APPLICATION_ID);
        try{
            java.lang.Process p=new ProcessBuilder("su","-c",script).redirectErrorStream(true).start();
            if(!p.waitFor(6,java.util.concurrent.TimeUnit.SECONDS)){p.destroy();return "Root command timed out";}
            return p.exitValue()==0?"Root setup: permissions and battery allowlist written":"Open Shizuku and start wireless debugging, or grant root first";
        }catch(Exception e){
            return "Open Shizuku and start wireless debugging, or grant root first";
        }
    }
    static void runDiagnostics(java.util.function.Consumer<String> done){
        new Thread(()->{
            String info;
            ILineAudio snapshot=line;
            if(snapshot!=null && snapshot.asBinder().isBinderAlive() && Shizuku.pingBinder()){
                try{info=snapshot.deviceDiagnostics();}
                catch(RemoteException | RuntimeException e){info="Could not read line diagnostics";}
            }else{
                String soc=android.os.Build.VERSION.SDK_INT>=31 && android.os.Build.SOC_MODEL!=null
                        ?android.os.Build.SOC_MODEL:android.os.Build.HARDWARE;
                info="Model: "+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL
                        +"\nSystem: Android "+android.os.Build.VERSION.RELEASE+" (SDK "+android.os.Build.VERSION.SDK_INT+")"
                        +"\nChip platform: "+soc
                        +"\nTip: connect Shizuku first to check the call uplink device (TYPE_TELEPHONY).";
            }
            final String out=info;
            main.post(()->done.accept(out));
        },"line-diagnostics").start();
    }
    private LineAccess(){}
}
