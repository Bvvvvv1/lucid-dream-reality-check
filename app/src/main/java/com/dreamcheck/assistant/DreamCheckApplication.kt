package com.dreamcheck.assistant

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.dreamcheck.assistant.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DreamCheckApplication : Application() {
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val appContainer by lazy { AppContainer(this) }
    private val foregroundTracker = MainActivityForegroundTracker {
        foregroundScope.launch { appContainer.foregroundScheduleRepairer.onAppForeground() }
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = foregroundTracker.onActivityStarted(activity::class.java)
            override fun onActivityStopped(activity: Activity) = foregroundTracker.onActivityStopped(activity::class.java)
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}

class MainActivityForegroundTracker(
    private val onMainForeground: () -> Unit,
) {
    private var visibleMainActivities = 0

    fun onActivityStarted(activityClass: Class<out Activity>) {
        if (activityClass != MainActivity::class.java) return
        if (visibleMainActivities++ == 0) onMainForeground()
    }

    fun onActivityStopped(activityClass: Class<out Activity>) {
        if (activityClass == MainActivity::class.java && visibleMainActivities > 0) {
            visibleMainActivities--
        }
    }
}

val android.content.Context.appContainer: AppContainer
    get() = (applicationContext as DreamCheckApplication).appContainer