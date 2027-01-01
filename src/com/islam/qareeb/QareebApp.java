package com.islam.qareeb;

import android.app.Application;
import android.content.Context;

import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Writes any crash to a file so the next launch can show it instead of failing silently. */
public class QareebApp extends Application {

    static final String CRASH_FILE = "crash.txt";
    /** application context, so the ring can fire with no screen open */
    static Context ctx;

    @Override public void onCreate() {
        super.onCreate();
        ctx = getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                FileOutputStream f = openFileOutput(CRASH_FILE, MODE_PRIVATE);
                f.write(sw.toString().getBytes("UTF-8"));
                f.close();
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
}
