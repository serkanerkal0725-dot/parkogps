package com.benim.parkbul

import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import kotlin.concurrent.thread

/**
 * Otomatik algılama için ön planda çalışan servis.
 * - Araç Bluetooth'u bağlanınca/kopunca yolculuğu başlatır/bitirir.
 * - Hareket algılama (Activity Recognition) ile yedek bir algılama sağlar.
 * - Yolculuk sırasında konum takip ederek mesafe/hız hesaplar ve
 *   yaklaşan benzin/şarj istasyonları için bildirim gösterir.
 */
class TakipServisi : Service() {

    companion object {
        const val AKSIYON_BASLAT = "com.benim.parkbul.BASLAT"
        const val AKSIYON_DURDUR = "com.benim.parkbul.DURDUR"
        const val AKSIYON_HAREKET_ARACTA = "com.benim.parkbul.HAREKET_ARACTA"
        const val AKSIYON_HAREKET_DURDU = "com.benim.parkbul.HAREKET_DURDU"
        const val AKSIYON_PARK_BASLADI = "com.benim.parkbul.PARK_BASLADI"

        const val EKSTRA_ENLEM = "enlem"
        const val EKSTRA_BOYLAM = "boylam"
        const val EKSTRA_KATEGORI = "kategori"

        const val KANAL_SERVIS = "takip_servis_kanal"
        const val KANAL_PARK_SORU = "park_soru_kanal"
        const val KANAL_ISTASYON = "istasyon_kanal"

        private const val BILDIRIM_ID_SERVIS = 1001
        private const val BILDIRIM_ID_PARK_SORU = 1002
        private const val ISTASYON_SORGU_ARALIK_METRE = 2000.0
        private const val ISTASYON_YON_TOLERANSI = 45f
        private const val HAREKET_HIZ_ESIGI_MS = 1.0f // m/s - bu hızın üstü "hareket ediyor" sayılır
        private const val GPS_DURMA_SURE_ESIGI_MS = 20_000L // GPS konumu bu kadar süre sabit kalırsa
        private const val GPS_DURMA_MESAFE_ESIGI_METRE = 15f // ve bu kadar az yer değiştirirse "durdu" say
        private const val MOLA_SURESI_ESIGI_MS = 2 * 60 * 60 * 1000L // 2 saat
        private const val BILDIRIM_ID_MOLA = 1005
        private const val BILDIRIM_ID_ANI_DURUS = 1006
        private const val ANI_DURUS_ONCEKI_HIZ_ESIGI_MS = 20f // ~72 km/sa
        private const val ANI_DURUS_SONRAKI_HIZ_ESIGI_MS = 2f // ~7 km/sa

        // "Park bitişi" (yer boşaldı) algılama ayarları
        private const val PARK_GPS_KONTROL_ARALIK_MS = 25_000L // park halindeyken bu sıklıkta GPS'e bakılır
        private const val PARK_BITIS_MESAFE_ESIGI_METRE = 50f // park yerinden bu kadar uzaklaşınca
        private const val PARK_BITIS_HIZ_ESIGI_MS = 2.2f // m/s, ~8 km/sa (yürüyüşten hızlı)
        private const val PARK_BITIS_ARDISIK_SAYISI = 2 // bu hız üst üste kaç ölçümde görülmeli
        private const val PARK_BITIS_DOGRULUK_ESIGI_METRE = 30f // GPS ölçümü bundan belirsizse yok sayılır
        private const val PARK_IZLEME_MAX_SURE_MS = 4 * 60 * 60 * 1000L // 4 saat sonra otomatik GPS kontrolü durur
    }

    private lateinit var konumIstemcisi: FusedLocationProviderClient
    private lateinit var hareketIstemcisi: ActivityRecognitionClient
    private var konumGeriCagirma: LocationCallback? = null
    private val anaHandler = Handler(Looper.getMainLooper())
    private var durmaRunnable: Runnable? = null
    private var molaRunnable: Runnable? = null

    private var sonKonum: Location? = null
    private var sonHiz: Float? = null
    private var sonBilinenYon: Float? = null
    private var gpsDurmaBaslangicKonumu: Location? = null
    private var sonIstasyonSorguKonumu: Location? = null
    private var onbellekIstasyonlar: List<Istasyon> = emptyList()
    private val bildirilenIstasyonIdleri = mutableSetOf<String>()

    private var parkKonumu: Location? = null
    private var parkKategori: String = "OTOMOBIL"
    private var parkIzlemeRunnable: Runnable? = null
    private var parkIzlemeBaslangicZamani: Long = 0L
    private var ardisikYuksekHizSayaci: Int = 0

    private val bluetoothAlici = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val secilen = Depo.secilenBluetoothCihazi(context) ?: return
            val cihaz: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            if (cihaz?.address != secilen.first) return
            when (intent.action) {
                // Bluetooth bağlanması artık tek başına "kesin" yolculuk başlangıcı saymıyor
                // (araç hâlâ yerindeyken sadece motor ısıtılıyor olabilir). Bunun yerine,
                // park izleme aktifse GPS kontrolünü beklemeden hemen bir kez çalıştırıyor.
                BluetoothDevice.ACTION_ACL_CONNECTED -> parkIzlemeHemenKontrolEt()
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> yolculukBitirVeSor()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        konumIstemcisi = LocationServices.getFusedLocationProviderClient(this)
        hareketIstemcisi = ActivityRecognition.getClient(this)
        kanallariOlustur()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AKSIYON_BASLAT -> {
                baslatOnPlanBildirimi()
                bluetoothKaydiYap()
                hareketAlgilamayiKaydet()
            }
            AKSIYON_DURDUR -> {
                durdur()
            }
            AKSIYON_HAREKET_ARACTA -> yolculukBaslat()
            AKSIYON_HAREKET_DURDU -> durmaZamanlayiciBaslat()
            AKSIYON_PARK_BASLADI -> {
                baslatOnPlanBildirimi()
                val enlem = intent.getDoubleExtra(EKSTRA_ENLEM, 0.0)
                val boylam = intent.getDoubleExtra(EKSTRA_BOYLAM, 0.0)
                val kategori = intent.getStringExtra(EKSTRA_KATEGORI) ?: "OTOMOBIL"
                parkIzlemeBaslat(enlem, boylam, kategori)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(bluetoothAlici) } catch (_: Exception) {}
        konumGeriCagirma?.let { konumIstemcisi.removeLocationUpdates(it) }
        hareketIstemcisi.removeActivityTransitionUpdates(hareketPendingIntent())
        parkIzlemeRunnable?.let { anaHandler.removeCallbacks(it) }
    }

    override fun onBind(intent: Intent?) = null

    // ---------- Kurulum ----------

    private fun kanallariOlustur() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val yonetici = getSystemService(NotificationManager::class.java)
        yonetici.createNotificationChannel(
            NotificationChannel(KANAL_SERVIS, "Takip Servisi", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Otomatik park algılama arka planda çalışıyor"
            }
        )
        yonetici.createNotificationChannel(
            NotificationChannel(KANAL_PARK_SORU, "Park Onayı", NotificationManager.IMPORTANCE_HIGH)
        )
        yonetici.createNotificationChannel(
            NotificationChannel(KANAL_ISTASYON, "İstasyon Bildirimleri", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun baslatOnPlanBildirimi() {
        val bildirim = NotificationCompat.Builder(this, KANAL_SERVIS)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Otopark ve Yol Arkadaşım")
            .setContentText("Otomatik park algılama çalışıyor")
            .setOngoing(true)
            .build()
        startForeground(BILDIRIM_ID_SERVIS, bildirim)
    }

    private fun bluetoothKaydiYap() {
        val filtre = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        registerReceiver(bluetoothAlici, filtre)
    }

    private fun hareketPendingIntent(): PendingIntent {
        val intent = Intent(this, AlgilamaAlici::class.java)
        val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(this, 0, intent, bayrak)
    }

    private fun hareketAlgilamayiKaydet() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACTIVITY_RECOGNITION)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return

        val gecisler = listOf(
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.IN_VEHICLE)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                .build(),
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.STILL)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                .build()
        )
        val istek = ActivityTransitionRequest(gecisler)
        try {
            hareketIstemcisi.requestActivityTransitionUpdates(istek, hareketPendingIntent())
        } catch (_: SecurityException) {
        }
    }

    private fun durdur() {
        konumGeriCagirma?.let { konumIstemcisi.removeLocationUpdates(it) }
        durmaRunnable?.let { anaHandler.removeCallbacks(it) }
        molaRunnable?.let { anaHandler.removeCallbacks(it) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------- Yolculuk mantığı ----------

    private fun yolculukBaslat() {
        if (Depo.aktifYolculukDurumunuGetir(this) != null) return // zaten başlamış
        val arac = Depo.aktifArac(this) ?: return
        durmaRunnable?.let { anaHandler.removeCallbacks(it) }

        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return

        konumIstemcisi.lastLocation.addOnSuccessListener { konum ->
            val baslangicKonum = konum ?: Location("").apply { latitude = 0.0; longitude = 0.0 }
            Depo.aktifYolculukDurumunuKaydet(
                this, AktifYolculukDurumu(
                    arac.id, System.currentTimeMillis(),
                    baslangicKonum.latitude, baslangicKonum.longitude, 0.0
                )
            )
            // Araç buradan ayrılıyor demek, bu yer başkaları için boşalıyor olabilir —
            // anonim ve geçici olarak paylaş (isim/kimlik gönderilmez).
            YerPaylasimi.yerBosaldiBildir(baslangicKonum.latitude, baslangicKonum.longitude, arac.kategori.name)
            sonKonum = baslangicKonum
            sonHiz = null
            sonBilinenYon = null
            gpsDurmaBaslangicKonumu = null
            sonIstasyonSorguKonumu = null
            onbellekIstasyonlar = emptyList()
            bildirilenIstasyonIdleri.clear()
            Depo.yolculukBaslangicZamaniKaydet(this, System.currentTimeMillis())
            molaHatirlaticisiniBaslat()
            konumTakibiBaslat()
        }
    }

    // ---------- Park izleme (yer boşaldı algılama) ----------
    // "Kaydet"e basılıp park kaydedildiğinde burası devreye girer. Otomatik Algılama
    // anahtarından bağımsız çalışır: amaç, araç gerçekten ayrılınca (sadece yürüyerek
    // uzaklaşma değil, GERÇEKTEN araçla uzaklaşınca) yakındaki kullanıcılara haber verebilmek.

    private fun parkIzlemeBaslat(enlem: Double, boylam: Double, kategori: String) {
        if (enlem == 0.0 && boylam == 0.0) return
        parkKonumu = Location("park").apply { latitude = enlem; longitude = boylam }
        parkKategori = kategori
        ardisikYuksekHizSayaci = 0
        parkIzlemeBaslangicZamani = System.currentTimeMillis()
        parkIzlemeRunnable?.let { anaHandler.removeCallbacks(it) }
        parkIzlemeKontrolDongusu()
    }

    /** Bluetooth bağlandığında, 25 saniyelik normal döngüyü beklemeden hemen bir ölçüm yapar. */
    private fun parkIzlemeHemenKontrolEt() {
        if (parkKonumu == null) return // şu an izlenen bir park yok, yapacak bir şey yok
        parkIzlemeRunnable?.let { anaHandler.removeCallbacks(it) }
        parkIzlemeKontrolDongusu()
    }

    private fun parkIzlemeKontrolDongusu() {
        val baslangic = parkKonumu ?: return
        if (Depo.aktifYolculukDurumunuGetir(this) != null) {
            // başka bir yoldan (hareket algılama vb.) zaten yolculuk başlamış
            parkKonumu = null
            return
        }
        if (System.currentTimeMillis() - parkIzlemeBaslangicZamani > PARK_IZLEME_MAX_SURE_MS) {
            parkKonumu = null // çok uzun süre bekledik, pil için izlemeyi durdur
            return
        }

        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            try {
                konumIstemcisi.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { konum -> parkIzlemeOlcumDegerlendir(konum, baslangic) }
            } catch (_: Exception) {
            }
        }

        val runnable = Runnable { parkIzlemeKontrolDongusu() }
        parkIzlemeRunnable = runnable
        anaHandler.postDelayed(runnable, PARK_GPS_KONTROL_ARALIK_MS)
    }

    /**
     * İki şart birlikte sağlanmalı: (1) park yerinden PARK_BITIS_MESAFE_ESIGI_METRE'den
     * fazla uzaklaşılmış olmalı, (2) bu sırada hız üst üste PARK_BITIS_ARDISIK_SAYISI kez
     * yürüyüşten hızlı ölçülmüş olmalı. Sadece yürüyerek uzaklaşmak (mesafe var, hız düşük)
     * veya GPS sıçraması (hız var ama mesafe yok) tek başına yeterli sayılmaz.
     */
    private fun parkIzlemeOlcumDegerlendir(konum: Location?, baslangic: Location) {
        if (konum == null || parkKonumu == null) return
        if (konum.hasAccuracy() && konum.accuracy > PARK_BITIS_DOGRULUK_ESIGI_METRE) return // güvenilmez ölçüm

        val mesafe = baslangic.distanceTo(konum)
        val hiz = if (konum.hasSpeed()) konum.speed else 0f

        ardisikYuksekHizSayaci = if (hiz > PARK_BITIS_HIZ_ESIGI_MS) ardisikYuksekHizSayaci + 1 else 0

        if (mesafe > PARK_BITIS_MESAFE_ESIGI_METRE && ardisikYuksekHizSayaci >= PARK_BITIS_ARDISIK_SAYISI) {
            parkBitisiOnayla()
        }
    }

    private fun parkBitisiOnayla() {
        parkIzlemeRunnable?.let { anaHandler.removeCallbacks(it) }
        parkKonumu = null
        ardisikYuksekHizSayaci = 0
        yolculukBaslat() // mevcut yolculuk mantığı zaten YerPaylasimi.yerBosaldiBildir'i çağırıyor
    }

    private fun molaHatirlaticisiniBaslat() {
        molaRunnable?.let { anaHandler.removeCallbacks(it) }
        val runnable = Runnable { molaBildirimiGoster() }
        molaRunnable = runnable
        anaHandler.postDelayed(runnable, MOLA_SURESI_ESIGI_MS)
    }

    private fun molaBildirimiGoster() {
        // Yolculuk bu sırada zaten bittiyse (park edildiyse) bayat bir hatırlatma gösterme.
        if (Depo.aktifYolculukDurumunuGetir(this) == null) return
        val bildirim = NotificationCompat.Builder(this, KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Mola Zamanı")
            .setContentText("Uzun süredir yoldasın. Kısa bir mola vermeyi düşünebilirsin.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(BILDIRIM_ID_MOLA, bildirim)
    }

    private fun konumTakibiBaslat() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return

        // Önceki yolculuktan kalma bir takip varsa önce onu kapat (tekrarlı sayımı önler)
        konumGeriCagirma?.let { konumIstemcisi.removeLocationUpdates(it) }

        val istek = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L).build()
        konumGeriCagirma = object : LocationCallback() {
            override fun onLocationResult(sonuc: LocationResult) {
                val yeniKonum = sonuc.lastLocation ?: return
                konumGuncellendi(yeniKonum)
            }
        }
        konumIstemcisi.requestLocationUpdates(istek, konumGeriCagirma!!, Looper.getMainLooper())
    }

    private fun konumGuncellendi(yeniKonum: Location) {
        val durum = Depo.aktifYolculukDurumunuGetir(this) ?: return
        val onceki = sonKonum
        if (onceki != null) {
            val eklenenMetre = onceki.distanceTo(yeniKonum)
            if (eklenenMetre > 3f) { // GPS gürültüsünü ele
                durum.toplamMesafeKm += eklenenMetre / 1000.0
                durum.sonEnlem = yeniKonum.latitude
                durum.sonBoylam = yeniKonum.longitude
                Depo.aktifYolculukDurumunuKaydet(this, durum)
            }
        }

        // Teşhis amaçlı: araç gerçekten hareket ediyor mu? (ana ekrandaki animasyonlu ikon için)
        val hareketEdiyor = yeniKonum.hasSpeed() && yeniKonum.speed > HAREKET_HIZ_ESIGI_MS
        Depo.hareketDurumunuAyarla(this, hareketEdiyor)
        gpsKonumSabitligineGoreDurmaKontrolEt(yeniKonum, hareketEdiyor)
        aniDurusKontrolEt(yeniKonum)

        // ÖNEMLİ: "önceki konum" burada, sonKonum güncellenmeden ÖNCE istasyon
        // kontrolüne iletiliyor. Aksi halde yön hesaplaması her zaman aynı noktayı
        // kendisiyle kıyaslar ve araç yönü yanlış hesaplanır (bildirimler hiç çıkmaz).
        istasyonlariKontrolEt(onceki, yeniKonum)

        sonKonum = yeniKonum
    }

    private fun istasyonlariKontrolEt(oncekiKonum: Location?, konum: Location) {
        val gerekiyorMu = sonIstasyonSorguKonumu == null ||
            sonIstasyonSorguKonumu!!.distanceTo(konum) > ISTASYON_SORGU_ARALIK_METRE
        if (gerekiyorMu) {
            sonIstasyonSorguKonumu = Location(konum)
            thread {
                val bulunan = IstasyonSorgusu.yakindakiIstasyonlariGetir(konum.latitude, konum.longitude)
                onbellekIstasyonlar = bulunan
                anaHandler.post { istasyonlariDegerlendir(oncekiKonum, konum) }
            }
        } else {
            istasyonlariDegerlendir(oncekiKonum, konum)
        }
    }

    private fun istasyonlariDegerlendir(oncekiKonum: Location?, konum: Location) {
        // Anlamlı bir yön hesaplamak için önceki konumla aradaki mesafe yeterince
        // büyük olmalı; değilse (GPS gürültüsü / duruyor olabilir) son bilinen yönü kullan.
        if (oncekiKonum != null && oncekiKonum.distanceTo(konum) > 10f) {
            sonBilinenYon = IstasyonSorgusu.yon(
                oncekiKonum.latitude, oncekiKonum.longitude, konum.latitude, konum.longitude
            )
        }
        val hareketYonu = sonBilinenYon

        for (istasyon in onbellekIstasyonlar) {
            if (bildirilenIstasyonIdleri.contains(istasyon.id)) continue
            val mesafe = IstasyonSorgusu.mesafeMetre(
                konum.latitude, konum.longitude, istasyon.enlem, istasyon.boylam
            )
            if (mesafe > Depo.istasyonMesafesiMetre(this)) continue
            // Yön henüz bilinmiyorsa (yolculuğun başı), mesafeye göre bildir;
            // yön biliniyorsa sadece gidilen yöndeki istasyonları bildir.
            if (hareketYonu != null) {
                val istasyonYonu = IstasyonSorgusu.yon(
                    konum.latitude, konum.longitude, istasyon.enlem, istasyon.boylam
                )
                if (IstasyonSorgusu.aciFarki(hareketYonu, istasyonYonu) > ISTASYON_YON_TOLERANSI) continue
            }
            bildirilenIstasyonIdleri.add(istasyon.id)
            istasyonBildirimiGoster(istasyon, mesafe)
        }
    }

    private fun istasyonBildirimiGoster(istasyon: Istasyon, mesafeMetre: Float) {
        val kmYazi = String.format("%.1f km", mesafeMetre / 1000.0)
        val baslik = when (istasyon.tip) {
            IstasyonTipi.SARJ -> "Şarj İstasyonu Yaklaşıyor"
            IstasyonTipi.RADAR -> "Radar / Hız Kamerası Yaklaşıyor"
            IstasyonTipi.BENZIN -> "Benzin İstasyonu Yaklaşıyor"
        }
        val ikon = when (istasyon.tip) {
            IstasyonTipi.SARJ -> android.R.drawable.ic_lock_idle_charging
            IstasyonTipi.RADAR -> android.R.drawable.ic_menu_camera
            IstasyonTipi.BENZIN -> android.R.drawable.ic_menu_directions
        }
        val icerikYazisi = if (istasyon.tip == IstasyonTipi.RADAR) {
            "Yaklaşık $kmYazi ileride (deneme amaçlı özellik, veri eksik olabilir)"
        } else {
            "${istasyon.marka} • yaklaşık $kmYazi ileride"
        }
        val bildirim = NotificationCompat.Builder(this, KANAL_ISTASYON)
            .setSmallIcon(ikon)
            .setContentTitle(baslik)
            .setContentText(icerikYazisi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        val yonetici = getSystemService(NotificationManager::class.java)
        yonetici.notify(istasyon.id.hashCode(), bildirim)
    }

    // ---------- Durma / park soru akışı ----------

    /**
     * Telefonun kendi hareket algılaması (ActivityRecognition / STILL), telefon elde
     * tutulup sallanırken araç duruyorken bile yanlışlıkla "hareket" sanabiliyor, ya da
     * tam tersi. Bunun yerine burada GPS konumunun kendisinin gerçekten sabit kalıp
     * kalmadığına bakıyoruz: konum GPS_DURMA_SURE_ESIGI_MS kadar süre boyunca
     * GPS_DURMA_MESAFE_ESIGI_METRE'den az değiştiyse, araç gerçekten durmuş demektir
     * (telefonun kendi hareketinden etkilenmez). Araç tekrar hareket ederse bekleyen
     * "park ettiniz mi?" sorusu iptal edilir.
     */
    private fun gpsKonumSabitligineGoreDurmaKontrolEt(konum: Location, hareketEdiyor: Boolean) {
        if (Depo.aktifYolculukDurumunuGetir(this) == null) return

        if (hareketEdiyor) {
            if (gpsDurmaBaslangicKonumu != null) {
                gpsDurmaBaslangicKonumu = null
                durmaRunnable?.let { anaHandler.removeCallbacks(it) }
            }
            return
        }

        val baslangic = gpsDurmaBaslangicKonumu
        if (baslangic == null) {
            gpsDurmaBaslangicKonumu = Location(konum)
            return
        }

        val gecenSureMs = konum.time - baslangic.time
        val katedilenMesafe = baslangic.distanceTo(konum)
        if (gecenSureMs >= GPS_DURMA_SURE_ESIGI_MS && katedilenMesafe < GPS_DURMA_MESAFE_ESIGI_METRE) {
            durmaZamanlayiciBaslat()
        }
    }

    /**
     * Yüksek hızdan aniden neredeyse durma durumuna geçildiyse, otomatik olarak hiçbir
     * SMS/aksiyon GÖNDERMEDEN, sadece yumuşak bir "iyi misin?" bildirimi gösterir.
     * Kullanıcı bastan yanlış alarm riskine karşı otomatik kaza algılamasını istemediği
     * için bu sadece bir hatırlatma/kontrol amaçlıdır.
     */
    private fun aniDurusKontrolEt(yeniKonum: Location) {
        val oncekiHiz = sonHiz
        val yeniHiz = if (yeniKonum.hasSpeed()) yeniKonum.speed else null
        if (oncekiHiz != null && yeniHiz != null &&
            oncekiHiz > ANI_DURUS_ONCEKI_HIZ_ESIGI_MS && yeniHiz < ANI_DURUS_SONRAKI_HIZ_ESIGI_MS
        ) {
            aniDurusBildirimiGoster()
        }
        sonHiz = yeniHiz
    }

    private fun aniDurusBildirimiGoster() {
        val bildirim = NotificationCompat.Builder(this, KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Olası Ani Duruş")
            .setContentText("Aracın hızlıca durduğunu fark ettik. İyi misin?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(BILDIRIM_ID_ANI_DURUS, bildirim)
    }

    private fun durmaZamanlayiciBaslat() {
        if (Depo.aktifYolculukDurumunuGetir(this) == null) return
        durmaRunnable?.let { anaHandler.removeCallbacks(it) }
        val runnable = Runnable { parkSoruBildirimiGoster() }
        durmaRunnable = runnable
        val beklemeMs = Depo.durmaBeklemeSuresiDakika(this) * 60_000L
        anaHandler.postDelayed(runnable, beklemeMs)
    }

    private fun parkSoruBildirimiGoster() {
        val evetIntent = Intent(this, BildirimAksiyonAlici::class.java).apply {
            action = BildirimAksiyonAlici.AKSIYON_EVET
        }
        val hayirIntent = Intent(this, BildirimAksiyonAlici::class.java).apply {
            action = BildirimAksiyonAlici.AKSIYON_HAYIR
        }
        val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val evetPending = PendingIntent.getBroadcast(this, 10, evetIntent, bayrak)
        val hayirPending = PendingIntent.getBroadcast(this, 11, hayirIntent, bayrak)

        val bildirim = NotificationCompat.Builder(this, KANAL_PARK_SORU)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Park ettiniz mi?")
            .setContentText("Hareketsiz kaldığınızı fark ettik.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, "Evet, park ettim", evetPending)
            .addAction(0, "Hayır, sadece durdum", hayirPending)
            .build()
        val yonetici = getSystemService(NotificationManager::class.java)
        yonetici.notify(BILDIRIM_ID_PARK_SORU, bildirim)
    }

    /** Bluetooth koptuğunda doğrudan (beklemeden) park sorusu gösterir, çünkü bu kesin bir sinyaldir. */
    private fun yolculukBitirVeSor() {
        if (Depo.aktifYolculukDurumunuGetir(this) == null) return
        durmaRunnable?.let { anaHandler.removeCallbacks(it) }
        parkSoruBildirimiGoster()
    }
}
