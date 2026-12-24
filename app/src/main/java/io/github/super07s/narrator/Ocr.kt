package io.github.super07s.narrator

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Finds the words in a picture of the screen, on the device (ML Kit). */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun read(bmp: Bitmap, done: (List<Word>, List<List<Int>>, String?) -> Unit) {
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { text ->
                val words = ArrayList<Word>()
                val lines = ArrayList<List<Int>>()
                for (block in text.textBlocks) {
                    for (line in block.lines) {
                        val li = lines.size
                        val ids = ArrayList<Int>()
                        for (el in line.elements) {
                            val r = el.boundingBox ?: continue
                            if (el.text.isBlank()) continue
                            ids.add(words.size)
                            words.add(Word(el.text, r.left.toFloat(), r.top.toFloat(), r.width().toFloat(), r.height().toFloat(), li))
                        }
                        if (ids.isNotEmpty()) lines.add(ids)
                    }
                }
                done(words, lines, null)
            }
            .addOnFailureListener { e -> done(emptyList(), emptyList(), e.message ?: "error") }
    }
}
