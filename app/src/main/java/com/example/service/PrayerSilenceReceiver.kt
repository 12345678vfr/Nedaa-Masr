package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the alarms that start and end the quiet period after a prayer. */
class PrayerSilenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerSilence.ACTION_START -> PrayerSilence.startNow(context)
            PrayerSilence.ACTION_END -> PrayerSilence.end(context)
        }
    }
}
