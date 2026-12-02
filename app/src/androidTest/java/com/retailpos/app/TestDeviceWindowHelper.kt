package com.retailpos.app

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern

internal object TestDeviceWindowHelper {
    private val initialized = AtomicBoolean(false)

    fun prepareClass() {
        if (!initialized.compareAndSet(false, true)) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                    applyKeepAwakeFlags(activity)
                }

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityResumed(activity: Activity) {
                    applyKeepAwakeFlags(activity)
                    val keyguard = activity.getSystemService(KeyguardManager::class.java)
                    if (keyguard?.isKeyguardLocked == true) {
                        keyguard.requestDismissKeyguard(activity, null)
                    }
                }

                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )

        val automation = instrumentation.uiAutomation
        listOf(
            "settings put global anr_show_background 0",
            "settings put system screen_off_timeout 2147483647",
            "am force-stop com.google.android.apps.wellbeing",
            "am force-stop com.google.android.as"
        ).forEach { cmd ->
            runCatching {
                automation.executeShellCommand(cmd).use { descriptor ->
                    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                }
            }
        }
    }

    private fun applyKeepAwakeFlags(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        activity.window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
    }

    fun dismissSystemAnrDialogs(): Boolean {
        var dismissedAny = false
        try {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            repeat(3) {
                if (device.findObject(By.textContains("isn't responding")) == null) {
                    return dismissedAny
                }
                val isWellbeingAnr = device.findObject(By.textContains("Wellbeing")) != null
                val closeButton = device.findObject(By.text(Pattern.compile("close app", Pattern.CASE_INSENSITIVE)))
                val waitButton = device.findObject(By.text(Pattern.compile("wait", Pattern.CASE_INSENSITIVE)))
                val okButton = device.findObject(By.text(Pattern.compile("ok", Pattern.CASE_INSENSITIVE)))
                val target = when {
                    isWellbeingAnr && closeButton != null -> closeButton
                    waitButton != null -> waitButton
                    closeButton != null -> closeButton
                    okButton != null -> okButton
                    else -> null
                } ?: return dismissedAny
                target.click()
                dismissedAny = true
                SystemClock.sleep(250)
            }
        } catch (_: Throwable) {
            // Best-effort UI cleanup; ignore transient system dialog races.
        }
        return dismissedAny
    }
}
