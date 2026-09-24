package com.example.serena.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Guarda la foto de perfil dentro de la app (almacenamiento privado), reducida y bien orientada. */
object ProfilePhotoStore {
    private const val MAX_SIDE = 512
    private const val DIR = "profile_photos"

    /** Copia la imagen elegida y devuelve la ruta del archivo guardado, o null si fallo. */
    fun save(context: Context, userId: Long, uri: Uri, previousPath: String?): String? {
        val resolver = context.contentResolver

        // 1. Leer solo las dimensiones para calcular cuanto reducir
        // (con inJustDecodeBounds, decodeStream siempre devuelve null; lo que importa es 'bounds')
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val stream = resolver.openInputStream(uri) ?: return null
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_SIDE && bounds.outHeight / (sample * 2) >= MAX_SIDE) {
            sample *= 2
        }

        // 2. Decodificar reducida
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        // 3. Corregir orientacion (fotos de camara suelen venir giradas)
        val rotation = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotation != 0f) postRotate(rotation)
        }
        val finalBitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

        // 4. Guardar como JPEG (nombre con fecha para que la UI recargue la imagen nueva)
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, "user_${userId}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }

        if (finalBitmap !== decoded) decoded.recycle()
        finalBitmap.recycle()
        delete(previousPath)
        return file.absolutePath
    }

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }
}
