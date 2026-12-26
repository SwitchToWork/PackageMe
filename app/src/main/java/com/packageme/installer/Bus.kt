package com.packageme.installer

import java.util.ArrayList

/** Event pipe from native code to the web UI. Events are held until the page says it is ready. */
object Bus {
    fun interface Sink {
        fun emit(json: String)
    }

    private var sink: Sink? = null
    private val backlog = ArrayList<String>()

    @Synchronized
    fun attach(s: Sink?) {
        sink = s
        if (s != null) {
            for (j in backlog) s.emit(j)
            backlog.clear()
        }
    }

    @Synchronized
    fun detach(s: Sink?) {
        if (sink === s) sink = null
    }

    @Synchronized
    fun emit(json: String) {
        val sk = sink
        if (sk != null) {
            sk.emit(json)
            return
        }
        if (backlog.size > 200) backlog.removeAt(0)
        backlog.add(json)
    }
}
