package cc.identified.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.WindowManager

/**
 * Debug builds of the example app only: lets screenshots and screen recordings capture the
 * SDK's screens, so a developer can check the flow's look (the business logo in the header,
 * dark mode, right to left) on an emulator or a test phone.
 *
 * The SDK's Activity sets FLAG_SECURE in onCreate; this clears it once the Activity is up.
 * The class lives in the debug source set and is wired in by the debug manifest, so release
 * builds of the example, and every app that ships the SDK, keep blocking screenshots.
 */
class DebugExampleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) = allowCapture(activity)
                override fun onActivityResumed(activity: Activity) = allowCapture(activity)
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            },
        )
    }

    private fun allowCapture(activity: Activity) {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
