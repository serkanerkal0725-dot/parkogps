package com.benim.parkbul

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class GecmisActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gecmis)

        val liste = findViewById<RecyclerView>(R.id.gecmis_listesi)
        liste.layoutManager = LinearLayoutManager(this)
        val kayitlar = Depo.parkKayitlariGetir(this)
        liste.adapter = ParkGecmisAdaptoru(kayitlar) { kayit ->
            val uri = Uri.parse("google.navigation:q=${kayit.enlem},${kayit.boylam}&mode=w")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            intent.setPackage("com.google.android.apps.maps")
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                val yedek = Uri.parse("geo:${kayit.enlem},${kayit.boylam}?q=${kayit.enlem},${kayit.boylam}")
                startActivity(Intent(Intent.ACTION_VIEW, yedek))
            }
        }
    }
}
