# Orion for Android

**Type a command, tap Speak, or use your Android assistant gesture.** Orion
handles common phone tasks locally, with English, Hindi, Urdu and Hinglish
commands. No account, ads, analytics or conversation history.

**Android 12+** · Kotlin · Apache 2.0 · Direct APK distribution · 0.1.2 preview

[Build and install](#build-and-install) · [First steps](#first-steps) ·
[Background access](#background-access) · [Privacy](docs/PRIVACY.md) ·
[Contributing](#contributing)

## Download Orion

[**Download Orion 0.1.2 APK**](https://github.com/aftab-exr/orion-android/releases/download/v0.1.2/orion-0.1.2.apk) ·
[Release notes and SHA-256](https://github.com/aftab-exr/orion-android/releases/tag/v0.1.2)

This signed prerelease runs on Android 12 or later. Open the APK on your
phone and follow Android’s installation prompts. If you allow installation
from your browser or file manager, you can turn that permission off afterward.
An existing debug install uses a different signature and cannot be upgraded
in place. Uninstalling it removes Orion’s preferences.

The standard APK uses Android’s offline speech provider. It excludes
hands-free listening, wake detection and direct Wikipedia requests.
Developers can build the experimental version from the source below.

## What you can do

| Try typing | What happens |
|---|---|
| `25 + 17` | Shows **42** using local arithmetic. |
| `What time is it?` · `Aaj ki date kya hai?` | Reads the device clock or date. |
| `Battery kitni hai` · `बैटरी कितनी है` · `بیٹری کتنی ہے` | Shows the battery level. |
| `Open Calculator` · `YouTube kholo` | Opens a matching installed app or asks you to choose. |
| `Turn on Wi-Fi` · `Bluetooth band karo` | Offers the Android settings screen. You operate the switch. |
| `Call Ahmed on speaker` | Lets you review the number. Choose speaker on the system call screen. |
| `What is Saturn?` · `Search for Android development` | Shows the topic for review before any external search. |
| `Stop` · `रुको` · `رکو` | Cancels the current command. |

Orion recognizes a limited command grammar. It does not run a general-purpose
chat model. Available apps, voice packs and Android controls vary by device.

## Build and install

Use Git, JDK 17, Android SDK command-line tools, SDK platform 36, Build Tools
36.0.0 and USB ADB. The repository includes a pinned Gradle wrapper. No
Android Studio, emulator, Play Services dependency or API key is required.

1. Clone the repository. Set `JAVA_HOME` to your JDK and `ANDROID_HOME` to
   your SDK, or put `sdk.dir` in an untracked `local.properties`.
2. Build the standard debug APK. The first build downloads Gradle and
   dependencies. The project uses one worker and a 1,536 MiB Gradle heap.

   ```sh
   git clone https://github.com/aftab-exr/orion-android.git
   cd orion-android
   ./gradlew :app:assembleDebug
   ```

3. Enable USB debugging on a physical Android phone, connect it and accept
   the authorization prompt. Replace `SERIAL` with the selected device ID.

   ```sh
   adb devices -l
   adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
   adb -s SERIAL shell am start -W -n com.aaftab.orion/.MainActivity
   ```

If Android reports a signing mismatch, use the same signing key as the
installed build. Uninstalling deletes the app’s private preferences.

## First steps

1. Pick a language and tap **Continue**. English is the default.
2. Type `25 + 17` and tap **Run**. Tap **Clear** to dismiss the answer.
   Typing requires no microphone permission.
3. To try speech, tap **Speak**, grant microphone access if you choose,
   wait for **Listening**, then say a command. Tap **Stop** to cancel.
4. Open **Settings** to change language, enable **Read answers aloud**,
   reduce motion, inspect permissions or check offline voice support.
   Use **Done** to apply a language change.

| Mode | Interface | Preferred recognition locales |
|---|---|---|
| English | English | en-IN, en-US |
| Hindi | हिन्दी | hi-IN |
| Urdu | اردو · right to left | ur-IN, ur-PK |
| Hinglish | English | en-IN, hi-IN, en-US |

Standard voice input needs Android's on-device recognition service and compatible
language packs. Spoken local answers need an offline TTS voice. If either is
missing, use text. Mixed-language recognition depends on the installed engine.

## Background access

### Hands-free English commands (experimental ARM64 debug build)

Use the build commands under **Test wake monitoring on ARM64** below.
For a single command, select English and tap **Speak**. This build tries its
own offline English decoder first. Other languages still use Android.

1. In **Settings → Assistant → Choose assistant**, select Orion and return.
2. Tap **Start hands-free**. If asked, allow microphone access and notifications,
   then tap Start again. Wait for the listening notification and press Home.
3. While unlocked, say “Open Calculator”, “Open YouTube” or “Open Free Fire”.
   A unique Free Fire MAX is the fallback when Free Fire is absent.
   Nearby voices and media can trigger actions. Misrecognition is possible.
   Ambiguous matches need a choice. Calls always require review. Select
   speaker in the phone app if needed.
4. Locking pauses listening. Unlocking resumes it while the session survives.
   Use **Stop** in the notification to end it. Start again after reboot,
   task removal, audio interruption or Android stopping the service.

Android shows its green microphone indicator while Orion listens. Use **Stop**
to release the microphone. For brief microphone use, tap **Speak** for one command.

Hands-free mode disables spoken answers during the session. Tapping **Speak**
ends hands-free mode. Test in a quiet place before relying on the assistant.

### Keep a shortcut after restarting

Open **Settings → Quick access after restart** and allow notifications if
prompted. Press Home. Tap the Orion notification to return to the app.
After a reboot, unlock the phone once so Android can deliver the boot event.
Turn the option off to remove the notification and stop restoring it.

The shortcut needs no continuously running process. It does not listen,
launch a screen at boot or replay commands. If it disappears, reopen Orion
and check Android's notification and battery restrictions. Force-stop and
manufacturer restrictions can prevent delivery. Reboot behavior still needs
physical verification.

### Use the assistant gesture

Open **Settings → Assistant → Choose assistant**. If Android offers Orion,
select it and try your device's assistant gesture while unlocked. Then tap
**Speak** or type. Change the default assistant in Android settings at any time.

### Test wake monitoring on ARM64

The optional debug prototype uses a local English keyword model. Run the
standard build first. The preparation script uses Python 3 to download
pinned public assets and verify their checksums. They are excluded from Git.

```sh
scripts/prepare-wake --download
scripts/check-wake-build
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

1. Open **Settings → Assistant**. Try `Orion` or `Blue Planet`.
2. Tap **Preview and save**. If prompted for microphone access, grant it
   only if you want to listen, then tap again. A match saves the phrase.
3. Tap **Start wake monitoring** while Orion is visible. Allow notifications
   if prompted and tap Start again. Press Home to keep listening.
4. Use **Stop** in the monitoring notification to release the microphone.
   A match ends listening and offers a notification to open Orion.
   Tap **Speak** to start a separate command.

This is one-shot monitoring. Android may interrupt it. It never resumes
microphone capture automatically after a reboot. In a small synthetic test,
the prototype matched 6/30 clean Orion samples and 19/30 Blue Planet samples.
These are not real-world accuracy estimates. See [wake setup and model
licenses](docs/WAKE.md) and [Android microphone restrictions](https://developer.android.com/develop/background-work/services/fgs/service-types#microphone).

## Calls and web search

**Calls.** Use a contact name or type `Call` followed by a number. Contacts
permission is optional. Review the number and choose **Open dialer**.
Direct calling requires a separate permission and confirmation. A real call
may incur charges. Android handles SIM selection and audio routing. Use the
system dialer for emergencies.

**Search.** Check the exact topic before choosing **Search the web**. Your
browser or search app may keep history. Debug builds can optionally retrieve
a short Wikipedia excerpt with a source link. Direct lookup starts off and
requires confirmation for each topic. The release variant has no internet
permission. No voice recording is sent to Wikipedia.

## Privacy and permissions

| Access | Purpose |
|---|---|
| Microphone | User-started voice input or optional wake and hands-free monitoring |
| Contacts and phone | Optional name lookup and confirmed direct calling |
| Notifications and boot completion | Restore the opt-in shortcut after unlock |
| Internet | Confirmed Wikipedia lookups in debug builds only |
| Microphone foreground service | Visible monitoring in the experimental build only |

**Settings → Reset Orion preferences** clears display and voice choices,
first-run acknowledgement, the shortcut and any saved wake phrase. Android
permissions and the assistant role are managed separately. Read the
[privacy guide](docs/PRIVACY.md) and [security policy](SECURITY.md).

## Checks and release builds

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleRelease
scripts/check-locales
scripts/check-assistant
scripts/check-candidate
./gradlew --stop
```

The unsigned review artifact is
`app/build/outputs/apk/release/app-release-unsigned.apk`. It cannot be
installed until signed. The audit checks package identity, permissions,
locales and the 50 MiB size limit. The release excludes experimental
wake assets and direct lookup.

Earlier testing on a Realme 9 Pro+ running Android 14 covered typed commands,
the dialer handoff with a fictional number, language switching, RTL control
order and an opt-in Wikipedia lookup. Android 12 on 4 GB hardware, live
wake reliability, standby drain, offline speech coverage and signed-release
performance still need verification.

## Contributing

[Open an issue](https://github.com/aftab-exr/orion-android/issues) with
your Android version, build variant, a fictional example, expected behavior
and what happened. Keep personal data out of reports. For a pull request,
include a regression test and describe any permission or storage changes.
Report sensitive issues privately using [SECURITY.md](SECURITY.md).

Licensed under [Apache 2.0](LICENSE). See [NOTICE](NOTICE) for credits.
External speech services and experimental models have their own licenses.
