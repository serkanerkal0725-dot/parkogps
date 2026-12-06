package com.benim.parkbul

import android.location.Location
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * OpenStreetMap'in ücretsiz Overpass API'sinden, verilen konumun etrafındaki
 * benzin istasyonlarını ve elektrikli şarj istasyonlarını çeker.
 * Hiçbir API anahtarı ya da kredi kartı gerekmez.
 */
object IstasyonSorgusu {
    private const val ETIKET = "IstasyonSorgusu"
    private const val SORGU_YARICAPI_METRE = 8000

    fun yakindakiIstasyonlariGetir(enlem: Double, boylam: Double): List<Istasyon> {
        // NOT: "highway"="speed_camera" sorgusu deneme amaçlıdır (radar uyarısı özelliği).
        // Türkiye'deki OpenStreetMap radar/hız kamerası verisi eksik/güncel olmayabilir,
        // bu yüzden bu özellik sadece bulunabilen verilerle çalışır, garanti vermez.
        val sorgu = """
            [out:json][timeout:15];
            (
              node["amenity"="fuel"](around:$SORGU_YARICAPI_METRE,$enlem,$boylam);
              node["amenity"="charging_station"](around:$SORGU_YARICAPI_METRE,$enlem,$boylam);
              node["highway"="speed_camera"](around:$SORGU_YARICAPI_METRE,$enlem,$boylam);
            );
            out body;
        """.trimIndent()

        val sonuc = mutableListOf<Istasyon>()
        try {
            val adres = "https://overpass-api.de/api/interpreter?data=" +
                URLEncoder.encode(sorgu, "UTF-8")
            val baglanti = URL(adres).openConnection() as HttpURLConnection
            baglanti.requestMethod = "GET"
            baglanti.connectTimeout = 10000
            baglanti.readTimeout = 15000
            val yanit = baglanti.inputStream.bufferedReader().use { it.readText() }
            baglanti.disconnect()

            val kok = JSONObject(yanit)
            val elemanlar = kok.getJSONArray("elements")
            for (i in 0 until elemanlar.length()) {
                val e = elemanlar.getJSONObject(i)
                val etiketler = e.optJSONObject("tags") ?: JSONObject()
                val amenity = etiketler.optString("amenity")
                val highway = etiketler.optString("highway")
                val tip = when {
                    highway == "speed_camera" -> IstasyonTipi.RADAR
                    amenity == "charging_station" -> IstasyonTipi.SARJ
                    else -> IstasyonTipi.BENZIN
                }
                val marka = etiketler.optString("brand").ifBlank {
                    etiketler.optString("name").ifBlank {
                        etiketler.optString("operator").ifBlank {
                            when (tip) {
                                IstasyonTipi.SARJ -> "Şarj İstasyonu"
                                IstasyonTipi.RADAR -> "Radar / Hız Kamerası"
                                IstasyonTipi.BENZIN -> "Benzin İstasyonu"
                            }
                        }
                    }
                }
                val istEnlem = e.optDouble("lat")
                val istBoylam = e.optDouble("lon")
                if (!istEnlem.isNaN() && !istBoylam.isNaN()) {
                    sonuc.add(Istasyon("${istEnlem}_${istBoylam}", marka, tip, istEnlem, istBoylam))
                }
            }
        } catch (ex: Exception) {
            Log.w(ETIKET, "İstasyon verisi alınamadı: ${ex.message}")
        }
        return sonuc
    }

    /** İki konum arasındaki mesafe, metre cinsinden. */
    fun mesafeMetre(enlem1: Double, boylam1: Double, enlem2: Double, boylam2: Double): Float {
        val sonuc = FloatArray(1)
        Location.distanceBetween(enlem1, boylam1, enlem2, boylam2, sonuc)
        return sonuc[0]
    }

    /** 1. noktadan 2. noktaya bakan yön açısı, derece (0-360). */
    fun yon(enlem1: Double, boylam1: Double, enlem2: Double, boylam2: Double): Float {
        val baslangic = Location("a").apply { latitude = enlem1; longitude = boylam1 }
        val hedef = Location("b").apply { latitude = enlem2; longitude = boylam2 }
        var aci = baslangic.bearingTo(hedef)
        if (aci < 0) aci += 360f
        return aci
    }

    /** İki yön açısı arasındaki en kısa fark (0-180 derece). */
    fun aciFarki(a: Float, b: Float): Float {
        var fark = Math.abs(a - b) % 360f
        if (fark > 180f) fark = 360f - fark
        return fark
    }
}
