# Android update release notes

The About page reads the newest release's `body` from the public update manifest. Include
the same short Markdown changelog in the GitHub release body and in the published
`update.json` (release asset and Pages feed). Keep the tag, APK size and SHA-256 aligned
with the signed universal APK. This lets What's new work without using the GitHub REST API;
older manifests without a body use a best-effort exact-tag API fallback only when tapped.

Use a brief `## What's new` section. If publishing installation instructions, keep them in
a separate `## Updating` section; technical verification metadata belongs after that and
does not appear in the About changelog.

## Next release draft

- Show cumulative data and percentage for the active backup batch.
- Keep automatic backup scans running when new media arrives.
- Retry temporary backup failures with bounded retries.
- Reduce memory use during backup scanning.
- Hold and resume queued backups as charging and network requirements change.
- Download and install updates directly from the About page, with background progress.
- View the latest release's changes inside the app.
- Double-tap either side of videos to seek, with a customizable 3–20 second interval (10 seconds by default).
