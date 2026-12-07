package com.headswap.desk.qa

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Separate disposable application task, with an ordinary isolated launcher activity. */
class LauncherSplitFixture : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        android.util.Log.i("DriveBridgeSplit", "fixture-onCreate; display=" + display?.displayId)
        setContentView(TextView(this).apply {
            text = "QA split window"
            gravity = Gravity.CENTER
            textSize = 24f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(12, 89, 56))
            var touched = false
            setOnClickListener {
                touched = !touched
                text = if (touched) "QA touch received" else "QA split window"
                setBackgroundColor(if (touched) Color.rgb(168, 45, 145) else Color.rgb(12, 89, 56))
            }
        })
    }

    override fun onResume() {
        super.onResume()
        android.util.Log.i("DriveBridgeSplit", "fixture-onResume; display=" + display?.displayId)
    }

    override fun onPause() {
        android.util.Log.i("DriveBridgeSplit", "fixture-onPause; finishing=" + isFinishing)
        super.onPause()
    }

    override fun onStop() {
        android.util.Log.i("DriveBridgeSplit", "fixture-onStop; finishing=" + isFinishing)
        super.onStop()
    }

    override fun onDestroy() {
        android.util.Log.i("DriveBridgeSplit", "fixture-onDestroy; finishing=" + isFinishing)
        super.onDestroy()
    }
}
