package com.benim.parkbul

import android.animation.ObjectAnimator
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * Butonlara ve kartlara dokunulduğunda kısa bir "büyüme/küçülme" basma
 * efekti uygular. Tıklama (click) davranışını değiştirmez, sadece görsel
 * geri bildirim ekler.
 */
object Animasyonlar {
    private const val SURE_MS = 100L
    private const val KUCULME_OLCEGI = 0.92f
    private const val BELIRGIN_KUCULME_OLCEGI = 0.8f

    fun basmaEfektiUygula(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(KUCULME_OLCEGI)
                        .scaleY(KUCULME_OLCEGI)
                        .setDuration(SURE_MS)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(SURE_MS)
                        .start()
                }
            }
            // false: dokunma olayı normal şekilde tıklama (click) olarak da işlensin
            false
        }
    }

    /**
     * Bir butonu (örn. fener, SOS) parmakla basılı tutup ekranda istediğin yere
     * sürükleyip bırakabilmeyi sağlar. Az hareket varsa (parmağın pek kaymadığı
     * durum) bunu sürükleme değil, normal tıklama (click) sayar. Basarken daha
     * belirgin büyüme/küçülme (zıplama hissi veren overshoot) efekti uygular.
     */
    fun surukleBirakEfektiUygula(view: View) {
        var dX = 0f
        var dY = 0f
        var baslangicRawX = 0f
        var baslangicRawY = 0f
        val tiklamaEsigiPx = 12 * view.resources.displayMetrics.density
        val zipInterpolator = OvershootInterpolator(3f)

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dX = v.x - event.rawX
                    dY = v.y - event.rawY
                    baslangicRawX = event.rawX
                    baslangicRawY = event.rawY
                    v.animate()
                        .scaleX(BELIRGIN_KUCULME_OLCEGI)
                        .scaleY(BELIRGIN_KUCULME_OLCEGI)
                        .setDuration(SURE_MS)
                        .start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val konteyner = v.parent as? View
                    var yeniX = event.rawX + dX
                    var yeniY = event.rawY + dY
                    if (konteyner != null) {
                        yeniX = yeniX.coerceIn(0f, (konteyner.width - v.width).toFloat())
                        yeniY = yeniY.coerceIn(0f, (konteyner.height - v.height).toFloat())
                    }
                    v.x = yeniX
                    v.y = yeniY
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1.15f)
                        .scaleY(1.15f)
                        .setDuration(140L)
                        .setInterpolator(zipInterpolator)
                        .withEndAction {
                            v.animate().scaleX(1f).scaleY(1f).setDuration(90L).start()
                        }
                        .start()
                    val hareketMesafesi = Math.hypot(
                        (event.rawX - baslangicRawX).toDouble(),
                        (event.rawY - baslangicRawY).toDouble()
                    )
                    if (hareketMesafesi < tiklamaEsigiPx) {
                        v.performClick()
                    }
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Bir butona tıklandıktan sonra kısa bir "zıplama" animasyonu oynatır
     * (örn. Park Et butonuna basınca). Tıklama davranışını etkilemez, sadece
     * ekstra görsel bir efekt olarak çağrılır.
     */
    fun zipla(view: View) {
        view.animate()
            .scaleX(1.18f)
            .scaleY(1.18f)
            .setDuration(140L)
            .setInterpolator(OvershootInterpolator(4f))
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
            }
            .start()
    }

    /**
     * Bir görünümü (örn. kategori ikonu) tıklanınca 360 derece döndürür.
     */
    fun donEfektiUygula(view: View) {
        view.animate()
            .rotationBy(360f)
            .setDuration(400L)
            .setInterpolator(OvershootInterpolator(1.5f))
            .start()
    }

    /**
     * Bir görünüme (başlık, ikon vb.) ekran açılışında hafif kayarak/solarak
     * beliren bir giriş animasyonu uygular.
     */
    fun girisAnimasyonuUygula(view: View, gecikmeMs: Long = 0L) {
        view.alpha = 0f
        view.translationY = -40f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(gecikmeMs)
            .setDuration(450L)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    /**
     * Arka plan deseni gibi büyük bir görünümü, kenarları taşırmayacak kadar
     * küçük bir mesafede, yavaşça ileri-geri kaydırarak canlı bir "paralaks"
     * hissi verir. Sonsuz döngüde çalışır.
     */
    fun paralaksBaslat(view: View) {
        val animatorY = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, 18f, 0f)
        animatorY.duration = 9000L
        animatorY.repeatCount = ObjectAnimator.INFINITE
        animatorY.start()

        val animatorX = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0f, -10f, 0f)
        animatorX.duration = 13000L
        animatorX.repeatCount = ObjectAnimator.INFINITE
        animatorX.start()
    }

    /**
     * RecyclerView satırlarına, listeye girdiklerinde hafif solarak/kayarak
     * beliren bir giriş animasyonu uygular. onBindViewHolder içinde,
     * her satır (holder.itemView) ve sıra numarası (position) ile çağrılır.
     */
    fun satirGirisAnimasyonuUygula(itemView: View, position: Int) {
        itemView.alpha = 0f
        itemView.translationY = 40f
        itemView.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay((position * 40).toLong())
            .setDuration(260L)
            .start()
    }

    /**
     * Bir görünümü (örn. Park Et butonunun arkasındaki halka) sürekli
     * büyüyüp solan bir "nabız/parlama" efektiyle sonsuz döngüde çalıştırır.
     */
    fun nabizBaslat(view: View) {
        listOf(
            ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.4f),
            ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 1.4f),
            ObjectAnimator.ofFloat(view, View.ALPHA, 0.75f, 0f)
        ).forEach {
            it.duration = 1300L
            it.repeatCount = ObjectAnimator.INFINITE
            it.start()
        }
    }

    /**
     * Teknolojik/3D his veren hafif bir "eğilme" (tilt) efekti: parmağını
     * bir kart üzerinde gezdirdiğinde, kart parmağın yönüne göre hafifçe
     * döner; parmağını kaldırınca düz haline geri döner. Kartın üstündeki
     * butonlar kendi dokunmalarını normal şekilde almaya devam eder.
     */
    fun egikEfektiUygula(view: View) {
        view.cameraDistance = 16000f * view.resources.displayMetrics.density
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val merkezX = v.width / 2f
                    val merkezY = v.height / 2f
                    if (merkezX > 0f && merkezY > 0f) {
                        val dx = (event.x - merkezX) / merkezX
                        val dy = (event.y - merkezY) / merkezY
                        v.rotationY = (dx * 8f).coerceIn(-8f, 8f)
                        v.rotationX = (-dy * 8f).coerceIn(-8f, 8f)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().rotationX(0f).rotationY(0f).setDuration(220L).start()
                    true
                }
                else -> false
            }
        }
    }
}
