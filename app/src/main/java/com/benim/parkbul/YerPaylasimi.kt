package com.benim.parkbul

import android.location.Location
import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase

/**
 * Yakındaki ParkBul kullanıcılarına, bir park yerinin az önce boşaldığını
 * anonim ve geçici olarak bildiren basit bir paylaşım sistemi.
 *
 * Hiçbir kimlik/isim/hesap bilgisi gönderilmez — sadece konum (enlem/boylam)
 * ve zaman damgası. Kayıtlar YAKINDAKI_SURE_ESIGI_MS'den eski olunca
 * otomatik olarak göz ardı edilir (okurken filtrelenir).
 */
object YerPaylasimi {

    private const val YOL = "ayrilanlar"
    private const val MESAFE_ESIGI_METRE = 500.0
    private const val YAKINDAKI_SURE_ESIGI_MS = 5 * 60 * 1000L // 5 dakika

    data class BosalanYer(
        val enlem: Double,
        val boylam: Double,
        val zaman: Long,
        val kategori: String,
        val mesafeMetre: Float
    )

    /** Bir araç, park edilmiş olduğu yerden ayrılmaya (yolculuğa) başladığında çağrılır. */
    fun yerBosaldiBildir(enlem: Double, boylam: Double, kategori: String) {
        try {
            val veri = mapOf(
                "enlem" to enlem,
                "boylam" to boylam,
                "zaman" to System.currentTimeMillis(),
                "kategori" to kategori
            )
            FirebaseDatabase.getInstance().getReference(YOL).push().setValue(veri)
        } catch (e: Exception) {
            Log.w("YerPaylasimi", "Boşalma bildirilemedi: ${e.message}")
        }
    }

    /**
     * Verilen konuma yakın (500m içinde) ve son 5 dakika içinde paylaşılmış
     * "boşalan yer" kayıtlarını getirir, mesafeye göre yakından uzağa sıralar.
     */
    fun yakindakiYerleriGetir(
        enlem: Double,
        boylam: Double,
        sonuc: (List<BosalanYer>) -> Unit
    ) {
        try {
            FirebaseDatabase.getInstance().getReference(YOL)
                .get()
                .addOnSuccessListener { anlik -> sonuc(yerleriFiltrele(anlik, enlem, boylam)) }
                .addOnFailureListener { sonuc(emptyList()) }
        } catch (e: Exception) {
            sonuc(emptyList())
        }
    }

    private fun yerleriFiltrele(anlik: DataSnapshot, enlem: Double, boylam: Double): List<BosalanYer> {
        val simdi = System.currentTimeMillis()
        val sonuclar = mutableListOf<BosalanYer>()
        for (cocuk in anlik.children) {
            val e = cocuk.child("enlem").getValue(Double::class.java) ?: continue
            val b = cocuk.child("boylam").getValue(Double::class.java) ?: continue
            val z = cocuk.child("zaman").getValue(Long::class.java) ?: continue
            val kategori = cocuk.child("kategori").getValue(String::class.java) ?: "OTOMOBIL"
            if (simdi - z > YAKINDAKI_SURE_ESIGI_MS) continue
            val mesafe = FloatArray(1)
            Location.distanceBetween(enlem, boylam, e, b, mesafe)
            if (mesafe[0] <= MESAFE_ESIGI_METRE) {
                sonuclar.add(BosalanYer(e, b, z, kategori, mesafe[0]))
            }
        }
        return sonuclar.sortedBy { it.mesafeMetre }
    }
}
