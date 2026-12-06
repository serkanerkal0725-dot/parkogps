package com.benim.parkbul

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.UUID

/**
 * "Park ettiniz mi?" bildirimindeki Evet/Hayır butonlarını işler.
 */
class BildirimAksiyonAlici : BroadcastReceiver() {

    companion object {
        const val AKSIYON_EVET = "com.benim.parkbul.PARK_EVET"
        const val AKSIYON_HAYIR = "com.benim.parkbul.PARK_HAYIR"
        const val AKSIYON_FAVORI_EKLE = "com.benim.parkbul.FAVORI_EKLE"
        const val EKSTRA_ENLEM = "enlem"
        const val EKSTRA_BOYLAM = "boylam"
        private const val BILDIRIM_ID_PARK_SORU = 1002
        private const val BILDIRIM_ID_YOLCULUK_OZETI = 1003
        private const val BILDIRIM_ID_FAVORI_ONERISI = 1004
        // Bu konumda art arda bu kadar kez park edilirse favori önerisi gösterilir.
        private const val SIK_PARK_ESIGI = 3
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AKSIYON_EVET -> {
                context.getSystemService(NotificationManager::class.java).cancel(BILDIRIM_ID_PARK_SORU)
                yolculuguBitirVeParkKaydet(context)
            }
            AKSIYON_HAYIR -> {
                context.getSystemService(NotificationManager::class.java).cancel(BILDIRIM_ID_PARK_SORU)
                /* Yolculuk devam ediyor, bir şey yapma */
            }
            AKSIYON_FAVORI_EKLE -> {
                context.getSystemService(NotificationManager::class.java).cancel(BILDIRIM_ID_FAVORI_ONERISI)
                val enlem = intent.getDoubleExtra(EKSTRA_ENLEM, 0.0)
                val boylam = intent.getDoubleExtra(EKSTRA_BOYLAM, 0.0)
                Depo.favoriYerEkle(context, "Sık Park Yeri", enlem, boylam)
            }
        }
    }

    private fun yolculuguBitirVeParkKaydet(context: Context) {
        val durum = Depo.aktifYolculukDurumunuGetir(context) ?: return
        val arac = Depo.araclariGetir(context).find { it.id == durum.aracId }
        val suAn = System.currentTimeMillis()
        val sureSaat = (suAn - durum.baslangicZamani) / 3_600_000.0
        val ortalamaHiz = if (sureSaat > 0) durum.toplamMesafeKm / sureSaat else 0.0
        val tuketim = if (arac != null) (durum.toplamMesafeKm / 100.0) * arac.tuketim else 0.0

        Depo.yolculukEkle(
            context,
            Yolculuk(
                UUID.randomUUID().toString(), durum.aracId,
                durum.baslangicZamani, suAn, durum.toplamMesafeKm, ortalamaHiz, tuketim
            )
        )
        Depo.yolculukBaslangicZamaniTemizle(context)
        yolculukOzetiBildirimiGoster(context, durum.toplamMesafeKm, ortalamaHiz, tuketim, arac)

        val eskiAktifId = Depo.aktifAracId(context)
        Depo.aktifAracIdAyarla(context, eskiAktifId) // değişmeden kalsın
        val yeniKayit = Depo.parkKaydiEkle(context, durum.sonEnlem, durum.sonBoylam)
        Depo.aktifYolculukDurumunuKaydet(context, null)

        favoriOnerisiniDegerlendir(context, durum.sonEnlem, durum.sonBoylam)

        // Kullanıcının not/fotoğraf ekleyebilmesi için uygulamayı aç
        val acmaIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EKSTRA_YENI_PARK_ID, yeniKayit.id)
        }
        context.startActivity(acmaIntent)
    }

    private fun yolculukOzetiBildirimiGoster(
        context: Context, mesafeKm: Double, ortalamaHizKmh: Double, tuketim: Double, arac: Arac?
    ) {
        val birim = if (arac?.tip == YakitTipi.ELEKTRIK) "kWh" else "L"
        val mesafeYazi = String.format("%.1f km", mesafeKm)
        val hizYazi = String.format("%.0f km/sa", ortalamaHizKmh)
        val tuketimYazi = String.format("%.1f %s", tuketim, birim)
        val bildirim = NotificationCompat.Builder(context, TakipServisi.KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Yolculuk Tamamlandı")
            .setContentText("$mesafeYazi • Ort. $hizYazi • $tuketimYazi")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(BILDIRIM_ID_YOLCULUK_OZETI, bildirim)
    }

    /** Aynı konumda sık sık park edildiyse, favorilere eklemeyi önerir. */
    private fun favoriOnerisiniDegerlendir(context: Context, enlem: Double, boylam: Double) {
        if (Depo.favoriOnerisiGosterildiMi(context, enlem, boylam)) return
        val ziyaretSayisi = Depo.parkKonumuZiyaretEkle(context, enlem, boylam)
        if (ziyaretSayisi < SIK_PARK_ESIGI) return

        Depo.favoriOnerisiGosterildiOlarakIsaretle(context, enlem, boylam)

        val ekleIntent = Intent(context, BildirimAksiyonAlici::class.java).apply {
            action = AKSIYON_FAVORI_EKLE
            putExtra(EKSTRA_ENLEM, enlem)
            putExtra(EKSTRA_BOYLAM, boylam)
        }
        val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val eklePending = PendingIntent.getBroadcast(context, 20, ekleIntent, bayrak)

        val bildirim = NotificationCompat.Builder(context, TakipServisi.KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Sık Kullanılan Yer")
            .setContentText("Burayı sık sık park yeri olarak kullanıyorsun. Favorilere eklemek ister misin?")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(0, "Favorilere Ekle", eklePending)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(BILDIRIM_ID_FAVORI_ONERISI, bildirim)
    }
}
