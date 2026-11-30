# Changelog

Versions follow the git tags of this repository and the Maven Central version of
`cc.identified:identified-sdk`. Each version is published once and never changed.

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
