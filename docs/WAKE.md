# Experimental wake monitoring

The optional debug build uses local inference. No microphone data is uploaded.

| Component | Evidence | Bytes |
|---|---|---:|
| [English GigaSpeech Zipformer 3.3M](https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2) | int8 encoder, decoder, joiner and tokens.txt from archive | 5,253,530 |
| SentencePiece model | bpe.model from same archive | 244,837 |
| [sherpa-onnx 2.0.4](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4) | static ONNX Runtime AAR, extracted arm64-v8a JNI library | 26,528,000 |

The archive README declares Apache License 2.0 for the converted English
weights and identifies GigaSpeech XL training. The [engine](https://github.com/k2-fsa/sherpa-onnx)
is Apache-2.0. The [ONNX Runtime](https://github.com/microsoft/onnxruntime)
is MIT. The model grant does not grant rights to redistribute the training
corpus or test recordings. Neither belongs in Orion. Keep native experiments
local pending a full transitive binary notice and training provenance review.
Hashes from local measurement, with AAR matched to release metadata:

- Model archive SHA-256 f170013b4716e41b62b9bfd809687c207cef798ef9bc6534d524e17af9b6561a
- Static AAR SHA-256 0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087

An ARM64-only prototype is plausible under the size cap. Extracted component
sizes do not establish installed footprint or accuracy. Never ship multiple
ABIs or float weights just because they occur in the download. Custom wake
remains blocked until physical detection, false positives, battery, license
review and installed size pass. No phone test is implied by the desktop audit.

## Reproduce the tokenizer check

With owner approval for public downloads, run `scripts/prepare-wake --download`.
Thereafter run `scripts/prepare-wake` offline to verify both files and regenerate
ignored assets. Use JDK 17 and run
`./gradlew --offline -PorionWake=true :app:testDebugUnitTest --tests '*ModelTest'`.
The scored segmentation matched all nine upstream token sequences. This is
a text encoding test only. Keep both downloaded archives and derived artifacts
in ignored .tools/kws. The normal build uses no candidate artifacts.

## Local preview build

After the approved download, run `scripts/check-wake-build` to recheck the
archives, build both paths sequentially, run JVM tests and lint, check service
bindings and verify the APK asset lists. The last debug APK includes the ARM64
evaluation runtime. Install it only with device consent. Running scripts/reload
without the experimental flag rebuilds the standard app.

Open Settings → Assistant. The standard version displays the unavailability message.
The evaluation panel accepts one to three English words, 5–48 letters and
spaces overall, 2–18 letters per word and at least one vowel or Y per word.
This filter rejects several generic commands but cannot establish phonetic
uniqueness. Choose a distinctive phrase. Preview is local. Permission dialogs
never start capture automatically. Tap Preview again after granting access.
The detector processes 16 kHz mono audio in 100 ms blocks, single-thread
inference and bounded Kotlin buffers. Stop or leave to cancel. No enrollment
recording is made. Timeout leaves the last selection unchanged.

The runtime adds stream keywords to its base graph. Orion uses separate
result labels for the base phrase and the selected phrase. Only the selected
label can succeed. On success, store the effective text in private preferences.
Reset removes the stored value. Re-test the original and new phrase after
each change. Physical old-phrase rejection and accuracy remain unverified.

## One-shot experimental monitoring

Preview the displayed phrase first. A successful match saves it. The separate
Start button requires the saved phrase, an activity with focus, microphone
consent, notifications enabled and a visible notification channel. After a
permission dialog, tap Start again. Press Home to leave monitoring active.
Use Stop in the notification or the Assistant screen. Returning to the command
screen, dismissing the notification, a silenced recorder, or a call interrupts
monitoring. A notification visibility check runs only during the opt-in session.

Detection ends capture and offers a private notification for 20 seconds.
Tap to open Orion and unlock as needed. Tap Speak to begin a new command.
A wake match never authorizes an action. No activity launch from background,
microphone restart or persistent listening flag is used. The separate reboot
shortcut only posts a notification.
If Android suspends or kills Orion, reopen it and use the manual path.
The prototype uses the software detector. No hardware hotword support is assumed.

## Synthetic Realme benchmark

After preparing the pinned model and setting JAVA_HOME to JDK 17, use
`scripts/make-wake-fixtures` (eSpeak NG and FFmpeg), then run
`./gradlew --offline --configuration-cache -PorionWake=true :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`.
With explicit device approval run `scripts/run-wake-benchmark`. It verifies
the synthetic test assets and package isolation, updates the prototype,
installs a separate temporary test APK, runs the shared native engine on the
Realme and removes only that test APK. No microphone, saved phrase, notification,
contact or network is needed. The command stops any active Orion session.

Each phrase has 30 eSpeak variations from three voices, five rates and two
pitches. Each has a repeat with deterministic additive Gaussian noise (0.01
standard deviation on normalized samples). Controls use the other phrase and
30 clips drawn from ten unrelated utterances. Samples include silence padding.
The reset check reopens the default stream after the custom stream. It does
not exercise the UI. Instrumentation success means the measurement ran,
not that recognition met its threshold. These are synthetic tests, not
independent speakers, standby measurements or real microphone acceptance.

## Manual acceptance checks

Keep aggregate counts only. Leave out recordings, transcripts and personal
phrases. Record the phone, OS version, build and power-saving mode.

1. With the phone unlocked, optionally select Orion in Android's assistant
   settings. Invoke the gesture and check that Orion opens without recording.
2. Preview Orion, stop mid-preview, then retry. Repeat for Blue Planet.
   After a successful change, start monitoring and say the old phrase first.
   Verify the old phrase does nothing and the new phrase ends capture.
   Reset, preview Orion again and repeat with the phrases reversed.
3. Check notification Stop after Home and after locking. Check the microphone
   indicator clears. Repeat with the screen off and verify that opening the
   result still requires unlock. Record any OS interruption.
4. Count hits in at least 30 attempts per phrase in quiet and again in typical
   room noise. Restart the one-shot monitor for each attempt. The quiet goal
   is at least 27/30. Count unintended triggers over one hour of ordinary
   speech or TV without the phrases. Restart after each trigger and exclude
   downtime. The goal is zero.
5. Compare two unplugged eight-hour screen-off runs under matched conditions,
   one without monitoring and one with monitoring. Record starting and ending
   charge and interruptions. Subtract baseline drain from monitored drain.
   The goal is at most three additional percentage points. A monitor that
   stops early invalidates the comparison.

Repeat on Android 12 and 14 or newer. Keep manual activation available while
any release gate is open.

## Separate hands-free English experiment

The same debug assets also support a streaming command decoder. This mode
uses the selected assistant, skips keyword detection and pauses while locked.
Start it explicitly from Assistant. See [setup](../README.md#background-access).
The wake phrase preview is independent and is unnecessary for this mode.

To evaluate the decoder with synthetic audio on an authorized test phone,
use eSpeak NG, FFmpeg and the prepared ARM64 build above. These commands
update the debug app, install a temporary test APK and remove the test APK.
They do not turn on the microphone or execute recognized commands.

```sh
scripts/make-command-fixtures
./gradlew --offline -PorionWake=true :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest
scripts/run-wake-benchmark commands
```

Compare each transcript to the fixture text. A successful instrumentation
exit only means decoding finished. Separately test actual speech after Home,
pause on lock, resume on unlock, notification Stop and background launch.
Avoid private names and numbers. Never complete a call for a test.
