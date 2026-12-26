package com.packageme.installer;

import java.util.ArrayList;

/** Event pipe from native code to the web UI. Events are held until the page says it is ready. */
final class Bus {
    interface Sink { void emit(String json); }

    private static Sink sink;
    private static final ArrayList<String> backlog = new ArrayList<String>();

    static synchronized void attach(Sink s) {
        sink = s;
        if (s != null) {
            for (String j : backlog) s.emit(j);
            backlog.clear();
        }
    }

    static synchronized void detach(Sink s) { if (sink == s) sink = null; }

    static synchronized void emit(String json) {
        if (sink != null) { sink.emit(json); return; }
        if (backlog.size() > 200) backlog.remove(0);
        backlog.add(json);
    }
}
