package com.ifp.whiteboard.presentation.common

import android.os.Looper

// call to stop getting updates
fun interface Disposable {
    fun dispose()
}

// tiny LiveData replacement, main thread only
class ObservableValue<T>(initialValue: T) {

    private val observers = ArrayList<(T) -> Unit>()

    var value: T = initialValue
        set(newValue) {
            checkMainThread()
            field = newValue
            // Copy so an observer may unsubscribe while being notified.
            observers.toList().forEach { it(newValue) }
        }

    // observer gets the current value right away too
    fun observe(observer: (T) -> Unit): Disposable {
        checkMainThread()
        observers += observer
        observer(value)
        return Disposable { observers.remove(observer) }
    }

    fun removeAllObservers() {
        observers.clear()
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "ObservableValue must be used on the main thread" }
    }
}

// for one-time stuff like toasts
class OneTimeEvent<out T>(private val content: T) {

    private var handled = false

    // null after the first call
    fun consume(): T? {
        if (handled) return null
        handled = true
        return content
    }
}
