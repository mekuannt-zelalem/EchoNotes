# Audio Trimming Feature Implementation Plan

Add Audio Trimming ✂️ capability to cut unwanted beginning or ending parts of a voice recording in EchoNotes.

## User Review Required

> [!IMPORTANT]
> - **Trimming Engine**: We will implement `AudioTrimUtils` supporting both `.wav` (PCM byte slicing and header adjustment) and `.m4a`/AAC (`MediaExtractor` and `MediaMuxer`) containers to ensure seamless trimming across recorded and imported audio files.
> - **UI Integration**: A dedicated Audio Trimming Dialog/BottomSheet accessible directly from the Audio Player card in [NoteDetailScreen.kt](file:///C:/Users/lalawit/AndroidStudioProjects/EchoNotes/app/src/main/java/com/example/ui/detail/NoteDetailScreen.kt), allowing users to adjust start and end time sliders (with millisecond precision and live audio preview), and save the trimmed recording.

## Open Questions

- None. The approach covers both WAV and M4A/AAC formats natively on Android SDK 24+.

## Proposed Changes

### Audio Processing & Utils
#### [NEW] [AudioTrimUtils.kt](file:///C:/Users/lalawit/AndroidStudioProjects/EchoNotes/app/src/main/java/com/example/data/audio/AudioTrimUtils.kt)
- Implement robust audio file trimming utility for `.m4a`/AAC using `MediaExtractor` and `MediaMuxer`, and for `.wav` via direct PCM buffer slicing.

### ViewModel & Repository
#### [MODIFY] [NoteDetailViewModel.kt](file:///C:/Users/lalawit/AndroidStudioProjects/EchoNotes/app/src/main/java/com/example/ui/detail/NoteDetailViewModel.kt)
- Add `trimAudio(startTimeMs: Long, endTimeMs: Long)` function to process the audio file, update the note's duration and audio file path, update database/repository, and reload audio playback.

### UI / Presentation
#### [MODIFY] [NoteDetailScreen.kt](file:///C:/Users/lalawit/AndroidStudioProjects/EchoNotes/app/src/main/java/com/example/ui/detail/NoteDetailScreen.kt)
- Add scissors ✂️ ("Trim Audio") action button to the Audio Player card.
- Implement `AudioTrimDialog` composable featuring start/end range sliders, current time position indicators, duration readouts, preview playback controls, and "Save Trim" action.

## Verification Plan

### Automated Tests
- Build verification via `./gradlew app:assembleDebug`.

### Manual Verification
- Open a note with an audio recording in `NoteDetailScreen`.
- Tap the Trim Audio ✂️ button on the audio player card.
- Adjust start and end sliders in `AudioTrimDialog`, preview audio, and tap Save.
- Verify that the recording is successfully trimmed, audio duration updates, and playback works correctly.
