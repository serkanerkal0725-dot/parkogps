package com.benim.parkbul

import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.location.LocationServices
import com.google.android.material.switchmaterial.SwitchMaterial

/**
 * İkinci ekran: bildirim/titreşim/ses ayarları, istasyon mesafesi ve durma bekleme
 * süresi için kaydırıcılar, Favorilerim (favori park yerleri) ve hakkında/gizlilik/veri
 * temizleme bölümü.
 */
class AyarlarActivity : AppCompatActivity() {

    // İstasyon mesafesi seçenekleri (metre) - seekbar progress -> metre
    private val istasyonMesafeSecenekleri = (1..20).map { it * 500 } // 500m - 10000m

    // Durma bekleme süresi seçenekleri (dakika)
    private val durmaBeklemeSecenekleri = (1..15).toList() // 1 - 15 dakika

    private lateinit var favoriListesi: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ayarlar)

        val bildirimSesiSwitch = findViewById<SwitchMaterial>(R.id.bildirim_sesi_switch)
        val titresimSwitch = findViewById<SwitchMaterial>(R.id.titresim_switch)
        val sesliUyariSwitch = findViewById<SwitchMaterial>(R.id.sesli_uyari_switch)

        bildirimSesiSwitch.isChecked = Depo.bildirimSesiAcikMi(this)
        titresimSwitch.isChecked = Depo.titresimAcikMi(this)
        sesliUyariSwitch.isChecked = Depo.sesliUyariAcikMi(this)

        bildirimSesiSwitch.setOnCheckedChangeListener { _, acik -> Depo.bildirimSesiAyarla(this, acik) }
        titresimSwitch.setOnCheckedChangeListener { _, acik -> Depo.titresimAyarla(this, acik) }
        sesliUyariSwitch.setOnCheckedChangeListener { _, acik -> Depo.sesliUyariAyarla(this, acik) }

        // ---- İstasyon mesafesi kaydırıcısı ----
        val istasyonMesafesiYazisi = findViewById<TextView>(R.id.istasyon_mesafesi_yazisi)
        val istasyonMesafesiSeekbar = findViewById<SeekBar>(R.id.istasyon_mesafesi_seekbar)
        val mevcutMesafe = Depo.istasyonMesafesiMetre(this)
        val mesafeIndex = istasyonMesafeSecenekleri.indexOfFirst { it >= mevcutMesafe }
            .let { if (it < 0) istasyonMesafeSecenekleri.size - 1 else it }
        istasyonMesafesiSeekbar.max = istasyonMesafeSecenekleri.size - 1
        istasyonMesafesiSeekbar.progress = mesafeIndex
        istasyonMesafesiYazisi.text = "İstasyon Bildirim Mesafesi: ${istasyonMesafeSecenekleri[mesafeIndex]} m"
        istasyonMesafesiSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val metre = istasyonMesafeSecenekleri[progress]
                istasyonMesafesiYazisi.text = "İstasyon Bildirim Mesafesi: $metre m"
                if (fromUser) Depo.istasyonMesafesiAyarla(this@AyarlarActivity, metre)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // ---- Durma bekleme süresi kaydırıcısı ----
        val durmaBeklemeYazisi = findViewById<TextView>(R.id.durma_bekleme_yazisi)
        val durmaBeklemeSeekbar = findViewById<SeekBar>(R.id.durma_bekleme_seekbar)
        val mevcutDakika = Depo.durmaBeklemeSuresiDakika(this)
        val dakikaIndex = durmaBeklemeSecenekleri.indexOfFirst { it >= mevcutDakika }
            .let { if (it < 0) durmaBeklemeSecenekleri.size - 1 else it }
        durmaBeklemeSeekbar.max = durmaBeklemeSecenekleri.size - 1
        durmaBeklemeSeekbar.progress = dakikaIndex
        durmaBeklemeYazisi.text = "Durma Bekleme Süresi: ${durmaBeklemeSecenekleri[dakikaIndex]} dakika"
        durmaBeklemeSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val dakika = durmaBeklemeSecenekleri[progress]
                durmaBeklemeYazisi.text = "Durma Bekleme Süresi: $dakika dakika"
                if (fromUser) Depo.durmaBeklemeSuresiAyarla(this@AyarlarActivity, dakika)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // ---- Acil durum (SOS) kişisi ----
        val acilDurumTelefonuGirisi = findViewById<EditText>(R.id.acil_durum_telefonu_girisi)
        acilDurumTelefonuGirisi.setText(Depo.acilDurumTelefonu(this))
        findViewById<Button>(R.id.acil_durum_telefonu_kaydet_butonu).setOnClickListener {
            val numara = acilDurumTelefonuGirisi.text.toString().trim()
            Depo.acilDurumTelefonuAyarla(this, numara)
            Toast.makeText(
                this,
                if (numara.isBlank()) "Acil durum numarası temizlendi" else "Acil durum numarası kaydedildi",
                Toast.LENGTH_SHORT
            ).show()
        }

        // ---- Favorilerim ----
        favoriListesi = findViewById(R.id.favori_listesi)
        favoriListesi.layoutManager = LinearLayoutManager(this)
        favorileriGuncelle()

        findViewById<Button>(R.id.favori_ekle_butonu).setOnClickListener { favoriEkleDialogGoster() }

        // ---- Veri temizleme ----
        findViewById<Button>(R.id.veri_temizle_butonu).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Tüm Verileri Temizle")
                .setMessage("Tüm araçlar, park kayıtları, yolculuklar ve ayarlar silinecek. Emin misiniz?")
                .setPositiveButton("Sil") { _, _ ->
                    Depo.tumVerileriTemizle(this)
                    Toast.makeText(this, "Tüm veriler temizlendi", Toast.LENGTH_SHORT).show()
                    recreate()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
    }

    private fun favorileriGuncelle() {
        val yerler = Depo.favoriYerleriGetir(this)
        favoriListesi.adapter = FavoriAdaptoru(yerler) { yer ->
            Depo.favoriYerSil(this, yer.id)
            favorileriGuncelle()
        }
    }

    private fun favoriEkleDialogGoster() {
        val sonPark = Depo.sonParkKaydi(this)
        if (sonPark != null) {
            val girisKutusu = android.widget.EditText(this)
            girisKutusu.hint = "Yer adı (ör. İş Yeri Otoparkı)"
            AlertDialog.Builder(this)
                .setTitle("Son Park Yerini Favorilere Ekle")
                .setView(girisKutusu)
                .setPositiveButton("Ekle") { _, _ ->
                    val isim = girisKutusu.text.toString().ifBlank { "Favori Yer" }
                    Depo.favoriYerEkle(this, isim, sonPark.enlem, sonPark.boylam)
                    favorileriGuncelle()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
            return
        }

        // Son park kaydı yoksa anlık konumu favorilere eklemeyi dene.
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Önce bir park kaydınız veya konum izniniz olmalı", Toast.LENGTH_LONG).show()
            return
        }
        LocationServices.getFusedLocationProviderClient(this).lastLocation.addOnSuccessListener { konum ->
            if (konum == null) {
                Toast.makeText(this, "Konum alınamadı", Toast.LENGTH_SHORT).show()
                return@addOnSuccessListener
            }
            val girisKutusu = android.widget.EditText(this)
            girisKutusu.hint = "Yer adı (ör. Ev Otoparkı)"
            AlertDialog.Builder(this)
                .setTitle("Anlık Konumu Favorilere Ekle")
                .setView(girisKutusu)
                .setPositiveButton("Ekle") { _, _ ->
                    val isim = girisKutusu.text.toString().ifBlank { "Favori Yer" }
                    Depo.favoriYerEkle(this, isim, konum.latitude, konum.longitude)
                    favorileriGuncelle()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
    }
}
