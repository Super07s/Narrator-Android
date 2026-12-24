# Narrator for Android

Narrator reads any text on your tablet or phone aloud. You can select text in any app and choose **Narrator**. For text you can't select, like some story sites, games and pictures, you can pick it straight off the screen. While it reads, the sentence and the word being spoken are highlighted.

It uses natural voices: a free voice that runs on your device, or expressive Gemini and Grok voices with your own key. It's the Android version of the [Narrator browser extension](https://github.com/Super07s/Narrator-Extension) and [Narrator for PC](https://github.com/Super07s/Narrator-PC).

## Install

1. On your tablet or phone, open **[Releases](https://github.com/Super07s/Narrator-Android/releases/latest)** and download `Narrator-Android-<version>.apk`.
2. Open the download. If Android asks, allow your browser (or Files app) to **install unknown apps**, then tap **Install**.
3. Open **Narrator** and follow the three setup steps:
   - **Floating player:** allow Narrator to *display over other apps*.
   - **Pick text off the screen:** go to **Settings → Accessibility**, find **Narrator** (under *Downloaded apps* or *Installed apps*) and turn it on.
   - **Notification:** allow it, so you get play and pause while Narrator reads.

**Android says the accessibility option is a "restricted setting"?** Android does this for apps that aren't from the Play Store:

1. Go to **Settings → Apps → Narrator**.
2. Tap **⋮** in the top right, then **Allow restricted settings**.
3. Turn Narrator on under Accessibility again.

Needs Android 8 or newer. Picking text off the screen needs Android 11 or newer.

## Use it

| To | Do this |
|---|---|
| Read text you can select | Select it, then choose **Narrator** in the menu that pops up. In some apps it's under **⋮**. |
| Read from the Share button | Share text from any app and pick **Narrator**. |
| Read text you can't select | Tap the **accessibility button**, the **Pick text** tile in Quick Settings, or the pick button on the player. The screen freezes and your device finds the words. Tap the first word, then the last word, or drag a box around the text. |
| Read what you copied | Open Narrator and tap **Read what I copied**. |

When you pick text off the screen, Narrator stays in the same column, so a menu or sidebar next to the text isn't read out.

### The player

- It floats over your apps. Drag it by its top bar.
- The **↘** button shrinks it to a small pill, and the arrow on the pill opens it again.
- Play, pause and close are also in the notification.
- There are five looks: **Classic**, **Quest Log**, **Tape Deck**, **Expressive** and **Dot Matrix**. Change them in **Settings → Player look**.

### Quick Settings tile

Swipe down twice, tap the **pencil** (edit), and drag **Pick text** into your tiles. After that, picking text is two swipes and a tap away.

## Voices

| Voice | Cost | Notes |
|---|---|---|
| **Free voice** (Kokoro) | Free | Runs on your device. The first time, it downloads the voice model (a few hundred MB, so Wi-Fi is best). |
| **Gemini** | Free tier, then paid | Expressive. Needs your own key from [Google AI Studio](https://aistudio.google.com/apikey). |
| **Grok** | Pay as you go | Expressive. Needs a key and credits from the [xAI console](https://console.x.ai). |

Add keys in **Narrator → Settings and voices**. To switch voices, use the voice button at the top of the player. The **Spending** panel shows what you've used and lets you set a monthly budget.

## Updating

When a new version is out, Narrator says so on its home screen and in **Settings → Updates**. Tap **Download update**, open the file, and tap **Update**. Your voices, keys and settings are kept.

## Privacy

- **Your keys:** they're stored only on your device, in Narrator's private storage, and sent only to Google or xAI.
- **The free voice:** it runs entirely on your device.
- **Gemini and Grok:** they receive only the text you ask Narrator to read.
- **Picking text off the screen:** Narrator takes a picture of the screen only when you pick text. It finds the words on your device and never uploads the picture.
- Narrator has no account, no tracking and no server of its own. To check for updates, it asks GitHub for the newest version number.

## Troubleshooting

- **Narrator isn't in the selection menu.** Some apps show it under **⋮** or **More**. Sharing the text to Narrator works too. For apps that block selecting altogether, pick the text off the screen.
- **The player doesn't appear.** Open Narrator and check the **Floating player** step is **On**.
- **Pick text does nothing, or the tile opens Narrator.** Turn on **Pick text off the screen** in Narrator's setup steps. Android turns accessibility services off after some updates, so check it again after one.
- **The highlight is in the wrong place.** The page moved after you picked the text. Pick again, or turn the highlight off in Settings.
- **The free voice is slow.** The first reading downloads and prepares the model. On older phones, Gemini or Grok may be quicker.

## Building it yourself

GitHub Actions builds the app on every push (see `.github/workflows/build.yml`). To build on your own computer, you need Android Studio, or the Android SDK with JDK 17 and Gradle 8.11:

```bash
gradle assembleRelease        # app/build/outputs/apk/release/app-release.apk
gradle testDebugUnitTest      # tests for the pick logic
```

How it's put together:

- `app/src/main/java/…/Narrator.kt` runs the show: the player, reading, picking and the highlight.
- `PlayerWindow.kt` is the floating player window. `WebHost.kt` runs the pages, serves the app's files, and makes Gemini and Grok requests for the voice engine.
- `NarratorAccessibility.kt` takes the screen picture when you pick. `Ocr.kt` finds the words using ML Kit, on the device. `PickLogic.kt` works out which words you picked, in reading order. `Overlays.kt` draws the pick screen and the highlight.
- `app/src/main/assets/web/` holds the player, voice engine and settings page, shared with the browser extension (copied in by `tools/sync-ext.js`), plus `shim.js`, which stands in for the browser's extension API, and the home screen.

To publish a new version:

1. Raise `narratorVersion` and `narratorCode` in `app/build.gradle.kts`.
2. Add a `## <version>` section to `CHANGELOG.md`.
3. Push a tag such as `v1.0.1`. GitHub builds the signed app and publishes the release.

## Licence

Narrator's own code is under GPL-3.0-or-later, with permission to combine it with Google ML Kit. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
