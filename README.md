# App Privacy (Android)

Pick apps like WhatsApp, and they are blurred whenever they are open.

- Blur is applied **per app**: you choose which apps, and everything else is left alone.
- Touches pass through the blur, so the app still works underneath.
- **Hold the eye button** on the right edge of the screen to peek. Let go and the blur comes back.
- Android 12+ gives a real blur. Older versions use a dark cover.
- A pause switch turns everything off without losing your list.

## Get the APK without installing anything (GitHub)
1. Create a new **private** repository on GitHub and upload everything in this folder, including the hidden `.github` folder.
2. Open the **Actions** tab, choose **Build APK**, and press **Run workflow**.
3. After about 5 minutes, open the finished run and download **app-privacy-apk**. Unzip it to get `app-release.apk`.
4. Copy it to the phone and install it. Allow "install unknown apps" when asked.

### Share it with others
Every build also creates a **Release**: on the repository's main page, open **Releases** on the right and click the newest one. The `AppPrivacy.apk` file there has a download link.
- **Private repo:** only people you invite (Settings, Collaborators) can open the link.
- **Public repo:** anyone with the link can download it. The app contains no secrets, but make it public only if that is what you want.

## Build it yourself
You need Flutter and the Android SDK.

```bash
flutter create --org com.internal --project-name appprivacy --platforms android appprivacy
python3 setup_android.py appprivacy
cd appprivacy
flutter run                      # on a connected phone
flutter build apk --release      # APK in build/app/outputs/flutter-apk/
```

## First run
1. Open the app and tap **Open Accessibility settings**, then turn on **App Privacy**.
2. On Android 13 and newer, an installed APK may show the switch greyed out. Open Settings, Apps, App Privacy, tap the three dots and choose **Allow restricted settings**, then try again.
3. Switch on the apps you want blurred.

## How it works
`PrivacyService.kt` is an Android accessibility service. When the front app changes it checks the app's package name against your list. If it matches, it draws a full-screen blur window (type `TYPE_ACCESSIBILITY_OVERLAY`, so no "draw over other apps" permission is needed). The code reads nothing else from the screen. The release build asks for no internet permission, and the list is stored on the phone only.

## Limits
- **Android only.** iOS does not let one app draw over another.
- It blurs a whole app, not single chats or contacts inside it.
- The Accessibility permission is powerful, and Google Play restricts it. Use this for internal installs (APK or your device-management tool), not a public Play listing.
- Some phone makers switch off window blur. Then you get the dark cover instead.
- The eye button covers a small part of the right edge while a protected app is open.
- It was written without being run on a device. Expect a round of fixes on the first build.
