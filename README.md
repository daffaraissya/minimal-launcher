# Minimal Launcher

A plain-text, distraction-free Android home screen. Personal use, Android 8.0 and up.

**Install:** open the [Releases](../../releases) page on your phone, download `minimal-launcher.apk` from the newest release, and open it.

| Gesture on Home | What happens |
|---|---|
| Swipe left | News |
| Swipe right | Search all apps |
| Long-press an app | Block it |
| Long-press Phone | Favorite contacts |
| Long-press an empty area | Settings |
| Double tap an empty area | Lock the screen |

Blocking works for apps opened from this launcher. Apps opened from notifications, recents or links are not blocked.

Every push to `main` runs the tests, builds the APK and adds a release. The APK is signed with the debug key in this repo, so keep the repo private: anyone with the key could make an update that your phone accepts.

The typeface is Hanken Grotesk, under the SIL Open Font License (`FONT-LICENSE.txt`).
