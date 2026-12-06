package com.benim.parkbul

import android.os.Bundle
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class AracYonetimActivity : AppCompatActivity() {

    private lateinit var katalogSecici: Spinner
    private lateinit var tuketimGirisi: EditText
    private lateinit var liste: RecyclerView

    private lateinit var kategoriKartlari: Map<AracKategorisi, MaterialCardView>
    private var seciliKategori: AracKategorisi = AracKategorisi.OTOMOBIL

    private val kategoriler = listOf(
        AracKategorisi.OTOMOBIL, AracKategorisi.MOTOSIKLET, AracKategorisi.KAMYON_OTOBUS
    )
    private var filtrelenmisKatalog: List<KatalogAraci> = emptyList()

    private val SECILI_RENK = "#7C4DFF".toColorInt()
    private val NORMAL_RENK = "#CC1E1B3D".toColorInt()

    private fun String.toColorInt() = android.graphics.Color.parseColor(this)

    private fun kategoriIkonu(k: AracKategorisi) = when (k) {
        AracKategorisi.OTOMOBIL -> "🚗"
        AracKategorisi.MOTOSIKLET -> "🏍️"
        AracKategorisi.KAMYON_OTOBUS -> "🚚"
    }

    private fun kategoriAdi(k: AracKategorisi) = when (k) {
        AracKategorisi.OTOMOBIL -> "Otomobil"
        AracKategorisi.MOTOSIKLET -> "Motosiklet"
        AracKategorisi.KAMYON_OTOBUS -> "Kamyon / Otobüs / Kamyonet"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_arac_yonetimi)

        katalogSecici = findViewById(R.id.katalog_secici)
        tuketimGirisi = findViewById(R.id.tuketim_girisi)
        liste = findViewById(R.id.arac_listesi)
        liste.layoutManager = LinearLayoutManager(this)

        kategoriKartlari = mapOf(
            AracKategorisi.OTOMOBIL to findViewById(R.id.kategori_otomobil_kart),
            AracKategorisi.MOTOSIKLET to findViewById(R.id.kategori_motosiklet_kart),
            AracKategorisi.KAMYON_OTOBUS to findViewById(R.id.kategori_kamyon_kart)
        )
        kategoriKartlari.forEach { (kategori, kart) ->
            Animasyonlar.basmaEfektiUygula(kart)
            kart.setOnClickListener {
                seciliKategori = kategori
                kategoriKartlariniGuncelle()
                katalogSeciciyiDoldur(kategori)
                Animasyonlar.donEfektiUygula(kart)
                katalogSecici.performClick()
            }
        }
        kategoriKartlariniGuncelle()

        katalogSecici.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                if (pos in filtrelenmisKatalog.indices) {
                    tuketimGirisi.setText(filtrelenmisKatalog[pos].ortalamaTuketim.toString())
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        katalogSeciciyiDoldur(seciliKategori)

        findViewById<Button>(R.id.arac_ekle_butonu).setOnClickListener {
            val secilenIndex = katalogSecici.selectedItemPosition
            if (secilenIndex < 0 || secilenIndex !in filtrelenmisKatalog.indices) return@setOnClickListener
            val secilenKatalog = filtrelenmisKatalog[secilenIndex]
            val tuketim = tuketimGirisi.text.toString().toDoubleOrNull() ?: secilenKatalog.ortalamaTuketim
            Depo.aracEkle(this, secilenKatalog.model, secilenKatalog.tip, tuketim, secilenKatalog.kategori)
            listeyiGuncelle()
            Toast.makeText(this, "Araç eklendi", Toast.LENGTH_SHORT).show()
        }

        listeyiGuncelle()
    }

    private fun kategoriKartlariniGuncelle() {
        kategoriKartlari.forEach { (kategori, kart) ->
            kart.setCardBackgroundColor(if (kategori == seciliKategori) SECILI_RENK else NORMAL_RENK)
        }
    }

    private fun katalogSeciciyiDoldur(kategori: AracKategorisi) {
        filtrelenmisKatalog = AracKatalogu.LISTE.filter { it.kategori == kategori }
        val isimler = filtrelenmisKatalog.map { "${it.model} (${it.tip.name})" }
        val adaptor = ArrayAdapter(this, R.layout.satir_spinner_secili, isimler)
        adaptor.setDropDownViewResource(R.layout.satir_spinner_dropdown)
        katalogSecici.adapter = adaptor
        if (filtrelenmisKatalog.isNotEmpty()) {
            tuketimGirisi.setText(filtrelenmisKatalog[0].ortalamaTuketim.toString())
        }
    }

    private fun listeyiGuncelle() {
        val araclar = Depo.araclariGetir(this)
        val aktifId = Depo.aktifAracId(this)
        liste.adapter = AracAdaptoru(
            araclar, aktifId,
            aktifYapTiklandi = { arac ->
                Depo.aktifAracIdAyarla(this, arac.id)
                listeyiGuncelle()
            },
            silTiklandi = { arac ->
                AlertDialog.Builder(this)
                    .setTitle("Aracı Sil")
                    .setMessage("${arac.model} silinsin mi?")
                    .setPositiveButton("Sil") { _, _ ->
                        Depo.aracSil(this, arac.id)
                        listeyiGuncelle()
                    }
                    .setNegativeButton("Vazgeç", null)
                    .show()
            }
        )
    }
}
