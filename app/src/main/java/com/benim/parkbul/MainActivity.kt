package com.benim.parkbul

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.LayoutInflater
import android.view.View
import android.view.animation.TranslateAnimation
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    companion object {
        const val EKSTRA_YENI_PARK_ID = "yeni_park_id"
    }

    private lateinit var aracSecici: Spinner
    private lateinit var sonParkBilgisi: TextView
    private lateinit var sonParkFoto: ImageView
    private lateinit var sonYolculukBilgisi: TextView
    private lateinit var otomatikAlgilamaSwitch: SwitchMaterial
    private lateinit var seciliBluetoothYazisi: TextView
    private lateinit var bluetoothSecimiKaldirButonu: TextView
    private lateinit var hareketIkonu: TextView
    private lateinit var hareketIkonuBuyuk: TextView
    private lateinit var fenerButonu: Button

    private var beklenenFotoDosyasi: File? = null
    private var dialogFotoOnizleme: ImageView? = null
    private var dialogUyariKutusu: View? = null
    private var fotoEklendiMi = false
    private var duzenlenenParkId: String? = null

    private var fenerAcikMi = false
    private var kameraYoneticisi: CameraManager? = null
    private var fenerKimligi: String? = null

    private val hareketHandler = Handler(Looper.getMainLooper())
    private var hareketIkonuAnimasyonlu = false
    private val hareketKontrolRunnable = object : Runnable {
        override fun run() {
            val hareketEdiyor = Depo.hareketEdiyorMu(this@MainActivity)
            if (hareketEdiyor && !hareketIkonuAnimasyonlu) {
                hareketIkonuBuyuktenKuculeGecisiBaslat()
                hareketIkonu.visibility = View.VISIBLE
                hareketIkonuAnimasyonuBaslat()
            } else if (!hareketEdiyor) {
                hareketIkonu.visibility = View.GONE
                hareketIkonuAnimasyonlu = false
                hareketIkonu.clearAnimation()
            }
            hareketHandler.postDelayed(this, 1500L)
        }
    }

    private val fotoCekici = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicture()
    ) { basarili ->
        if (basarili && beklenenFotoDosyasi != null) {
            dialogFotoOnizleme?.visibility = View.VISIBLE
            dialogFotoOnizleme?.setImageBitmap(
                BitmapFactory.decodeFile(beklenenFotoDosyasi!!.absolutePath)
            )
            netlikOnayDialogGoster()
        }
    }

    /** Fotoğraf çekildikten sonra, plaka ve çevrenin net görünüp görünmediğini kullanıcıya sorar. */
    private fun netlikOnayDialogGoster() {
        AlertDialog.Builder(this)
            .setTitle("Fotoğraf Kontrolü")
            .setMessage("Fotoğrafta aracın plakası ve bulunduğu çevre (kat, tabela, bina girişi vb.) net görünüyor mu?")
            .setCancelable(false)
            .setPositiveButton("Evet, net görünüyor") { _, _ ->
                fotoEklendiMi = true
                dialogUyariKutusu?.visibility = View.GONE
            }
            .setNegativeButton("Hayır, tekrar çekeyim") { _, _ ->
                fotoEklendiMi = false
                dialogFotoOnizleme?.visibility = View.GONE
                fotografiCek()
            }
            .show()
    }

    /** Kamerayı başlatır (yeni çekim veya "tekrar çek" için). */
    private fun fotografiCek() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Önce kamera iznini verin", Toast.LENGTH_SHORT).show()
            izinleriIste()
            return
        }
        val dosya = FotoYardimcisi.yeniFotografDosyasiOlustur(this)
        beklenenFotoDosyasi = dosya
        fotoCekici.launch(FotoYardimcisi.dosyaUriGetir(this, dosya))
    }

    private val izinSonucu = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { /* sonuçlar görmezden gelinir, kullanıcı tekrar deneyebilir */ }

    private val sosIzinSonucu = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { sonuclar ->
        if (sonuclar.values.all { it }) sosGonder() else {
            Toast.makeText(this, "SOS için SMS ve konum izni gerekli", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        aracSecici = findViewById(R.id.arac_secici)
        sonParkBilgisi = findViewById(R.id.son_park_bilgisi)
        sonParkFoto = findViewById(R.id.son_park_foto)
        sonYolculukBilgisi = findViewById(R.id.son_yolculuk_bilgisi)
        otomatikAlgilamaSwitch = findViewById(R.id.otomatik_algilama_switch)
        seciliBluetoothYazisi = findViewById(R.id.secili_bluetooth_yazisi)
        bluetoothSecimiKaldirButonu = findViewById(R.id.bluetooth_secimi_kaldir_butonu)
        bluetoothSecimiKaldirButonu.setOnClickListener {
            Depo.bluetoothCihaziniAyarla(this, null, null)
            seciliBluetoothYazisi.text = "Seçili cihaz yok"
            bluetoothSecimiKaldirButonu.visibility = View.GONE
            Toast.makeText(this, "Bluetooth seçimi kaldırıldı", Toast.LENGTH_SHORT).show()
        }
        hareketIkonu = findViewById(R.id.hareket_ikonu)
        hareketIkonuBuyuk = findViewById(R.id.hareket_ikonu_buyuk)
        fenerButonu = findViewById(R.id.fener_butonu)

        kameraYoneticisi = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        try {
            fenerKimligi = kameraYoneticisi?.cameraIdList?.firstOrNull { id ->
                kameraYoneticisi?.getCameraCharacteristics(id)
                    ?.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
        }
        if (fenerKimligi == null) fenerButonu.isEnabled = false

        // Açılışta başlık ve araç emojisi hafif kayarak/solarak belirsin
        Animasyonlar.girisAnimasyonuUygula(findViewById(R.id.ana_baslik_yazisi))
        Animasyonlar.girisAnimasyonuUygula(hareketIkonu, 80L)
        // Park Et butonunun arkasında sürekli parlayan/büyüyen nabız halkası
        Animasyonlar.nabizBaslat(findViewById(R.id.park_et_parlama))
        // Kartlara dokununca hafif 3D eğilme (teknolojik/hologram hissi)
        listOf(
            R.id.arac_sec_karti, R.id.son_park_karti, R.id.son_yolculuk_karti, R.id.otomatik_algilama_karti
        ).forEach { Animasyonlar.egikEfektiUygula(findViewById(it)) }

        findViewById<Button>(R.id.araclarim_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            startActivity(Intent(this, AracYonetimActivity::class.java))
        }
        findViewById<Button>(R.id.gecmis_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            startActivity(Intent(this, GecmisActivity::class.java))
        }
        findViewById<Button>(R.id.yolculuk_gecmisi_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            startActivity(Intent(this, YolculukGecmisActivity::class.java))
        }
        findViewById<Button>(R.id.sos_butonu).also { Animasyonlar.surukleBirakEfektiUygula(it) }.setOnClickListener {
            sosGonder()
        }
        findViewById<Button>(R.id.yakin_yerler_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            yakindakiYerleriGoster()
        }
        findViewById<ImageButton>(R.id.ayarlar_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            startActivity(Intent(this, AyarlarActivity::class.java))
        }
        Animasyonlar.surukleBirakEfektiUygula(fenerButonu)
        fenerButonu.setOnClickListener { feneriAcKapat() }
        findViewById<Button>(R.id.park_et_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            Animasyonlar.zipla(it)
            parkEt()
        }
        findViewById<Button>(R.id.yol_tarifi_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener { yolTarifiAl() }
        findViewById<Button>(R.id.park_duzenle_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener {
            Depo.sonParkKaydi(this)?.let { parkDetayDialogGoster(it) }
        }
        findViewById<Button>(R.id.bluetooth_sec_butonu).also { Animasyonlar.basmaEfektiUygula(it) }.setOnClickListener { bluetoothSecDialogGoster() }

        otomatikAlgilamaSwitch.setOnCheckedChangeListener { _, acikMi ->
            Depo.otomatikAlgilamaAyarla(this, acikMi)
            val intent = Intent(this, TakipServisi::class.java)
            intent.action = if (acikMi) TakipServisi.AKSIYON_BASLAT else TakipServisi.AKSIYON_DURDUR
            if (acikMi) ContextCompat.startForegroundService(this, intent) else startService(intent)
            if (acikMi) {
                AlertDialog.Builder(this)
                    .setTitle("Otomatik Algılama Nedir?")
                    .setMessage(
                        "Açık olduğunda uygulama, telefonun konumunu ve hareket durumunu arka planda " +
                            "izler. Araç hareket etmeye başladığında yolculuğu otomatik başlatır; " +
                            "araç durduğunda ve bir süre hareketsiz kaldığında 'park ettiniz mi?' " +
                            "bildirimi gösterir. Bunun için konum izinlerinin verilmiş olması gerekir."
                    )
                    .setPositiveButton("Anladım", null)
                    .show()
            }
        }

        intent?.getStringExtra(EKSTRA_YENI_PARK_ID)?.let { id ->
            Depo.parkKayitlariGetir(this).find { it.id == id }?.let { parkDetayDialogGoster(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        aracListesiniDoldur()
        ekraniGuncelle()
        otomatikAlgilamaSwitch.isChecked = Depo.otomatikAlgilamaAcikMi(this)
        val secili = Depo.secilenBluetoothCihazi(this)
        seciliBluetoothYazisi.text = if (secili != null) "Seçili cihaz: ${secili.second}" else "Seçili cihaz yok"
        bluetoothSecimiKaldirButonu.visibility = if (secili != null) View.VISIBLE else View.GONE
        hareketHandler.post(hareketKontrolRunnable)
    }

    override fun onPause() {
        super.onPause()
        hareketHandler.removeCallbacks(hareketKontrolRunnable)
        if (fenerAcikMi) feneriKapat()
    }

    // ---------- Elle SOS ----------

    private fun sosGonder() {
        val numara = Depo.acilDurumTelefonu(this).trim()
        if (numara.isBlank()) {
            AlertDialog.Builder(this)
                .setTitle("Acil Durum Kişisi Tanımlı Değil")
                .setMessage("SOS mesajı gönderebilmek için önce Ayarlar ekranından bir acil durum telefon numarası girmelisin.")
                .setPositiveButton("Ayarlara Git") { _, _ -> startActivity(Intent(this, AyarlarActivity::class.java)) }
                .setNegativeButton("Vazgeç", null)
                .show()
            return
        }

        val smsIzniVar = ContextCompat.checkSelfPermission(this, android.Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val konumIzniVar = ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!smsIzniVar || !konumIzniVar) {
            sosIzinSonucu.launch(arrayOf(android.Manifest.permission.SEND_SMS, android.Manifest.permission.ACCESS_FINE_LOCATION))
            return
        }

        AlertDialog.Builder(this)
            .setTitle("SOS Gönderilsin mi?")
            .setMessage("Konumunu içeren bir acil durum SMS'i $numara numarasına gönderilecek. Emin misin?")
            .setPositiveButton("Evet, Gönder") { _, _ -> sosKonumuAlVeGonder(numara) }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    @Suppress("MissingPermission")
    private fun sosKonumuAlVeGonder(numara: String) {
        val fusedClient = LocationServices.getFusedLocationProviderClient(this)
        fusedClient.lastLocation
            .addOnSuccessListener { konum ->
                val mesaj = if (konum != null) {
                    "ACİL DURUM: Yardıma ihtiyacım var. Konumum: https://maps.google.com/?q=${konum.latitude},${konum.longitude}"
                } else {
                    "ACİL DURUM: Yardıma ihtiyacım var. Konumum şu anda alınamadı."
                }
                sosSmsGonder(numara, mesaj)
            }
            .addOnFailureListener {
                sosSmsGonder(numara, "ACİL DURUM: Yardıma ihtiyacım var. Konumum şu anda alınamadı.")
            }
    }

    private fun sosSmsGonder(numara: String, mesaj: String) {
        try {
            val smsYoneticisi = getSystemService(android.telephony.SmsManager::class.java)
                ?: android.telephony.SmsManager.getDefault()
            val parcalar = smsYoneticisi.divideMessage(mesaj)
            smsYoneticisi.sendMultipartTextMessage(numara, null, parcalar, null, null)
            Toast.makeText(this, "SOS mesajı gönderildi", Toast.LENGTH_SHORT).show()
        } catch (ex: Exception) {
            Toast.makeText(this, "SOS mesajı gönderilemedi: ${ex.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Fener (teşhis: hareket eden araç ikonu için değil, kullanıcı özelliği) ----------

    private fun feneriAcKapat() {
        val kimlik = fenerKimligi ?: run {
            Toast.makeText(this, "Bu cihazda fener bulunamadı", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            fenerAcikMi = !fenerAcikMi
            kameraYoneticisi?.setTorchMode(kimlik, fenerAcikMi)
            fenerButonu.backgroundTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor(if (fenerAcikMi) "#F2A33C" else "#2B3445")
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Fener açılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun feneriKapat() {
        val kimlik = fenerKimligi ?: return
        try {
            kameraYoneticisi?.setTorchMode(kimlik, false)
        } catch (_: Exception) {
        }
        fenerAcikMi = false
        fenerButonu.backgroundTintList = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.parseColor("#2B3445")
        )
    }

    // ---------- Hareket eden araç ikonu (teşhis amaçlı) ----------

    private fun hareketIkonuAnimasyonuBaslat() {
        hareketIkonuAnimasyonlu = true
        val animasyon = TranslateAnimation(0f, 40f, 0f, 0f).apply {
            duration = 260
            repeatCount = android.view.animation.Animation.INFINITE
            repeatMode = android.view.animation.Animation.REVERSE
        }
        hareketIkonu.startAnimation(animasyon)
    }

    /** Araç hareket etmeye başladığında büyük ikon ekranın ortasında belirir,
     * sonra küçülerek sağ üstteki yerine (hareket_ikonu) kayar. */
    private fun hareketIkonuBuyuktenKuculeGecisiBaslat() {
        hareketIkonuBuyuk.visibility = View.VISIBLE
        hareketIkonuBuyuk.scaleX = 1f
        hareketIkonuBuyuk.scaleY = 1f
        hareketIkonuBuyuk.translationX = 0f
        hareketIkonuBuyuk.translationY = 0f
        hareketIkonuBuyuk.alpha = 1f

        hareketIkonuBuyuk.post {
            try {
                val hedefKoordinat = IntArray(2)
                hareketIkonu.getLocationOnScreen(hedefKoordinat)
                val kaynakKoordinat = IntArray(2)
                hareketIkonuBuyuk.getLocationOnScreen(kaynakKoordinat)

                val dx = (hedefKoordinat[0] - kaynakKoordinat[0]).toFloat()
                val dy = (hedefKoordinat[1] - kaynakKoordinat[1]).toFloat()

                hareketIkonuBuyuk.animate()
                    .translationX(dx)
                    .translationY(dy)
                    .scaleX(0.25f)
                    .scaleY(0.25f)
                    .alpha(0.3f)
                    .setDuration(700)
                    .withEndAction {
                        hareketIkonuBuyuk.visibility = View.GONE
                        hareketIkonuBuyuk.scaleX = 1f
                        hareketIkonuBuyuk.scaleY = 1f
                        hareketIkonuBuyuk.translationX = 0f
                        hareketIkonuBuyuk.translationY = 0f
                        hareketIkonuBuyuk.alpha = 1f
                    }
                    .start()
            } catch (_: Exception) {
                hareketIkonuBuyuk.visibility = View.GONE
            }
        }
    }

    // ---------- Araç listesi ----------

    private fun aracListesiniDoldur() {
        val araclar = Depo.araclariGetir(this)
        val isimler = if (araclar.isEmpty()) listOf("Önce bir araç ekleyin") else araclar.map { it.model }
        aracSecici.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, isimler)
        val aktifId = Depo.aktifAracId(this)
        val index = araclar.indexOfFirst { it.id == aktifId }
        if (index >= 0) aracSecici.setSelection(index)

        aracSecici.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos < araclar.size) Depo.aktifAracIdAyarla(this@MainActivity, araclar[pos].id)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    // ---------- Ekran güncelleme ----------

    private fun ekraniGuncelle() {
        val sonPark = Depo.sonParkKaydi(this)
        if (sonPark == null) {
            sonParkBilgisi.text = "Henüz park kaydı yok"
            sonParkFoto.visibility = View.GONE
        } else {
            val zamanYazisi = android.text.format.DateFormat.format("dd.MM.yyyy HH:mm", sonPark.zaman)
            val notYazisi = if (sonPark.not.isNotBlank()) "\nNot: ${sonPark.not}" else ""
            sonParkBilgisi.text = "$zamanYazisi$notYazisi"
            if (sonPark.fotografYolu != null && File(sonPark.fotografYolu!!).exists()) {
                sonParkFoto.visibility = View.VISIBLE
                sonParkFoto.setImageBitmap(BitmapFactory.decodeFile(sonPark.fotografYolu))
            } else {
                sonParkFoto.visibility = View.GONE
            }
        }

        val sonYolculuk = Depo.sonYolculuk(this)
        sonYolculukBilgisi.text = if (sonYolculuk == null) {
            "Henüz yolculuk kaydı yok"
        } else {
            val arac = Depo.araclariGetir(this).find { it.id == sonYolculuk.aracId }
            val birim = if (arac?.tip == YakitTipi.ELEKTRIK) "kWh" else "L"
            String.format(
                "Mesafe: %.1f km\nOrtalama hız: %.0f km/sa\nTahmini tüketim: %.1f %s",
                sonYolculuk.mesafeKm, sonYolculuk.ortalamaHizKmh, sonYolculuk.tahminiTuketim, birim
            )
        }
    }

    // ---------- Park Et ----------

    /** Fotoğraf çekip Kaydet'e basınca, araba alarmı kurulunca çıkan kısa "vik vik" sesi çalar. */
    private fun alarmSesiCal() {
        try {
            val mp = MediaPlayer.create(this, R.raw.arac_alarmi)
            mp?.setVolume(1f, 1f)
            mp?.setOnCompletionListener { it.release() }
            mp?.start()
        } catch (_: Exception) {
        }
    }

    /** Yakında (500m içinde), son 5 dakika içinde boşalmış park yeri olup olmadığını gösterir. */
    private fun yakindakiYerleriGoster() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Önce konum iznini verin", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Yakındaki yerler kontrol ediliyor...", Toast.LENGTH_SHORT).show()
        LocationServices.getFusedLocationProviderClient(this).lastLocation.addOnSuccessListener { konum ->
            if (konum == null) {
                Toast.makeText(this, "Konum alınamadı, GPS'in açık olduğundan emin olun", Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            YerPaylasimi.yakindakiYerleriGetir(konum.latitude, konum.longitude) { yerler ->
                if (yerler.isEmpty()) {
                    Toast.makeText(this, "Yakında yeni boşalan bir yer yok", Toast.LENGTH_LONG).show()
                    return@yakindakiYerleriGetir
                }

                val disContainer = LinearLayout(this)
                disContainer.orientation = LinearLayout.VERTICAL
                val kenarBosluk = (16 * resources.displayMetrics.density).toInt()
                disContainer.setPadding(kenarBosluk, kenarBosluk, kenarBosluk, kenarBosluk)

                val dialog = AlertDialog.Builder(this)
                    .setTitle("Yakında Boşalan Yerler")
                    .setView(disContainer)
                    .setPositiveButton("Kapat", null)
                    .create()

                yerler.forEach { yer ->
                    val satir = LayoutInflater.from(this).inflate(R.layout.satir_yakin_yer, disContainer, false)
                    val ikon = when (yer.kategori) {
                        "MOTOSIKLET" -> "🏍️"
                        "KAMYON_OTOBUS" -> "🚚"
                        else -> "🚗"
                    }
                    val dakika = ((System.currentTimeMillis() - yer.zaman) / 60000L).coerceAtLeast(0)
                    satir.findViewById<TextView>(R.id.yakin_yer_ikon).text = ikon
                    satir.findViewById<TextView>(R.id.yakin_yer_mesafe).text =
                        "${yer.mesafeMetre.toInt()} m uzakta • $dakika dk önce"
                    satir.findViewById<Button>(R.id.yakin_yer_yol_tarifi_butonu).setOnClickListener {
                        navigasyonBaslat(yer.enlem, yer.boylam)
                        dialog.dismiss()
                    }
                    disContainer.addView(satir)
                }

                dialog.show()
            }
        }
    }

    private fun parkEt() {
        if (Depo.aktifArac(this) == null) {
            Toast.makeText(this, "Önce Araçlarım'dan bir araç ekleyin", Toast.LENGTH_LONG).show()
            return
        }
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Önce konum iznini verin", Toast.LENGTH_LONG).show()
            izinleriIste()
            return
        }
        LocationServices.getFusedLocationProviderClient(this).lastLocation.addOnSuccessListener { konum ->
            if (konum == null) {
                Toast.makeText(this, "Konum alınamadı, GPS'in açık olduğundan emin olun", Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            Depo.aktifYolculukDurumunuKaydet(this, null) // manuel parkta aktif yolculuk varsa sonlandır
            val kayit = Depo.parkKaydiEkle(this, konum.latitude, konum.longitude)
            ekraniGuncelle()
            parkDetayDialogGoster(kayit)
        }
    }

    // ---------- Park detayı diyaloğu ----------

    private fun parkDetayDialogGoster(kayit: ParkKaydi) {
        duzenlenenParkId = kayit.id
        fotoEklendiMi = kayit.fotografYolu != null
        val gorunum = LayoutInflater.from(this).inflate(R.layout.dialog_park_detay, null)
        val notGirisi = gorunum.findViewById<EditText>(R.id.not_girisi)
        val fotoOnizleme = gorunum.findViewById<ImageView>(R.id.dialog_foto_onizleme)
        val ucretliSwitch = gorunum.findViewById<SwitchMaterial>(R.id.ucretli_switch)
        val sureGirisi = gorunum.findViewById<EditText>(R.id.sure_girisi)
        val uyariKutusu = gorunum.findViewById<View>(R.id.foto_uyari_kutusu)
        dialogFotoOnizleme = fotoOnizleme
        dialogUyariKutusu = uyariKutusu

        notGirisi.setText(kayit.not)
        ucretliSwitch.isChecked = kayit.ucretliMi
        sureGirisi.visibility = if (kayit.ucretliMi) View.VISIBLE else View.GONE
        if (kayit.fotografYolu != null && File(kayit.fotografYolu!!).exists()) {
            fotoOnizleme.visibility = View.VISIBLE
            fotoOnizleme.setImageBitmap(BitmapFactory.decodeFile(kayit.fotografYolu))
        }

        ucretliSwitch.setOnCheckedChangeListener { _, acik ->
            sureGirisi.visibility = if (acik) View.VISIBLE else View.GONE
        }

        gorunum.findViewById<Button>(R.id.foto_cek_butonu).setOnClickListener {
            uyariKutusu.visibility = View.GONE
            Toast.makeText(
                this,
                "İpucu: Plakanın ve çevrenin (kat, tabela, bina girişi vb.) net göründüğünden emin olun",
                Toast.LENGTH_LONG
            ).show()
            fotografiCek()
        }

        // Artık geri tuşuyla / dışına dokunarak vazgeçilebiliyor (zorla kilitlemiyor)
        val dialog = AlertDialog.Builder(this).setView(gorunum).setCancelable(true).create()

        gorunum.findViewById<Button>(R.id.kaydet_butonu).setOnClickListener {
            if (!fotoEklendiMi) {
                uyariKutusu.visibility = View.VISIBLE
                if (Depo.titresimAcikMi(this)) titret()
                if (Depo.sesliUyariAcikMi(this)) sesliUyariVer()
                Toast.makeText(this, "Kaydetmeden önce lütfen bir fotoğraf çekin", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            alarmSesiCal()
            Depo.aktifArac(this)?.let { arac ->
                val servisIntent = Intent(this, TakipServisi::class.java)
                servisIntent.action = TakipServisi.AKSIYON_PARK_BASLADI
                servisIntent.putExtra(TakipServisi.EKSTRA_ENLEM, kayit.enlem)
                servisIntent.putExtra(TakipServisi.EKSTRA_BOYLAM, kayit.boylam)
                servisIntent.putExtra(TakipServisi.EKSTRA_KATEGORI, arac.kategori.name)
                ContextCompat.startForegroundService(this, servisIntent)
            }
            val guncel = kayit.copy(
                not = notGirisi.text.toString(),
                fotografYolu = beklenenFotoDosyasi?.absolutePath ?: kayit.fotografYolu,
                ucretliMi = ucretliSwitch.isChecked
            )
            if (ucretliSwitch.isChecked) {
                val dakika = sureGirisi.text.toString().toIntOrNull()
                if (dakika != null && dakika > 0) {
                    guncel.hatirlaticiZamani = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(dakika.toLong())
                    OtoparkHatirlatici.kur(this, guncel)
                }
            }
            Depo.parkKaydiGuncelle(this, guncel)
            beklenenFotoDosyasi = null
            ekraniGuncelle()
            dialog.dismiss()
        }

        dialog.show()
    }

    // ---------- Yol tarifi ----------

    private fun yolTarifiAl() {
        val kayit = Depo.sonParkKaydi(this)
        if (kayit == null) {
            Toast.makeText(this, "Henüz bir park kaydı yok", Toast.LENGTH_SHORT).show()
            return
        }
        navigasyonBaslat(kayit.enlem, kayit.boylam)
    }

    /** Verilen konuma Google Haritalar (varsa) üzerinden yürüyüş yol tarifi başlatır. */
    private fun navigasyonBaslat(enlem: Double, boylam: Double) {
        val uri = Uri.parse("google.navigation:q=$enlem,$boylam&mode=w")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.setPackage("com.google.android.apps.maps")
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            val yedekUri = Uri.parse("geo:$enlem,$boylam?q=$enlem,$boylam")
            startActivity(Intent(Intent.ACTION_VIEW, yedekUri))
        }
    }

    // ---------- Bluetooth seçimi ----------

    private fun bluetoothSecDialogGoster() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Önce Bluetooth iznini verin", Toast.LENGTH_SHORT).show()
            izinleriIste()
            return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            Toast.makeText(this, "Bu cihazda Bluetooth bulunamadı", Toast.LENGTH_SHORT).show()
            return
        }
        val eslesmis: Set<BluetoothDevice> = try {
            adapter.bondedDevices
        } catch (_: SecurityException) {
            emptySet()
        }
        if (eslesmis.isEmpty()) {
            Toast.makeText(this, "Eşleşmiş Bluetooth cihazı bulunamadı", Toast.LENGTH_LONG).show()
            return
        }
        val isimler = eslesmis.map { it.name ?: it.address }.toTypedArray()
        val cihazListesi = eslesmis.toList()
        AlertDialog.Builder(this)
            .setTitle("Aracınızın Bluetooth'unu Seçin")
            .setItems(isimler) { _, hangisi ->
                val secilen = cihazListesi[hangisi]
                Depo.bluetoothCihaziniAyarla(this, secilen.address, secilen.name ?: secilen.address)
                seciliBluetoothYazisi.text = "Seçili cihaz: ${secilen.name ?: secilen.address}"
                bluetoothSecimiKaldirButonu.visibility = View.VISIBLE
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // ---------- İzinler ----------

    private fun izinleriIste() {
        val gerekliIzinler = mutableListOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
            android.Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            gerekliIzinler.add(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            gerekliIzinler.add(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            gerekliIzinler.add(android.Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gerekliIzinler.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        gerekliIzinler.add(android.Manifest.permission.SEND_SMS)
        izinSonucu.launch(gerekliIzinler.toTypedArray())
    }

    private fun titret() {
        val titresimci = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            titresimci.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            titresimci.vibrate(300)
        }
    }

    private fun sesliUyariVer() {
        try {
            val ton = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            ton.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            Handler(Looper.getMainLooper()).postDelayed({ ton.release() }, 500)
        } catch (_: Exception) {
        }
    }
}
