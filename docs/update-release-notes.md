# Android update release notes

The About page reads the newest release's `body` from the public update manifest. Include
the same short Markdown changelog in the GitHub release body and in the published
`update.json` (release asset and Pages feed). Keep the tag, APK size and SHA-256 aligned
with the signed universal APK. This lets What's new work without using the GitHub REST API;
older manifests without a body use a best-effort exact-tag API fallback only when tapped.

Use a brief `## What's new` section. If publishing installation instructions, keep them in
a separate `## Updating` section; technical verification metadata belongs after that and
does not appear in the About changelog.

The What's new row is always available on Android. When no update is known, it displays the
installed build's bundled `about_whats_new_installed_notes` string from
`ui/src/commonMain/composeResources/values/strings.xml` without network access.
**Before every new Android build**, update that string to the new version's changes in Markdown;
keep it consistent with the release notes (use escaped newlines in the XML resource).
When an update is available, its notes take precedence over the installed notes.

## Next release draft

- What's new stays available in About, including offline.
- Improve audio playback recovery when cached files have been removed.
- Browse audio files in Gallery, including a dedicated Audio tab.
