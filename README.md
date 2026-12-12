# NexCam — Capture Beyond Limits.

**Package ID:** `com.nabil.nexcam`  
**Brand:** NexBrand · **Developer:** Nabil Rahman  
**Stack:** Kotlin · Jetpack Compose · Material 3 · CameraX + Camera2Interop · Jetpack Media3 · Room · DataStore · Android Keystore · Firebase AI Logic

---

## Core Modules & Features

- **NexCamera (`core/camera`)**: CameraX live preview, touch-to-focus/AE metering, Camera2Interop manual ISO/shutter/focus/white-balance (strictly gated by `DeviceCapabilityManager`), 5 composition grids, real `SensorManager` horizon level, real-time 32-bin luma histogram + clipping & focus sharpness telemetry, Voice Shutter (`SpeechRecognizer`), Volume-Button Shutter, and Photo/Video mode switching.
- **NexZoom**: Smooth zoom slider up to 100x with dynamic optical/sensor-crop/hybrid/digital/AI-enhanced stage classification, extreme zoom warnings, and 3-frame burst alignment/super-resolution.
- **NexModes (`55` Modes)**: Categorized, searchable shooting modes across Standard, Advanced, Creative, and Video with runtime hardware availability checks and honest fallbacks.
- **NexVideo**: CameraX `VideoCapture<Recorder>` validated against device-supported qualities (`4K UHD`, `1080p FHD`, `720p HD`, `480p SD`), pause/resume, audio/stabilization toggles, plus Media3 `ExoPlayer` + `Transformer` video editor (trim, rotate, crop, speed, mute, progress/cancel).
- **NexComputational & NexStudio (`106` Styles + `52` Templates)**: Multi-frame burst alignment with motion rejection, HDR shadow/highlight recovery, edge-preserving denoise, unsharp mask, 106 parameterized presets, 3D `.cube` LUT parser, 52 editable multi-font templates, undo/redo, and non-destructive MediaStore exports.
- **NexGallery & Keystore Vault**: MediaStore timeline, zero-permission Android Photo Picker import, EXIF metadata viewer, perceptual `aHash` duplicate/similar detector, AES-256-GCM Keystore-backed Private Vault, and Trash/Recovery.
- **NexAI Hybrid (Offline + Firebase AI Logic)**: Offline scene audit, `NexPixel`, `NexNight`, `NexPortrait`, `NexColor` tools; optional consent-gated Cloud AI (`NexBrain` streaming coach via `gemini-3.5-flash` / `gemini-3.5-flash-lite` failover, `NexVision` JSON critique, `NexErase`/`NexCloud` via `gemini-3.1-flash-image`) secured with Firebase App Check.
- **Diagnostics & Localization**: English & বাংলা (`values-bn`) localization, Device Camera Capability Report, and 349-entry Feature Registry browser.

## Configuration Notes

- **Firebase AI Logic**: Uses `app/google-services.json` and Firebase App Check (no client-side `GEMINI_API_KEY` required).
- **Optional Self-Hosted NexCloud Backend**: See `docs/NEXCLOUD_BACKEND.md` for deploying the external GPU REST contract (`NexCloudRestApi`).
- **Signing Keys**: Never commit `.jks` keystores or secrets. Release builds in CI consume `UPLOAD_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, and `KEY_PASSWORD` via GitHub Secrets.
