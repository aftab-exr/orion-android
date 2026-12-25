# Reporting security issues

No private reporting address has been supplied. Use the project's private
vulnerability reporting channel if the maintainer enables one. Otherwise ask
the maintainer for a private channel without posting details publicly.

Include the Orion version, build type, Android version, device model, expected
behavior and minimal steps using fictional data. Exclude contacts, recordings,
commands, account details, keys and full device logs. Never place test calls
or share a working exploit in a public issue.

## Security boundaries

- The launcher ignores external command extras. Android protects assistant
  binding. Wake and speech recognition never establish identity.
- Calls default to the dialer. Direct calls require permission, unlock,
  emergency screening and a fresh confirmation. Contact and microphone
  grants are optional. Android and the carrier control real calls.
- The unsigned candidate has no network permission. User-selected searches
  leave Orion. Experimental excerpts use bounded HTTPS responses and never
  become actions. The experimental microphone service has a stop control.
- Sessions clear on interruption or inactivity. Android providers, keyboards
  and external apps can retain information separately. See [privacy](docs/PRIVACY.md).
- Release keys belong to the maintainer. A checksum detects changed bytes
  only when obtained from a trusted source. Never install an unsigned build
  or treat a locally signed debug APK as a public release.

The [README](README.md) lists current test coverage and known limitations.
The optional boot receiver can restore a notification only. It never starts
recording, launches an activity or submits a command on its own.
