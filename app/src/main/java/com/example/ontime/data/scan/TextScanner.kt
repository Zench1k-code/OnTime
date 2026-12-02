package com.example.ontime.data.scan

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the words of a picture with ML Kit. Everything runs on the device, no internet is needed. */
object TextScanner {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun readWords(context: Context, uri: Uri): List<OcrWord> {
        // Opening and decoding the picture is slow, so it runs on a background thread
        val image = withContext(Dispatchers.IO) {
            InputImage.fromFilePath(context, uri)
        }
        val text = recognize(image)
        return text.textBlocks
            .flatMap { block -> block.lines }
            .flatMap { line -> line.elements }
            .mapNotNull { element ->
                val box = element.boundingBox ?: return@mapNotNull null
                OcrWord(element.text, box.left, box.top, box.right, box.bottom)
            }
    }

    /** ML Kit gives the result in a callback. This turns the callback into a suspend function. */
    private suspend fun recognize(image: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { text -> continuation.resume(text) }
                .addOnFailureListener { error -> continuation.resumeWithException(error) }
        }
}