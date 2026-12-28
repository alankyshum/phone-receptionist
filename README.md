# Phone Receptionist (English / Cantonese fork)

This is a fork of [ZhizhenS/phone-receptionist](https://github.com/ZhizhenS/phone-receptionist) v2.0.3, an Android app
that lets an AI model answer calls from unknown numbers on your own phone, using your own API key.
MIT licensed; see [LICENSE](./LICENSE) and [LICENSE-OpenLine.txt](./LICENSE-OpenLine.txt). All credit for the app's
call handling and audio design goes to the upstream authors.

## What is different

- The whole interface and every model prompt are in English. The app is named **Phone Receptionist** and installs
  as `local.jiexian.phone.en`, next to the upstream app rather than over it.
- The call language is decided in code from the caller's country code, never by the model. **Default language**
  (English) applies unless a code under **Language by country code** matches; the list starts with `+852` →
  Cantonese, the longest matching code wins, and hidden numbers get the default. Numbers written without a country
  code follow the receiving SIM (eight digits on a Hong Kong SIM count as `+852`). English calls stay English;
  Cantonese calls are spoken Cantonese in Traditional Chinese, with English if the caller speaks it. No Mandarin.
- Separate English and Cantonese greetings, with an optional `{name}`. The assistant says it is an AI if asked and
  never claims to be you.
- The after-call summary uses the engine you already chose, with its key and custom endpoint.
- **System**, **Light** and **Dark** themes, including the call overlay.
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
6. Under **Call language** set the default language and any country codes. Under **Answering and greeting** set your
   name (optional), the greetings, ring time and maximum call length, then tap **Save all settings**.
   - **Smart summary after calls** (optional): **Summary model ID** left blank uses `gpt-6-luna` (OpenAI),
     `gemini-3.5-flash-lite` (Gemini), `qwen-flash` (Model Studio) or `mimo-v2.6-flash` (MiMo), remembered per
     engine. Doubao's voice key cannot call a text model. **Save and test summary** checks it.
   - **Appearance → Theme**: **System**, **Light** or **Dark**, applied at once.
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
