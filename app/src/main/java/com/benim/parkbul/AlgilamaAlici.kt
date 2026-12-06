package com.benim.parkbul

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

/**
 * Google'ın Hareket Algılama (Activity Recognition) servisinden gelen
 * "araçtasın" / "duruyorsun" geçişlerini yakalar ve Takip Servisi'ne iletir.
 */
class AlgilamaAlici : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val sonuc = ActivityTransitionResult.extractResult(intent) ?: return

        for (olay in sonuc.transitionEvents) {
            if (olay.activityType == DetectedActivity.IN_VEHICLE) {
                baslatServis(context, TakipServisi.AKSIYON_HAREKET_ARACTA)
            } else if (olay.activityType == DetectedActivity.STILL) {
                baslatServis(context, TakipServisi.AKSIYON_HAREKET_DURDU)
            }
        }
    }

    private fun baslatServis(context: Context, aksiyon: String) {
        val servisIntent = Intent(context, TakipServisi::class.java).apply { action = aksiyon }
        context.startForegroundService(servisIntent)
    }
}
