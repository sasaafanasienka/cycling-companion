package com.velocompanion.primary.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle

/**
 * Process-wide foreground state without adding a lifecycle dependency (ADR-014).
 *
 * The primary advertises while its process is alive and no link exists; after
 * ten minutes in the background the attempts stop, and returning to the
 * foreground brings the advertising decision back. One started-Activity counter
 * matches the story's "app in the background" wording.
 */
object AppForeground {

    private var application: Application? = null
    private var startedActivities: Int = 0
    private val listeners: MutableSet<(Boolean) -> Unit> = LinkedHashSet()

    /** Subscribe; the listener is called immediately with the current value. */
    fun observe(context: Context, listener: (Boolean) -> Unit) {
        val app = context.applicationContext as? Application ?: return
        synchronized(this) {
            if (application !== app) {
                application?.unregisterActivityLifecycleCallbacks(callbacks)
                app.registerActivityLifecycleCallbacks(callbacks)
                application = app
                startedActivities = 0
            }
            listeners.add(listener)
        }
        listener(startedActivities > 0)
    }

    /** Unsubscribe; the Activity calls this from `onDestroy`. */
    fun remove(listener: (Boolean) -> Unit) {
        synchronized(this) {
            listeners.remove(listener)
        }
    }

    private val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            val notify: List<(Boolean) -> Unit>
            synchronized(this@AppForeground) {
                startedActivities++
                if (startedActivities != 1) return
                notify = listeners.toList()
            }
            notify.forEach { it(true) }
        }

        override fun onActivityStopped(activity: Activity) {
            val notify: List<(Boolean) -> Unit>
            synchronized(this@AppForeground) {
                if (startedActivities <= 0) return
                startedActivities--
                if (startedActivities != 0) return
                notify = listeners.toList()
            }
            notify.forEach { it(false) }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
