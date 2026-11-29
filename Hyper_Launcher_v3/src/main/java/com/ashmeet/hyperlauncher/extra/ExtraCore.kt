package com.ashmeet.hyperlauncher.extra

import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

object ExtraCore {
    private val mValueMap = ConcurrentHashMap<String, Any>()
    private val mListenerMap = ConcurrentHashMap<String, ConcurrentLinkedQueue<WeakReference<ExtraListener<*>>>>()

    @JvmStatic
    fun setValue(key: String?, value: Any?) {
        if (value == null || key == null) return
        mValueMap[key] = value
        val extraListenerList = mListenerMap[key] ?: return
        val iterator = extraListenerList.iterator()
        while (iterator.hasNext()) {
            val listenerRef = iterator.next()
            val listener = listenerRef.get()
            if (listener == null) {
                iterator.remove()
                continue
            }
            @Suppress("UNCHECKED_CAST")
            if ((listener as ExtraListener<Any>).onValueSet(key, value)) {
                removeExtraListenerFromValue(key, listener)
            }
        }
    }

    @JvmStatic
    fun getValue(key: String?): Any? {
        if (key == null) return null
        return mValueMap[key]
    }

    @JvmStatic
    fun getValue(key: String?, defaultValue: Any?): Any? {
        if (key == null) return defaultValue
        val value = mValueMap[key]
        return value ?: defaultValue
    }

    @JvmStatic
    fun consumeValue(key: String?): Any? {
        if (key == null) return null
        return mValueMap.remove(key)
    }

    @JvmStatic
    fun addExtraListener(key: String, listener: ExtraListener<*>) {
        val listenerList = mListenerMap.getOrPut(key) { ConcurrentLinkedQueue() }
        listenerList.add(WeakReference(listener))
    }

    @JvmStatic
    fun removeExtraListenerFromValue(key: String, listener: ExtraListener<*>?) {
        val listenerList = mListenerMap.getOrPut(key) { ConcurrentLinkedQueue() }
        val iterator = listenerList.iterator()
        while (iterator.hasNext()) {
            val listenerWeakReference = iterator.next()
            val actualListener = listenerWeakReference.get()
            if (actualListener == null || actualListener == listener) {
                iterator.remove()
            }
        }
    }
}
