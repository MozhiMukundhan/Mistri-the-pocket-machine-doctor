# Mistri: the pocket machine doctor

Your phone feels your motor vibrate and tells you when it stops running like it usually does.

Built for the iQOO Builders Cup, India Edition 2026 (Smart Living track).

## What works today

- Reads the phone's accelerometer (409 Hz measured on an iQOO Neo 10R)
- Shows a live vibration spectrum, 0-100 Hz
- Learns a machine's healthy vibration in 30 seconds, with no fault dataset
- Flags a sustained change from that baseline with a red screen and a beep
- Speaks alerts in English, Hindi and Tamil, using the phone's text-to-speech voices
- Detection runs fully on the phone

So far it has been tested by inducing vibration on a table. Tests on real machines are in progress.

## Try it

[Download Mistri.apk](https://github.com/MozhiMukundhan/Mistri-the-pocket-machine-doctor/raw/main/prototype/Mistri.apk) on an Android 10+ phone, open it and allow installing from your browser if asked.

1. Put the phone on a machine (or a table) and tap **Learn my machine**.
2. Keep it undisturbed for 30 seconds.
3. Make it shake differently (drum on the table). After a few seconds it turns red and speaks a warning.

## How it works

1. Each window of 512 samples is Hann-windowed and transformed with an FFT, per axis.
2. The window is reduced to log band energies from 3 to 100 Hz plus overall strength.
3. Learning stores the mean and spread of those features.
4. A window is abnormal when any feature is more than 4 spreads from the mean. Three abnormal windows in a row raise an alert, and three normal ones clear it.

The detection logic is in `app/src/main/java/com/example/mistri/Detector.kt`, with unit tests in `app/src/test`.

## Run it

Open the project in Android Studio, connect an Android 10+ phone with USB debugging on, and press Run.

```
./gradlew testDebugUnitTest assembleDebug
```

## Planned

- Microphone-based detection
- Motor nameplate scanning
