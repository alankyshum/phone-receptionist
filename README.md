# Phone Receptionist (English / Cantonese fork)

This is a fork of [ZhizhenS/phone-receptionist](https://github.com/ZhizhenS/phone-receptionist) v2.0.3, an Android app
that lets an AI model answer calls from unknown numbers on your own phone, using your own API key.
MIT licensed; see [LICENSE](./LICENSE) and [LICENSE-OpenLine.txt](./LICENSE-OpenLine.txt). All credit for the app's
call handling and audio design goes to the upstream authors.

## What is different

- The whole interface and every model prompt are in English. The app is named **Phone Receptionist** and installs
  as `local.jiexian.phone.en`, next to the upstream app rather than over it.
- The call language is decided from the caller's number. Hong Kong numbers (`+852`, `852`, `00852`, `011852`, or
  eight digits on a Hong Kong SIM) get spoken Cantonese in Traditional Chinese. All other and hidden numbers get
  English, whatever the caller speaks. No Mandarin.
- Separate English and Cantonese greetings, with an optional `{name}`. The assistant says it is an AI if asked and
  never claims to be you.
- "Is this *your name*?" is treated as a normal opening, not a sales or debt-collection signal.
- Default rules suit the US and Hong Kong. The call limit is a setting (3, 5 or 10 minutes; default 10).
- The private in-app updater is removed. Updates are installed by hand from this fork's releases.

## Status

- OpenAI and Google Gemini are the engines to use.
- **Unverified:** ByteDance Doubao, Xiaomi MiMo and Alibaba Model Studio are kept, but have not been tried in
  English or Cantonese. Doubao's built-in voices are Mandarin voices.
- **Unverified:** real cellular call audio on any phone. It depends on the phone's audio hardware and firmware, so
  run the self-test and playback test below before relying on it. Upstream's compatibility notes are in
  [README_EN.md](./README_EN.md).

## Setup

Needs Android 14 or later.

1. Install the APK from [Releases](https://github.com/alankyshum/phone-receptionist/releases).
2. Install [Shizuku](https://shizuku.rikka.app/) and start it (wireless debugging or root).
3. Open **Phone Receptionist** and tap, in the **Status** card, each button that is shown:
   **Allow phone audio**, **Allow contacts access**, **Allow caller SIM region detection**,
   **Turn on call overlay**.
4. Tap **⚡ Set up battery allowlist and overlay**.
5. Tap **Settings and voices** (or **Enter engine key**). Under **Live voice engine** choose **OpenAI** or **Gemini Live**,
   paste the **API Key**, then tap **Save and test connection**. **▶ Preview this voice** plays a sample.
6. Under **Answering and greeting** set your name (optional), the greetings, ring time and maximum call length,
   then tap **Save all settings**.
7. Back on the main screen tap **Line self-test**. It should report that `TYPE_TELEPHONY` is ready.
8. Tap **Test playback**, then call the phone from a number that is not in your contacts within two minutes. After
   the tone, say a sentence and pause; you should hear it played back.
9. Turn on **Auto-answer unknown callers**.

## Build

JDK 17 and Android SDK 36:

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Signing reads `JIEXIAN_STORE_FILE`, `JIEXIAN_STORE_PASSWORD` and optionally `JIEXIAN_KEY_ALIAS` (PKCS12).
If `gradlew` is not executable, use `sh gradlew`.
