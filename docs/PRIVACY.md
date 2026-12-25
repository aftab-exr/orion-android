# Orion privacy

Orion has no account, ads, analytics or Orion backend. It does
not save audio, transcripts, commands, results, app lists or conversation
history. It disables backup, screen capture and command-field state saving.
It asks keyboards to avoid personalized learning. Keyboard and operating
system policies are independent. Orion does not guarantee RAM erasure.

The private appearance preferences store only the chosen language, whether
first-run guidance was acknowledged, reduced motion, spoken answers and the quick access setting.
They are excluded from cloud backup and device transfer. Direct Wikipedia
access is never saved. Reset Orion preferences in Settings and confirm to
remove these choices and any experimental wake phrase. The next launch
uses English, spoken answers off and the system animation policy. Android
manages microphone, notification, call and contact permissions and the
assistant role separately. Reset does not revoke these permissions.

Speak requests RECORD_AUDIO and starts a short on-device session only when
permission is granted. It does not start when the device boots.
Stop, editing, timeout or leaving the activity cancels audio. Dismissal,
pause and inactivity clear input and answers. No session text goes to logs.
The debug capability check logs capability metadata, never speech content.

In standard builds Android's on-device recognition service processes microphone input. Optional
speech playback sends only the local answer to the default TTS service after
checking for an installed voice that reports no network requirement. These
external services can be proprietary, run separately and have their own
policies. Their asset downloads and storage are separate from Orion. There
is no automatic cloud fallback. Offline audio behavior still needs physical
airplane-mode verification per provider and language.

Other apps opened by Orion control their own data.

## Background shortcut

Quick access is off by default. When enabled, Orion posts a generic shortcut
notification. The system boot event after unlock lets a private receiver
restore it if notifications are allowed. Opening the notification requires a
tap. It contains no command text, contact, wake phrase or recording. The
receiver does not start a service or access the microphone or internet.
Turn off Quick access after restart in Settings to remove the shortcut.

## Public lookup

Direct access is experimental and only debug manifests request INTERNET.
The checkbox starts off and is not saved. Each confirmed request sends
the displayed topic as a title, fixed query options and an app User-Agent
to the selected English, Hindi or Urdu Wikipedia endpoint over HTTPS.
The service sees network metadata such as IP address. No audio, contact
lookup results, app list, previous query, account or device ID is attached.
Keep personal details out of public topics. Orion disables HTTP caching,
declines redirects and does not log queries or store responses. Clear,
editing, pause or inactivity dismisses results and cancels active lookup.
Cancellation cannot retract a request that already reached the service.

Search and article buttons are separate handoffs. Android's web search
handler receives the topic. If unavailable Orion opens Wikipedia search.
Article links use the Wikipedia page ID. Wikimedia, the external app,
browser and network services may retain activity under their own policies.

## Calling

Only a named call offers contact access. If you choose Allow contact search,
Android can grant READ_CONTACTS. Orion queries matching display names and
phone numbers only. Over 30 matching rows require a narrower search. It never
copies your address book, reads call history or sends contacts to a server.
Call choices and numbers are excluded from Orion speech output, saved state and
logs. Android accessibility services can announce visible controls.

Opening the system dialer passes the reviewed number to that app. A direct
request additionally needs CALL_PHONE permission and a fresh on-screen
confirmation. Neither permission callback initiates a call. Android controls
SIM choice, audio routing and call history. The dialer and carrier have their
own retention policies. Revoke any permission in Orion's Android app settings.

## System assistant and optional evaluation build

The assistant entry declines assist screen content and screenshots and ignores
invocation extras. It requires unlock and opens manual input. Android controls
the assistant role. The standard build contains no keyword model.

Only the experimental ARM64 APK offers a local wake preview. It processes
temporary mono audio blocks. It saves only the text of a phrase detected in a
user-started preview under the private wake preference. Cloud backup and
device transfer rules explicitly exclude preferences. Reset to Orion removes
the saved phrase. No failed candidate, recording or detection history is saved.

After a successful preview, a separate Start action enables a microphone
foreground service in the evaluation APK only. The notification provides
Stop. Orion does not put a phrase, transcript or command in notifications.
The detector keeps processing temporary audio while opted in, including when
the screen is off if the OS permits. Detection ends the session and posts
a temporary tap-to-open notification. Orion never restarts monitoring at boot.


### Experimental English commands

The ARM64 debug build processes English speech locally with sherpa-onnx.
Speak can fall back to Android's on-device service. Hands-free requires
selecting Orion and starting a visible microphone session. Nearby speech
can trigger apps without a wake phrase. Lock pauses capture and clears any
pending command. A recognized command waits in memory for up to five
seconds for the unlocked assistant screen. Stop ends the session. There is
no saved audio or transcript and no microphone startup at boot.
