# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
Mobile audiophiles and everyday Hi-Res headphone listeners on Android (phones, tablets, and foldables) who switch between phone speakers, wired audio, and Bluetooth headphones/earbuds and want immediate, tactile, system-wide control over their sound without leaving their favorite streaming or local music sources.

## Product Purpose
Eqking gives listeners a unified Android audio control center that shapes sound system-wide across external music apps and built-in playback. Success means effortless, responsive EQ and DSP tuning that stays reliable in the background, remembers the right profile per audio output device, and lets users browse and play their music directly alongside their EQ controls.

## Positioning
Combines a physics-based, haptic 8-band Liquid Equalizer and full Android DSP chain (Master Gain, Bass Boost, 3D Spatial Audio, Reverb, Limiter, Channel Balance) with active Bluetooth Hi-Res codec detection (LDAC, aptX HD/Adaptive, SSC, BLE Audio), automatic per-device EQ profile memory, shareable preset import/export, home-screen widgets, and an integrated multi-source playback hub (local library, internet radio, native in-app TIDAL streaming, and Spotify OAuth PKCE / Spotify Connect control).

## Operating Context
- Native Android app (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`) built with Jetpack Compose, Material 3, Media3 (ExoPlayer / MediaSession), Room, and Android `AudioEffect` / `DynamicsProcessing` / `Spatializer` APIs.
- Background `EqService` foreground service tracks active system audio sessions (`ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` / `ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION`) so EQ stays attached across external streaming apps and local/TIDAL playback.
- Used one-handed during active listening, on home screens via widgets (`EqVisualizerWidget`, `MiniEqWidget`, `NowPlayingWidget`, `PowerToggleWidget`), and across high-refresh-rate displays (up to 120Hz/185Hz).

## Capabilities and Constraints
- **System-wide DSP:** 8-band EQ (62Hz–8kHz), Master Gain, Bass Boost, Reverb presets, Limiter, Channel Balance, A/B bypass comparison, and 3D Spatial Audio; Pixel Tensor HAL compatibility fallback to legacy `Equalizer`.
- **Hardware & Profiles:** Active Bluetooth/BLE codec detection, per-device saved EQ profiles with Auto-EQ recall, factory & custom presets, and JSON preset transfer.
- **Streaming & Playback:** Local MediaStore library + playlists, Radio Browser live streams, official TIDAL Android SDK (OAuth 2.1 PKCE + native Media3 playback), and Spotify Web API OAuth PKCE library browsing + Spotify Connect remote playback (note: Spotify does not allow third-party native full-track audio decryption, so playback routes through Spotify Connect / external Spotify app).
- **Platform Constraints:** Must handle Android runtime permissions cleanly by API level (`BLUETOOTH_CONNECT` API 31+, `POST_NOTIFICATIONS` API 33+, `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`), edge-to-edge system bar insets, and 16 KB page-size alignment.

## Brand Commitments
- **Name:** Eqking ("Master your sound.")
- **Voice:** Confident, audio-literate, concise, and practical — focused on tangible sound control rather than gimmicks.
- **Identity Assets:** Bundled Josefin Sans font family (`app/src/main/res/font/josefin_sans_*.ttf`) and Play Store positioning in `PLAY_STORE_LISTING.txt`.

## Evidence on Hand
- Product positioning and feature copy in `PLAY_STORE_LISTING.txt`.
- Working Jetpack Compose screens across Dashboard/EQ (`DashboardScreen`, `FluidEqBox`, `DeviceCard`), Home Player & Streaming Hub (`HomePlayerScreen`, `MusicPlayerScreen`, `StreamingComponents`), Library (`LibraryScreen`), Radio (`RadioScreen`), Settings (`SettingsScreen`), Onboarding (`OnboardingScreen`), and 4 home-screen widgets.
- No customer testimonials, press quotes, or external benchmark metrics are committed in the repository; future work must not fabricate them.

## Product Principles
- **Tactile immediacy over menu depth:** Primary sound controls (EQ curve, presets, bypass, device profile) must stay directly manipulable with responsive feedback.
- **Hardware-aware by default:** Reflect the user's real output device and codec state, and recall per-device tuning automatically without manual reconfiguration.
- **Unified listening, honest platform boundaries:** Keep local music, radio, TIDAL, and Spotify accessible in one flow while staying transparent about native playback versus remote Connect handoff.
- **Audio reliability first:** UI polish must never jeopardize background DSP stability, lifecycle safety, or smooth high-refresh-rate rendering.

## Accessibility & Inclusion
- Follow Android Material 3 accessibility baselines: minimum 48×48 dp touch targets, legible scalable `sp` typography (11sp+ floor in widgets), clear content descriptions on media and power controls, and full dark/light theme support.
