package com.smlj.nfcpatrol.logic;

import android.app.Application;
import android.content.pm.ApplicationInfo;

import com.smlj.nfcpatrol.core.network.OkHttpProvider;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();

        // release 包关闭 http body 日志，debug 包保留
        boolean debuggable = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        OkHttpProvider.setDebug(debuggable);

        /*SocketIoManager.getInstance().connect("https://example.com", "user_token");*/
    }
}
