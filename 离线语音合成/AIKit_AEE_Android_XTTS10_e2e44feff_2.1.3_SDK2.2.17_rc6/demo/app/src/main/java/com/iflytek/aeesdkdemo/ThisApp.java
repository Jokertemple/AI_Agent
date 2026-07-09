package com.iflytek.aeesdkdemo;

import android.app.Application;
import android.content.Context;

public class ThisApp extends Application {

    public static Context mAppContext;

    @Override
    public void onCreate() {
        super.onCreate();
        mAppContext = this;
    }

}
