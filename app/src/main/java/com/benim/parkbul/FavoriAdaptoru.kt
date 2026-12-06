package com.benim.parkbul

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class FavoriAdaptoru(
    private val yerler: List<FavoriYer>,
    private val silTiklandi: (FavoriYer) -> Unit
) : RecyclerView.Adapter<FavoriAdaptoru.SatirTutucu>() {

    class SatirTutucu(v: View) : RecyclerView.ViewHolder(v) {
        val isim: TextView = v.findViewById(R.id.favori_isim)
        val silButonu: Button = v.findViewById(R.id.favori_sil_butonu)

        init {
            Animasyonlar.basmaEfektiUygula(silButonu)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.satir_favori, parent, false)
        return SatirTutucu(v)
    }

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) {
        val yer = yerler[position]
        holder.isim.text = "⭐ ${yer.isim}"
        holder.silButonu.setOnClickListener { silTiklandi(yer) }
    }

    override fun getItemCount() = yerler.size
}
