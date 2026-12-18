# Anduril for Android

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="150" alt="Anduril, a small forest cobra of bark and leaves with amber gem eyes">
</p>

Anduril for Android is the phone app of [Nod](https://nod.davshn.tech): it opens Nod's real web app in a native window and dresses it in the forest of [Anduril](https://github.com/davshn/anduril-proxy), the desktop mail and calendar assistant.

It is an **open source** app, released under the [MIT](#license) license.

## Features

- **Nod as it is.** The app loads `https://nod.davshn.tech` in a WebView, so you sign in with your authentication token and use your chats, files and connected apps as in the browser. The sign-in stays on the phone between launches.
- **Anduril's forest.** Nod's own design variables take the palette of anduril-proxy: bark and moss for the surfaces, leaf green for the accent. The colors go on before the page draws, so Nod's pink never flashes first.
- **Day and night by the clock.** Like anduril-proxy, the light forest runs from 6:00 to 17:59 and the dark one from 18:00 to 5:59, whatever theme Nod is set to. The system bars follow it.
- **Links that leave Nod** open in the phone's browser: web, mail and phone links only. Nod links from other apps can open here once Android is told to (Settings, Anduril, Open by default); the app shows the whole address and asks before it opens anything but Nod's front page, and leaves one longer than 2,000 characters unopened.
- **A voice widget.** Anduril dozes on the home screen in black and white pixel art, the same idle loop anduril-proxy plays on the desktop, with a pixel microphone at her side. Tapping her opens the app; tapping the microphone opens it and presses Nod's own microphone, so you start talking at once and send the voice message from Nod. The first time, Android asks for the microphone; the app lets only Nod use it.
- **Reply notifications.** Turn on Notifications in Nod's settings and Android asks once for permission; then, while the app is open in the background, the app tells of each reply Nod would tell of in a browser: a new answer in Nod's conversation, or a bot's new reply. One notification stays for each conversation, the newer taking the older's place, and tapping it opens the bot or the message. None shows during Nod's quiet hours, while the app is on screen, or while Nod's notifications are off on the phone. Chromium stops Nod's page soon after the app leaves the screen, so the app listens to Nod's event stream itself: while Android lets the app notify, it keeps a silent "Anduril escucha a Nod" notification on, a foreground service that holds that connection and the network Android 15 otherwise takes from an app in the background. Your sign-in goes with those requests to Nod only, and a redirect is never followed. Take the notification permission away to turn it off. A closed app shows none: Nod has no push of its own.
- **Back after the network.** Android 15 takes the network from an app a few seconds after it leaves the screen, and while the phone sleeps. When Nod failed to load in that time, its page or its account and chat, the app loads it again once the network is back, checking every 10 seconds while it is on screen.
- **Files** can be attached from the phone's file picker, and files Nod offers download to the phone's Downloads folder; your sign-in goes with the request to Nod only, never to another site a download redirects to. With notifications allowed, a download shows how far it is and tapping it when done opens the phone's downloads; it stops if Android closes the app. Downloads from other sites open in the browser.

## Installation

Build a signed release APK and install it on a phone with Android 10 or later. Install the release build on a phone you use: a debug build lets any computer the phone trusts over USB read your Nod sign-in.

Create your signing key once, outside version control:

```sh
keytool -genkeypair -v -keystore anduril.jks -alias anduril -keyalg RSA -keysize 4096 -validity 10000
```

Name it in a `keystore.properties` file at the root of the repository (git ignores it and the key):

```properties
storeFile=anduril.jks
storePassword=...
keyAlias=anduril
keyPassword=...
```

Then build and install:

```sh
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Without `keystore.properties` the release build comes out unsigned and Android refuses to install it.

## Development

The app is a single activity in Kotlin with no UI toolkit beyond the WebView.

| Path | What it holds |
| --- | --- |
| `app/src/main/assets/page/skin.css` | Nod's variables mapped to Anduril's palette, for day and night |
| `app/src/main/assets/page/skin.js` | Adopts the styles at document start |
| `app/src/main/assets/page/theme.js` | Keeps Nod's `data-theme` on the clock's theme |
| `app/src/main/assets/page/voice.js` | Presses Nod's microphone button when the widget asks |
| `app/src/main/assets/page/notify.js` | Gives Nod a browser `Notification` that follows Android's permission, and tells the app whether Nod's notifications are on |
| `app/src/main/assets/page/heal.js` | Tells the app when Nod's account or chat failed to load and never loaded since |
| `app/src/main/java/.../Healing.kt` | When the app loads a stuck Nod again |
| `app/src/main/java/.../NodListener.kt` | The foreground service that listens to Nod and shows its replies, and `Listening.kt` when it runs and notifies |
| `app/src/main/java/.../NodStream.kt` | Reads Nod's event stream and state with the sign-in for Nod alone |
| `app/src/main/java/.../Replies.kt` | Which states hold a new reply, and Nod's quiet hours |
| `app/src/main/java/.../Alerts.kt` | What the page hears of Android's permission, and where a tap on a reply goes |
| `app/src/main/java/.../VoiceWidget.kt` | The home screen widget, which opens the app through the private `VoiceEntry` alias |
| `tools/pixel-widget.ps1` | Rebuilds the widget's pixel-art frames from anduril-proxy's idle video (needs ffmpeg) |
| `app/src/main/java/.../Forest.kt` | The day hours and the ground colors behind the page |
| `app/src/main/java/.../PageScript.kt` | Builds the one script the WebView runs on Nod |
| `app/src/main/java/.../Links.kt` | Which addresses stay in the app |
| `app/src/main/java/.../Downloads.kt` | Follows a download's redirects, with the sign-in for Nod alone |

Run the unit tests and build:

```sh
./gradlew test assembleDebug
```

Debug builds (`./gradlew assembleDebug`) can be inspected from a computer at `chrome://inspect`; keep them to the emulator or a test sign-in.

## License

[MIT](LICENSE) © Davshn
