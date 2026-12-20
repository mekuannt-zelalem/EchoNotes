# EchoNotes Cloud Sync (Firebase) Setup

EchoNotes keeps working fully offline. Cloud synchronization activates automatically
once Firebase is configured and the user signs in.

## What is implemented

- **Firebase Authentication** (email/password, plus the existing anonymous sign-in API)
  identifies the owner. Every local note is scoped to the Firebase UID that created it,
  or to the signed-out guest workspace (`userId = ""`).
- **Cloud Firestore** stores note metadata, transcripts, summaries, takeaways, action
  items and sync status.
- **Firebase Cloud Storage** stores the audio recordings when Storage is enabled.
  If Storage is unavailable (Spark plan), audio can instead be backed up to the
  signed-in user's **Google Drive app-data folder** (free, 15 GB per Google account).
  Without either backend, audio stays on the recording device and the note text
  still synchronizes (`LOCAL_ONLY`).
- **WorkManager** performs uploads/deletes in the background with network constraints
  and exponential backoff.
- **Realtime listeners** pull changes made on other devices while the app is open.
- **Permanent-deletion tombstones** stop deleted recordings from reappearing.
- The app builds and runs without Firebase; cloud actions then report that Firebase is
  not configured instead of crashing.

## Firebase Console configuration (manual)

1. Create a Firebase project at <https://console.firebase.google.com>.
2. Add an **Android app** with package name:

   ```
   com.aistudio.echonotes.kzvbx
   ```

   The package name must match `applicationId` in `app/build.gradle.kts`.
3. Download `google-services.json` and place it here:

   ```
   app/google-services.json
   ```

   This file is client configuration, not a service-account credential. Never add a
   service-account JSON key to the Android app.
4. **Authentication** → Sign-in method:
   - Enable **Email/Password**.
   - Optionally enable **Anonymous** (the `FirebaseAuthManager` supports it).
5. **Firestore Database** → Create database (Native mode), choose a region.
6. **Storage** (optional) → Get started, create the default bucket. Cloud Storage
   for Firebase requires the Blaze plan on new projects; the free usage tier still
   applies. Skip this step if you do not want billing enabled.
7. Deploy the security rules from this repository:

   ```bash
   npm install -g firebase-tools
   firebase login
   firebase use <your-firebase-project-id>
   firebase deploy --only firestore:rules,storage
   ```

   `firebase.json` maps the rules files:
   - `firestore.rules`
   - `storage.rules`

8. Rebuild the app:

   ```bash
   ./gradlew :app:assembleDebug
   ```

### Running without Cloud Storage (Spark plan)

Storage rules can only be published after Storage is enabled. Without it:

- Sign-in, history restore, title edits, trash and permanent-delete tombstones
  still work through Firestore.
- Audio cannot leave the recording device. Other devices show the note with an
  "audio stays on the device that recorded it" hint.
- `audioUploadStatus` is stored as `LOCAL_ONLY` instead of retrying forever.
- If Storage is enabled later, newly saved recordings upload audio automatically;
  editing an older note re-queues it and uploads its audio too.

## Google Drive audio backup (free, no billing)

Instead of Cloud Storage, EchoNotes can store audio in the user's own Google
Drive app-data folder. Files are hidden from the normal Drive UI and only this
app can see them. Drive includes 15 GB free per Google account.

1. Open the Google Cloud Console for the same project as `google-services.json`
   (currently `echonotes-a17ab`):
   `https://console.cloud.google.com/apis/library/drive.googleapis.com`
   and click **Enable** for the **Google Drive API**.
2. Configure the OAuth consent screen (APIs & Services → OAuth consent screen):
   - User type: External (or Internal for Workspace).
   - Add your Google account under **Test users** while the app is in Testing.
   - Under **Data access**, add the scope:
     `https://www.googleapis.com/auth/drive.appdata`
3. In the app: sign in, open **Settings → Cloud Account & Sync**, tap **Enable**
   next to **Google Drive audio backup**, choose the Google account and allow
   access.
4. On every other device: sign in with the same EchoNotes account and link the
   **same Google account**. Settings shows the linked address.

Notes:

- The Drive account is linked to the current Firebase UID. Changing accounts in
  the app never reuses another account's token or Drive files.
- Access tokens last about an hour and refresh silently when the app opens. If
  the token has expired while the app is closed, audio uploads resume on the
  next launch (text sync is unaffected).
- Audio is stored as `drive://<fileId>/<extension>` in the note's
  `audioStoragePath` field.
- `drive.appdata` is a sensitive scope: in Testing mode only added test users can
  authorize it. Personal use is fine; public distribution may require Google
  verification.

### App Check

The project includes App Check libraries but does **not** initialize App Check.
Do not enable App Check enforcement in the Firebase Console unless you also add App
Check initialization to the app, otherwise Firestore and Storage requests will fail.

## Cloud data layout

```
Firestore
  users/{uid}/notes/{noteId}
      id, recordingId, title, transcript, transcription, summary,
      keyTakeaways, actionItems, audioStoragePath, remoteAudioUrl,
      audioUploadStatus, transcriptionStatus, durationSeconds, fileSize,
      category, timestamp, createdAt, updatedAt, isDeleted, deletedAt,
      isLocked, userId, schemaVersion

  users/{uid}/tombstones/{noteId}
      noteId, deletedAt, userId

Cloud Storage
  users/{uid}/audio/{noteId}/{version}.{m4a|mp3|wav|...}

Google Drive (optional audio backend)
  hidden appDataFolder file: echonotes_{noteId}_{version}.{ext}
  Firestore stores: audioStoragePath = "drive://{fileId}/{ext}"
```

The version segment is the note's `updatedAt` at upload time. It prevents an older
device from overwriting a newer recording's audio.

## Security model

Firestore:

- `users/{uid}/notes/{noteId}`: only `request.auth.uid == uid` may read or write.
- Writes must keep `userId == uid` and `id == noteId`.
- `users/{uid}/tombstones/{noteId}`: owner only.
- Everything else is denied.

Cloud Storage:

- `users/{uid}/audio/**`: owner only.
- Uploads are limited to 2 GB and audio/octet-stream content types.
- Everything else is denied.

The client never contains service-account credentials.

## Local-first behavior

1. A recording is saved to Room and to local files first.
2. `SyncWorker` uploads the audio (if present), then writes the Firestore document
   in a transaction.
3. The note becomes `SYNCED` only after the cloud write succeeds.
4. Failed work is marked `FAILED`, retried with WorkManager backoff, and can be retried
   manually from the dashboard banner or Settings.
5. A permanent delete first writes a tombstone; local files are removed only after the
   cloud tombstone and document deletion succeed.

## Conflict strategy

- Last writer wins on `updatedAt` (milliseconds).
- A remote snapshot is applied when strictly newer.
- On a timestamp tie the cloud copy wins unless the local copy still has unsynced
  changes (`PENDING_UPLOAD`, `SYNCING`, `FAILED`).
- Uploads only overwrite a missing or strictly older cloud copy.
- Tombstones always win; a permanently deleted note never reappears.

The rules live in `SyncConflictResolver` and are unit-tested.

## Google Sign-In

- Enable **Google** under Authentication → Sign-in method.
- Register the SHA-1 and SHA-256 of every signing key (debug and release) in
  Project settings → Your apps → Android app.
- The app uses Android Credential Manager and the web OAuth client that the
  Google Services plugin generates as `default_web_client_id`.
- A fresh Google ID token is requested for every sign-in attempt; nothing is cached.

## Password reset

- **Forgot Password?** is available on the login dialog. The confirmation is
  always generic so it never reveals whether an email is registered.
- The reset email's action link is handled in-app when it matches
  `https://<project>.firebaseapp.com/__/auth/action` (see `AndroidManifest.xml`).
  If the Firebase project changes, update both hosts in the intent filter
  (`*.firebaseapp.com` and `*.web.app`).
- The reset screen verifies the `oobCode` before showing the form and calls
  `confirmPasswordReset(code, newPassword)`. Passwords are never stored locally
  or in Firestore.
- Google-only accounts should keep using Google Sign-In; password recovery applies
  to accounts that have the Email/Password provider. The app never merges accounts
  by matching email addresses.

## Existing recordings migration

Local notes created while signed out belong to the guest workspace. After signing in:

- Open **Settings → Cloud Account & Sync**.
- The card shows how many local recordings are not linked to an account.
- Tap **Upload to this account**.

Notes are linked to the UID and queued for upload. Progress appears in the sync status,
and failures can be retried. Seeded demo notes are excluded from migration.

## Manual test plan (two devices/emulators)

1. Register on Device A.
2. Record audio and save a transcription.
3. Confirm the dashboard banner reaches "All notes synced".
4. Install on Device B and log in with the same account.
5. Confirm the recordings appear in history.
6. Open an old recording on Device B; if Storage is enabled the audio downloads
   on demand and plays, otherwise the note is readable and shows that audio
   stayed on Device A.
7. Edit a title on Device B and confirm it changes on Device A.
8. Delete a recording (trash) and confirm it appears in both devices' trash.
9. Permanently delete it, empty the trash, and confirm it does not reappear.
10. Enable airplane mode, record a note, disable airplane mode and confirm the note
    uploads automatically.
11. Log in with a different account and confirm the first account's notes are not
    visible (local rows are filtered by UID and Firebase rules deny cross-account
    reads).

## Remaining limitations

- Password reset and email verification are not implemented.
- Without Cloud Storage or Google Drive backup, audio does not sync across devices.
- Audio for cloud-only notes is downloaded on demand; large recordings can take time.
- Tombstone documents are intentionally retained to prevent resurrection. Add a
  scheduled cleanup only after all devices have synced.
- Subtitle cue files and chat history are local-only; the transcript, summary,
  takeaways and action items are synchronized.
