# Releasing to Maven Central

The SDK source lives in the `fening/verifica` monorepo under `mobile/android`. Cut a release by
exporting one committed revision with `mobile/scripts/export_native_sdk_candidate.py` (it sets
the version), replacing this repository's tree with the export, and adding a `CHANGELOG.md` entry.

Coordinates: `cc.identified:identified-sdk:<version>`. Central releases are immutable: a
published version can never be changed or deleted, so a bad build means a new version.

## One-time setup (owner)

1. Sign in at <https://central.sonatype.com> (GitHub login is fine) and add the namespace
   `cc.identified`. Add the TXT record it shows to the `identified.cc` zone in Cloudflare, then
   click **Verify Namespace**.
2. **Account > Generate User Token**. Store `<username>:<password>` in the macOS keychain, typed
   at the prompt (never on a command line):
   `security add-generic-password -U -s identified-central-portal -a "$USER" -w`
   Tokens can be revoked or expire (the Nov 9 token was rejected with 401 on Nov 30). When
   `publish-central.sh check` reports a 401, generate a new token and rerun this command; `-U`
   replaces the old item.
3. Signing key: the "Identified SDK Releases" key (fingerprint
   `FFC9EC0CCFA70A8DE726535A16A9EED962DBA5EF`, created 2026-11-09). It signed 0.1.1 on Central,
   is on keys.openpgp.org and keyserver.ubuntu.com, and its secret half is in the local gpg
   keyring. Do not use the older "Zuno SDK Releases" key (`9C44…9230`): it has a different
   passphrase. `scripts/publish-central.sh` pins this fingerprint, refuses any other `GPG_KEY_ID`,
   and checks that every `.asc` in the bundle was made by it.
   The local gpg has only the terminal pinentry, so unlock the key first in Terminal.app:
   `export GPG_TTY=$(tty); echo test | gpg -u "$GPG_KEY_ID" --clearsign > /dev/null && echo OK`.

## Each release

1. Bump `version` in `identified-sdk/build.gradle.kts`, update the README coordinates, merge to
   `main`, and tag the merge commit with the same version (`git tag <version> && git push origin <version>`).
   The tag also triggers JitPack on first request.
2. Unlock the key (above), then run `scripts/publish-central.sh upload`. It first checks the
   Central token and the unlocked key (`scripts/publish-central.sh check` does only that). It builds, signs
   with the cached key, checks every file has a `.asc` from the pinned key, zips and uploads for
   validation only. Note the deployment id it prints.
3. `scripts/publish-central.sh status <id>` until `VALIDATED` (or see it at
   <https://central.sonatype.com/publishing/deployments>). `FAILED` lists the rule that broke.
4. `scripts/publish-central.sh release <id>`, or click **Publish** in the portal. Irreversible.
5. Wait for sync (usually 10-30 minutes), then verify: the file
   `https://repo1.maven.org/maven2/cc/identified/identified-sdk/<version>/identified-sdk-<version>.pom`
   returns 200, and a scratch Gradle project with only `mavenCentral()` resolves
   `cc.identified:identified-sdk:<version>`.
6. Check JitPack still builds the tag: <https://jitpack.io/#fening/identified-android-sdk>.

## Dry run (no credentials, no network upload)

`./gradlew :identified-sdk:publishReleasePublicationToMavenLocal` installs unsigned artifacts into
`~/.m2`. Signing is opt-in (`-Psigning.gnupg.keyName=...`), so JitPack builds are unaffected.
