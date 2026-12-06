package com.benim.parkbul

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class AracAdaptoru(
    private var araclar: List<Arac>,
    private val aktifAracId: String?,
    private val aktifYapTiklandi: (Arac) -> Unit,
    private val silTiklandi: (Arac) -> Unit
) : RecyclerView.Adapter<AracAdaptoru.SatirTutucu>() {

    class SatirTutucu(v: android.view.View) : RecyclerView.ViewHolder(v) {
        val kart: MaterialCardView = v as MaterialCardView
        val model: TextView = v.findViewById(R.id.satir_model)
        val detay: TextView = v.findViewById(R.id.satir_detay)
        val aktifRozeti: TextView = v.findViewById(R.id.satir_aktif_rozeti)
        val aktifYapButonu: Button = v.findViewById(R.id.satir_aktif_yap)
        val silButonu: Button = v.findViewById(R.id.satir_sil)

        init {
            Animasyonlar.basmaEfektiUygula(aktifYapButonu)
            Animasyonlar.basmaEfektiUygula(silButonu)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.satir_arac, parent, false)
        return SatirTutucu(v)
    }

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) {
        val arac = araclar[position]
        val birim = if (arac.tip == YakitTipi.ELEKTRIK) "kWh" else "L"
        val aktifMi = arac.id == aktifAracId
        val ikon = when (arac.kategori) {
            AracKategorisi.OTOMOBIL -> "🚗"
            AracKategorisi.MOTOSIKLET -> "🏍️"
            AracKategorisi.KAMYON_OTOBUS -> "🚚"
        }
        holder.model.text = "$ikon ${arac.model}"
        holder.aktifRozeti.visibility = if (aktifMi) android.view.View.VISIBLE else android.view.View.GONE
        holder.kart.setCardBackgroundColor(
            android.graphics.Color.parseColor(if (aktifMi) "#CC123625" else "#CC141A26")
        )
        holder.kart.strokeWidth = if (aktifMi) 4 else 0
        holder.kart.strokeColor = android.graphics.Color.parseColor("#00D98B")
        holder.detay.text = "100 km'de ${arac.tuketim} $birim • ${arac.tip.name}"
        holder.aktifYapButonu.isEnabled = !aktifMi
        holder.aktifYapButonu.setOnClickListener { aktifYapTiklandi(arac) }
        holder.silButonu.setOnClickListener { silTiklandi(arac) }
        Animasyonlar.satirGirisAnimasyonuUygula(holder.itemView, position)
    }

    override fun getItemCount() = araclar.size
}
