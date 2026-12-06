package com.benim.parkbul

import android.content.Context
import androidx.core.content.FileProvider
import java.io.File

object FotoYardimcisi {
    fun yeniFotografDosyasiOlustur(context: Context): File {
        val klasor = File(context.getExternalFilesDir(null), "fotograflar")
        if (!klasor.exists()) klasor.mkdirs()
        return File(klasor, "park_${System.currentTimeMillis()}.jpg")
    }

    fun dosyaUriGetir(context: Context, dosya: File) =
        FileProvider.getUriForFile(context, "com.benim.parkbul.fileprovider", dosya)
}
