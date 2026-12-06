package com.benim.parkbul

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object OtoparkHatirlatici {
    private const val ERKEN_UYARI_MS = 10 * 60 * 1000L // son 10 dakika kala uyar

    fun kur(context: Context, kayit: ParkKaydi) {
        val sonZaman = kayit.hatirlaticiZamani ?: return
        val simdi = System.currentTimeMillis()
        // Süre doluşundan 10 dakika önce alarm ver. Eğer girilen süre zaten
        // 10 dakikadan azsa (ya da az kaldıysa), birkaç saniye içinde uyar.
        var zaman = sonZaman - ERKEN_UYARI_MS
        if (zaman <= simdi) {
            zaman = simdi + 5_000L
        }
        val intent = Intent(context, HatirlaticiAlici::class.java).apply {
            putExtra("parkId", kayit.id)
        }
        val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getBroadcast(context, kayit.id.hashCode(), intent, bayrak)
        val alarmYoneticisi = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            alarmYoneticisi.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, zaman, pending)
        } catch (_: SecurityException) {
            alarmYoneticisi.set(AlarmManager.RTC_WAKEUP, zaman, pending)
        }
    }
}
