# EpicReader

EpicReader is a 100% free, offline Android audiobook & ebook reader built with Kotlin, Jetpack Compose, Room, and Android's native Text-to-Speech & MediaSession APIs. Everything runs strictly on-device with no accounts, no cloud backend, and no paid APIs.

## Features
- **Local Ebook Library**: Import DRM-free **EPUB**, **PDF**, and **TXT** files via Android's Storage Access Framework. Covers, chapters, and reading progress are saved locally in Room SQLite.
- **Expressive Narration Engine**: Splits prose into sentences and clauses (commas ~250ms, semicolons/colons ~400ms, periods ~600ms, paragraphs ~900ms, chapters ~1.5s), modulates pitch/rate for questions, exclamations, and quoted dialogue, and pre-queues upcoming sentences for gapless flow.
- **Reading Modes**:
  - **Natural**: Balanced pace with gentle inflection.
  - **Epic**: Slower cadence, deeper pitch, longer dramatic pauses, and a procedurally synthesized `AudioTrack` ambient drone with adjustable volume.
  - **Calm**: Soft, unhurried bedtime pacing.
- **Interactive Reader**: Chapter selector, large readable serif typography (`Literata` + `Cinzel`), adjustable font size, light/dark toggle, live sentence highlighting, auto-scrolling, and tap-any-sentence to narrate from there.
- **Background & Lock-Screen Playback**: Foreground `MediaSessionCompat` service keeps reading with the screen off and exposes transport controls on the lock screen and notification shade, plus a built-in Sleep Timer.

## How to Install on Android & Export as a Free APK
1. **Export directly from Google AI Studio**:
   - Open the **Settings** menu in AI Studio and choose **Generate APK / AAB** (or export the project as a ZIP / push to GitHub).
   - Transfer the generated `.apk` file to your Android phone, tap it, and allow installation from your browser or file manager if prompted.
2. **Build locally from source (free, using Gradle)**:
   - Open the project in Android Studio (or run `gradle :app:assembleDebug` from the command line).
   - Locate the APK at `app/build/outputs/apk/debug/app-debug.apk` and install it via USB (`adb install app/build/outputs/apk/debug/app-debug.apk`) or copy it directly onto your phone.
3. **Offline Voices Tip**:
   - Open **Settings → Voice Picker** inside EpicReader to choose among installed system voices (Neural / Enhanced / Google voices are prioritized). To download additional free offline voices, tap **Open Android TTS Voice Settings**.
