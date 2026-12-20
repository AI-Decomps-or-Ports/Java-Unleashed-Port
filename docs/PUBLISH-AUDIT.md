# Pre-publication Git history audit

**Decision: do not make the repository public yet.** A private signing
keystore and its matching plaintext passwords are tracked and still used
to sign Android debug and release builds. Developer-machine paths are
also present. Resolve these issues, rotate the signing identity, check
the outstanding provenance and artifact questions, and rescan the final
history before the owner publishes. This audit changes no signing
configuration, Git refs, assets, or repository visibility.

## Scope and method

Repository: `AI-Decomps-or-Ports/Java-Unleashed-Port`; pinned main:
`3c4cdd8cf67fec329208c9fbfe8ddf5d3f63a99e`. This is a source/history audit, not a legal
clearance or a validation of the retail game. It follows the pre-release
gate in [ROADMAP.md](ROADMAP.md) and the data policy in
[ARCHITECTURE.md](ARCHITECTURE.md), [GAME-CHANGES.md](GAME-CHANGES.md),
[EXTRAS.md](EXTRAS.md) and [EDITOR.md](EDITOR.md).

The GitHub connector enumerated branches and matching tag refs. The
pre-audit branch tips were:

| Ref | Tip | History |
| --- | --- | --- |
| `main` | `3c4cdd8cf67fec329208c9fbfe8ddf5d3f63a99e` | 118 commits |
| `launcher` | `c7bfdbaaf189fa53a1d12e049d30e04728dd6319` | 3 commits, all ancestors of main |

No tags were returned by the matching-tags ref endpoint. Four
`chatgpt/*` task branches appeared during the coordinated work and
pointed at the same pinned main commit when rechecked. Audit coverage is
of the pinned pre-audit history, not subsequent changes.

Walked the paginated commit histories for both original branch tips,
deduplicated commits and checked that every returned parent was present.
Fetched each of the 118 distinct recursive tree listings: no errors or
truncation. Inventory covered 303 distinct tracked paths across history,
644 unique Git blobs; 277 blobs at pinned main. Root commit:
`f2024d725a651d7fb69bb91ba98a175ca7c80e3c`.

- Scanned all 599 text-classified unique blobs (13,217,620 bytes); each
  returned UTF-8 content matched its tree-listed byte size. No text-blob
  download failures. Patterns included private-key headers, known GitHub/
  cloud/service token formats, URLs with embedded auth, passwords and
  secret/token/key assignments, long high-entropy literals and auth
  headers, home/drive/workspace/temp paths, common embedded game/archive
  data signatures, and LFS pointer headers. Also scanned all 118 commit
  messages for credential/path patterns. This is a heuristic scan, not
  proof that every possible secret or encoded payload would be detected.
- Examined metadata only for 45 other unique blobs: seven font blobs,
  30 launcher icon PNGs, seven route-recording blob versions, one
  keystore. No key material or game resources were downloaded for this
  audit; the recording format and intended provenance were assessed from
  their reader, tests, and commit metadata.
- No symlink or submodule entries were present in the inventoried trees;
  no LFS pointer headers, known service-token formats, embedded-auth
  URLs, private-key headers, or suspicious long encoded asset signatures
  were found in the scanned text. URL hosts detected were public
  documentation/license/schema domains or a reserved example domain
  in a manifest test. No credential/path pattern matches were found
  in the scanned commit messages.
- In addition to the branch/tag scope, queried pull requests, matching
  pull refs, releases and repository Actions-artifact metadata
  (see coverage limits below).

Secrets and local absolute path values are deliberately redacted here.
Commit hashes and repository-relative paths identify findings for
the owner; historical line numbers may vary between versions.

## Confirmed findings

### P0 — tracked Android signing material; rotate before any publication

| Evidence | Where | Introduction and historical exposure |
| --- | --- | --- |
| Binary signing keystore (2,676 bytes; one unique blob) | `app/signing/port.keystore` | Introduced in `6d1ee25d5cb114cad7541ef019908c60404ec019`; present in 102 of the 118 reachable commits, including pinned main. Metadata only; key bytes not opened. |
| Literal keystore and key passwords (same value; **redacted**) | `app/build.gradle`, the `storePassword` and `keyPassword` fields | Both introduced in `6d1ee25d5cb114cad7541ef019908c60404ec019`; seven distinct file versions, present in 102 commits, including pinned main (lines 55 and 57 in that revision). |
| Both build types use the tracked key | `app/build.gradle`, signing configuration and debug/release build types (pinned lines 51–69) | The above introduction commit states the key is intended to let builds install over previous builds. The current CI builds and uploads the debug APK, which uses the same signing config. |

The roadmap already describes the key as throwaway and notes its
password is in history. Treat the old signing private key and its
password as compromised rather than changing the password on that key
and continuing to ship it. Never reuse either for production. The
audit establishes the tracked presence and signing configuration, not
whether any third party obtained the key or used it.

**Owner actions before publication:**

1. Generate a fresh release signing key in a trusted environment under
   the owner's control; back up the new key, passwords, and certificate
   securely outside Git. Never copy the key into source or an issue,
   PR, log, or shared artifact. Retire the old debug/release key for all
   distributable builds. If any other account or key uses the same old
   password, rotate that credential as well.
2. A new signing certificate may prevent an in-place Android update
   over builds signed with the old certificate. Plan migration with
   the owner (including save backup/export and a clean install, or
   a separately approved supported signing migration). Do not promise
   seamless install-over or use the compromised key to sign public
   releases. The updater should verify the expected new signer.
3. Remove the old keystore from the working tree and every historical
   ref being published, and add ignore/guard rules for signing files
   (`.keystore`, `.jks`, private key files and local signing
   configuration). Replace the two literal credential values in every
   historical `app/build.gradle` version. Removing the file/password
   at the tip alone is insufficient.
4. Configure a protected GitHub Actions release environment with secret
   values such as `RELEASE_KEYSTORE_B64`,
   `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
   `RELEASE_KEY_PASSWORD`. These are proposed names only;
   base64 is a transport encoding, not encryption. The owner must
   create the real secrets through GitHub's protected secret settings,
   not by putting values in Git.
5. Change Gradle's release signing to read credentials from environment
   variables or ignored local properties and a securely recreated
   keystore path. Fail release signing if inputs are absent; do not
   fall back to the historical key. CI should decode the protected
   keystore into a restricted temporary file, build `:app:assembleRelease`,
   verify the result against the expected certificate, and remove the
   temporary key even on failure. Do not echo secret values or use
   verbose command tracing. Normal debug/test jobs should require no
   release credentials or access to protected secrets; give release
   secrets only to an owner-approved protected build, never an
   untrusted pull-request workflow. Review `.github/workflows/apk.yml`
   because it currently runs on push, builds `:app:assembleDebug`,
   and retains APK artifacts for 30 days. Use least-privilege release
   permissions and publish only the approved signed artifact.
6. Run a signing smoke test with a separate dummy key and no real
   credentials, verify the new artifact contains no game data nor signing
   key, and explicitly confirm the release certificate and migration
   plan before distributing builds.

### P1 — one developer-specific absolute game-file path

One identical absolute home-directory path to a local game JAR appears
throughout the history (85 distinct commits across 12 repository files).
The path is intentionally not printed; it reveals a developer-specific
filesystem location and makes the code less portable. Some sites already
support a system property/environment variable but use this path as a
fallback. These are path strings, **not** evidence that the target JAR
was tracked in Git.

Each row identifies the commit that first introduced the finding in
that path, the observed line positions across versions, distinct literal
count, and number of reachable commits containing the literal at that
path. Counts overlap across rows.

| Repository-relative path | Introducing commit | Historical line(s) | Literals | Commits | Pinned main |
| --- | --- | --- | ---: | ---: | --- |
| `advance/src/test/java/unleashed/advance/game/AdvanceStageTest.java` | `61160f79ab89d69dd2a61aed8a6f2a5fed10a244` | 39 | 1 | 62 | present |
| `advance/src/test/java/unleashed/advance/game/RouteRecordingTest.java` | `a6756aedc58c6e65b3be7f5f3efaa76391da35b8` | 29, 30 | 1 | 46 | present |
| `advance/src/test/java/unleashed/advance/stage/ChunkCacheTest.java` | `357f5eccdbff2dd7ce8e4f046fd9a62f247b006a` | 17 | 1 | 37 | present |
| `advance/src/test/java/unleashed/advance/stage/StageDescriptionV2Test.java` | `fa3c7366637de3875803c559e74644d7bbea30e8` | 21 | 1 | 18 | present |
| `advance/src/test/java/unleashed/advance/stage/StageLoaderTest.java` | `099ce499d5c1f41ad77b6be0758b0c0c48d84e2a` | 32 | 1 | 75 | present |
| `app/src/test/java/unleashed/android/launcher/EditorShotTest.java` | `9b8e75440bf9644b0faf2c5c07dcad365741ee28` | 36, 37, 50, 51 | 1 | 24 | present |
| `app/src/test/java/unleashed/android/launcher/ShotTest.java` | `c7bfdbaaf189fa53a1d12e049d30e04728dd6319` | 43, 44 | 1 | 10 | historical only |
| `desktop/build.gradle` | `177eaed65979808f4edca90b7c8490b4f92b2579` | 9, 11, 15, 17 | 1 | 51 | present |
| `desktop/src/test/java/unleashed/desktop/ClassicRegressionTest.java` | `177eaed65979808f4edca90b7c8490b4f92b2579` | 31, 54, 55 | 1 | 51 | present |
| `docs/SHIM.md` | `16c2e0ec4b95c3ff64e0b96f783ec360523f092b` | 162 | 1 | 48 | present |
| `editor/build.gradle` | `8f8bf4a99a0a04c23d7a26a612fa589b9f07a0c3` | 14 | 1 | 26 | present |
| `editor/src/test/java/unleashed/editor/EditorTest.java` | `8f8bf4a99a0a04c23d7a26a612fa589b9f07a0c3` | 25, 38 | 1 | 26 | present |

**Owner action:** replace with a parameter, a documented environment
variable (such as the existing `UNLEASHED_GAME_JAR`), a deliberately
ignored local setting or neutral relative example. Tests that need the
purchased/owned game file should explicitly skip if no user-provided
file is configured, rather than guess its location. Remove/redact the
literal in historical versions as well as the working tree.

### P2 — hard-coded temporary paths and examples

The path scan also found 26 different temporary-directory literals
across 12 files (96 distinct commits across history). Unlike the home
path, these are generic temporary paths/results/examples, not demonstrated
personal identifiers or secrets. Some are test defaults or command-line
tool output paths; others are documentation examples. Their presence
does not establish that the referenced output files were tracked.
Listed for completeness and portability review, with local values
redacted. Counts in rows overlap.

| Repository-relative path | Introducing commit | Historical line(s) | Literals | Commits | Pinned main |
| --- | --- | --- | ---: | ---: | --- |
| `advance/src/test/java/unleashed/advance/physics/PlayerTest.java` | `05e3894e41b41586cb44e2cb17684ac7137a65ac` | 11 | 1 | 84 | present |
| `advance/src/test/java/unleashed/advance/physics/TrailPng.java` | `05e3894e41b41586cb44e2cb17684ac7137a65ac` | 38 | 1 | 84 | present |
| `app/icon/make_advance_icon.py` | `1eda588b682046b4e05a7b208742c9127b2b9904` | 9 | 1 | 34 | historical only |
| `app/src/test/java/unleashed/android/launcher/EditorShotTest.java` | `9b8e75440bf9644b0faf2c5c07dcad365741ee28` | 37, 69 | 1 | 14 | historical only |
| `app/src/test/java/unleashed/android/launcher/EditorShotTest.java` | `a6dace290eb8d7bba27a8ea9242670c2dc6e7356` | 38, 75 | 1 | 10 | present |
| `desktop/src/main/java/unleashed/desktop/AdvanceRun.java` | `dabe5edf6ba8fe828bf000a98cffa4c88fd662bf` | 27, 38 | 2 | 65 | present |
| `desktop/src/main/java/unleashed/desktop/EditorApp.java` | `057d264aeeef3ac8ed5f28c911ba4a15353d4d01` | 85 | 1 | 11 | present |
| `desktop/src/main/java/unleashed/desktop/EditorApp.java` | `9528fb6d180d4d2a7a68a27734e7757c82c34f36` | 69, 114, 150 | 2 | 25 | 1/2 literals present |
| `desktop/src/main/java/unleashed/desktop/RouteSearch.java` | `e67dd08b22cfd7c8020b7e143c24f6f77d20eac3` | 33, 53 | 2 | 47 | present |
| `desktop/src/main/java/unleashed/desktop/SpriteSheet.java` | `25fc772526ef015597b5ef85eab6b6da94d87d02` | 20, 28 | 2 | 68 | present |
| `desktop/src/main/java/unleashed/desktop/StageDump.java` | `d2ff6cef67add2a7a514b59a45b46f398a5f3361` | 30, 31, 42, 44 | 2 | 80 | present |
| `docs/ADVANCE.md` | `73ef9b2a3d8ce4780225e60d06dc943391a086a9` | 302, 303, 304 | 1 | 74 | present |
| `docs/ADVANCE.md` | `8138cfec142caa6e64dc2d15391b3b23a85e629b` | 124, 137, 138 | 1 | 82 | present |
| `docs/ADVANCE.md` | `8d96e07ceeee3ae746cb2fa6b2094b07c6530075` | 418, 419, 422, 423, 459, 461, 463, 465, 469, 471 | 2 | 60 | present |
| `docs/EDITOR.md` | `45b33f77cd2b00cbe6f64a4eddd96e57e4bfed8f` | 15, 87, 230, 232, 242, 244 | 3 | 15 | historical only |
| `docs/EDITOR.md` | `95d08e298e3f49fd8b4c8cd7e6f5b135ff84a587` | 33, 133, 311, 315 | 3 | 8 | present |
| `docs/SHIM.md` | `13ea8b1ed7ff6ddcb48744713b6b9dd6f23880fd` | 148 | 3 | 52 | present |
| `docs/SHIM.md` | `3823a7be5f7a2d34b89f5966b1032f944092644b` | 123 | 2 | 96 | present |

**Owner action:** use configurable input/output paths and OS-provided
temporary directories in tests/tools, and neutral examples in docs.
If the owner treats any of these locations as private, also scrub that
literal from the relevant history. A generic temp path is not equivalent
to a credential leak.

### P2 — review Git author/committer metadata

One distinct non-GitHub-noreply email identity occurs in both the author
and committer metadata of all 118 commits, from the root commit through
pinned main. Address and personal portions are not reproduced. Git
metadata, not just file contents, becomes public when history is published.
The audit did not determine whether this identity is fictitious, already
public, or personal; the owner should review and approve it. If not
intended for publication, use an owner-approved identity and rewrite
author/committer metadata for the affected history. This is independent
of code authorship/AI-assistance disclosure, which should remain accurate.

## Game data and asset inventory

No recognizable tracked retail game archive (`.jar`, `.apk`), raw
numbered data pack, game language file, extracted sprite/tile sheet,
sound file, or generated stage JSON/TSV asset was identified in
the complete reachable **path inventory**. The text scanner did not
detect common embedded base64 PNG/archive signatures or long encoded
asset literals. This does **not** establish the absence of retail
content hidden in an unusual file or encoded inside source.

The following is the full non-text-classified blob inventory, including
assets deleted from current main:

| Tracked paths / category | Distinct blobs in history | First observed commit | Evidence / disposition |
| --- | ---: | --- | --- |
| `app/signing/port.keystore` | 1 | `6d1ee25d5cb114cad7541ef019908c60404ec019` | Signing key; confirmed blocker, above. |
| `app/src/main/assets/fonts/{Silkscreen-Bold,Silkscreen-Regular}.ttf` | 2 | `5af1a82fbeacfd039146ae6d57fb9573879dadd3` | Commit and tracked OFL-Silkscreen license indicate project launcher fonts, not extracted retail game fonts. Current main. |
| `app/src/main/assets/fonts/ChakraPetch-*.ttf`, `SairaCondensed-ExtraBold.ttf` | 5 | `c7bfdbaaf189fa53a1d12e049d30e04728dd6319` | Earlier fonts under tracked OFL-ChakraPetch/OFL-SairaCondensed licenses; historical only. |
| `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` | 15 | `6d1ee25d5cb114cad7541ef019908c60404ec019` | Current launcher icons, introduction commit describes custom art. |
| `app/src/advance/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` | 15 | `1eda588b682046b4e05a7b208742c9127b2b9904` | Historical launcher-icon variant, custom-art claim and generation script `app/icon/make_advance_icon.py` support provenance. |
| `advance/src/test/resources/unleashed/advance/routes/level{0,2,3,5}.rec` | 7 across 4 files | `6b754cfc930878d0522e1d169cc0c8983d2bb301` (levels 0,2,3); newer versions and level 5 in `0ec1973b49b27317eb97f85a5819b833455236cd` | Regression-route fixtures, intended as text input recordings, discussed below. |
| **Total** | **45** | | |

- **Fonts and icons:** the history's commit metadata, font license files
  under `app/src/main/assets/licenses/` and icon-generation script
  provide evidence of intended licensed/project-created assets. The
  binary bytes were not retrieved or compared to upstream originals;
  actual visual/font provenance and redistribution-license compliance
  remain **unverified**. Owner should confirm these assets (including
  earlier versions) and accompanying license obligations locally.
- **Route recordings:** the file extension should not itself be
  interpreted as a game asset. `advance/.../game/InputRecording.java`
  documents and parses line-based frame/button changes, level number,
  and end frame; `advance/.../game/RouteRecordingTest.java` says the
  recordings are made with the desktop route-search tool and that
  tests need the player's separately supplied game file. The two
  introduction commits describe recorded test routes. This supports
  their intended status as project-generated gameplay input fixtures
  rather than sprite/map/audio bytes; actual historical fixture
  contents/provenance are **unverified** because the seven blobs
  were not downloaded. Owner should confirm each contains only the
  declared recording format and non-sensitive comments, not copied
  stage geometry, source assets or private paths. Remove any
  nonconforming record from all published refs.
- **Source:** `game` intentionally contains the decompiled/ported
  Java source, not a separate binary game data archive. Source
  constants, stage behavior, test expectations and descriptions are
  distinct from extracted asset files, but this inventory does not
  establish that all source and other material may legally be
  redistributed. Owner must review the project's publishing permissions,
  licenses, and asset policy separately.

## Owner-approved cleanup and re-audit

Do not run a destructive history rewrite automatically. The owner
must choose the publication date, signing migration, and history
strategy (retain a cleaned history versus start a new public history).
A history-cleaning PR does not sanitize old commits.

For a retained history, with repository still private:

1. Secure a restricted backup and pause pushes/CI/releases. Record
   all branch/tag tips, decide which refs to retain, and coordinate
   with collaborators. Preserve necessary attribution/AI disclosure.
2. Rotate the affected signing identity first. Remove the historical
   keystore path with a reviewed history-rewrite tool (e.g.
   `git filter-repo`), and replace sensitive text literals throughout
   all affected blobs/refs using a local, restricted replacement file
   containing the owner-verified old values. Do **not** put literal
   replacement rules containing credentials in a public commit, command
   history, or log. Redact the home path and any other owner-selected
   metadata or local paths. Review all variants identified above.
3. Review the rewritten history and current tree against a complete
   object/path and secret scan (including deleted refs, tags and
   historical versions). Review the source and public APK contents,
   build with new signing configuration, and verify no restricted
   assets, credentials, or private paths are present. Confirm intended
   license notices and recording format.
4. With explicit owner approval only, replace the remote history and
   handle obsolete branches/tags, stale clones, forks, open/closed PR
   refs, cached objects and old release/CI artifacts. The Git host may
   retain or cache old commits even after rewriting; coordinate any
   necessary removal with its support. Have collaborators re-clone
   or migrate reviewed work, not merge old history back in. A new
   public repo/history may reduce exposure but would not revoke
   credentials or clean existing private copies.
5. Re-run the audit on every actually published ref **after** cleanup;
   build and inspect the exact artifact to publish. Verify that clean
   builds obtain the user's own game data only at runtime and that
   release signing is correct. Enable secret scanning/push protection
   and a repository asset/signing guard where available. Owner alone
   approves visibility change/release.

## Remaining coverage limitations

- The complete **reachable** history for the pinned branch tips was
  inventoried. Git server-side unreachable/dangling objects, deleted
  refs, forks, collaborator clones, cached diffs, server backups,
  reflogs and other repositories were not accessible to this audit.
  Matching-tag and matching-pull-ref endpoints returned empty, and
  the all-state PR list returned no PRs at audit time; these checks
  cannot guarantee that no inaccessible, hidden, or later refs exist.
- The releases endpoint returned an empty list. The Actions-artifact
  endpoint returned 26 unexpired artifacts, all named
  `SonicUnleashed-apk`. Their payloads, workflow run logs, previous or
  expired artifacts, caches, self-hosted runner disks and release
  attachments elsewhere were not downloaded/inspected. These artifacts
  may have been signed with the old key under the historical CI setup;
  review/delete obsolete artifacts and logs as appropriate, and inspect
  the newly produced APK before publication. An APK containing only a
  public signer certificate is not the same as a private keystore, but
  it is not suitable to distribute when the signer is compromised.
- No LFS pointer was seen in scanned text; any inaccessible Git LFS
  object store, detached LFS content, or binary payload is outside the
  byte-content review. The 45 metadata-only blobs listed above and
  potentially encoded content cannot receive source-content clearance
  from filename checks alone.
- GitHub secret settings, private credential stores, signing material
  contents and installed devices were intentionally not inspected.
  Secret-pattern scans can miss nonstandard values, obfuscated or
  compressed payloads. This report does not certify legal permission
  to publish a port or that all retained data is safe; the owner must
  resolve the confirmed blockers and remaining checks first.

**Audit result at the pinned commit: publication blocked pending owner
remediation and a subsequent re-audit.**

