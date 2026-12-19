<img src="logo/mistri-logo.svg" width="96" alt="Mistri logo">

# Mistri: the pocket machine doctor

Your phone feels your motor vibrate and tells you when it stops running like it usually does.

Built for the iQOO Builders Cup, India Edition 2026 (Smart Living track).

## What works today

- Reads the phone's accelerometer (409 Hz measured on an iQOO Neo 10R)
- Shows a live vibration spectrum, 0-100 Hz
- Learns a machine's healthy vibration in 30 seconds, with no fault dataset
- Flags a sustained change from that baseline with a red screen and a beep
- The whole app works in English, Hindi and Tamil, with spoken alerts using the phone's text-to-speech voices
- Detection runs fully on the phone
- **Show Mistri the problem:** take or choose a photo, describe the problem in your own words, or both, and Gemini 3.8 Flash reads it together with the vibration measurements and explains the likely cause out loud (needs internet; the photo is sent through our server to the model)
- **Send to mechanic:** share the photo and the explanation, for example on WhatsApp
- **Find a mechanic near me:** opens a map search for repair shops; the owner chooses who to contact
- **Alert the owner by SMS (optional):** one SMS when a problem lasts 10 seconds, at most one every 30 minutes, and one when the phone's battery is low. Needs a SIM with signal. The number stays on the phone
- Asks before closing with Back, and stays open if nobody answers for 30 seconds

Mistri watches only while it is open on the screen, and it forgets the machine when it is closed.

So far it has been tested on a table and in a first trial on a top-load washing machine. More structured testing is in progress.

## Try it

[Download Mistri.apk](https://github.com/MozhiMukundhan/Mistri-the-pocket-machine-doctor/raw/main/prototype/Mistri.apk) on an Android 10+ phone, open it and allow installing from your browser if asked.

1. Put the phone on a machine (or a table) and tap **Check my machine**.
2. Keep it undisturbed for 30 seconds.
3. Make it shake differently (drum on the table). After a few seconds it turns red and speaks a warning.

4. Tap **Show Mistri the problem** and add a photo, a description, or both, to hear the AI explanation. No setup or key needed (there is a shared daily limit).

## How it works

1. Each window of 512 samples is Hann-windowed and transformed with an FFT, per axis.
2. The window is reduced to log band energies from 3 to 100 Hz plus overall strength.
3. Learning stores the mean and spread of those features.
4. A window is abnormal when any feature is more than 4 spreads from the mean. Three abnormal windows in a row raise an alert, and three normal ones clear it.

The AI explanation goes through a small Cloudflare Worker in `server/`, which holds the API key so that no key ships in the app or this repository.

The detection logic is in `app/src/main/java/com/example/mistri/Detector.kt`, with unit tests in `app/src/test`.

## Run it

Open the project in Android Studio, connect an Android 10+ phone with USB debugging on, and press Run.

```
./gradlew testDebugUnitTest assembleDebug
```

## Planned

- Microphone-based detection
- Motor nameplate scanning
