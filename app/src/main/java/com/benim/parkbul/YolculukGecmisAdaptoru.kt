package com.benim.parkbul

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

class YolculukGecmisAdaptoru(
    private val yolculuklar: List<Yolculuk>,
    private val araclar: List<Arac>
) : RecyclerView.Adapter<YolculukGecmisAdaptoru.SatirTutucu>() {

    class SatirTutucu(v: View) : RecyclerView.ViewHolder(v) {
        val tarih: TextView = v.findViewById(R.id.yolculuk_satir_tarih)
        val detay: TextView = v.findViewById(R.id.yolculuk_satir_detay)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.satir_yolculuk, parent, false)
        return SatirTutucu(v)
    }

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) {
        val yolculuk = yolculuklar[position]
        val arac = araclar.firstOrNull { it.id == yolculuk.aracId }
        val birim = if (arac?.tip == YakitTipi.ELEKTRIK) "kWh" else "L"
        val tarihYazisi = DateFormat.format("dd.MM.yyyy HH:mm", yolculuk.baslangicZamani)
        holder.tarih.text = "$tarihYazisi${if (arac != null) " • ${arac.model}" else ""}"
        val mesafe = (yolculuk.mesafeKm * 10).roundToInt() / 10.0
        val hiz = yolculuk.ortalamaHizKmh.roundToInt()
        val tuketim = (yolculuk.tahminiTuketim * 10).roundToInt() / 10.0
        holder.detay.text = "$mesafe km • Ort. $hiz km/sa • $tuketim $birim"
    }

    override fun getItemCount() = yolculuklar.size
}
