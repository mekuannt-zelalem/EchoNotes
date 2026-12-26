# EchoNotes UI/UX Exact Replication Plan

Refine the UI/UX of EchoNotes to precisely match the authoritative reference screenshots provided by the user, updating the Dashboard, Recorder, and Settings screens while maintaining 100% of the existing functionality, Room database, Gemini/Deepgram integrations, and Firebase sync.

## User Review Required

> [!IMPORTANT]
> This redesign strictly adheres to the visual layout, typography, padding, color palette, and component positioning shown in the reference screenshots (light surface cards with subtle borders, orange gradient waveform canvas, circular usage progress indicator, Upgrade to Pro banner, and floating bottom navigation bar).

## Open Questions

- None. All UI components map directly to existing state properties in `DashboardViewModel`, `RecorderViewModel`, and `SettingsViewModel`.

## Proposed Changes

### UI Components & Screens

#### [MODIFY] [DashboardScreen.kt](file:///C:/Users/user/Desktop/EchoNotes/app/src/main/java/com/example/ui/dashboard/DashboardScreen.kt)
- Update top app bar branding to match reference ("Wavelogs" / EchoNotes logo, search & add action buttons).
- Refine note card layout: soft rounded cards, clean spacing, audio duration pill badges, date & word count metadata.
- Integrate floating bottom navigation bar with Home, active Mic record button, and Settings icons.

#### [MODIFY] [RecorderScreen.kt](file:///C:/Users/user/Desktop/EchoNotes/app/src/main/java/com/example/ui/recorder/RecorderScreen.kt)
- Align header with close `×` button and "Recording" title.
- Implement authoritative orange gradient animated waveform canvas.
- Display bold live timer (`00:32:07` format).
- Render live transcription card container below waveform.
- Add bottom control bar with Pause (`|| Pause`) and dark Stop (`■ Stop`) pill buttons.

#### [MODIFY] [SettingsScreen.kt](file:///C:/Users/user/Desktop/EchoNotes/app/src/main/java/com/example/ui/settings/SettingsScreen.kt)
- Add "Upgrade to Pro" decorative banner with orange gradient and "View Plans" button.
- Implement "Monthly Usage" progress card with `75%` circular progress indicator and usage minutes (`45/60 min`).
- Clean up settings list rows with consistent icons, toggles, and navigation chevrons.
- Include floating bottom navigation bar.

## Verification Plan

### Automated Tests
- Run Gradle build (`app:assembleDebug`) to verify zero compilation errors.
- Run existing unit tests.

### Manual Verification
- Deploy app to connected device/emulator.
- Verify visual alignment of Dashboard, Recorder, and Settings screens against reference screenshots.
- Test recording flow, pause/stop actions, and settings toggles.
