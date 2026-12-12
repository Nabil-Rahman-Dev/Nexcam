# NexCam – Improvement Pass

## Bug fixes
- Camera: focus ring no longer sticks; flash/tap-to-focus no longer broken by forced AE/AF modes; torch no longer double-fires; zoom survives lens rebinds; countdown can be cancelled and cannot double-start; no double captures.
- Software zoom beyond hardware max now applies to both preview and the saved photo.
- Voice shutter keeps listening (Bengali trigger words included).
- Memory: ViewModel no longer leaks the Activity/PreviewView; OOM-safe frame fusion, bitmap recycling, streamed JPEG writes.
- Pipeline: aspect-ratio distortion on crop fixed; trilinear, allocation-free LUT; template text auto-fits.
- Gallery: imports/trash no longer lost on reload; EXIF orientation respected; trash can be emptied / deleted permanently.
- Studio: full-resolution export (up to 4096px) instead of 1400px; undo grouped; custom presets keep all 21 parameters.
- Video: real clip duration for trim, correct square crop, audio removed when speed changes (prevents desync).
- Security: PIN stored as salted PBKDF2 (legacy hashes upgraded on unlock), lockout after 5 failed attempts.
- Settings permission badges refresh on resume.

## New features
- Animated logarithmic zoom, shutter press/flash feedback, haptics.
- Pro mode: manual shutter speed and manual focus distance.
- Camera settings remembered between launches; selfie mirror wired.
- Vault: encrypts the original bytes, restore-to-gallery, numeric keypad, lockout countdown.
- Share original file (photos and videos).
- "Open App Settings" shortcut when permissions are denied.
- Faster, smoother navigation transitions.

## Notes
- Moving a photo to the vault puts the plain original in Trash (not deleted instantly).
- Not compiled in the authoring environment (no Android SDK). Run `./gradlew assembleDebug testDebugUnitTest`.

## Round 2 – Styles, smooth zoom, LMC
- **Smooth zoom (on/off):** the zoom glides to its target with eased speed (Slow / Smooth / Quick). Works with the slider, pinch and lens chips. One-tap 10x / 20x / 30x targets (limited by the device's maximum).
- **DSLR style:** top-LCD readout, Picture Styles (Standard, Neutral, Landscape, Portrait, Monochrome), drive modes (Single, Burst x5, Bracket -2/0/+2 EV), metering (Matrix, Centre, Spot), AE-L, focus peaking, zebra, histogram, level. Manual ISO / shutter / focus via the Pro panel.
- **iCam style:** Photographic Styles (Standard, Rich Contrast, Vibrant, Warm, Cool, Bright, Tender) with Tone and Warmth, Smart HDR, Night, Burst, selfie mirror.
- **LMC XML import:** reads LMC / GCam config files, applies the settings that describe the colour look, shows which ones were recognised, strength slider, manage in Settings.
- **Glass UI:** frosted glass dock, panels and pills (sheen + light-catching border), style switcher.
- Fixed a compile error in SettingsScreen (variable used before declaration).

### Limits (honest)
- Styles and LMC looks are applied to the saved photo, not to the live preview.
- LMC configs mostly tune Google's native HDR+ engine; only colour-look settings can be used.
- Not implemented: Live Photos, Cinematic video, ProRAW, depth-based portrait blur.

## Round 3 – Clean viewfinder, 75 filters, DSLR blur
- **Full-screen viewfinder:** only the menu button, flash, lens chips, PHOTO / VIDEO / MENU tabs and the shutter stay on screen. The MENU tab (or the top-left button) opens a glass menu with Quick, Controls, Filters and Zoom tabs. Back closes it.
- **75 colour filters** in six families (Vivid, Neon, Cinema, Retro, Pastel, Moody) with an intensity slider. Live preview approximates the colours; the saved photo gets the full grade. Works together with picture styles and LMC profiles.
- **DSLR:** aperture blur (f/16 to f/1.6) around the tap-to-focus point, extra sharpness slider, maximum-quality capture mode, JPEG quality 97, "Keep original" (saves the unfiltered photo too).
- Limits: aperture blur is focus-point based, not depth based. Live filter preview is an approximation and needs a real-device check.

## Round 4 / Step 1 – Honest registry + real RAW/DNG
- RAW+JPEG capture (CameraX 1.5 `OUTPUT_FORMAT_RAW_JPEG`), saved as `.dng` + `.jpg` in DCIM/NexCam. Only on phones that report support; filters/blur are not applied to the DNG.
- Feature registry now has states: Implemented, Hardware-Gated, Partial, Preset only, Planned. Shooting modes without their own engine are "Preset only"; ~75 unbuilt roadmap items are listed as "Planned" (see NexPlannedFeatures.kt).

## Round 4 / Step 2 – Camera aids
- AF lock (tap point held, auto-cancel disabled), AWB lock (CONTROL_AWB_LOCK), AE lock already existed; all in the menu and the DSLR panel.
- RGB histogram and false-colour exposure overlay (sampled from the analysis frame).
- Photo resolution: Auto / Max / ~12 MP / ~8 MP / ~2 MP (closest size the sensor really offers).
- HEIF output via androidx.heifwriter (API 28+, hardware encoder). Falls back to JPEG automatically; EXIF text is not written to HEIF. Manifest uses `tools:overrideLibrary` because the library needs minSdk 28.
- New settings are not persisted between launches yet.

## Round 4 / Step 3 – Creative capture engines
- New "Creative" tab in the camera menu: Interval, Long exposure, Light painting, Star trails, Double exposure, Focus bracket, Focus stack, Panorama.
- All engines combine ordinary photos in software (core/camera/NexCaptureEngines.kt, JVM-testable). Tap the shutter while one runs to finish early.
- Limits: long exposure / light painting / star trails are frame-based (each frame is a short exposure) and capped at 2048 px; focus bracket/stack need manual focus distance support and a tripod; panorama is strip stitching for a steady pan, no warping or blending.
- Not built yet and moved: motion photo, remote shutter, live exposure meter (step 10), tilt-shift (step 6).

## Round 4 / Step 4 – Security and export (official Android APIs only)
- App lock with AndroidX BiometricPrompt (fingerprint/face; screen lock fallback on Android 11+). Locks on start and after 15 s in the background. If the phone no longer has any lock method, NexCam opens instead of locking you out.
- Screenshot protection via FLAG_SECURE (also blocks your own screenshots and the recents preview).
- Export settings: JPEG / PNG / WebP, quality, longest side, metadata (keep / no location / remove all), text watermark with 5 positions. Used by Studio export and the new gallery Export buttons (single photo and up to 100 photos per run).
- Camera captures are not re-processed. EXIF is only written to JPEG. Export history moved to step 10.
- New dependency: androidx.biometric:biometric:1.1.0. MainActivity now extends FragmentActivity (required by BiometricPrompt).

## Round 4 / Step 5 – Editor tools (Studio > Adjust)
- HSL colour mixer (8 bands), tone curves (RGB/R/G/B, five points each), dehaze, texture (negative smooths), flip H/V, straighten (-15..15), perspective V/H sliders with automatic crop.
- Applied in preview and in full-resolution export. Order: geometry, crop/rotate, colour grade, then dehaze/texture/HSL/curves.
- Not part of undo/redo and not saved with edit projects yet; "Reset detail" clears them.
- Curves are slider-based (no draggable curve canvas). Perspective is manual. Dehaze is a simplified dark-channel method.

## Round 4 / Step 6 – Editor part 2 (Studio: Masks, Retouch, Layers, Collage)
- Masks: linear band, radial and finger-painted brush masks with local exposure / contrast / saturation / warmth / blur. Tilt-shift = linear band + Invert + Blur.
- Retouch: heal spot (best-matching nearby patch with tone match), clone stamp, erase brush (a row of heal spots). Works on the uncropped photo only; reset rotation, crop and geometry first. Small objects only, not generative.
- Layers: text and emoji stickers (colour, size, rotation, position, reorder, hide, delete), plus white / black / polaroid / rounded frames. Tap the preview to move a layer.
- Collage: up to 6 photos, 6 layouts, spacing and background; exports at 2400 px using the export settings.
- All of it renders in the preview and in the full-resolution export. Not part of undo/redo and not saved with edit projects.

## Round 4 / Step 7 - On-device AI (ML Kit, no cloud)
- New: `NexPortrait` (skin smoothing, teeth whitening, red-eye, background blur/colour, cut-out), `NexMlKit` (face detection, person segmentation).
- Studio: new "Portrait" tab (analyse, per-face smile/eye %, sliders, background mode, "Save cut-out PNG").
- Gallery: "People" filter + "Scan for faces" (newest 150 photos).
- Dependencies: ML Kit face-detection 16.1.7, segmentation-selfie 16.0.0-beta6 (bundled models).
- Limits: ML Kit cannot identify who a person is, so there is no per-person grouping; segmentation is people only; heuristics may miss in odd lighting.

## Round 4 / Step 8 - Video capture
- New: FPS target (24/30/60), bitrate (8-50 Mbps), HDR 10-bit HLG (only if reported), software slow-mo 2x/4x, time-lapse 8x/15x/30x, live audio meter, mic source label, snapshot while recording.
- Slow-mo and time-lapse retime the saved clip with Media3 (original kept, new NEX_VID_EDIT file). Sound is dropped in these modes.
- Not possible via CameraX: true 120/240 fps high-speed, forcing H.264 vs HEVC, choosing the microphone. Labelled Partial / Hardware-Gated.
- Snapshot is a preview-resolution grab.

## Round 4 / Step 9 - Movie Maker (video editing)
- New Studio tab "Movie Maker": merge up to 10 clips, fade-through-black transitions, reverse (frame-based), 8 colour looks, .cube 3D LUT import, timed captions, background music, voice-over recording, volume mixing, export settings (480/720/1080p, 4-20 Mbps, H.264/HEVC).
- New files: core/video/NexVideoProject.kt, feature/studio/MovieExporter.kt, VoiceRecorder.kt, StudioMoviePane.kt.
- Limits: no cross-dissolve, reverse is 12 fps / 12 s / silent, one caption style, no .srt import.

## Round 4 / Step 10 - Tools, gallery, customisation
- Settings > Photo Tools: DoF/hyperfocal/FoV/exposure calculators, sun/golden hour/blue hour/moon phase, 10 offline tutorials, 7 social-size exports, export history.
- Gallery: photo slideshow. Camera: live exposure meter (EV vs middle grey) under the histogram. Remote shutter also accepts camera key and headset hook. Home-screen widget (opens the camera).
- Not built: motion photo, custom camera layout/shortcuts, custom sounds/fonts (still listed as Planned).
- Added docs/FEATURE_AUDIT_415.md: honest status for all 415 requested features.

## AI branding removed + GitHub APK build
- Visible "AI" wording and the sparkle icon are replaced with neutral names ("Smart", bolt icon). Cloud edits are still marked "Cloud-edited" and the cloud upload consent still states that the photo is sent to Firebase AI Logic (Gemini).
- New workflow `.github/workflows/build-apk.yml` (APK artifact). Old workflow had an invalid job-level `secrets` condition; fixed and made manual-only. Debug keystore is generated in CI because it is git-ignored.
- Guide: docs/GITHUB_APK_BN.md

## Glass + 3D interface, Firebase guide
- Cards and pills are raised glass (shadow, bevel, press tilt); floating glass tab bar with a lifted active tab; soft colour orbs behind screens; all switch off in Reduced effects mode.
- Cloud model names updated to the ones Google documents (gemini-3.5-flash, gemini-3.5-flash-lite, gemini-3.1-flash-image).
- docs/FIREBASE_SETUP_BN.md
