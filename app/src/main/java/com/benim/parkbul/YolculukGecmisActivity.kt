package com.benim.parkbul

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class YolculukGecmisActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_yolculuk_gecmisi)

        val liste = findViewById<RecyclerView>(R.id.yolculuk_gecmisi_listesi)
        val bosYazisi = findViewById<TextView>(R.id.yolculuk_gecmisi_bos_yazisi)
        liste.layoutManager = LinearLayoutManager(this)

        val yolculuklar = Depo.yolculuklariGetir(this)
        val araclar = Depo.araclariGetir(this)

        if (yolculuklar.isEmpty()) {
            bosYazisi.visibility = View.VISIBLE
            liste.visibility = View.GONE
        } else {
            liste.adapter = YolculukGecmisAdaptoru(yolculuklar, araclar)
        }
    }
}
