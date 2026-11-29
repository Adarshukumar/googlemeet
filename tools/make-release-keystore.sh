#!/bin/sh
# Meet Agent — create a release keystore (PKCS12) and wire the GitHub secrets.
# Needs: openssl. No JDK/keytool required — Android/Gradle accept PKCS12 directly.
#
# Usage:
#   ./tools/make-release-keystore.sh [output-file] [alias]
# Then set the 4 printed secrets in the repo (needs a GitHub token with
# actions/secrets write permission — e.g. `gh auth login` with full `repo` scope):
#   ./tools/make-release-keystore.sh | tail -6 | sh
set -eu

OUT="${1:-meetagent-release.p12}"
ALIAS="${2:-meet-agent}"
STORE_PASS="$(openssl rand -hex 24)"

if [ -f "$OUT" ]; then
  echo "refusing to overwrite existing $OUT" >&2
  exit 1
fi

openssl genrsa -out "$OUT.key" 2048 2>/dev/null
openssl req -new -x509 -key "$OUT.key" -out "$OUT.crt" -days 10950 \
  -subj "/CN=Meet Agent/OU=MeetAgent/O=Adarshukumar/C=IN" 2>/dev/null
openssl pkcs12 -export -in "$OUT.crt" -inkey "$OUT.key" -out "$OUT" \
  -name "$ALIAS" -passout "pass:$STORE_PASS" 2>/dev/null
shred -u "$OUT.key" "$OUT.crt" 2>/dev/null || rm -f "$OUT.key" "$OUT.crt"

echo "Keystore written to: $OUT"
echo "Certificate SHA-256 fingerprint:"
openssl pkcs12 -in "$OUT" -passin "pass:$STORE_PASS" -nokeys -clcerts 2>/dev/null \
  | openssl x509 -noout -fingerprint -sha256

echo
echo "Next steps (requires full repo admin; the sandbox token may not have actions/secrets write):"
echo "  base64 -w0 \"$OUT\" | gh secret set RELEASE_KEYSTORE_BASE64 --repo Adarshukumar/googlemeet"
echo "  printf '%s' '$STORE_PASS' | gh secret set RELEASE_STORE_PASSWORD --repo Adarshukumar/googlemeet"
echo "  printf '%s' '$ALIAS'      | gh secret set RELEASE_KEY_ALIAS      --repo Adarshukumar/googlemeet"
echo "  printf '%s' '$STORE_PASS' | gh secret set RELEASE_KEY_PASSWORD  --repo Adarshukumar/googlemeet"
echo
echo "Keep $OUT in a password manager — it is the app's identity forever. Never commit it."
