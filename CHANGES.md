# Changes against upstream

Modified version of [DrKLO/Telegram](https://github.com/DrKLO/Telegram) 13.4.6 (7421), GPLv2.
Files were changed in December 2026. The exact list is the diff against upstream commit `4a0740d`.

## Unreleased

Added
- Each account has its own password; the app passcode is removed (an existing one becomes the password of the accounts it protected). Locked accounts can also be hidden. Panic password, locked and hidden chats.
- Ghost mode switches (read receipts, online, typing, stories, voice messages).
- Messenger mode (Private Chats and Groups tabs only) and Private mode.
- Option to lock the app when the screen turns off.
- EXIF and GPS removal from images sent as files.
- Optional: neutral notifications, hidden content in recent apps, calculator icon, call confirmation, media cache wipe on unlock, no link previews.
- Switches that hide stories, AI features and Premium, Stars and gift offers.
- Material Design 3 theme with dynamic colors.
- Wavy playback bar in the video and music players.
- Chat list: larger avatars, unread chats stand out with a heavier name and brighter preview.

Changed
- Package id is `app.hidegram`, with its own name and icon.
- `api_id` / `api_hash` and the release signing key are read from `local.properties`; the build stops without them.
- Media, cache and media keys are kept in the app's internal storage.
- System notification channels no longer show account or chat names.
- Profile opens from an avatar button in the main header; the Settings tab lists settings only.
- Translation uses only Telegram's servers.
- In-app browser history is not kept while any account has a password.
- Maps use OpenStreetMap (osmdroid) instead of Google Maps.
- Turning a protection off in the mod settings asks for the password.
- Blur and glass effects are off.

Removed or turned off
- Sponsored messages and promo blocks.
- Google push (FCM), Firebase App Indexing, Firebase phone number verification, Telegram's Firebase project config in the app module.
- In the release manifests used for the APK: Google Maps key, call log access and Google service permissions.
- Telegram launcher icons.
