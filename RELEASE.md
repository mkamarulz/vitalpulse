# Releasing VitalPulse APK via GitHub

This repository includes `.github/workflows/release-apk.yml` to automatically build a signed **release APK** and publish it to **GitHub Releases**.

## 1. Create an upload keystore (one-time)

Run locally (keep the `.jks` file private — do **not** commit it):

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias upload
```

Note the **SHA-1** and **SHA-256** fingerprints from your release keystore:

```bash
keytool -list -v -keystore my-upload-key.jks -alias upload
```

Add both fingerprints to your Android app (`com.aistudio.vitalpulse.krmqvx`) in **Firebase Console → Project Settings → Your apps** so **Google Sign-In** works in the signed release APK.

## 2. Add GitHub Actions secrets

Encode your keystore to base64:

- **macOS/Linux:** `base64 -i my-upload-key.jks | tr -d '\n'`
- **Windows (PowerShell):** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks"))`

In your GitHub repository, open **Settings → Secrets and variables → Actions** and add:

| Secret name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded contents of `my-upload-key.jks` |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

## 3. Publish a release APK

Push a version tag to trigger the workflow and create a GitHub Release with `VitalPulse-<tag>.apk` attached:

```bash
git tag v1.0.0
git push origin v1.0.0
```

You can also trigger a build manually from **Actions → Build & Release Android APK → Run workflow**.
