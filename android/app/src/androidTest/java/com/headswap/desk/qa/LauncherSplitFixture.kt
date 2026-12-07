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
        setContentView(TextView(this).apply {
            text = "QA split window"
            gravity = Gravity.CENTER
            textSize = 24f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(12, 89, 56))
            setOnClickListener { text = "QA touch received" }
        })
    }
}
