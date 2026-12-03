package com.smlj.nfcpatrol.core.network;

import java.util.concurrent.TimeUnit;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;

public class OkHttpProvider {
    private static OkHttpClient _instance;

    // 由 App.onCreate 按 ApplicationInfo.FLAG_DEBUGGABLE 设置：
    // debug 包打印完整请求/响应体，release 包完全不打印（大响应体的日志拼接会拖慢请求）
    private static boolean debug = false;

    public static void setDebug(boolean value) {
        debug = value;
    }

    public static OkHttpClient instance() {
        if (_instance == null) {
            HttpLoggingInterceptor logInterceptor = new HttpLoggingInterceptor();
            logInterceptor.setLevel(debug ? HttpLoggingInterceptor.Level.BODY : HttpLoggingInterceptor.Level.NONE);

            _instance = new OkHttpClient.Builder()
                    // 添加拦截器
                    .addInterceptor(headerInterceptor)
                    .addInterceptor(logInterceptor)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .build();
        }
        return _instance;
    }

    private static final Interceptor headerInterceptor = chain -> {
        Request original = chain.request();
        Request request = original.newBuilder()
                .header("Authorization", "Bearer " + getToken())
                .build();

        return chain.proceed(request);
    };

    private static String getToken() {
        return "token";
    }
}
