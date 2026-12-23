# hidegram

Unofficial Telegram client for Android with a focus on privacy, a fork of [DrKLO/Telegram](https://github.com/DrKLO/Telegram) 13.4.6 (7421).
Not affiliated with or endorsed by Telegram. It uses the Telegram API.

What differs from the official app: [CHANGES.md](CHANGES.md).

## Know the limits

- Hiding accounts and chats protects from a person holding your unlocked phone. It does not protect from forensic extraction:
  the message database and session keys on the phone are not encrypted by the app, same as in the official client.
- The app's network traffic has not been independently captured and checked yet. Some Google libraries are still included.
- There is no Google push. Messages arrive over a background connection, so the app must be excluded from battery optimisation.
- Maps load from OpenStreetMap servers when you open a map. If Telegram is blocked on your network, server addresses are looked up
  through Google and Cloudflare DNS, as in the official client.

## Build

Only the `TMessagesProj_App` module (arm64) is maintained. The Huawei, HockeyApp, Standalone and Tests modules and the `Dockerfile`
come from upstream unchanged and are not used for hidegram.

You need JDK 17, Android SDK 36 with build-tools 36.0.0, NDK 27.2.12479018 and CMake 3.22.1.

1. Clone this repository with its submodules (`--recursive`), or run this in an existing clone:
   ```bash
   git submodule update --init --recursive --depth=1
   ```
2. Get your own `api_id` and `api_hash` at https://my.telegram.org. Do not reuse someone else's.
3. Create `local.properties` in the project root. It is ignored by git: never commit it.
   ```properties
   sdk.dir=/path/to/android/sdk
   SAFEGRAM_APP_ID=your api_id
   SAFEGRAM_APP_HASH=your api_hash
   ```
4. Test build, package `app.hidegram.beta`:
   ```bash
   ./gradlew :TMessagesProj_App:assembleAfatDebug
   ```
   It is signed with upstream's public dummy key (`TMessagesProj/config/release.keystore`), which anyone can use. Do not distribute it.
5. Release build, package `app.hidegram`. Create your own key and keep it outside the repository:
   ```bash
   keytool -genkeypair -keystore /path/to/release-key.jks -alias release -keyalg RSA -keysize 4096 -validity 10000
   ```
   Add it to `local.properties` (the store and the key must have the same password):
   ```properties
   HIDEGRAM_KEY_FILE=/path/to/release-key.jks
   HIDEGRAM_KEY_ALIAS=release
   HIDEGRAM_KEY_PASSWORD=your password
   ```
   ```bash
   ./gradlew :TMessagesProj_App:assembleAfatRelease
   ```
   Without these three lines the release build stops with an error.

If you publish your own fork, change `APP_PACKAGE` in `gradle.properties`, the app name and the icon, and follow Telegram's
[rules for API clients](https://core.telegram.org/api/terms).

## License and credits

GNU GPL v2, see [LICENSE](LICENSE). The source files of the original app state "GPL v. 2 or later"; the files added here are under the same terms.

- [Telegram for Android](https://github.com/DrKLO/Telegram) by Nikolai Kudashov and contributors: the app this fork is based on.
- [MonoGram](https://github.com/monogram-android/monogram): source of some interface ideas. No code was taken from it.
- [osmdroid](https://github.com/osmdroid/osmdroid) (Apache 2.0) and map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.
- Other bundled libraries keep their own licenses, see their folders and submodules.
