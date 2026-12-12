package com.example.serena.data.voice

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Junta tus grabaciones y tus marcas en un .zip dentro de Descargas, para entrenar el modelo. */
object TrainingExport {
    /** Devuelve el nombre del archivo creado, o null si algo falló. */
    fun export(context: Context): String? = try {
        val name = "serena_entrenamiento_${java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date())}.zip"
        val tmp = File(context.cacheDir, name)
        ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
            // Las palabras grabadas con tu marca (FLUIDO / REPETICION / BLOQUEO)
            File(context.filesDir, "entrenamiento").listFiles()?.filter { it.isFile }?.forEach { add(zip, "entrenamiento/${it.name}", it) }
            // Lo que grabaron los ejercicios con voz (sin marca)
            context.filesDir.listFiles()?.filter { it.isFile && (it.name.startsWith("serena_recording_") || it.name.startsWith("serena_pullout_")) }
                ?.forEach { add(zip, "ejercicios/${it.name}", it) }
            // Las marcas
            val labels = context.getSharedPreferences("serena_etiquetas", Context.MODE_PRIVATE).getString("items", "[]") ?: "[]"
            zip.putNextEntry(ZipEntry("etiquetas.json")); zip.write(labels.toByteArray()); zip.closeEntry()
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            context.contentResolver.openOutputStream(uri)!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs(); tmp.copyTo(File(dir, name), overwrite = true)
        }
        tmp.delete()
        name
    } catch (e: Exception) { null }

    private fun add(zip: ZipOutputStream, path: String, f: File) {
        zip.putNextEntry(ZipEntry(path)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
    }
}
