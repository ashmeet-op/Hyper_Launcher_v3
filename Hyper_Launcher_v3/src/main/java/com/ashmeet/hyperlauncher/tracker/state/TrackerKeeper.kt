package com.ashmeet.hyperlauncher.tracker.state

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

object TrackerKeeper {
    private val sProgressListeners = ConcurrentHashMap<String, CopyOnWriteArrayList<TrackerListener>>()
    private val sProgressStates = ConcurrentHashMap<String, TrackerState>()
    private val sTaskCountListeners = CopyOnWriteArrayList<TaskCountListener>()
    private val sTaskCount = AtomicInteger(0)
    private val sListenerLock = Any()

    @JvmStatic
    fun submitProgress(progressRecord: String, progress: Int, resid: Int, vararg va: Any?) {
        var isNewTask = false
        var isFinished = false

        synchronized(sProgressStates) {
            var progressState = sProgressStates[progressRecord]
            val alreadyExists = progressState != null
            val finishRequested = resid == -1 && progress == -1

            if (finishRequested) {
                if (alreadyExists) {
                    sProgressStates.remove(progressRecord)
                    isFinished = true
                }
            } else {
                if (!alreadyExists) {
                    progressState = TrackerState()
                    sProgressStates[progressRecord] = progressState
                    isNewTask = true
                }
                progressState.progress = progress
                progressState.resid = resid
                progressState.varArg = va
            }
        }

        if (isNewTask) {
            updateTaskCount(sTaskCount.incrementAndGet())
        } else if (isFinished) {
            updateTaskCount(sTaskCount.decrementAndGet())
        }

        val progressListeners = sProgressListeners[progressRecord]
        if (progressListeners != null) {
            for (listener in progressListeners) {
                if (isNewTask) listener.onProgressStarted()
                else if (isFinished) listener.onProgressEnded()
                else listener.onProgressUpdated(progress, resid, *va)
            }
        }
    }

    private fun updateTaskCount(count: Int) {
        sTaskCountListeners.removeIf { listener -> listener.onUpdateTaskCount(count) }
    }

    @JvmStatic
    fun hasProgressKey(key: String): Boolean {
        return sProgressStates.containsKey(key)
    }

    @JvmStatic
    fun addListener(progressRecord: String, listener: TrackerListener) {
        val state: TrackerState?
        synchronized(sProgressStates) {
            state = sProgressStates[progressRecord]
        }

        if (state != null && (state.resid != -1 || state.progress != -1)) {
            listener.onProgressStarted()
            listener.onProgressUpdated(state.progress, state.resid, *(state.varArg ?: emptyArray()))
        } else {
            listener.onProgressEnded()
        }

        var listenerList = sProgressListeners[progressRecord]
        if (listenerList == null) {
            synchronized(sListenerLock) {
                listenerList = sProgressListeners[progressRecord]
                if (listenerList == null) {
                    listenerList = CopyOnWriteArrayList()
                    sProgressListeners[progressRecord] = listenerList
                }
            }
        }
        listenerList!!.add(listener)
    }

    @JvmStatic
    fun removeListener(progressRecord: String, listener: TrackerListener) {
        val listenerList = sProgressListeners[progressRecord]
        listenerList?.remove(listener)
    }

    @JvmStatic
    @JvmOverloads
    fun addTaskCountListener(listener: TaskCountListener, runUpdate: Boolean = true) {
        if (runUpdate) {
            if (listener.onUpdateTaskCount(sTaskCount.get())) return
        }
        sTaskCountListeners.addIfAbsent(listener)
    }

    @JvmStatic
    fun removeTaskCountListener(listener: TaskCountListener) {
        sTaskCountListeners.remove(listener)
    }

    @JvmStatic
    fun waitUntilDone(runnable: Runnable) {
        if (getTaskCount() == 0) {
            runnable.run()
            return
        }
        val listener = TaskCountListener { taskCount ->
            if (taskCount == 0) {
                runnable.run()
                true
            } else {
                false
            }
        }
        addTaskCountListener(listener)
    }

    @JvmStatic
    fun getTaskCount(): Int {
        val count = sTaskCount.get()
        if (count < 0) {
            Log.w("TrackerKeeper", "Task count is negative: $count. Resetting to 0.")
            sTaskCount.set(0)
            return 0
        }
        return count
    }

    @JvmStatic
    fun hasOngoingTasks(): Boolean {
        return getTaskCount() > 0
    }
}
