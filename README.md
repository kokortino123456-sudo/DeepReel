# DeepReel

Reels, but for facts. A full-screen vertical feed you swipe through, where every reel is something worth knowing, with a photo, a source and an optional voice that reads it to you.

## Download

Every push to `main` is built by GitHub Actions. Get the newest APK here and open it on your phone:

**https://github.com/kokortino123456-sudo/DeepReel/releases/latest/download/DeepReel.apk**

Each build is signed with the same key (`app/signing.jks`), so a new build installs as an update over the old one and keeps your saved reels.

## How it works

| | |
|---|---|
| **Swipe** | Up for the next reel. The feed keeps loading as you go and doesn't repeat what you've seen. |
| **Save** | Double-tap anywhere, or tap the heart. Saved reels live in the Saved tab, on your phone only. |
| **Listen** | Tap the speaker. Like sound on Reels, voice stays on as you swipe, with a slow zoom on the photo and a progress bar. Optional: swipe on by itself when it finishes. |
| **Source** | Opens the Wikipedia article behind the reel (or a Wikipedia search for library facts). |
| **Share** | Sends the fact and its link to any app. |

## Where the facts come from

Out of every 8 reels the feed aims for about 4 from Wikipedia, 2 AI-written and 2 from the built-in library, skipping any source you've switched off. Every card says which source it came from.

- **Wikipedia (live).** Articles that Wikipedia's editors rated *Good* or *Featured*, filtered by your topics with Wikipedia's `articletopic:` search, at a random spot in the results. The article's opening becomes the reel, with its lead photo. When History is in your feed, "On this day" events are mixed in.
- **Built-in library (offline).** 263 hand-picked facts in [`app/src/main/assets/facts.json`](app/src/main/assets/facts.json), across 10 topics. If you have no internet, the feed falls back to these so it never stalls. `tools/check_facts.py` checks the file on every build.
- **AI-written (your key).** Facts written by Gemini, Claude or any OpenRouter model, on your own API key (Settings). Each AI fact names the Wikipedia article that backs it up, which DeepReel looks up for a photo and a **Check** link. AI cards are always labelled in amber, because AI can get things wrong.

Topics: Space, Nature & animals, History, Science, Earth & places, Human body, Food & drink, Art & culture, Math, and Technology split into Military tech, IT & software, Medical tech, Engineering & development and Other tech. Pick none to get all of them.

## Building

The app is Kotlin + Jetpack Compose (min Android 8.0). Photos load with Coil, voice uses the phone's own text-to-speech. There's no server and no account: settings, saved reels and your AI key stay on the phone.

GitHub Actions (`.github/workflows/build.yml`) checks the fact library, runs `gradle assembleRelease` and, on `main`, publishes the APK as the latest release. To build locally you need JDK 17, Gradle 8.11 and the Android SDK.

## Credits

Wikipedia text and images are by Wikipedia contributors, under CC BY-SA and other free licences; each reel links to its article. Font: [Barlow](https://github.com/jpt/barlow), SIL Open Font License (`tools/Barlow-OFL.txt`).
