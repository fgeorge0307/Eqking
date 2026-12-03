# Eqking Privacy Policy

**Effective Date:** December 3, 2026  
**Developer:** GeoFelix Prime Solution  
**Application:** Eqking (`com.geofelixprimesolution.eqking`)  
**Contact:** privacy@geofelixprimesolution.com *(replace with your published support email before hosting)*

---

## 1. Summary

Eqking is a local-first Android audio equalizer, live internet radio player, and music controller. We do **not** run third-party advertising networks, we do **not** sell or rent personal data, and we do **not** require you to create an Eqking account.

---

## 2. Information Accessed On Your Device

All core audio processing and equalizer settings happen locally on your Android device:

- **Audio Sessions & Playback Metadata (`MODIFY_AUDIO_SETTINGS`, optional Notification Listener):** Used exclusively on-device to attach the equalizer/dynamics engine to active audio sessions and display Now Playing track details and artwork in the app and home screen widgets. Playback metadata is never transmitted to GeoFelix Prime Solution servers.
- **Local Music Library (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` on Android 12 and below):** Used only when you browse or play local audio files stored on your device. File paths and custom playlists are stored locally in an on-device Room database.
- **Bluetooth Audio Devices (`BLUETOOTH_CONNECT`):** Used on-device to identify your connected headphones/speakers, display codec details, and automatically switch to your saved per-device EQ profile. Bluetooth device names and addresses are never uploaded off your device.
- **Equalizer Profiles & Preferences:** Saved locally on your device using Android `SharedPreferences`, `DataStore`, and Room. Sensitive streaming tokens are explicitly excluded from Android cloud backup (`backup_rules.xml` / `data_extraction_rules.xml`).

---

## 3. Optional Online Features & Third-Party Services

When you choose to use online features, your device communicates directly with those third-party services over HTTPS:

- **Internet Radio Directory (Radio Browser API):** Searches and station listings are requested from the public, community-maintained `radio-browser.info` API. Live radio audio streams connect directly to the broadcaster's stream server.
- **Spotify Integration (Optional):** If you choose to connect your Spotify account, authentication uses OAuth 2.0 PKCE directly with Spotify (`accounts.spotify.com` / `api.spotify.com`). Access and refresh tokens are stored locally on your device and are never shared with GeoFelix Prime Solution. You can disconnect at any time in **Settings → Streaming Services**.
- **TIDAL Integration (Optional):** If you choose to connect your TIDAL account, authentication and playback use the official TIDAL Android SDK directly with TIDAL (`login.tidal.com` / `api.tidal.com`). Tokens remain on your device and can be revoked at any time in **Settings → Streaming Services**.
- **Google Cast (Optional):** If you tap the Cast button, Android MediaRouter discovers Cast-compatible speakers/TVs on your local Wi-Fi network and hands off supported stream URLs to the selected receiver.
- **Crash Reporting (Firebase Crashlytics):** To diagnose app stability issues and fix crashes, Eqking uses Google Firebase Crashlytics. When a crash occurs, anonymous crash stack traces, device model, OS version, and Crashlytics installation UUID are transmitted over HTTPS to Google Firebase. Crash reports do not include your audio files, listening history, Bluetooth device names, or streaming credentials.

---

## 4. Data Sharing & Retention

- **No Data Selling:** We do not sell, trade, or share your personal data with data brokers or advertisers.
- **Crash Diagnostics Retention:** Firebase Crashlytics retains anonymized crash logs for up to 90 days for stability monitoring.
- **Local Data Control:** Because Eqking stores your EQ profiles, favorite stations, playlists, and optional streaming tokens locally on your device, you have full control over retention. You can disconnect Spotify/TIDAL in **Settings**, clear app data in Android Settings, or uninstall Eqking at any time to permanently erase all locally stored data.

---

## 5. Children's Privacy

Eqking is a general-audience audio utility and does not knowingly collect personal information from children under 13 (or the applicable age of digital consent in your jurisdiction).

---

## 6. Changes to This Policy

If we add optional diagnostics (such as crash reporting) or new cloud features in a future release, we will update this Privacy Policy and the Google Play Data Safety section before publishing the update.

---

## 7. Contact Us

If you have questions about this Privacy Policy or your data, contact GeoFelix Prime Solution at:  
`privacy@geofelixprimesolution.com` *(replace with your active support email before publishing)*
