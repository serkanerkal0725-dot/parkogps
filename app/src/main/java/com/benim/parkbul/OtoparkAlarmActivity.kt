package com.benim.parkbul

import android.app.NotificationManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * Ücretli otopark süresi bitmek üzereyken açılan, kilit ekranının üzerinde bile
 * görünebilen tam ekran alarm. "Tesla kornası" gibi gerçek bir marka sesi kullanmak
 * yerine (telif/marka sorunu olmasın diye) ToneGenerator ile eğlenceli, tekrar eden
 * bir "korna" tonu üretiyoruz. Titreşim ve ekran yanıp sönmesi kullanıcı ayarlarına göre çalışır.
 */
class OtoparkAlarmActivity : AppCompatActivity() {

    private val anaHandler = Handler(Looper.getMainLooper())
    private var yanipSonmeAcik = false
    private var calisiyor = true
    private var tonUretici: ToneGenerator? = null

    private lateinit var kokLayout: FrameLayout

    private val yanipSonmeRunnable = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            yanipSonmeAcik = !yanipSonmeAcik
            kokLayout.setBackgroundColor(if (yanipSonmeAcik) RENK_ACIK else RENK_KOYU)
            anaHandler.postDelayed(this, 350L)
        }
    }

    private val sesRunnable = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            if (Depo.bildirimSesiAcikMi(this@OtoparkAlarmActivity)) {
                // Kısa kısa, oyuncul bir "düt düt" korna sesi - gerçek bir marka sesi değil.
                tonUretici?.startTone(ToneGenerator.TONE_CDMA_HIGH_PBX_L, 150)
                anaHandler.postDelayed({
                    tonUretici?.startTone(ToneGenerator.TONE_CDMA_HIGH_PBX_L, 150)
                }, 220L)
            }
            anaHandler.postDelayed(this, 900L)
        }
    }

    private val titresimRunnable = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            if (Depo.titresimAcikMi(this@OtoparkAlarmActivity)) {
                titret()
            }
            anaHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Kilit ekranının üzerinde göster ve ekranı uyandır.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        kokLayout = FrameLayout(this)
        kokLayout.setBackgroundColor(RENK_KOYU)

        val baslik = TextView(this).apply {
            text = "⏰ Otopark Süreniz Bitiyor!"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
        }
        val aciklama = TextView(this).apply {
            text = "Ücretli otopark sürenizin bitmesine son 10 dakika kaldı."
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
        }
        val durdurButonu = Button(this).apply {
            text = "DURDUR"
            textSize = 20f
            setOnClickListener { alarmiDurdurVeKapat() }
        }

        val icerikLayout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(64, 64, 64, 64)
            addView(baslik)
            addView(aciklama, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 32; bottomMargin = 64 })
            addView(durdurButonu)
        }
        val sarmalayici = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = android.view.Gravity.CENTER }
        kokLayout.addView(icerikLayout, sarmalayici)

        setContentView(kokLayout)

        tonUretici = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (_: Exception) {
            null
        }

        anaHandler.post(yanipSonmeRunnable)
        anaHandler.post(sesRunnable)
        anaHandler.post(titresimRunnable)
    }

    private fun titret() {
        val titresimci = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            titresimci.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            titresimci.vibrate(400)
        }
    }

    private fun alarmiDurdurVeKapat() {
        calisiyor = false
        anaHandler.removeCallbacksAndMessages(null)
        tonUretici?.release()
        tonUretici = null
        val yonetici = getSystemService(NotificationManager::class.java)
        yonetici.cancel(2001)
        finish()
    }

    override fun onBackPressed() {
        // Geri tuşuyla kapatılamasın, kullanıcı mutlaka "Durdur"a bassın.
    }

    override fun onDestroy() {
        super.onDestroy()
        calisiyor = false
        anaHandler.removeCallbacksAndMessages(null)
        tonUretici?.release()
        tonUretici = null
    }

    companion object {
        private const val RENK_KOYU = 0xFF1A1A2E.toInt()
        private const val RENK_ACIK = 0xFFE94560.toInt()
    }
}
