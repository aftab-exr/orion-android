# Orion changelog

## 0.1.2 · public prerelease

- Reuse audio buffers for repeated same-size reads in experimental listening modes.
- Added optional offline English Speak and user-started hands-free commands to the ARM64 debug build. Lock pauses listening. Calls retain review.
- Open YouTube and Free Fire MAX directly for known aliases. Try on-device speech even when language metadata is incomplete.
- Added offline typed commands for local answers, app launching and settings
  handoffs. Android controls settings changes.
- Added optional on-device voice input and spoken answers. Language packs and
  provider support vary. Physical speech trials remain pending.
- Added number review, optional contact lookup and direct-call confirmation.
  The Realme dialer handoff was tested with a fictional number. Actual calls
  and contact access remain untested. Audio routing is manual.
- Added local debug reload and unsigned APK validation scripts, Apache-2.0
  licensing and a checkpoint-based recovery workflow.
- Added Android assistant selection and protected gesture entry. Invocation
  depends on the system role and OEM behavior. Physical gesture trials pending.
- Added a local ARM64 debug option for offline wake-phrase preview, change
  and reset. It requires a successful preview before saving. Audio performance
  is unverified. The standard APK excludes the candidate runtime and weights.
- Added opt-in, one-shot microphone monitoring to the experimental build.
  Detection offers a tap-to-open notification. Stop is available during
  monitoring. Physical background reliability remains under evaluation.
- Adjusted the experimental English detector for the pronunciation of Orion.
  Synthetic tests still miss most Orion samples. Use manual activation.
- Added review before external web search. Debug builds can optionally
  retrieve an attributed Wikipedia excerpt after confirming each topic.
  Direct network access remains excluded from release.
- Added first-run guidance, a settings panel, a permission summary and
  a larger Speak control. The listening border responds to microphone levels
  when animation is enabled.
- Added Hindi and Urdu interface strings and locale-aware layout direction.
  Hinglish uses the English interface.
- Remember language, reduced motion, spoken answers and first-run completion
  in private storage. Reset is available under Settings. Direct Wikipedia
  access always starts off.

- Added an optional notification shortcut that returns after reboot and unlock.
  Microphone monitoring always requires a separate user action.

The standard APK excludes experimental listening modes and direct lookup.
