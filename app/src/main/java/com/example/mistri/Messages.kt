package com.example.mistri

import java.util.Locale

enum class Lang(val label: String, val locale: Locale) {
    ENGLISH("English", Locale.forLanguageTag("en-IN")),
    HINDI("हिंदी", Locale.forLanguageTag("hi-IN")),
    TAMIL("தமிழ்", Locale.forLanguageTag("ta-IN")),
}

enum class Event { LEARNING, LEARNED, LEARN_FAILED, SHAKING, DIFFERENT, RECOVERED }

/** What, if anything, Mistri should say when the status changes. */
fun eventFor(before: Status, after: Status, strengthRatio: Float): Event? = when {
    after == Status.ALERT && before != Status.ALERT ->
        if (strengthRatio > 1.3f) Event.SHAKING else Event.DIFFERENT
    before == Status.ALERT && after == Status.NORMAL -> Event.RECOVERED
    else -> null
}

// Fixed, pre-written sentences: a safety message should never be generated on the fly.
fun spoken(lang: Lang, event: Event): String = when (lang) {
    Lang.ENGLISH -> when (event) {
        Event.LEARNING -> "I am learning your machine. Keep it running."
        Event.LEARNED -> "Got it. I will tell you if anything changes."
        Event.LEARN_FAILED -> "I could not learn your machine. Please try again."
        Event.SHAKING -> "Your machine is shaking more than usual. Switch it off and check if it is balanced."
        Event.DIFFERENT -> "Your machine is not running like it usually does. Please get it checked."
        Event.RECOVERED -> "Your machine is running normally again."
    }
    Lang.HINDI -> when (event) {
        Event.LEARNING -> "मैं आपकी मशीन को समझ रहा हूँ। इसे चलने दीजिए।"
        Event.LEARNED -> "समझ गया। कुछ बदला तो मैं बता दूँगा।"
        Event.LEARN_FAILED -> "मैं मशीन को समझ नहीं पाया। एक बार फिर कोशिश कीजिए।"
        Event.SHAKING -> "आपकी मशीन रोज़ से ज़्यादा हिल रही है। इसे बंद करके देखिए कि बैलेंस ठीक है या नहीं।"
        Event.DIFFERENT -> "आपकी मशीन रोज़ जैसी नहीं चल रही। एक बार इसे चेक करवा लीजिए।"
        Event.RECOVERED -> "आपकी मशीन फिर से ठीक चल रही है।"
    }
    Lang.TAMIL -> when (event) {
        Event.LEARNING -> "உங்க மெஷினை கவனிச்சுக்கிட்டு இருக்கேன். அது ஓடட்டும்."
        Event.LEARNED -> "புரிஞ்சுது. ஏதாவது மாறினா நான் சொல்றேன்."
        Event.LEARN_FAILED -> "மெஷினை புரிஞ்சுக்க முடியல. இன்னொரு தடவை முயற்சி பண்ணுங்க."
        Event.SHAKING -> "உங்க மெஷின் வழக்கத்தை விட அதிகமா ஆடுது. அதை ஆஃப் பண்ணி, பேலன்ஸ் சரியா இருக்கான்னு பாருங்க."
        Event.DIFFERENT -> "உங்க மெஷின் வழக்கம் போல ஓடல. ஒரு தடவை செக் பண்ணுங்க."
        Event.RECOVERED -> "உங்க மெஷின் மறுபடியும் நல்லா ஓடுது."
    }
}
