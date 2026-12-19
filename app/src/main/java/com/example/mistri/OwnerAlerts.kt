package com.example.mistri

enum class Sms { PROBLEM, BATTERY, TEST }

/** Decides when the owner gets an SMS. Times are in milliseconds from any steady clock. */
class OwnerAlerts(
    private val holdMs: Long = 10_000,
    private val gapMs: Long = 30 * 60_000,
    private val retryMs: Long = 60_000,
) {
    private var since: Long? = null
    private var sent = false
    private var nextAllowed = Long.MIN_VALUE
    private var batterySent = false

    /** True when a problem has lasted long enough to tell the owner. Picking up the phone should not. */
    fun problem(alerting: Boolean, now: Long): Boolean {
        if (!alerting) {
            since = null
            sent = false
            return false
        }
        val start = since ?: now.also { since = it }
        if (sent || now - start < holdMs || now < nextAllowed) return false
        sent = true
        nextAllowed = now + gapMs
        return true
    }

    fun problemFailed(now: Long) {
        sent = false
        nextAllowed = now + retryMs
    }

    /** True once each time the battery runs low. */
    fun battery(percent: Int, charging: Boolean): Boolean {
        if (charging || percent >= 30) batterySent = false
        if (charging || percent > 20 || batterySent) return false
        batterySent = true
        return true
    }

    fun batteryFailed() {
        batterySent = false
    }
}

/** The number without spaces and dashes, or null if it can't be a phone number. */
fun cleanNumber(raw: String): String? =
    raw.filterNot { it.isWhitespace() || it in "-()" }.takeIf { Regex("\\+?[0-9]{10,15}").matches(it) }

// Pre-written like the spoken alerts: a warning should never be generated on the fly.
fun smsText(lang: Lang, kind: Sms, battery: Int): String = when (lang) {
    Lang.ENGLISH -> when (kind) {
        Sms.PROBLEM -> "Mistri alert: your machine is not running like it usually does. Please check it."
        Sms.BATTERY -> "Mistri: the phone on your machine has only $battery% battery. Charge it, or I will stop watching."
        Sms.TEST -> "Mistri test: alerts about your machine will come to this number."
    }
    Lang.HINDI -> when (kind) {
        Sms.PROBLEM -> "Mistri अलर्ट: आपकी मशीन रोज़ जैसी नहीं चल रही। कृपया जाँच करें।"
        Sms.BATTERY -> "Mistri: मशीन पर लगे फ़ोन की बैटरी सिर्फ़ $battery% है। चार्ज करें, नहीं तो निगरानी बंद हो जाएगी।"
        Sms.TEST -> "Mistri टेस्ट: आपकी मशीन के अलर्ट इसी नंबर पर आएँगे।"
    }
    Lang.TAMIL -> when (kind) {
        Sms.PROBLEM -> "Mistri எச்சரிக்கை: உங்க மெஷின் வழக்கம் போல ஓடல. தயவுசெய்து பாருங்க."
        Sms.BATTERY -> "Mistri: மெஷின்ல இருக்கிற போன்ல $battery% சார்ஜ் தான் இருக்கு. சார்ஜ் போடுங்க, இல்லன்னா கவனிக்க முடியாது."
        Sms.TEST -> "Mistri டெஸ்ட்: உங்க மெஷின் பத்தின எச்சரிக்கை இந்த நம்பருக்கு வரும்."
    }
}
