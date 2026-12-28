package local.jiexian.phone;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** An in-memory stand-in for the app's "settings" preferences. */
final class FakePrefs {
    final Map<String,Object> values=new HashMap<>();

    Config config(){
        ClassLoader loader=FakePrefs.class.getClassLoader();
        Object[] editor=new Object[1];
        editor[0]=Proxy.newProxyInstance(loader,new Class[]{SharedPreferences.Editor.class},(proxy,method,args)->{
            switch(method.getName()){
                case "putString","putBoolean","putInt" -> values.put((String)args[0],args[1]);
                case "remove" -> values.remove((String)args[0]);
                case "apply" -> {return null;}
                default -> throw new AssertionError(method);
            }
            return editor[0];
        });
        SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(loader,new Class[]{SharedPreferences.class},
                (proxy,method,args)->switch(method.getName()){
                    case "getString","getBoolean","getInt" -> values.getOrDefault((String)args[0],args[1]);
                    case "getAll" -> new HashMap<>(values);
                    case "contains" -> values.containsKey((String)args[0]);
                    case "edit" -> editor[0];
                    default -> throw new AssertionError(method);
                });
        return new Config(new ContextWrapper(null){
            @Override public Context getApplicationContext(){return this;}
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
        });
    }
}
