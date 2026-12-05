package com.example.serena.data.voice

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/**
 * Mira la cara del video en los instantes pedidos, con el detector de rostro de Google que viene dentro de la app
 * (sin internet, la cara nunca sale del teléfono).
 */
object FaceFrames {
    private const val MAX_SIDE = 480

    /** Devuelve solo los instantes donde encontró una cara. */
    fun extract(path: String, times: List<Float>): List<FaceFrame> {
        val retriever = MediaMetadataRetriever()
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        val detector = FaceDetection.getClient(options)
        val out = mutableListOf<FaceFrame>()
        try {
            retriever.setDataSource(path)
            for (t in times) {
                val raw = retriever.getFrameAtTime((t * 1_000_000L).toLong(), MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                val bmp = shrink(raw)
                val faces = try { Tasks.await(detector.process(InputImage.fromBitmap(bmp, 0))) } catch (e: Exception) { emptyList() }
                val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (bmp !== raw) raw.recycle()
                bmp.recycle()
                if (face != null) features(t, face)?.let { out += it }
            }
        } catch (e: Exception) {
            // Si el video no se puede leer, se devuelve lo que se alcanzó
        } finally {
            retriever.release()
            detector.close()
        }
        return out
    }

    private fun shrink(b: Bitmap): Bitmap {
        val side = maxOf(b.width, b.height)
        if (side <= MAX_SIDE) return b
        val k = MAX_SIDE / side.toFloat()
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
    }

    private fun meanY(face: Face, type: Int): Float? =
        face.getContour(type)?.points?.takeIf { it.isNotEmpty() }?.map { it.y }?.average()?.toFloat()

    private fun features(t: Float, face: Face): FaceFrame? {
        val h = face.boundingBox.height().toFloat()
        if (h <= 0f) return null
        val upperLip = meanY(face, FaceContour.UPPER_LIP_BOTTOM) ?: return null
        val lowerLip = meanY(face, FaceContour.LOWER_LIP_TOP) ?: return null
        val leftEye = meanY(face, FaceContour.LEFT_EYE) ?: return null
        val rightEye = meanY(face, FaceContour.RIGHT_EYE) ?: return null
        val leftBrow = meanY(face, FaceContour.LEFT_EYEBROW_BOTTOM) ?: return null
        val rightBrow = meanY(face, FaceContour.RIGHT_EYEBROW_BOTTOM) ?: return null
        val open = listOfNotNull(face.leftEyeOpenProbability, face.rightEyeOpenProbability)
        if (open.isEmpty()) return null
        return FaceFrame(
            t = t,
            eyesOpen = open.average().toFloat(),
            mouthGap = ((lowerLip - upperLip) / h).coerceAtLeast(0f),
            browGap = (((leftEye - leftBrow) + (rightEye - rightBrow)) / 2f / h).coerceAtLeast(0f),
            yaw = face.headEulerAngleY,
            pitch = face.headEulerAngleX
        )
    }
}
