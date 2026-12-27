# EchoNotes — Hybrid Open-Model AI

EchoNotes is an Android voice-notes application built with Kotlin, Jetpack Compose, MVVM and Room.

## AI architecture in this revision

- **Qwen3-4B**: remote text intelligence through an OpenAI-compatible vLLM endpoint (summaries, key takeaways, action items, note chat and translation).
- **Addis Scribe**: online speech transcription via a secure application-server proxy using the official `/api/v1/scribe/transcribe` API for Amharic, Afaan Oromoo, Tigrinya, Sidama and Wolaytta. The Addis API key remains server-side.
- **Whisper Tiny**: optional multilingual offline transcription through the `whisper.cpp` Android runtime. The compatible GGML artifact is downloaded and validated on-device; runtime support is limited to arm64-v8a.
- **Shook Tiny Amharic**: listed as unavailable because its Transformers checkpoint has not been verified with a supported Android conversion/runtime.
- **Offline summary fallback**: simple extractive summary/key-point selection. This is deterministic local processing, not a generative LLM.
- **Deepgram / Android speech recognizer**: retained as existing fallback options where configured/supported.

Gemini client classes, API-key UI, BuildConfig key injection and Firebase AI dependency have been removed from the app source/build configuration. Firebase Authentication, Firestore, Storage and Drive integrations remain.

## Setup

See [`ai-backend/README.md`](ai-backend/README.md) for Qwen and the secure Addis proxy setup.

In EchoNotes open **Settings → AI Model Engine → Hybrid AI Settings** and enter:
- Qwen3 backend URL, for example `https://your-qwen-host/`
- Addis Scribe secure proxy URL, for example `https://your-addis-proxy/`

For local Android Emulator development, the debug build permits cleartext HTTP:
- `http://10.0.2.2:8000/` for Qwen
- `http://10.0.2.2:8001/` for the Addis proxy

A physical Android device needs a reachable server address. Release deployments should use HTTPS and an authenticated reverse proxy.

Open **Settings → Voice Models** to select the language, model and mode, configure the Addis proxy, download/delete Whisper Tiny, or test with an audio file. Whisper inference requires a supported arm64-v8a device; Addis transcription requires internet and a configured proxy.

The Android build verifies compilation, and Whisper installation checks the GGML checksum and loads the model with the native runtime. Actual speech inference has not yet been validated with device-recorded audio.

## Build and verification

This workspace does not include the Gradle wrapper script/JAR. `assembleDebug` was verified with Gradle 9.3.1. In Android Studio, allow Gradle sync, then run the app's unit tests and assemble the debug variant.

The Addis proxy requires an official server-side `ADDIS_API_KEY`; Qwen hosting needs suitable compute. API use, hosting and bandwidth may incur costs.

## Data preservation

This change does not intentionally alter Room entities or database schema. Existing notes, recordings, export and Firebase synchronization code are retained.
