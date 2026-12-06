package com.benim.parkbul

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Ücretli otopark süresinin bitmesine 10 dakika kala tetiklenir.
 * Sessiz bir bildirim yerine, tam ekran çalan/yanıp sönen bir alarm ekranı açar.
 */
class HatirlaticiAlici : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parkId = intent.getStringExtra("parkId")

        val tamEkranIntent = Intent(context, OtoparkAlarmActivity::class.java).apply {
            putExtra("parkId", parkId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val tamEkranPending = PendingIntent.getActivity(context, 2001, tamEkranIntent, bayrak)

        val bildirim = NotificationCompat.Builder(context, TakipServisi.KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Otopark Süreniz Bitiyor!")
            .setContentText("Son 10 dakika! Kontrol etmeyi unutmayın.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(tamEkranPending, true)
            .setAutoCancel(true)
            .build()
        val yonetici = context.getSystemService(NotificationManager::class.java)
        yonetici.notify(2001, bildirim)

        // Bazı cihazlarda full-screen intent arka planda yoksayılabildiği için
        // doğrudan da başlatmayı dene (uygulama zaten ön plan hizmeti çalıştırıyor olabilir).
        try {
            context.startActivity(tamEkranIntent)
        } catch (_: Exception) {
        }
    }
}
