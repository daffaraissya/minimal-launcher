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

Blocking works for apps opened from this launcher. Apps opened from notifications, recents or links are not blocked.

## Security

- The only permission that reaches outside the app is internet access, for the news page. Connections are HTTPS only.
- No accessibility, SMS, notification, contacts, location or storage access. Favorite contacts are picked one at a time.
- No accounts, ads, analytics or tracking. Your settings stay on your phone, apart from Android's own backup.

Every push to `main` runs the tests, builds the APK and adds a release. It is signed with the key in the `SIGNING_KEY` repository secret. Without that secret, the build still runs but nothing is released.

## Updates

The app looks for a newer release about twice a day and shows "Update ready" on Home. Tap it to download, then open the file and confirm. It installs over the old version and keeps your settings. This needs the repo to be public.

The typeface is Hanken Grotesk, under the SIL Open Font License (`FONT-LICENSE.txt`).
