package dev.kitkat.s5widgets.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.kitkat.s5widgets.widget.WidgetUpdateHelper

class LaunchMiFitnessActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetUpdateHelper.schedulePostMiFitnessSync(this)
        val target = (WidgetUpdateHelper.findMiFitnessIntent(this) ?: Intent(this, MainActivity::class.java)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { startActivity(target) }
        finish()
    }
}
