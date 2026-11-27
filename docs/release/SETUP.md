# Releasing Cute Town Life

Set up by [mobile-release-kit](https://github.com/nhickf/mobile-release-kit). One-time setup per store first,
then the checklist for every release.

**Rules.** Keystores, `.p8` keys, service-account JSON and passwords live only in `~/.secrets/cute-town-life/`
on your machine and in GitHub Actions secrets. Never in the repo (the `.gitignore` blocks the file types) and
never in a chat with an assistant (`.claude/settings.json` denies reading them). Production uploads, Play
promotion and App Review submission only ever happen when you run them yourself.

Always run fastlane through Bundler: `bundle exec fastlane …`.

| What | Where |
|---|---|
| App version (single source) | `app-version` in `gradle/libs.versions.toml` |
| Android signing values | `CTL_KEYSTORE_FILE`, `CTL_KEYSTORE_PASSWORD`, `CTL_KEY_ALIAS`, `CTL_KEY_PASSWORD` in `~/.gradle/gradle.properties` (local) or env (CI) |
| fastlane app config (not secret) | `fastlane/.env.default` (committed) |
| fastlane local paths/IDs | `fastlane/.env` (git-ignored; start from `fastlane/.env.example`) |
| Store listings, release notes | `fastlane/metadata/android/<locale>/`, `fastlane/metadata/ios/<locale>/`, `fastlane/screenshots/ios/` — uploaded only with `metadata:true` / `screenshots:true` |

---

## 0. Once per machine

```bash
mkdir -p ~/.secrets/cute-town-life && chmod 700 ~/.secrets ~/.secrets/cute-town-life
bundle install                      # uses the pinned fastlane from Gemfile
bundle lock --add-platform x86_64-linux arm64-darwin   # once, then commit Gemfile.lock
cp fastlane/.env.example fastlane/.env                 # then fill in paths and IDs (no secrets)
bundle exec fastlane doctor         # lists which variables are set (names only)
```

## 1. Google Play (one time)

1. **Upload keystore** (you keep this one; Google keeps the app signing key):
   ```bash
   keytool -genkeypair -v -keystore ~/.secrets/cute-town-life/upload.jks -alias upload \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
   Store the passwords in your password manager, then add to `~/.gradle/gradle.properties`:
   ```properties
   CTL_KEYSTORE_FILE=~/.secrets/cute-town-life/upload.jks
   CTL_KEYSTORE_PASSWORD=…
   CTL_KEY_ALIAS=upload
   CTL_KEY_PASSWORD=…
   ```
   Back up `upload.jks` somewhere other than this machine. If it's lost, Play can reset the upload key, but it takes a support request and a few days.
2. **Create the app** in Play Console with application ID `com.creativegrpcx.cutetownlife`. Play App Signing is on by default for new apps: Google generates and holds the app signing key, and you sign uploads with the key above.
3. **First AAB by hand.** Google requires the app's first bundle to be uploaded in Play Console (the API can't create the first release). Build it with `./gradlew :composeApp:bundleRelease` (or the Release (Android) workflow artifact) and upload it to Internal testing → Create release. Every later upload can go through fastlane.
4. **Service account for uploads:**
   - Google Cloud Console (any project you own) → enable *Google Play Android Developer API* → IAM → Service accounts → create one → Keys → Add key → JSON. Save it as `~/.secrets/cute-town-life/play-service-account.json`.
   - Play Console → Users and permissions → Invite new users → the service account's e-mail → App permissions for Cute Town Life only: *Release to testing tracks*; add *Release to production…* only if you'll promote with fastlane, and *Manage store presence* only if you'll upload listings. It can take up to a day before the account works.
   - `PLAY_JSON_KEY_FILE=~/.secrets/cute-town-life/play-service-account.json` in `fastlane/.env`.
5. Until the app's first release is published, Play only accepts **draft** releases: use `status:draft` (fastlane) or `release_status: draft` (workflow).

## 2. App Store Connect (one time)

1. **Team ID:** developer.apple.com → Account → Membership details (10 characters). `TEAM_ID=` in `fastlane/.env`. Keep `TEAM_ID` empty in the committed xcconfig.
2. **Bundle ID and app record:** Certificates, Identifiers & Profiles → Identifiers → register `com.creativegrpcx.cutetownlife`; App Store Connect → Apps → New App with that bundle ID.
3. **API key:** App Store Connect → Users and Access → Integrations → App Store Connect API → Team Keys → generate.
   - Role **App Manager** is enough for uploads, TestFlight and submission with **match** signing.
   - Role **Admin** is needed for `IOS_SIGNING=api` (cloud-managed signing: Xcode creates the distribution certificate and profile with the key).
   - Download the `.p8` (only possible once) to `~/.secrets/cute-town-life/AuthKey.p8`; note the Key ID and Issuer ID → `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_PATH` in `fastlane/.env`.
4. **Signing** (`IOS_SIGNING` in `fastlane/.env.default`):
   - `api` (default): nothing else to set up.
   - `match`: create an empty **private** repo (e.g. `certificates`), then
     ```bash
     bundle exec fastlane match init          # choose git, paste the repo URL → MATCH_GIT_URL
     bundle exec fastlane match appstore      # creates cert + profile, asks for MATCH_PASSWORD once
     ```
     Keep `MATCH_PASSWORD` in your password manager. For CI create a fine-grained PAT with read-only *Contents* on that repo, then `echo -n "your-github-user:PAT" | base64` → `CTL_MATCH_GIT_BASIC_AUTHORIZATION`.
5. **Version in Xcode:** the app target must take its version from the generated xcconfig: `Config.xcconfig` has `#include "Version.xcconfig"`, and the target's *Version* / *Build* are `$(MARKETING_VERSION)` / `$(CURRENT_PROJECT_VERSION)` (the default with a generated Info.plist). `./gradlew :composeApp:syncIosVersion` writes the file; the Xcode build fails when it's out of step.

## 3. GitHub (one time)

Create two environments (Settings → Environments): `play` and `app-store`. Add yourself as a required reviewer if you want a second click before any upload job runs, and put the store secrets there. Run these yourself (base64 output goes straight into `gh`, never to the screen):

```bash
gh secret set CTL_KEYSTORE_BASE64 < <(base64 -i ~/.secrets/cute-town-life/upload.jks)
gh secret set CTL_KEYSTORE_PASSWORD            # prompts; paste from the password manager
gh secret set CTL_KEY_ALIAS
gh secret set CTL_KEY_PASSWORD
gh secret set CTL_PLAY_SERVICE_ACCOUNT_JSON_BASE64 --env play < <(base64 -i ~/.secrets/cute-town-life/play-service-account.json)

gh secret set CTL_ASC_KEY_ID --env app-store
gh secret set CTL_ASC_ISSUER_ID --env app-store
gh secret set CTL_ASC_KEY_P8_BASE64 --env app-store < <(base64 -i ~/.secrets/cute-town-life/AuthKey.p8)
gh secret set CTL_TEAM_ID --env app-store
# match only:
gh secret set CTL_MATCH_GIT_URL --env app-store
gh secret set CTL_MATCH_PASSWORD --env app-store
gh secret set CTL_MATCH_GIT_BASIC_AUTHORIZATION --env app-store
```

On Linux use `base64 -w0 FILE` instead of `base64 -i FILE`.

## 4. Gradle wiring (already done by the release-setup skill)

- `settings.gradle.kts`: `pluginManagement { includeBuild("build-logic/release-kit") }`
- `gradle/libs.versions.toml`: `app-version = "1.0.0"` under `[versions]`; `release-kit = { id = "releasekit.app" }` under `[plugins]`. The included build compiles against the catalog's `agp` version.
- The root `build.gradle.kts` declares the Android/KMP plugins with `apply false` (the convention plugin uses the app's AGP).
- App module (`:composeApp`):
  ```kotlin
  plugins { alias(libs.plugins.release.kit) }

  releaseKit {
      secretsPrefix = "CTL"
      appVersionPackage = "com.creativegrpcx.cutetownlife"   // optional: generated AppVersion.NAME / AppVersion.CODE
  }
  kotlin { sourceSets { commonMain { kotlin.srcDir(tasks.named("generateAppVersion")) } } }
  android {
      // no versionCode / versionName / signingConfigs here: the plugin sets them
      buildTypes {
          release {
              isMinifyEnabled = true
              isShrinkResources = true
              proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-release-kit.pro")
          }
      }
  }
  compose.desktop { application { nativeDistributions { packageVersion = releaseKit.numericVersion } } }
  ```
- versionCode is computed: major × 10000 + minor × 100 + patch (1.2.3 → 10203), so minor and patch stay below 100. It is also the iOS build number, so **every upload to either store needs a version bump**. A second TestFlight build of the same version means a new patch version.
- Tasks: `syncIosVersion`, `checkIosVersion`, `generateAppVersion`, `printReleaseVersion`.
- Without all four signing values the release build is unsigned; with only some of them it fails with the missing names. `-Preleasekit.requireSigning=true` (CI) fails when they're absent.

---

## Every release

- [ ] Bump `app-version` in `gradle/libs.versions.toml`, run `./gradlew :composeApp:syncIosVersion`, commit both.
- [ ] Release notes, if you'll upload them: `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and `fastlane/metadata/ios/en-US/release_notes.txt`.
- [ ] Main is green on CI; the iOS build was run on the Mac.
- [ ] **Android → internal:** Actions → *Release (Android)* → Run workflow, tick *upload_internal* (or locally `bundle exec fastlane android internal`). Install from the internal testing link and smoke-test the release build (R8 problems only show at runtime).
- [ ] **iOS → TestFlight:** Actions → *Release (iOS)* → lane `beta` (or locally `bundle exec fastlane ios beta`). Wait for processing, test on a device.
- [ ] **Desktop:** Actions → *Desktop packages*; install each artifact once.
- [ ] Store listing changes: `bundle exec fastlane android internal metadata:true` / `ios release metadata:true` (screenshots with `screenshots:true`). Review the diff in each console.
- [ ] **Promote Android (you, locally):** `bundle exec fastlane android promote to:beta` (closed testing), then `bundle exec fastlane android promote to:production confirm:true rollout:0.1`; raise the rollout in Play Console.
- [ ] **Submit iOS (you):** `bundle exec fastlane ios release submit:true` (reuses the TestFlight build of this version), or the workflow with *submit_for_review* ticked. Release manually after approval (`automatic_release` is off).
- [ ] Tag: `git tag v<version> && git push origin v<version>`; optionally `gh release create v<version>` with the desktop artifacts.

## Troubleshooting

- `versionCode N is not above M` / `Build N … is not above M`: that number was already uploaded. Bump `app-version`.
- `release signing needs …_KEY_ALIAS`: only some of the four signing values are set.
- `Version.xcconfig doesn't match app version`: run `syncIosVersion` and commit.
- Play `403` / "The caller does not have permission": the service account isn't invited to this app yet, or the invite is less than a day old.
- Play "Only releases with status draft may be created on draft app": pass `status:draft` until the first release is live.
- iOS "No Accounts" / "No signing certificate" with `IOS_SIGNING=api`: the API key needs the Admin role.
