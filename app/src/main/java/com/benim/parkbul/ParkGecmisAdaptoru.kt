package com.benim.parkbul

import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.io.File

class ParkGecmisAdaptoru(
    private val kayitlar: List<ParkKaydi>,
    private val yolTarifiTiklandi: (ParkKaydi) -> Unit
) : RecyclerView.Adapter<ParkGecmisAdaptoru.SatirTutucu>() {

    class SatirTutucu(v: View) : RecyclerView.ViewHolder(v) {
        val zaman: TextView = v.findViewById(R.id.gecmis_zaman)
        val not: TextView = v.findViewById(R.id.gecmis_not)
        val foto: ImageView = v.findViewById(R.id.gecmis_foto)
        val yolTarifiButonu: Button = v.findViewById(R.id.gecmis_yol_tarifi)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SatirTutucu {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.satir_park_kaydi, parent, false)
        return SatirTutucu(v)
    }

    override fun onBindViewHolder(holder: SatirTutucu, position: Int) {
        val kayit = kayitlar[position]
        holder.zaman.text = DateFormat.format("dd.MM.yyyy HH:mm", kayit.zaman)
        holder.not.text = kayit.not.ifBlank { "Not eklenmemiş" }
        if (kayit.fotografYolu != null && File(kayit.fotografYolu!!).exists()) {
            holder.foto.visibility = View.VISIBLE
            holder.foto.setImageBitmap(BitmapFactory.decodeFile(kayit.fotografYolu))
        } else {
            holder.foto.visibility = View.GONE
        }
        holder.yolTarifiButonu.setOnClickListener { yolTarifiTiklandi(kayit) }
    }

    override fun getItemCount() = kayitlar.size
}
