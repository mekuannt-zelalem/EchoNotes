# EchoNotes

![Platform](https://img.shields.io/badge/platform-Android-green)
![Language](https://img.shields.io/badge/language-Kotlin-purple)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-blue)
![AI](https://img.shields.io/badge/AI-Gemini%20%7C%20Deepgram-orange)
![License](https://img.shields.io/badge/license-MIT-brightgreen)

EchoNotes is an Android voice-recording and meeting-intelligence application built with Kotlin and Jetpack Compose. It combines live subtitles, accurate audio recording, speech transcription, Gemini AI analysis, note organization, action-item tracking, translation, chat grounded in note transcripts, audio playback, cloud synchronization, exports, and biometric note protection.

The app is designed to remain useful without cloud services: recordings and note metadata are stored locally, and limited rule-based AI fallback analysis is available when a Gemini key or network connection is not available.

## Table of Contents

- [Highlights](#highlights)
- [Recording and Live Captions](#recording-and-live-captions)
- [Transcripts and Note Details](#transcripts-and-note-details)
- [AI and Meeting Intelligence](#ai-and-meeting-intelligence)
- [Organization and Productivity](#organization-and-productivity)
- [Audio and Playback](#audio-and-playback)
- [Translation](#translation)
- [Accounts and Cloud Sync](#accounts-and-cloud-sync)
- [Privacy and Security](#privacy-and-security)
- [User Interface](#user-interface)
- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Requirements](#requirements)
- [Installation and Setup](#installation-and-setup)
- [API Configuration](#api-configuration)
- [Firebase Configuration](#firebase-configuration)
- [Build and Run](#build-and-run)
- [Testing](#testing)
- [Project Structure](#project-structure)
- [Permissions](#permissions)
- [Export and Sharing](#export-and-sharing)
- [Known Limitations](#known-limitations)
- [Troubleshooting](#troubleshooting)
- [License](#license)

## Highlights

- Live microphone captions with Gemini, Deepgram, or Android on-device recognition.
- Dedicated display for the latest recognized/translated caption instead of a repeating accumulated transcript.
- Post-recording transcription and AI generation for accurate recordings.
- Audio import for WAV, MP3, M4A/MP4, AAC, FLAC, OGG, AIFF, and WebM files.
- Executive summaries, key takeaways, action items, and grounded chat.
- Searchable notes grouped by category.
- Favorites, trash and restore, permanent deletion, task checklists, and voice reminders.
- Timed subtitle cues and subtitle playback navigation.
- Editable transcript text and speaker labels.
- Audio replay, 10-second seek controls, and audio trimming.
- PDF, Markdown, and plain-text export.
- Local, Firebase, and Google Drive synchronization choices.
- Dark/light appearance, interface scaling, animation-performance settings, and biometric note protection.

## Recording and Live Captions

EchoNotes has two primary recording modes.

### Live Captions

The Live Captions mode records audio while streaming recognized text to the screen.

Supported live recognition providers:

1. **Gemini**
   - Captures live PCM16 audio into chunks.
   - Sends recognized chunks for transcription.
   - Works well as a fallback provider and for supported Amharic paths.

2. **Deepgram**
   - Streams microphone audio through the Deepgram websocket API.
   - Uses Nova models and multilingual or English language parameters according to provider settings.
   - Smart formatting and punctuation transformation can be disabled to preserve a more faithful transcript.

3. **Android on-device SpeechRecognizer**
   - Uses Android speech recognition when no suitable cloud provider is available or selected.
   - Supports language selection and device/speech-service behavior.

### Caption behavior

- Only text recognized from speech is displayed as the live caption.
- Connection messages, service status, and API errors are shown separately and are not treated as recognized words.
- Finalized Deepgram, Gemini, and Android segments are merged with overlap-aware deduplication.
- Repeated words are preserved where they are legitimate and non-overlapping.
- Partial/interim text is replaced as recognition is refined rather than appended repeatedly.
- The caption card shows the latest current sentence/cue so previous sentences do not remain on screen.

### Recording controls

Before starting a recording, users can choose:

- Live Captions or Accurate STT.
- An optional countdown of 3, 5, or 10 seconds.
- A note category such as Meetings, Ideas, Tasks, or Personal.
- Spoken language: Auto, English, Amharic, or Afaan Oromo.
- Caption output: Original, English, Amharic, or Afaan Oromo.
- Pause, resume, discard, and finish actions.

The app detects voice commands in recognized transcripts for supported actions, including category tagging and reminder scheduling.

## Transcripts and Note Details

Every saved recording opens into a note detail screen with:

- Recording title and metadata.
- Category.
- Duration.
- Audio playback controls.
- 10-second replay and skip controls.
- Transcript editing.
- Executive summary.
- Key takeaways.
- Checkable action items.
- Favorite status.
- Note lock/protection status.
- Cloud and audio availability status.
- Regenerate-AI and re-transcription actions.

### Timed subtitles

If timed subtitle cues were generated during live recording or are loaded from storage, the detail screen can:

- Display subtitle text beside the audio timeline.
- Seek to a cue.
- Play audio from a cue.
- Adjust subtitle text size.
- Move subtitles between top and bottom positions.
- Edit caption text and speaker labels.
- Rename speaker labels across cues and transcript text.

### Transcript editing

The note detail and edit screens allow title and transcript content changes. Edited timed captions can update the full transcript and refresh Gemini analysis, including the summary, key takeaways, and action items.

## AI and Meeting Intelligence

EchoNotes uses Gemini for cloud AI features when a key is configured.

Supported operations include:

- Full audio transcription.
- Live chunk transcription.
- Executive-summary generation.
- Key-takeaway extraction.
- Action-item extraction with due-date information.
- Transcript-grounded question answering.
- Text translation.
- Background transcription and AI processing.

The Gemini prompt and fallback logic are designed to keep conclusions based on the supplied transcript. Gemini failures and missing keys are handled separately from local note storage.

### Local fallback

When cloud AI is unavailable, EchoNotes can use local fallback analysis to extract basic summaries and tasks. The app clearly indicates when cloud processing is unavailable or when an analysis is fallback-generated.

## Organization and Productivity

### Dashboard

The dashboard provides:

- Search across note titles and transcript content.
- Category filtering.
- Note cards and audio metadata.
- Delete-to-trash actions.
- Favorite actions.
- Lock/unlock actions.
- Audio import.
- New recording navigation.
- Gemini key, account, theme, and settings controls.
- Cloud-sync status and retry actions.
- Background transcription progress and failure banners.

### Categories

Built-in categories include:

- All
- Meetings
- Ideas
- Tasks
- Personal

Users can assign a category while recording or editing note organization.

### Favorites

The Favorites screen shows notes marked as favorites and provides a separate shortcut for frequently used recordings.

### Action checklist

The Tasks screen combines action items extracted from all notes into one checklist:

- Completion status.
- Due dates.
- Opening the source note.
- Due-date editing.
- Opening the task in the Android Calendar app.
- Completion sorting and progress totals.

### Trash

Deleted notes are moved to Trash instead of being permanently removed immediately.

The Trash screen supports:

- Restore.
- Permanent deletion.
- Empty Trash.
- Cloud deletion tombstones for synchronized accounts.

### Voice reminders

Supported voice commands can create reminder data while recording. The app opens the Android Calendar insert flow when a recording is completed and a reminder action is found.

## Audio and Playback

EchoNotes uses Android audio APIs for recording and playback.

### Supported audio capture

- `MediaRecorder` for regular and accurate recording.
- PCM16 live capture for cloud live-caption streaming.
- Mono/16 kHz live audio for Deepgram and Gemini streaming paths.
- Android audio effects such as:
  - Noise suppression.
  - Automatic gain control.
  - Acoustic echo cancellation.

Device support varies. Some effects are unavailable on older or lower-end Android devices.

### Playback

The note detail screen supports:

- Play/pause.
- Seek by timeline progress.
- Replay 10 seconds.
- Skip forward 10 seconds.
- Play from timed subtitle cues.
- Download/open synchronized cloud audio when available.

### Audio import

The dashboard and recorder support imported audio files. Imports are checked for supported formats and size before transcription. The import UI supports files up to 2 GB.

### Audio trimming

The note detail screen can trim the local recording to a selected start and end range. Trimming updates the stored audio duration and can trigger note/transcript processing updates according to app state.

## Translation

### Live caption output

The recorder can display live captions in:

- Original recognized language.
- English.
- Amharic.
- Afaan Oromo.

Live translation is translated per finalized cue instead of translating every partial/interim result. This reduces Gemini traffic and quota usage.

If HTTP 429 is returned by Gemini, live translation is disabled for the recording session and original captions continue. The status message explains that translation fallback is active.

### Translated note content

Post-recording transcription can generate translated text for a note. Existing translated text can be loaded locally and included in PDF exports where available.

The Translation screen is available in the app navigation structure and includes a source/target language interface. Live note translation behavior is primarily implemented through the recorder and note-detail AI paths.

## Accounts and Cloud Sync

EchoNotes supports optional Firebase account synchronization.

### Authentication

- Email/password sign-in.
- Google Sign-In through Android Credential Manager/Google ID support.
- Password-reset flow.
- Anonymous compatibility behavior where implemented/configured.
- Signed-out guest/local workspace support.

### Firestore synchronization

When signed in:

- Notes are assigned to a Firebase UID.
- Metadata, transcripts, summaries, takeaways, action items, favorites, locks, and deletion state are synchronized.
- A realtime listener reflects compatible changes from other devices.
- WorkManager queues uploads and retries failed work.
- Conflict resolution protects compatible local and remote state.

### Firebase Storage

Firebase Storage stores audio files when configured and available.

If Cloud Storage is unavailable or the project is on a Spark/free setup, EchoNotes can use Google Drive app-data storage as a fallback where authorized.

### Google Drive fallback

- Uses the signed-in user's Google account and app-data folder.
- Supports background audio upload/download paths.
- Accounts for storage backends without billing/upgrade requirements.
- Keeps note text synchronization available even if audio storage is unavailable.

### Offline behavior

- Local notes remain available without an internet connection.
- Sync work is queued and retried through WorkManager.
- Cloud audio may remain unavailable locally until a connection and authorization are restored.
- Local-only audio status is stored instead of repeatedly retrying an unavailable backend.

## Privacy and Security

### Local data

EchoNotes stores:

- Room database entities.
- Audio files.
- Transcript files.
- Subtitle cue JSON/files.
- Translated text.
- Cached exports.
- User preferences.
- Sync tombstones and pending recording state.

### Biometric protection

Individual notes can be marked as locked.

When opening a locked note, EchoNotes uses Android BiometricPrompt with support for device credentials when configured. Locked note titles and previews are hidden from parts of the dashboard until the note is unlocked.

Important: biometric protection is an app access gate. It does not encrypt the Room database, transcript files, or audio files at rest.

### API and Firebase credentials

- Gemini keys are stored according to app configuration/preferences and never intended to be committed to source control.
- Deepgram keys are stored through app settings/preferences.
- `google-services.json` is an app-client Firebase configuration file, not a service-account key.
- Do not commit service-account JSON credentials or private API keys.

## User Interface

EchoNotes uses a dark-first Google Stitch-inspired design with:

- Jetpack Compose Material 3 components.
- Dark and light themes.
- Purple/cyan highlight colors.
- Modern cards and rounded surfaces.
- Scrollable and pinned recorder controls.
- Bottom navigation for Home, Favorites, Record, and Settings.
- Dedicated pages for tasks and trash.
- Interface-scale controls.
- Animation-performance controls.

## Architecture

EchoNotes follows an MVVM and clean-architecture direction:

- **UI layer:** Compose screens and `ViewModel` state using `StateFlow`.
- **Domain layer:** Models and repository interfaces.
- **Data layer:** Room, file storage, Gemini, Deepgram, Firebase, Google Drive, WorkManager, and audio engines.
- **Coroutines:** Lifecycle-aware asynchronous work.
- **Offline-first persistence:** Room and local files first; cloud sync when available.
- **Background processing:** Media and AI processing services/managers run outside the immediate UI flow where needed.

## Tech Stack

| Area | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose / Material 3 |
| Architecture | MVVM, StateFlow, Coroutines |
| Database | Room / SQLite |
| Cloud AI | Google Gemini API / Firebase AI dependencies |
| Live caption providers | Deepgram websocket, Android SpeechRecognizer |
| Networking | Retrofit / Moshi |
| Audio | MediaRecorder, PCM capture, AudioTrack, MediaPlayer APIs, Android AudioFX |
| Authentication | Firebase Authentication, Credential Manager, Google ID |
| Cloud metadata | Firebase Firestore |
| Cloud audio | Firebase Storage and Google Drive app data |
| Background work | Android WorkManager |
| Export | Android `PdfDocument`, text/Markdown files, `FileProvider` |
| Min SDK | 24 |
| Target/compile SDK | 36 |

## Requirements

- Android Studio with JDK 17 or a compatible recent JDK.
- Android SDK Platform 36 for the current build configuration.
- Android SDK 24 or newer on target devices.
- A microphone-capable Android device or emulator.
- Internet access for Gemini, Deepgram, Firebase, Drive, and cloud sync.
- Optional Gemini API key.
- Optional Deepgram API key.
- Optional Firebase project and `google-services.json`.

## Installation and Setup

### 1. Clone the project

```bash
git clone https://github.com/mekuze7/EchoNotes.git
cd EchoNotes
```

### 2. Open in Android Studio

Open the repository root as a Gradle project. Android Studio should load the `app` module and Gradle configuration.

### 3. Add Android SDK configuration

A `local.properties` file may be needed for a local Android SDK path:

```properties
sdk.dir=C:\Users\YOUR_USER\AppData\Local\Android\Sdk
```

### 4. Configure optional keys

Add Gemini, Deepgram, or Firebase configuration as described below.

### 5. Build and install

Build and run the `app` debug configuration on a physical device or emulator with microphone support.

## API Configuration

### Gemini

The app can read a Gemini key from:

1. Root `.env`.
2. `app/.env`.
3. Root `local.properties`.
4. The `GEMINI_API_KEY` environment variable.
5. The in-app API-key settings screen when implemented by the active build.

Example `.env`:

```properties
GEMINI_API_KEY=your-gemini-api-key
```

Example `local.properties`:

```properties
GEMINI_API_KEY=your-gemini-api-key
```

PowerShell environment example:

```powershell
$env:GEMINI_API_KEY="your-gemini-api-key"
```

Do not commit real keys. Use `.gitignore` for `.env` and local secret files.

### Deepgram

Configure the Deepgram API key from the app Settings/API-key dialog.

In Settings, EchoNotes can test:

- Deepgram key validity/connection.
- Gemini key validity/connection.
- Deepgram model/language configuration.

The connection test verifies provider setup; a successful websocket test does not replace end-device microphone verification.

## Firebase Configuration

Firebase is optional. EchoNotes should be able to build without `google-services.json`, but Firebase account and cloud-sync features will be unavailable or report not configured.

1. Create a Firebase project.
2. Register an Android app with package name:

```text
com.aistudio.echonotes.kzvbx
```

3. Download `google-services.json` and place it at:

```text
app/google-services.json
```

4. Enable Authentication providers:
   - Email/Password.
   - Google Sign-In, if using Google account login.

5. Create a Firestore database.

6. Optionally enable Firebase Storage.

7. Deploy repository rules:

```bash
firebase login
firebase use <firebase-project-id>
firebase deploy --only firestore:rules,storage
```

The repository includes:

- `firebase.json`
- `firestore.rules`
- `storage.rules`

Complete setup details are documented in [FIREBASE_SETUP.md](FIREBASE_SETUP.md).

### Google Drive setup

Google Drive support may require OAuth and Google Sign-In configuration in addition to the Firebase setup. Authorization is requested interactively when a Drive-backed audio operation needs the user's account.

## Build and Run

A Gradle wrapper executable is not guaranteed to be committed in every source snapshot. Open the project in Android Studio or run Gradle using a local/installed distribution.

### Debug APK

```powershell
gradle :app:assembleDebug --no-daemon --no-configuration-cache
```

### Unit tests

```powershell
gradle :app:testDebugUnitTest --no-daemon --no-configuration-cache
```

### Debug APK with the local cached Gradle distribution

```powershell
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.3.1-bin\23ovyewtku6u96viwx3xl3oks\gradle-9.3.1\bin\gradle.bat" :app:assembleDebug :app:testDebugUnitTest --no-daemon --no-configuration-cache
```

Generated debug APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Release build

Release signing configuration reads environment variables:

```text
KEYSTORE_PATH
STORE_PASSWORD
KEY_ALIAS
KEY_PASSWORD
```

The exact release signing block and Android Studio AI Studio setup may require updating signing paths before distributing a release APK or bundle.

## Testing

Unit tests cover parts of:

- Transcript overlap merging.
- Deepgram websocket message parsing.
- Voice-command parsing.
- AI fallback and duplicate detection.
- Local file and repository behavior.

Run all unit tests with:

```powershell
gradle :app:testDebugUnitTest --no-daemon --no-configuration-cache
```

Android device verification is still recommended for:

- Microphone recording permission.
- SpeechRecognizer language behavior.
- Deepgram websocket audio delivery.
- Gemini network/quota behavior.
- Audio effects support.
- Firebase and Google Drive authorization.
- Biometric and Android Calendar flows.

## Project Structure

```text
EchoNotes/
├── app/
│   ├── google-services.json
│   └── src/main/java/com/example/
│       ├── data/
│       │   ├── ai/                 Gemini API and fallback analysis
│       │   ├── audio/              Recording, playback, trimming, PCM capture
│       │   ├── local/db/           Room entities, DAO, database
│       │   ├── local/files/        Files, subtitles, exports, recovery
│       │   ├── local/preferences/  Interface and live-caption preferences
│       │   ├── remote/drive/       Google Drive app-data storage
│       │   ├── remote/firebase/    Firebase auth and sync
│       │   ├── repository/         Repository implementations
│       │   ├── speech/             SpeechRecognizer, Deepgram, merge, commands
│       │   └── sync/               WorkManager and conflict handling
│       ├── domain/
│       │   ├── model/              Note, cue, chat, task, sync models
│       │   └── repository/         Repository contracts
│       ├── ui/
│       │   ├── auth/               Sign-in and password reset
│       │   ├── chat/               Chat grounded in a note
│       │   ├── dashboard/          Note library and import
│       │   ├── detail/             Audio and note detail
│       │   ├── edit/               Transcript editing
│       │   ├── favorites/          Favorite notes
│       │   ├── recorder/           Live and accurate recording
│       │   ├── settings/           API, sync, appearance, performance
│       │   ├── tasks/              Extracted action checklist
│       │   ├── translation/        Translation interface
│       │   ├── trash/              Restore/delete UI
│       │   └── theme/              Compose theme, colors, scaling
│       └── util/                   Android and permission helpers
├── FIREBASE_SETUP.md
├── firestore.rules
├── storage.rules
├── firebase.json
└── README.md
```

## Permissions

EchoNotes requests or uses Android permissions for:

- `RECORD_AUDIO` — live/accurate recording and speech recognition.
- Calendar insert intents — opening action/reminder entries in a calendar app.
- Notification permission where used for transcription/background work.
- `READ_EXTERNAL_STORAGE` or Android Storage Access Framework document access — audio imports on supported Android versions.
- Biometric or device credential support — local note protection.
- Internet/network access — Gemini, Deepgram, Firebase, Drive, and cloud sync.

The app handles microphone denial and permanent permission-denied states and provides access to Android App Settings where appropriate.

## Export and Sharing

### PDF export

The PDF exporter includes:

- Note title.
- Category and date.
- Duration.
- Executive summary.
- Key takeaways.
- Action items and completion status.
- Original transcript.
- Optional translated transcript, where available.
- Automatic page wrapping and pagination.

### Markdown and text export

Markdown and plain-text export create shareable files containing note metadata and content.

### Audio sharing

Audio files are shared using Android `FileProvider` URIs, allowing external apps to receive the recording securely.

## Known Limitations

- Live translation is not guaranteed to be word-for-word: model translation can vary while preserving the original context.
- Gemini API quotas, HTTP 429 responses, model availability, and network conditions can affect live transcription and translation.
- Deepgram support depends on account balance, API access, language model availability, and network delivery.
- Android SpeechRecognizer behavior depends on the Android version and installed recognition service.
- Device hardware effects and PCM streaming support vary by manufacturer and Android implementation.
- Background transcription still depends on the AI key and network for cloud processing.
- Some study/translation screens may be demonstration or partially implemented UI paths; live translation and note chat are the primary implemented AI workflows.
- Cloud audio synchronization can remain device-local if Storage and Google Drive are unavailable.
- Biometric protection is an access gate, not encrypted-at-rest protection.
- Subtitles and AI analysis can lag behind the voice because intermediate and finalized recognition are intentionally separated.

## Troubleshooting

### No live captions appear

- Grant microphone permission.
- Confirm the app is in Live Captions mode.
- Verify the selected Gemini or Deepgram API key.
- Try Auto, English, Amharic, or Afaan Oromo according to the voice being spoken.
- Check that the device is connected to the internet for cloud providers.
- Android on-device recognition may still be unavailable if no recognition service is installed/enabled.

### Deepgram connects but does not show words

- The connection test only verifies websocket setup.
- Confirm microphone audio is reaching the app and that Android microphone permission is granted.
- Check Deepgram account balance/API access.
- Try English or Auto and test on the device, not only the emulator.

### Gemini returns HTTP 429

- Wait for quota/rate limits to reset.
- Check Gemini API usage and billing/quota status.
- EchoNotes reduces live translation traffic and falls back to Original captions if 429 is encountered.

### Duplicate words or repeated sentences

- Update to the latest build.
- The merger preserves legitimate repeated words when audio segments do not overlap.
- If partial/interim text and finalized text both arrive, finalized cues are used to de-duplicate the live display.

### No cloud sync

- Confirm Firebase configuration and `google-services.json`.
- Sign in to an account.
- Check Firestore and optional Storage rules.
- Verify network access and pending WorkManager work.

### No cloud audio on another device

- Check Firebase Storage or Google Drive authorization.
- Confirm the originating recording uploaded successfully.
- Local-only audio is not necessarily transferable unless a cloud audio backend is available.

### Gradle or build errors

- Use JDK 17 or a compatible JDK supported by the Android Gradle plugin.
- Stop Gradle daemons if build caches are locked:

```powershell
gradle --stop
gradle :app:assembleDebug :app:testDebugUnitTest --no-daemon --no-configuration-cache
```

- Confirm Android SDK 36 is installed.
- Add or update `local.properties` with the local SDK path.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) if the license file is included in your distribution.
