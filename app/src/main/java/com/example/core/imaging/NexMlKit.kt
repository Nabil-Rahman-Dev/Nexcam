package com.example.core.imaging

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * On-device ML Kit wrappers (bundled models, no network, no cloud). Face detection reports boxes, landmarks,
 * smile and eye-open probabilities; it cannot tell who a person is. Segmentation separates people from background.
 */
object NexMlKit {

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    suspend fun detectFaces(bitmap: Bitmap): List<FaceInfo> {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
        val detector = FaceDetection.getClient(options)
        try {
            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            fun lm(face: com.google.mlkit.vision.face.Face, type: Int): Pair<Float, Float>? =
                face.getLandmark(type)?.position?.let { (it.x / w).coerceIn(0f, 1f) to (it.y / h).coerceIn(0f, 1f) }
            return detector.process(InputImage.fromBitmap(bitmap, 0)).await().map { f ->
                val b = f.boundingBox
                FaceInfo(
                    left = (b.left / w).coerceIn(0f, 1f), top = (b.top / h).coerceIn(0f, 1f),
                    right = (b.right / w).coerceIn(0f, 1f), bottom = (b.bottom / h).coerceIn(0f, 1f),
                    smile = f.smilingProbability,
                    leftEyeOpen = f.leftEyeOpenProbability,
                    rightEyeOpen = f.rightEyeOpenProbability,
                    leftEye = lm(f, FaceLandmark.LEFT_EYE),
                    rightEye = lm(f, FaceLandmark.RIGHT_EYE),
                    mouthLeft = lm(f, FaceLandmark.MOUTH_LEFT),
                    mouthRight = lm(f, FaceLandmark.MOUTH_RIGHT),
                    mouthBottom = lm(f, FaceLandmark.MOUTH_BOTTOM)
                )
            }
        } finally {
            detector.close()
        }
    }

    suspend fun segmentPerson(bitmap: Bitmap): PersonMask? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        try {
            val mask = segmenter.process(InputImage.fromBitmap(bitmap, 0)).await()
            val buf = mask.buffer
            buf.rewind()
            val n = mask.width * mask.height
            if (buf.remaining() < n * 4) return null
            val conf = FloatArray(n) { buf.getFloat() }
            return PersonMask(mask.width, mask.height, conf)
        } finally {
            segmenter.close()
        }
    }
}
