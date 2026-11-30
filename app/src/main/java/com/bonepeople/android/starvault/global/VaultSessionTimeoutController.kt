package com.bonepeople.android.starvault.global

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.bonepeople.android.starvault.module.start.StartActivity

object VaultSessionTimeoutController : Application.ActivityLifecycleCallbacks {
    private val handler = Handler(Looper.getMainLooper())
    private val activityList = mutableListOf<Activity>()
    private var startedActivityCount = 0
    private var backgroundStartedAt: Long? = null
    private var openRecentVaultOnNextStart = false
    private var registered = false
    private val timeoutRunnable = object : Runnable {
        override fun run() {
            val startedAt = backgroundStartedAt ?: return
            if (startedActivityCount != 0) return
            val remainingMillis = BACKGROUND_TIMEOUT_MILLIS - (SystemClock.elapsedRealtime() - startedAt)
            if (remainingMillis > 0L) {
                handler.postDelayed(this, remainingMillis)
                return
            }
            if (!VaultManager.closeSessionIfActive()) return
            openRecentVaultOnNextStart = true
            activityList.asReversed().firstOrNull { !it.isFinishing }?.finishAndRemoveTask()
        }
    }

    fun register(application: Application) {
        if (registered) return
        registered = true
        application.registerActivityLifecycleCallbacks(this)
    }

    fun consumeOpenRecentVaultOnNextStart(): Boolean {
        val shouldOpenRecentVault = openRecentVaultOnNextStart
        openRecentVaultOnNextStart = false
        return shouldOpenRecentVault
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activityList.add(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivityCount == 0) {
            handler.removeCallbacks(timeoutRunnable)
            val backgroundDurationMillis = backgroundStartedAt?.let { SystemClock.elapsedRealtime() - it }
            backgroundStartedAt = null
            if (backgroundDurationMillis != null && backgroundDurationMillis >= BACKGROUND_TIMEOUT_MILLIS && VaultManager.closeSessionIfActive()) {
                activity.startActivity(StartActivity.newSessionRequiredIntent(activity))
            }
        }
        startedActivityCount++
    }

    override fun onActivityStopped(activity: Activity) {
        if (startedActivityCount > 0) startedActivityCount--
        if (startedActivityCount != 0) return
        backgroundStartedAt = SystemClock.elapsedRealtime()
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, BACKGROUND_TIMEOUT_MILLIS)
    }

    override fun onActivityDestroyed(activity: Activity) {
        activityList.remove(activity)
    }

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private const val BACKGROUND_TIMEOUT_MILLIS = 60_000L
}