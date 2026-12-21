# Build YourTube

The source starts from SmartTube 32.99 at c056940aa7074b767f610992f6b4c1b0c6f49c24, with a modified MediaServiceCore based on 7fb6662bf655696d34906db906a0a3f766f5d934 and SharedModules at 3ba376dd50714984705314680d9a28a24c06a96d. Upstream notices are in [notices](notices) and the app assets.

## Requirements

Use JDK 17, Python 3.9 or later, Android SDK Platform 34 and Build Tools 35.0.0. Set ANDROID_HOME to your SDK and JAVA_HOME to your JDK. The wrapper supplies Gradle. Start with a Git clone so the pinned submodule is available.

~~~sh
git clone --recurse-submodules https://github.com/cantwalkwontrun/YourTube.git
cd YourTube
python prepare_sources.py
./gradlew :smarttubetv:assembleStstableRelease
~~~

For Android phones, run `./gradlew -PyourtubeMobile :smarttubetv:assembleStstableRelease`. Mobile APKs go to `smarttubetv/build/mobile/outputs/apk/ststable/release`. Run the TV and mobile builds sequentially because they share build outputs.

On Windows, run the last command with .\gradlew.bat. For an existing clone, run git submodule update --init SharedModules first.

The Python step applies [the storage fixes](shared-storage.patch) to the pinned SharedModules checkout. The three modified Java files in that submodule are expected. Running the step again keeps the existing fixes.

It also downloads nine unchanged Kotlin client files from a pinned MediaServiceCore commit and verifies each SHA-256 against [the manifest](upstream-sources.json). It refuses to overwrite an edited file. These files are ignored by Git and are required to compile. Upstream account test captures and developer-specific publishing configuration are excluded.

The APKs are written to smarttubetv/build/outputs/apk/ststable/release. Sign your own builds with your own Android key. Android requires matching signatures for updates. Use a separate test device or application ID for local builds if you already have a published build installed.

Build-YourTube.ps1 is for the release maintainer. It checks the certificate and expects a local Windows-protected password and keystore. Neither is needed for an unsigned build. Keep private keys outside the checkout.

## Tests

[TV controls and tests](TV-CONTROLS.md) describes the offline PowerShell checks, including the separate Java 8 runtime used by Robolectric. Run Test-YourTubeRelease.ps1 after caching dependencies. Casting, live playback and microphone behaviour also depend on the Android device and external services.

## Branding

Generated launcher and banner assets are included. To edit the artwork, use the files in branding with Node.js, Segoe UI and npm ci --ignore-scripts, then run node render.cjs from that directory.
