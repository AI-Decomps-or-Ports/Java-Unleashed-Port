# Launcher updates

The launcher can check the latest stable public GitHub release of this Android
port. This does not fetch the original Java game or its data. It never updates
the game data, saves, stage editor, or separate desktop builds.

## Using the updater

- Open **UPDATES** in Options or from the setup screen (when there is room). An available update is also indicated by a
  launcher-only notice/shortcut when the automatic startup check finds one.
- **AUTO CHECK AT START** is on by default. Turn it off to persistently opt out;
  only an explicit **CHECK FOR UPDATES** will then contact GitHub. A check
  contacts the fixed public release API, so GitHub sees the ordinary network
  request (including your IP address). The updater sends no game files, profile,
  saves, crash report, device identifiers, personal access token, or credentials.
  There is no background job in the game process.
- Startup checks are asynchronous; unavailable/private releases, malformed
  metadata, offline connections and rate limiting do not interrupt launch. An
  explicit check reports its outcome instead. No private API credentials are used.
- If the release is newer, the screen shows its version code, display tag, and
  paginated plain-text changelog. Choose **DOWNLOAD UPDATE** to download its APK.
  No automatic download or automatic installation takes place.
- Only after successful download and verification is **INSTALL VERIFIED UPDATE**
  enabled. On Android 8.0 (API 26) or later, Android may require permission to
  install apps from this source. The updater opens Android's Settings only upon
  this explicit action. Returning from Settings does not launch the installer:
  choose **INSTALL VERIFIED UPDATE** again. Android provides the final
  installation confirmation; the user can decline. Android 7.x uses its own
  unknown-sources controls, which the launcher cannot override.
- Back/cancel aborts checks, downloads, and pre-install verification; no failed
  verification opens the installer. A discarded download must be downloaded again.

## Release publishing contract (for maintainers)

The endpoint is the public unauthenticated
`https://api.github.com/repos/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest`.
A private repository or one without an eligible release is not yet an update
source. This capability does not publish a release or change repository visibility.

For each future public stable release:

1. Increment the positive integer Android `versionCode` in the app build. It
   must be strictly greater than every supported prior installed version code.
   `versionName` and the Git tag are labels only, not ordering mechanisms.
2. Build a **single, standalone APK** (not an AAB, split set, or game archive),
   for the unchanged application ID. Use the same secure release signing
   certificate set as the installed public release.
3. Publish the stable release (neither draft nor prerelease) with a nonempty
   human-readable changelog. Use a tag starting with an ASCII alphanumeric,
   containing only ASCII alphanumerics and `._+-`, at most 80 characters.
   Remote text is displayed as plain text, with layout controls removed and a
   length cap; do not rely on rich formatting/links for essential instructions.
4. Attach exactly one APK asset named
   `SonicUnleashed-<versionCode>.apk` (example: `SonicUnleashed-42.apk`).
   The identifier must be the canonical decimal integer (no leading zeroes)
   matching the actual APK's version code, at most 2,147,483,647.
   Other non-APK assets are allowed. The APK must be 1 byte to 128 MiB.
5. Confirm that the GitHub Releases API advertises the uploaded asset's
   `digest` as `sha256:` followed by 64 hexadecimal digits, and the exact
   GitHub asset URL for that tag and filename. Missing, ambiguous, or malformed
   metadata fails closed. A separately uploaded digest file is not a fallback.

The release is downloaded over HTTPS from the derived GitHub release URL, with
redirects limited to the known GitHub release asset CDN hosts. The payload
length and SHA-256 of the downloaded bytes must match the selected asset.
Download size, metadata size (1 MiB), redirects, and operation/socket time
are bounded. The launcher also uses Android's APK parser and compares the
archive's package name, real version code, and current signing certificate set
against those of the installed launcher. Missing or different certificates are
rejected, even if the metadata/digest matches. Both digest and package checks
run again before passing the file to Android's installer. The SHA-256 digest
checks the release bytes; it is not a replacement for APK signing.

## Signing and migration

**Do not ship future public releases signed with any historical development or
throwaway key that has been exposed to others.** Such a key cannot authenticate
future public builds. Establish a dedicated, securely managed release key before
shipping, and keep it consistent across public releases. This updater does
not create, select, rotate, or manage release keys.

An existing installation signed with a different key cannot update in place
through this updater. It rejects the APK and never weakens signer validation or
uninstalls the old app. Android may likewise reject it. Migration from historical
development builds to a new trusted public signing key may require a separately
planned uninstall and reinstall; uninstalling normally removes the app's
private data, including saves. Plan and validate any supported user data
migration before that step. This updater does not provide a backup or migration
mechanism. Signer rotation and certificate-history equivalence are intentionally
not accepted by this release contract.

## Private cache and Android installer

Only the launcher's private `cache/launcher-updates/` directory is used.
Incomplete and rejected downloads are removed; leaving a pending update or
destroying the launcher discards files not already handed to the installer.
An individual verified random-named APK may be passed through a non-exported,
read-only content provider via a single-file URI grant to an unambiguous Android
system package installer. No game paths are exposed, no broad storage permission
is requested, and no file URI is used. Installer return revokes the grant and
deletes the staged file. If Android destroys the launcher during installation,
the handed-off file is retained for the installer; a future startup removes
owned files older than one day. The Android installer, not the launcher,
ultimately authenticates and installs the APK. Unsupported/multiple system
installers cause a safe failure.

## Validation

`ReleaseUpdateTest` (in the shared `launcher` module, `gradle :launcher:test`) exercises synthetic release metadata, strict version
selection, malformed/missing digests, URL/redirect restrictions, length/digest
mismatch, cancellation, re-checking staged bytes, and exact signing certificate
sets. There are no network requests or original game assets in these tests.
The protocol is plain Java in `launcher/` (`unleashed.launcher.ReleaseUpdate`), shared by the
Android app and the PC version; its checks are `unleashed.launcher.ReleaseUpdateChecks`.

These tests do not replace device validation. Before shipping the updater,
test a deliberately signed, newer synthetic APK on API 24–27, API 28–32 and
API 33+; verify denial/approval of install-from-source permission, installer
confirmation/cancel, incorrect package/version/signature, release privacy and
offline/rate-limit behavior, opt-out across restarts, background lifecycle
and cache/grant cleanup on rotation and app replacement. Verify the public
release contract with a real **public** release when one is authorized.
This development change does not itself publish or verify a real release.

## The PC version

The PC version (docs/PC.md) reads the same latest release with the same rules (stable, public,
nonempty changelog, tag format, digest, derived GitHub URL) and takes its own asset, so one release
can carry both the APK and the PC zip; the Android app ignores the zip and the PC ignores the APK.

For each PC release, in addition to the steps above:

1. Increment `pcVersionCode` in `pc/build.gradle`, a positive integer strictly greater than every
   earlier PC build's. It is separate from Android's `versionCode`.
2. Build the zip with the `pc-windows` workflow (started by hand) and attach it unchanged, named
   `SonicUnleashed-PC-Windows-x64-<pcVersionCode>.zip` (example: `SonicUnleashed-PC-Windows-x64-3.zip`),
   canonical decimal, 1 byte to 512 MiB. It must be the only asset whose name starts with
   `SonicUnleashed-PC-Windows-`. Later macOS and Linux downloads will get names of their own.
3. Confirm that the Releases API shows its `sha256:` digest, as for the APK.

The PC launcher shows a newer release's version and changelog and opens its release page in the
browser; it does not download or replace itself. The player unzips the new version; saves and
settings are in the user's folders and are kept. There is no in-app installer on PC, so no signing
check takes place in the app (the download is unsigned for now; README-PC.txt explains Windows
SmartScreen).
