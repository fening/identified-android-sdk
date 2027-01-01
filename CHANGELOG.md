# Changelog

Versions follow the git tags of this repository and the Maven Central version of
`cc.identified:identified-sdk`. Each version is published once and never changed.

## 0.3.3 (2027-01-01)

### Fixed
- **Typing a Ghana Card PIN without "GHA-".** After the first digit the field added "GHA-" but
  left the cursor before it, so the rest of the number landed in the wrong place and the PIN was
  refused. The cursor now stays behind the digit just typed.

## 0.3.2 (2026-12-14)

### Added
- **Retake an ID photo that shows no card.** Each ID card photo, manual or automatic, is
  checked with the same on-device card detector as auto-capture. A photo with no card asks
  for a retake. After two failed retakes the applicant may keep it: the upload sends
  `card_not_detected=true` and the case goes to manual review ("card not detected"), as on
  the web. A Ghana Card is not checked.
- **Business logo in the header.** When the business has uploaded a logo in the Identified
  console, the header shows it on a small rounded tile beside the business name, as on the
  web. Without one, or while it loads or if it fails, the initial badge shows as before.

### Fixed
- **Back camera on Android 17.** CameraX 1.4 failed to start a camera that reports a
  dynamic-range profile it does not know (the Android 17 emulator's back camera does), so the
  ID and Ghana Card PIN cameras showed "camera unavailable". The SDK now uses CameraX 1.6.2.

### Dependencies
- `androidx.camera:camera-camera2`, `camera-lifecycle` and `camera-view` move from 1.4.2 to 1.6.2.

## 0.3.1 (2026-12-09)

### Added
- **Ghana Card PIN scanner.** When the applicant picks Ghana Card, the PIN field gets a
  camera button. The scanner reads the GHA- number from the front of the card, formats it
  and fills the field; the applicant checks it before continuing and can always type it.
  English and French copy.
- **Verified celebration** on the Status screen: the badge spins in, the shield pops, the
  tick draws and confetti fades. It plays once; reduced motion shows the final frame.

### Dependencies
- Adds `com.google.mlkit:text-recognition:16.0.1` for on-device PIN reading.

## 0.3.0 (2026-12-05)

The native flow now matches the hosted web flow screen for screen.

### Changed
- **Header** as on the web: a back arrow and the business badge from the session's
  branding. The close button is gone.
- **Welcome, consent, ID details, email and phone confirmation, review and Status screens**
  match the web's copy, layout and spacing. The review card shows the email and phone.
- **ID capture:** the camera frame stays landscape on phones and is sized like the web's.
  The confirm screen shows one line asking the applicant to check the whole document is
  visible, sharp and free of glare (English and French), with 52dp buttons, and keeps the
  full ID photo. Visual step progress is gone.
- **Selfie:** the live camera sits in the page inside the hosted viewfinder and runs edge to
  edge on phones, never taller than 3:4; a taller camera fills it, trimmed top and bottom,
  and face framing uses the visible band. Hints follow the web's centre phase. Liveness no
  longer falls back when no face is found; only a failing detector falls back.
- **Status:** the closing button reads "Done" once the applicant is verified and otherwise
  shows an outlined "Return to <business name>", as on the web.
- Smaller matches with the web: checklist greys, consent and select chevrons, the review
  edit pencil.

### Added
- `returnButtonTitle` on `IdentifiedConfiguration` sets your own label for the Status
  screen's closing button.

## 0.2.0 (2026-11-30)

### Changed
- **Redesigned applicant flow** to match the hosted web flow: white pages, light Figtree
  headings, tonal grey cards and olive-green pill buttons. The default `Appearance` is now
  light (it followed the device before) and fields and cards use an 8pt corner radius.
  Hosts that set their own palette, fonts or colour scheme keep them.
- The bundled fonts are now Figtree (SIL OFL) in place of DM Sans and Outfit.
- The applicant can open ID capture straight from the checklist, and first-time ID photo
  capture takes fewer steps. ID viewfinder masks are fully opaque and follow the appearance.

### Added
- English and French. A supported session locale (for example `fr-CA`) wins over the app
  language, and the applicant can switch language on the welcome screen.
- Published template messages on the welcome, checklist and submission screens, and
  published checklist paths.
- Email (and, where the profile requires it, phone) ownership checks with a six-digit code
  before review.
- Opt-in ID photo file upload instead of the camera, when the session allows it.
- Passport issuer and face-match ID options from the verification profile.
- Opt-in recurring watchlist monitoring and app installation recognition, each with its own
  consent control.
- Reviewer-requested replacement evidence in the correction flow.
- The SDK reports its capture platform to the API.

### Fixed
- Interrupted ID and selfie uploads resume instead of starting over.
- The bundled ML Kit consumer rule now keeps every ML Kit component registrar, not only the
  face registrar.

## 0.1.1 (2026-11-08)

- Published to Maven Central as `cc.identified:identified-sdk`. No code changes.

## 0.1.0 (2026-11-06)

- First release via JitPack (`com.github.fening:identified-android-sdk`).
