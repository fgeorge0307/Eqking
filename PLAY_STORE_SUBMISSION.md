# Eqking — Google Play Store Submission Kit

Use this ready-to-paste submission package in **Google Play Console** when uploading `app/build/outputs/bundle/release/app-release.aab`.

---

## 1. Store Listing Copy

- **App Name (max 30 chars):** `Eqking — 10-Band EQ & Radio` *(27 chars)*
- **Short Description (max 80 chars):**  
  `10-band studio equalizer, per-headphone AutoEQ, live radio, Cast & Android Auto.` *(80 chars)*

- **Full Description:**
  > **Sculpt every frequency. Master every pair of headphones.**
  >
  > **Eqking** is a precision 10-band parametric/graphic equalizer, dynamics processor, local music player, and global internet radio hub engineered for Android audiophiles.
  >
  > **Key Features**
  > - **Precision 10-Band Equalizer & Dynamics:** Shape sub-bass through air frequencies with an interactive spline curve, Bass Boost, Virtualizer, Pre-Amp gain, and multi-band Limiter.
  > - **Per-Device Bluetooth Profiles:** Automatically detects your connected headphones or speakers, displays active Bluetooth codec telemetry, and recalls your custom EQ profile per device.
  > - **Live Global Radio & Direct Streams:** Browse thousands of worldwide radio stations by genre, favorite your go-to stations, or play custom stream URLs.
  > - **Local Music & Playlists:** Scan on-device audio tracks, albums, and artists, create custom playlists, and listen with full EQ processing.
  > - **Optional Spotify & TIDAL Integration:** Connect your existing Spotify or TIDAL account via secure OAuth PKCE to browse playlists and control playback.
  > - **Google Cast & Android Auto:** Cast live radio to Cast-enabled speakers/TVs or browse your Favorite Stations, Live Radio, Local Music, and Playlists safely from your car display.
  > - **Home Screen Widgets & Android AppFunctions:** Control power, presets, and Now Playing directly from Material You Glance widgets or system shortcuts.
  > - **Privacy First:** Local-first storage, zero ad SDKs, and no Eqking account required.

- **Category:** `Music & Audio`
- **Tags:** Equalizer, Music Player, Internet Radio, Bass Booster, Audio Enhancer

---

## 2. Release Notes (`v1.0` — `versionCode 1`)

```text
• Precision 10-band interactive equalizer with Bass Boost, Virtualizer & Dynamics Processing
• Automatic Bluetooth headphone detection & per-device EQ profiles
• Global internet radio directory, favorites, and custom stream URL playback
• Local audio library browser, playlists, and dynamic artwork theming
• Optional Spotify & TIDAL streaming integration
• Google Cast support & Android Auto media browsing
• Jetpack Glance home screen widgets & Baseline Profile fast startup
```

---

## 3. Data Safety Form Answers

| Play Console Question | Recommended Answer | Notes |
| --- | --- | --- |
| Does your app collect or share any of the required user data types? | **Yes (Collected, not Shared)** | **App info and performance → Crash logs** and **Device or other IDs → Firebase Crashlytics installation UUID** (collected strictly for **App functionality / Crash diagnostics**; not linked to personal identity; not used for ads). Core EQ, Bluetooth profiles, local library, and OAuth tokens stay strictly on-device. |
| Is all data encrypted in transit? | **Yes** | Firebase Crashlytics, Spotify, TIDAL, and Radio Browser metadata use HTTPS; cleartext is permitted only for user-selected legacy public radio streams via domain-scoped configuration. |
| Do you provide a way for users to request that their data is deleted? | **Not applicable** (no Eqking user account; Crashlytics logs are anonymous and auto-expire after 90 days) | Users can disconnect Spotify/TIDAL in Settings and clear local app data at any time. |
| Privacy Policy URL | `https://fgeorge0307.github.io/Eqking/privacy-policy.html` | Live & verified HTTP 200 via GitHub Pages (`main` → `/docs`, HTTPS enforced). |

---

## 4. App Content Declarations

### A. Foreground Service Permissions (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`)
- **Declared Services:**
  1. `com.geofelixprimesolution.eqking.audio.EqService` — keeps Android `AudioEffect` / `DynamicsProcessing` / `Equalizer` DSP attached to active audio sessions while the user listens in background or lock screen.
  2. `com.geofelixprimesolution.eqking.audio.LocalMediaPlaybackService` — Media3 `MediaLibraryService` playing local audio files, live internet radio streams, Google Cast sessions, and Android Auto playback with persistent media notification controls.
- **Demo Video Checklist (required by Play Console):**
  1. Open Eqking, tap **EQ**, enable the equalizer, adjust bands/presets, and show the persistent EQ notification while returning to the home screen.
  2. Tap **Radio**, start any live radio station, show playback continuing in the background with MediaStyle lock-screen / shade controls, and pause/skip from the notification.

### B. Notification Listener Service (`MediaSessionCallback`)
- **Optional & User-Initiated:** Never required at startup. Users optionally grant Notification Access in **Settings** only if they want Eqking to read Now Playing metadata/artwork from external music apps (e.g., Spotify, YouTube Music) and synchronize media transport buttons.

### C. App Access (Review Instructions)
- **All core features work without login** (EQ, Bluetooth device profiles, Local Music, Global Live Radio, Home Screen Widgets, Android Auto browsing, Google Cast).
- Spotify and TIDAL integrations are optional sign-ins for users with their own accounts.

### D. Android Auto & Google Cast Notes
- `automotive_app_desc.xml` declares `<uses name="media" />` backed by `LocalMediaPlaybackService` (`MediaLibraryService`), exposing **Favorites**, **Live Radio**, **Local Music**, and **Playlists**.
- Before opting into the **Android Auto** form factor in Play Console, verify browsing & playback on the **Desktop Head Unit (DHU)** emulator to satisfy Car App Quality guidelines.

### E. Spotify Developer Dashboard Setup (2026 Web API)
- **Dashboard:** `https://developer.spotify.com/dashboard`
- **Client ID:** `996d4568e52247f0bdbe7f1532a247c4`
- **Redirect URI (add & click Save):** `https://fgeorge0307.github.io/Eqking/spotify-callback.html`
- **User Management:** While in Development Mode, ensure your Spotify account email is listed under **User Management**.

---

## 5. Pre-Upload Release Verification Checklist

- [x] Replace placeholder email in `PRIVACY_POLICY.md` (`amassomago@gmail.com`) and publish at `https://fgeorge0307.github.io/Eqking/privacy-policy.html` (HTTP 200 verified).
- [x] Run `./gradlew :app:testDebugUnitTest :app:lintDebug :app:bundleRelease` (58 unit tests passed, 0 lint errors, signed `app-release.aab` built — 15 MB).
- [x] Verify R8 mapping file `app/build/outputs/mapping/release/mapping.txt` is generated (bundled automatically in AAB for Play Console crash deobfuscation).
- [x] Capture 4 phone screenshots (1344×2992) in `play-store-assets/screenshots/` (`01_home.png`, `02_eq.png`, `03_radio.png`, `04_settings.png`).
- [x] Generate Play Store high-res app icon `play-store-assets/app_icon_512.png` (512×512 PNG) and Feature Graphic `play-store-assets/feature_graphic_1024x500.png` (1024×500 PNG).
- [x] Record a 20-second screen recording for Play Console's `FOREGROUND_SERVICE_MEDIA_PLAYBACK` declaration: `play-store-assets/fgs_media_playback_demo.mp4` (shows EQ, live radio playback, Home screen background continuation, and expanded notification shade controls).
- [ ] Confirm `keystore.properties` and `release.jks` are backed up securely off-machine (already excluded from Git).
- [ ] Save the Spotify HTTPS Redirect URI in Spotify Developer Dashboard and upload `app-release.aab` in Google Play Console.
