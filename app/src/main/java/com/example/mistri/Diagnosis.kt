package com.example.mistri

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** What the accelerometer measured when the problem was detected. */
data class Readings(val strengthRatio: Float, val peakHz: Float, val healthyPeakHz: Float, val change: Float)

// Our own small server (see server/). It holds the API key and asks Gemini, so no key ships in the app.
private const val ENDPOINT = "https://mistri-ai.mozhimukundhan2007.workers.dev/diagnose"

fun requestBody(jpegBase64: String?, text: String, lang: Lang, readings: Readings?): String {
    val body = JSONObject().put("lang", lang.name)
    if (jpegBase64 != null) body.put("image", jpegBase64)
    if (text.isNotBlank()) body.put("text", text.trim())
    if (readings != null) {
        body.put(
            "readings",
            JSONObject()
                .put("strengthRatio", readings.strengthRatio.toDouble())
                .put("peakHz", readings.peakHz.toDouble())
                .put("healthyPeakHz", readings.healthyPeakHz.toDouble())
                .put("change", readings.change.toDouble()),
        )
    }
    return body.toString()
}

fun replyText(response: String): String {
    val text = JSONObject(response).optString("text").trim()
    check(text.isNotEmpty()) { "The AI sent back an empty answer. Try again." }
    return text
}

fun friendlyError(code: Int): String = when (code) {
    503 -> "The AI service is not set up yet."
    402 -> "The AI credits have run out."
    429 -> "Mistri has reached today's limit for AI questions. Try again tomorrow."
    else -> "The AI service returned error $code. Try again."
}

/** Decodes the photo at most maxSide pixels wide or tall, turned the right way up. */
fun uprightBitmap(file: File, maxSide: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: error("Could not read the photo. Try taking it again.")
    val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true)
}

/** Shrinks the photo and turns it upright, so the upload is small and the model sees it the right way. */
fun photoAsBase64(file: File): String {
    val upright = uprightBitmap(file, 1024)
    val out = ByteArrayOutputStream()
    upright.compress(Bitmap.CompressFormat.JPEG, 75, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** Blocking network call. Run it off the main thread. */
fun askMistri(photo: File?, text: String, lang: Lang, readings: Readings?): String {
    val body = requestBody(photo?.let(::photoAsBase64), text, lang, readings)
    val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toByteArray()) }
        val code = connection.responseCode
        if (code !in 200..299) error(friendlyError(code))
        return replyText(connection.inputStream.bufferedReader().use { it.readText() })
    } catch (e: IOException) {
        error("Could not reach the AI. Check your internet connection.")
    } finally {
        connection.disconnect()
    }
}
