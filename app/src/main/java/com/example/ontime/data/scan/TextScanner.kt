package com.example.ontime.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the words of a picture or a PDF with ML Kit. Everything runs on the device, no internet is needed. */
object TextScanner {

    /** A PDF page is drawn 3 times bigger than its size, so the small text is sharp. */
    private const val PDF_SCALE = 3

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Screenshot or photo. */
    suspend fun readWords(context: Context, uri: Uri): List<OcrWord> {
        // Opening and decoding the picture is slow, so it runs on a background thread
        val image = withContext(Dispatchers.IO) {
            InputImage.fromFilePath(context, uri)
        }
        return toWords(recognize(image))
    }

    /** First page of a PDF file. */
    suspend fun readWordsFromPdf(context: Context, uri: Uri): List<OcrWord> {
        val bitmap = withContext(Dispatchers.IO) {
            renderFirstPage(context, uri)
        }
        val text = recognize(InputImage.fromBitmap(bitmap, 0))
        bitmap.recycle()
        return toWords(text)
    }

    /** PdfRenderer is part of Android: it draws a PDF page into a picture (Bitmap). */
    private fun renderFirstPage(context: Context, uri: Uri): Bitmap {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IOException("Cannot open the file")
        descriptor.use { file ->
            PdfRenderer(file).use { renderer ->
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(
                        page.width * PDF_SCALE,
                        page.height * PDF_SCALE,
                        Bitmap.Config.ARGB_8888
                    )
                    // A PDF page has a transparent background, text is easier to read on white
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bitmap
                }
            }
        }
    }

    /** ML Kit gives the result in a callback. This turns the callback into a suspend function. */
    private suspend fun recognize(image: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { text -> continuation.resume(text) }
                .addOnFailureListener { error -> continuation.resumeWithException(error) }
        }

    private fun toWords(text: Text): List<OcrWord> =
        text.textBlocks
            .flatMap { block -> block.lines }
            .flatMap { line -> line.elements }
            .mapNotNull { element ->
                val box = element.boundingBox ?: return@mapNotNull null
                OcrWord(element.text, box.left, box.top, box.right, box.bottom)
            }
}