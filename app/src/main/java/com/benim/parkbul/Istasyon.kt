package com.benim.parkbul

enum class IstasyonTipi { BENZIN, SARJ, RADAR }

data class Istasyon(
    val id: String,       // "lat_lon" biçiminde benzersiz anahtar
    val marka: String,    // yazı olarak marka adı (örn. "Shell", "Tesla Supercharger")
    val tip: IstasyonTipi,
    val enlem: Double,
    val boylam: Double
)
