# Build and release

The app uses native Java, Android SDK 35 and a minimum API level of 26. Open the repository in Android Studio with JDK 17 and run the app on an emulator or device. Debug builds use your local debug certificate. Use a separate test device or profile to avoid conflicting with the release installation.

## Test and build on Linux

Install JDK 17, Android platform 35, Build Tools 35.0.0 and zip. Set ANDROID_HOME to your SDK location.

```bash
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
export BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
bash tests/run.sh
bash build-apk.sh --unsigned
```

The output is `build/aligned.apk`. For local signing, set `SIGNING_KEYSTORE`, `SIGNING_ALIAS` and `SIGNING_PASSWORD` outside Git, then run `bash scripts/sign-apk.sh`. Set `SIGNING_KEY_PASSWORD` if it differs from the store password.

## Official releases

Only the maintainer needs to configure [Actions secrets](https://github.com/arz03/ShiftTrackerApp/settings/secrets/actions). Keep an offline backup of the original signing keystore. A different key will prevent existing installations from updating.

For the original private 1.5 archive, download the [setup script](../scripts/configure-signing.py) and run it locally with Python 3 and the [GitHub CLI](https://cli.github.com/). The script reads the archive in memory and passes both values to GitHub CLI via standard input. The public GitHub source archive contains no signing material.

```sh
gh auth login
python scripts/configure-signing.py /path/to/ShiftHours_Source.zip
```

Alternatively, set these two repository secrets manually.

| Repository secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Original keystore, encoded as one line of Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Password for the keystore and the signing key |

The official key alias is `shift-hours`. Never commit a signing key, its Base64 value or credentials. Review changes to workflows and scripts before merging.

1. Increase `versionCode` and `versionName` in both `app/build.gradle` and `app/src/main/AndroidManifest.xml`. Update `docs/release-notes.md`.
2. Push the changes together to `main`. The release workflow runs tests, builds and signs the APK, verifies its certificate and version, then publishes a GitHub Release with a SHA-256 checksum.
3. Check the [release](https://github.com/arz03/ShiftTrackerApp/releases/latest) and install over the previous version. Test a shift, widget update, PDF export and live location alerts on a device.

The download link always resolves to the latest release asset named `ShiftHours.apk`. Published versions are skipped. Use **Actions → Publish signed APK → Run workflow** on main to retry an unpublished version. Pull requests build without signing secrets.
