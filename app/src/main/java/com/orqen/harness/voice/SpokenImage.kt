package com.orqen.harness.voice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

/** One bounded visual sample, re-encoded without file metadata. */
internal fun voiceJpeg(file: File): String? = runCatching {
    if (!file.isFile || file.length() !in 1L..12_000_000L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth !in 1..20_000 || bounds.outHeight !in 1..20_000) return null
    val sample = generateSequence(1) { it * 2 }.first { maxOf(bounds.outWidth, bounds.outHeight) / it <= 1536 }
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    try {
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 83, out) || out.size() > 1_500_000) return null
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } finally { bitmap.recycle() }
}.getOrNull()
