package com.benim.parkbul

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Arac(
    val id: String,
    val model: String,
    val tip: YakitTipi,
    var tuketim: Double, // 100 km'de litre ya da kWh
    val kategori: AracKategorisi = AracKategorisi.OTOMOBIL
)

data class FavoriYer(
    val id: String,
    val isim: String,
    val enlem: Double,
    val boylam: Double
)

data class ParkKaydi(
    val id: String,
    val aracId: String,
    val enlem: Double,
    val boylam: Double,
    val zaman: Long,
    var not: String = "",
    var fotografYolu: String? = null,
    var ucretliMi: Boolean = false,
    var hatirlaticiZamani: Long? = null
)

data class Yolculuk(
    val id: String,
    val aracId: String,
    val baslangicZamani: Long,
    val bitisZamani: Long,
    val mesafeKm: Double,
    val ortalamaHizKmh: Double,
    val tahminiTuketim: Double // litre ya da kWh
)

data class AktifYolculukDurumu(
    var aracId: String,
    var baslangicZamani: Long,
    var sonEnlem: Double,
    var sonBoylam: Double,
    var toplamMesafeKm: Double
)

object Depo {
    private const val DOSYA = "park_bul_depo"
    private const val ANAHTAR_ARACLAR = "araclar"
    private const val ANAHTAR_AKTIF_ARAC = "aktif_arac_id"
    private const val ANAHTAR_PARK_KAYITLARI = "park_kayitlari"
    private const val ANAHTAR_YOLCULUKLAR = "yolculuklar"
    private const val ANAHTAR_AKTIF_YOLCULUK = "aktif_yolculuk"
    private const val ANAHTAR_OTOMATIK_ALGILAMA = "otomatik_algilama"
    private const val ANAHTAR_BT_ADRES = "bt_cihaz_adresi"
    private const val ANAHTAR_BT_ISIM = "bt_cihaz_ismi"
    private const val ANAHTAR_FAVORILER = "favori_yerler"
    private const val ANAHTAR_ISTASYON_MESAFESI = "istasyon_mesafesi_metre"
    private const val ANAHTAR_DURMA_BEKLEME = "durma_bekleme_dakika"
    private const val ANAHTAR_TITRESIM = "titresim_acik"
    private const val ANAHTAR_SESLI_UYARI = "sesli_uyari_acik"
    private const val ANAHTAR_BILDIRIM_SESI = "bildirim_sesi_acik"
    private const val ANAHTAR_HAREKET_EDIYOR = "hareket_ediyor"
    private const val ANAHTAR_HAREKET_ZAMAN = "hareket_zaman"
    private const val ANAHTAR_ACIL_DURUM_TELEFONU = "acil_durum_telefonu"
    private const val ANAHTAR_YOLCULUK_BASLANGIC_ZAMANI = "yolculuk_baslangic_zamani"
    private const val ANAHTAR_SIK_PARK_SAYACLARI = "sik_park_sayaclari"
    private const val ANAHTAR_ONERILEN_FAVORI_KONUMLAR = "onerilen_favori_konumlar"

    private fun tercihler(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)

    // ---------- Araçlar ----------
    fun araclariGetir(ctx: Context): MutableList<Arac> {
        val metin = tercihler(ctx).getString(ANAHTAR_ARACLAR, null) ?: return mutableListOf()
        val sonuc = mutableListOf<Arac>()
        try {
            val dizi = JSONArray(metin)
            for (i in 0 until dizi.length()) {
                val o = dizi.getJSONObject(i)
                sonuc.add(
                    Arac(
                        o.getString("id"), o.getString("model"),
                        YakitTipi.valueOf(o.getString("tip")), o.getDouble("tuketim"),
                        if (o.has("kategori")) AracKategorisi.valueOf(o.getString("kategori")) else AracKategorisi.OTOMOBIL
                    )
                )
            }
        } catch (_: Exception) {
        }
        return sonuc
    }

    private fun araclariKaydet(ctx: Context, araclar: List<Arac>) {
        val dizi = JSONArray()
        for (a in araclar) {
            val o = JSONObject()
            o.put("id", a.id); o.put("model", a.model)
            o.put("tip", a.tip.name); o.put("tuketim", a.tuketim)
            o.put("kategori", a.kategori.name)
            dizi.put(o)
        }
        tercihler(ctx).edit().putString(ANAHTAR_ARACLAR, dizi.toString()).apply()
    }

    fun aracEkle(
        ctx: Context,
        model: String,
        tip: YakitTipi,
        tuketim: Double,
        kategori: AracKategorisi = AracKategorisi.OTOMOBIL
    ): Arac {
        val araclar = araclariGetir(ctx)
        val yeni = Arac(UUID.randomUUID().toString(), model, tip, tuketim, kategori)
        araclar.add(yeni)
        araclariKaydet(ctx, araclar)
        if (araclar.size == 1) aktifAracIdAyarla(ctx, yeni.id)
        return yeni
    }

    fun aracGuncelle(ctx: Context, arac: Arac) {
        val araclar = araclariGetir(ctx)
        val idx = araclar.indexOfFirst { it.id == arac.id }
        if (idx >= 0) {
            araclar[idx] = arac
            araclariKaydet(ctx, araclar)
        }
    }

    fun aracSil(ctx: Context, aracId: String) {
        val araclar = araclariGetir(ctx).filter { it.id != aracId }
        araclariKaydet(ctx, araclar)
        if (aktifAracId(ctx) == aracId) {
            aktifAracIdAyarla(ctx, araclar.firstOrNull()?.id)
        }
    }

    fun aktifAracId(ctx: Context): String? = tercihler(ctx).getString(ANAHTAR_AKTIF_ARAC, null)

    fun aktifAracIdAyarla(ctx: Context, aracId: String?) {
        tercihler(ctx).edit().putString(ANAHTAR_AKTIF_ARAC, aracId).apply()
    }

    fun aktifArac(ctx: Context): Arac? {
        val id = aktifAracId(ctx) ?: return null
        return araclariGetir(ctx).find { it.id == id }
    }

    // ---------- Park Kayıtları ----------
    fun parkKayitlariGetir(ctx: Context): MutableList<ParkKaydi> {
        val metin = tercihler(ctx).getString(ANAHTAR_PARK_KAYITLARI, null) ?: return mutableListOf()
        val sonuc = mutableListOf<ParkKaydi>()
        try {
            val dizi = JSONArray(metin)
            for (i in 0 until dizi.length()) {
                val o = dizi.getJSONObject(i)
                sonuc.add(
                    ParkKaydi(
                        o.getString("id"), o.getString("aracId"),
                        o.getDouble("enlem"), o.getDouble("boylam"), o.getLong("zaman"),
                        o.optString("not", ""), o.optString("fotografYolu", null).takeIf { o.has("fotografYolu") },
                        o.optBoolean("ucretliMi", false),
                        if (o.has("hatirlaticiZamani") && !o.isNull("hatirlaticiZamani")) o.getLong("hatirlaticiZamani") else null
                    )
                )
            }
        } catch (_: Exception) {
        }
        return sonuc
    }

    private fun parkKayitlariniKaydet(ctx: Context, kayitlar: List<ParkKaydi>) {
        val dizi = JSONArray()
        for (p in kayitlar) {
            val o = JSONObject()
            o.put("id", p.id); o.put("aracId", p.aracId)
            o.put("enlem", p.enlem); o.put("boylam", p.boylam); o.put("zaman", p.zaman)
            o.put("not", p.not); o.put("fotografYolu", p.fotografYolu)
            o.put("ucretliMi", p.ucretliMi); o.put("hatirlaticiZamani", p.hatirlaticiZamani)
            dizi.put(o)
        }
        tercihler(ctx).edit().putString(ANAHTAR_PARK_KAYITLARI, dizi.toString()).apply()
    }

    fun parkKaydiEkle(ctx: Context, enlem: Double, boylam: Double): ParkKaydi {
        val kayitlar = parkKayitlariGetir(ctx)
        val yeni = ParkKaydi(
            UUID.randomUUID().toString(),
            aktifAracId(ctx) ?: "",
            enlem, boylam, System.currentTimeMillis()
        )
        kayitlar.add(0, yeni)
        parkKayitlariniKaydet(ctx, kayitlar.take(300))
        return yeni
    }

    fun parkKaydiGuncelle(ctx: Context, kayit: ParkKaydi) {
        val kayitlar = parkKayitlariGetir(ctx)
        val idx = kayitlar.indexOfFirst { it.id == kayit.id }
        if (idx >= 0) {
            kayitlar[idx] = kayit
            parkKayitlariniKaydet(ctx, kayitlar)
        }
    }

    fun sonParkKaydi(ctx: Context): ParkKaydi? = parkKayitlariGetir(ctx).firstOrNull()

    // ---------- Yolculuklar ----------
    fun yolculuklariGetir(ctx: Context): MutableList<Yolculuk> {
        val metin = tercihler(ctx).getString(ANAHTAR_YOLCULUKLAR, null) ?: return mutableListOf()
        val sonuc = mutableListOf<Yolculuk>()
        try {
            val dizi = JSONArray(metin)
            for (i in 0 until dizi.length()) {
                val o = dizi.getJSONObject(i)
                sonuc.add(
                    Yolculuk(
                        o.getString("id"), o.getString("aracId"),
                        o.getLong("baslangicZamani"), o.getLong("bitisZamani"),
                        o.getDouble("mesafeKm"), o.getDouble("ortalamaHizKmh"), o.getDouble("tahminiTuketim")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return sonuc
    }

    fun yolculukEkle(ctx: Context, yolculuk: Yolculuk) {
        val liste = yolculuklariGetir(ctx)
        liste.add(0, yolculuk)
        val dizi = JSONArray()
        for (y in liste.take(300)) {
            val o = JSONObject()
            o.put("id", y.id); o.put("aracId", y.aracId)
            o.put("baslangicZamani", y.baslangicZamani); o.put("bitisZamani", y.bitisZamani)
            o.put("mesafeKm", y.mesafeKm); o.put("ortalamaHizKmh", y.ortalamaHizKmh)
            o.put("tahminiTuketim", y.tahminiTuketim)
            dizi.put(o)
        }
        tercihler(ctx).edit().putString(ANAHTAR_YOLCULUKLAR, dizi.toString()).apply()
    }

    fun sonYolculuk(ctx: Context): Yolculuk? = yolculuklariGetir(ctx).firstOrNull()

    // ---------- Aktif yolculuk durumu (anlık takip) ----------
    fun aktifYolculukDurumunuGetir(ctx: Context): AktifYolculukDurumu? {
        val metin = tercihler(ctx).getString(ANAHTAR_AKTIF_YOLCULUK, null) ?: return null
        return try {
            val o = JSONObject(metin)
            AktifYolculukDurumu(
                o.getString("aracId"), o.getLong("baslangicZamani"),
                o.getDouble("sonEnlem"), o.getDouble("sonBoylam"), o.getDouble("toplamMesafeKm")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun aktifYolculukDurumunuKaydet(ctx: Context, durum: AktifYolculukDurumu?) {
        if (durum == null) {
            tercihler(ctx).edit().remove(ANAHTAR_AKTIF_YOLCULUK).apply()
            return
        }
        val o = JSONObject()
        o.put("aracId", durum.aracId); o.put("baslangicZamani", durum.baslangicZamani)
        o.put("sonEnlem", durum.sonEnlem); o.put("sonBoylam", durum.sonBoylam)
        o.put("toplamMesafeKm", durum.toplamMesafeKm)
        tercihler(ctx).edit().putString(ANAHTAR_AKTIF_YOLCULUK, o.toString()).apply()
    }

    // ---------- Ayarlar ----------
    fun otomatikAlgilamaAcikMi(ctx: Context): Boolean =
        tercihler(ctx).getBoolean(ANAHTAR_OTOMATIK_ALGILAMA, false)

    fun otomatikAlgilamaAyarla(ctx: Context, acik: Boolean) {
        tercihler(ctx).edit().putBoolean(ANAHTAR_OTOMATIK_ALGILAMA, acik).apply()
    }

    fun secilenBluetoothCihazi(ctx: Context): Pair<String, String>? {
        val adres = tercihler(ctx).getString(ANAHTAR_BT_ADRES, null) ?: return null
        val isim = tercihler(ctx).getString(ANAHTAR_BT_ISIM, "") ?: ""
        return adres to isim
    }

    fun bluetoothCihaziniAyarla(ctx: Context, adres: String?, isim: String?) {
        tercihler(ctx).edit().putString(ANAHTAR_BT_ADRES, adres).putString(ANAHTAR_BT_ISIM, isim).apply()
    }

    // ---------- Favori Yerler ----------
    fun favoriYerleriGetir(ctx: Context): MutableList<FavoriYer> {
        val metin = tercihler(ctx).getString(ANAHTAR_FAVORILER, null) ?: return mutableListOf()
        val sonuc = mutableListOf<FavoriYer>()
        try {
            val dizi = JSONArray(metin)
            for (i in 0 until dizi.length()) {
                val o = dizi.getJSONObject(i)
                sonuc.add(
                    FavoriYer(
                        o.getString("id"), o.getString("isim"),
                        o.getDouble("enlem"), o.getDouble("boylam")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return sonuc
    }

    private fun favoriYerleriKaydet(ctx: Context, yerler: List<FavoriYer>) {
        val dizi = JSONArray()
        for (f in yerler) {
            val o = JSONObject()
            o.put("id", f.id); o.put("isim", f.isim)
            o.put("enlem", f.enlem); o.put("boylam", f.boylam)
            dizi.put(o)
        }
        tercihler(ctx).edit().putString(ANAHTAR_FAVORILER, dizi.toString()).apply()
    }

    fun favoriYerEkle(ctx: Context, isim: String, enlem: Double, boylam: Double): FavoriYer {
        val yerler = favoriYerleriGetir(ctx)
        val yeni = FavoriYer(UUID.randomUUID().toString(), isim, enlem, boylam)
        yerler.add(0, yeni)
        favoriYerleriKaydet(ctx, yerler)
        return yeni
    }

    fun favoriYerSil(ctx: Context, id: String) {
        val yerler = favoriYerleriGetir(ctx).filter { it.id != id }
        favoriYerleriKaydet(ctx, yerler)
    }

    // ---------- Ayarlar (bildirim, titreşim, ses, mesafe, bekleme süresi) ----------
    fun istasyonMesafesiMetre(ctx: Context): Int =
        tercihler(ctx).getInt(ANAHTAR_ISTASYON_MESAFESI, 3000)

    fun istasyonMesafesiAyarla(ctx: Context, metre: Int) {
        tercihler(ctx).edit().putInt(ANAHTAR_ISTASYON_MESAFESI, metre).apply()
    }

    fun durmaBeklemeSuresiDakika(ctx: Context): Int =
        tercihler(ctx).getInt(ANAHTAR_DURMA_BEKLEME, 2)

    fun durmaBeklemeSuresiAyarla(ctx: Context, dakika: Int) {
        tercihler(ctx).edit().putInt(ANAHTAR_DURMA_BEKLEME, dakika).apply()
    }

    fun titresimAcikMi(ctx: Context): Boolean =
        tercihler(ctx).getBoolean(ANAHTAR_TITRESIM, true)

    fun titresimAyarla(ctx: Context, acik: Boolean) {
        tercihler(ctx).edit().putBoolean(ANAHTAR_TITRESIM, acik).apply()
    }

    fun sesliUyariAcikMi(ctx: Context): Boolean =
        tercihler(ctx).getBoolean(ANAHTAR_SESLI_UYARI, true)

    fun sesliUyariAyarla(ctx: Context, acik: Boolean) {
        tercihler(ctx).edit().putBoolean(ANAHTAR_SESLI_UYARI, acik).apply()
    }

    fun bildirimSesiAcikMi(ctx: Context): Boolean =
        tercihler(ctx).getBoolean(ANAHTAR_BILDIRIM_SESI, true)

    fun bildirimSesiAyarla(ctx: Context, acik: Boolean) {
        tercihler(ctx).edit().putBoolean(ANAHTAR_BILDIRIM_SESI, acik).apply()
    }

    // ---------- Hareket durumu (anlık - animasyonlu ikon için teşhis amaçlı) ----------
    fun hareketDurumunuAyarla(ctx: Context, hareketEdiyor: Boolean) {
        tercihler(ctx).edit()
            .putBoolean(ANAHTAR_HAREKET_EDIYOR, hareketEdiyor)
            .putLong(ANAHTAR_HAREKET_ZAMAN, System.currentTimeMillis())
            .apply()
    }

    fun hareketEdiyorMu(ctx: Context): Boolean {
        val zaman = tercihler(ctx).getLong(ANAHTAR_HAREKET_ZAMAN, 0L)
        // Konum güncellemeleri 15 saniyede bir geldiği için, bayatlık eşiği bundan
        // kısa olursa ikon her güncelleme arasında "hareketsiz" görünüp geri gelir
        // ve neredeyse hiç animasyonlu görünmez. Bu yüzden eşik GPS aralığından
        // daha uzun tutuluyor (25 sn).
        if (System.currentTimeMillis() - zaman > 25_000L) return false
        return tercihler(ctx).getBoolean(ANAHTAR_HAREKET_EDIYOR, false)
    }

    // ---------- Acil durum (SOS) kişisi ----------
    fun acilDurumTelefonu(ctx: Context): String =
        tercihler(ctx).getString(ANAHTAR_ACIL_DURUM_TELEFONU, "") ?: ""

    fun acilDurumTelefonuAyarla(ctx: Context, numara: String) {
        tercihler(ctx).edit().putString(ANAHTAR_ACIL_DURUM_TELEFONU, numara).apply()
    }

    // ---------- Yolculuk başlangıç zamanı (mola hatırlatıcısı için) ----------
    fun yolculukBaslangicZamaniKaydet(ctx: Context, zaman: Long) {
        tercihler(ctx).edit().putLong(ANAHTAR_YOLCULUK_BASLANGIC_ZAMANI, zaman).apply()
    }

    fun yolculukBaslangicZamani(ctx: Context): Long =
        tercihler(ctx).getLong(ANAHTAR_YOLCULUK_BASLANGIC_ZAMANI, 0L)

    fun yolculukBaslangicZamaniTemizle(ctx: Context) {
        tercihler(ctx).edit().remove(ANAHTAR_YOLCULUK_BASLANGIC_ZAMANI).apply()
    }

    // ---------- Sık kullanılan park yerleri (favori önerisi için) ----------
    // Konumu ~100m hassasiyetle yuvarlayıp ziyaret sayısını tutuyoruz.
    private fun konumAnahtari(enlem: Double, boylam: Double): String {
        val eY = Math.round(enlem * 1000.0) / 1000.0
        val bY = Math.round(boylam * 1000.0) / 1000.0
        return "${eY}_${bY}"
    }

    /** Bu konumu ziyaret sayacına ekler ve güncel sayıyı döndürür. */
    fun parkKonumuZiyaretEkle(ctx: Context, enlem: Double, boylam: Double): Int {
        val anahtar = konumAnahtari(enlem, boylam)
        val json = JSONObject(tercihler(ctx).getString(ANAHTAR_SIK_PARK_SAYACLARI, "{}") ?: "{}")
        val yeniSayi = json.optInt(anahtar, 0) + 1
        json.put(anahtar, yeniSayi)
        tercihler(ctx).edit().putString(ANAHTAR_SIK_PARK_SAYACLARI, json.toString()).apply()
        return yeniSayi
    }

    /** Bu konum için daha önce favori önerisi gösterilmiş mi? */
    fun favoriOnerisiGosterildiMi(ctx: Context, enlem: Double, boylam: Double): Boolean {
        val anahtar = konumAnahtari(enlem, boylam)
        val liste = JSONArray(tercihler(ctx).getString(ANAHTAR_ONERILEN_FAVORI_KONUMLAR, "[]") ?: "[]")
        for (i in 0 until liste.length()) {
            if (liste.optString(i) == anahtar) return true
        }
        return false
    }

    fun favoriOnerisiGosterildiOlarakIsaretle(ctx: Context, enlem: Double, boylam: Double) {
        val anahtar = konumAnahtari(enlem, boylam)
        val liste = JSONArray(tercihler(ctx).getString(ANAHTAR_ONERILEN_FAVORI_KONUMLAR, "[]") ?: "[]")
        liste.put(anahtar)
        tercihler(ctx).edit().putString(ANAHTAR_ONERILEN_FAVORI_KONUMLAR, liste.toString()).apply()
    }

    // ---------- Tüm verileri temizle ----------
    fun tumVerileriTemizle(ctx: Context) {
        tercihler(ctx).edit().clear().apply()
    }
}
