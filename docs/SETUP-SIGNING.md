# Setting up release signing (one-time, ~5 minutes)

The release workflow (`.github/workflows/build-apk.yml`) signs the APK one of two ways:

1. **Stable identity (recommended):** secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` are present → every release is signed with the same key. Updates install cleanly over older builds.
2. **Ephemeral (fallback):** secrets absent → CI generates a throwaway key for that build. Installs fine, but each build has a different signature, so users must uninstall before updating.

> Play Protect does not treat either signature type as "safe" — the warning-free routes are in [INSTALL.md](../INSTALL.md). Signing matters for update continuity and is required for Play / Developer Console registration.

## Step 1 — generate the keystore
```bash
./tools/make-release-keystore.sh meetagent-release.p12 meet-agent
```
Uses `openssl` only (no JDK needed). Output: a PKCS12 keystore, a random 48-hex-char password, and the certificate SHA-256 fingerprint. **The keystore file and password belong in a password manager — losing them means you can never ship an update with the same identity again.** Never commit the keystore.

## Step 2 — set the secrets in GitHub
Your token needs **Actions secrets write** permission (repo admin). With `gh` logged in as the repo owner:
```bash
base64 -w0 meetagent-release.p12 | gh secret set RELEASE_KEYSTORE_BASE64 --repo Adarshukumar/googlemeet
printf '%s' '<your-store-password>' | gh secret set RELEASE_STORE_PASSWORD --repo Adarshukumar/googlemeet
printf '%s' 'meet-agent'             | gh secret set RELEASE_KEY_ALIAS      --repo Adarshukumar/googlemeet
printf '%s' '<your-store-password>' | gh secret set RELEASE_KEY_PASSWORD  --repo Adarshukumar/googlemeet
```
(Or paste them in the web UI: Settings → Secrets and variables → Actions → New repository secret ×4.)

## Step 3 — re-release
Re-tag (or push a new tag) and the workflow will print `Release signing: using RELEASE_KEYSTORE_BASE64 secret (stable identity)` in the run summary, and sign with your key thereafter.
