#!/usr/bin/env bash
# Publish the SDK to Maven Central through the Sonatype Central Portal.
#
#   scripts/publish-central.sh check             check the Central token and that the signing key is unlocked
#   scripts/publish-central.sh bundle            build, sign, verify and zip (no network)
#   scripts/publish-central.sh upload            bundle, then upload it for validation (not released)
#   scripts/publish-central.sh release <id>      release a validated deployment (IRREVERSIBLE)
#   scripts/publish-central.sh status <id>       show a deployment's state
#
# Needs (nothing is stored in this repo):
#   - the "Identified SDK Releases" gpg key, pinned below. Every Identified release is signed with it.
#     This Mac also holds a "Zuno SDK Releases" key with a different passphrase; the script refuses
#     any key other than the pinned one, and checks every signature it made.
#   - the Central Portal user token   macOS keychain item "identified-central-portal" holding
#                                     "<token username>:<token password>", or env CENTRAL_PORTAL_TOKEN.
#                                     Central user tokens can be revoked or expire: `check` (run first by
#                                     `upload`) fails fast with 401 before anything is built or signed.
# Signing goes through gpg-agent, so the key passphrase is typed into pinentry only.
set -euo pipefail

cd "$(dirname "$0")/.."
api="https://central.sonatype.com/api/v1/publisher"
stage="identified-sdk/build/release-repository"
# "Identified SDK Releases <feningokai@gmail.com>", created 2026-11-09. Signed 0.1.1 and later.
identified_key="FFC9EC0CCFA70A8DE726535A16A9EED962DBA5EF"
GPG_KEY_ID="${GPG_KEY_ID:-$identified_key}"
if [ "$GPG_KEY_ID" != "$identified_key" ]; then
  echo "GPG_KEY_ID=$GPG_KEY_ID is not the Identified release key $identified_key; unset it" >&2
  exit 1
fi
out="build/central"

token() {
  if [ -n "${CENTRAL_PORTAL_TOKEN:-}" ]; then printf %s "$CENTRAL_PORTAL_TOKEN" | base64; return; fi
  security find-generic-password -s identified-central-portal -w 2>/dev/null | tr -d '\n' | base64 ||
    { echo "no token: set CENTRAL_PORTAL_TOKEN or add keychain item identified-central-portal" >&2; exit 1; }
}

version() { sed -n 's/^version = "\(.*\)"/\1/p' identified-sdk/build.gradle.kts; }
group_path() { sed -n 's/^group = "\(.*\)"/\1/p' identified-sdk/build.gradle.kts | tr . /; }

check_token() {
  local code
  code=$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $(token)" \
    "$api/published?namespace=cc.identified&name=identified-sdk&version=0.1.1")
  [ "$code" = 200 ] || {
    echo "Central rejected the token (HTTP $code). Generate a new user token at" >&2
    echo "https://central.sonatype.com/account and store it with:" >&2
    echo "  security add-generic-password -U -s identified-central-portal -a \"\$USER\" -w" >&2
    exit 1
  }
  echo "Central token: ok"
}

check_key() {
  export GPG_TTY="${GPG_TTY:-$(tty 2>/dev/null || true)}"
  echo test | gpg --batch --pinentry-mode error -u "$GPG_KEY_ID" --clearsign >/dev/null 2>&1 || {
    echo "signing key $GPG_KEY_ID is locked. Unlock it in Terminal.app first:" >&2
    echo "  export GPG_TTY=\$(tty); echo test | gpg -u $GPG_KEY_ID --clearsign > /dev/null && echo OK" >&2
    exit 1
  }
  echo "signing key: unlocked ($GPG_KEY_ID)"
}

bundle() {
  local v; v="$(version)"
  rm -rf "$stage" "$out"; mkdir -p "$out"
  ./gradlew --no-daemon :identified-sdk:publishReleasePublicationToReleaseStagingRepository \
    -Psigning.gnupg.keyName="$GPG_KEY_ID" ${GPG_HOME:+-Psigning.gnupg.homeDir="$GPG_HOME"}
  # Central rejects bundles with a missing file, a missing signature or an incomplete POM.
  local dir="$stage/$(group_path)/identified-sdk/$v" f
  for f in "identified-sdk-$v.aar" "identified-sdk-$v.pom" "identified-sdk-$v.module" \
           "identified-sdk-$v-sources.jar" "identified-sdk-$v-javadoc.jar"; do
    [ -f "$dir/$f" ] && [ -f "$dir/$f.asc" ] || { echo "missing $f or its .asc" >&2; exit 1; }
    # VALIDSIG ends with the primary key fingerprint, whichever subkey signed.
    gpg --batch --status-fd 1 --verify "$dir/$f.asc" "$dir/$f" 2>/dev/null |
      grep -Eq "^\[GNUPG:\] VALIDSIG .* $identified_key\$" ||
      { echo "$f.asc is not a valid signature by $identified_key" >&2; exit 1; }
  done
  for tag in '<name>' '<description>' '<url>' '<licenses>' '<developers>' '<scm>'; do
    grep -q "$tag" "$dir/identified-sdk-$v.pom" || { echo "POM lacks $tag" >&2; exit 1; }
  done
  # The portal computes metadata itself; the staging repo's maven-metadata* files are not part of a bundle.
  (cd "$stage" && find . -type f ! -name 'maven-metadata*' | sed 's|^\./||' | zip -q -@ "$OLDPWD/$out/identified-sdk-$v-bundle.zip")
  echo "bundle: $out/identified-sdk-$v-bundle.zip"
}

case "${1:-}" in
  check) check_token; check_key ;;
  bundle) check_key; bundle ;;
  upload)
    check_token
    check_key
    bundle
    id=$(curl -fsS -X POST -H "Authorization: Bearer $(token)" \
      -F "bundle=@$out/identified-sdk-$(version)-bundle.zip" \
      "$api/upload?name=identified-sdk-$(version)&publishingType=USER_MANAGED")
    echo "deployment id: $id"
    echo "check:   scripts/publish-central.sh status $id   (wait for VALIDATED)"
    echo "release: scripts/publish-central.sh release $id" ;;
  status) curl -fsS -X POST -H "Authorization: Bearer $(token)" "$api/status?id=${2:?deployment id}"; echo ;;
  release) curl -fsS -X POST -H "Authorization: Bearer $(token)" "$api/deployment/${2:?deployment id}" && echo "release requested" ;;
  *) sed -n '2,10p' "$0"; exit 1 ;;
esac
