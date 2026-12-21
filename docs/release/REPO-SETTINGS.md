# Repository settings for the public release (draft, not applied)

Settings to apply on GitHub by hand when the repository goes public. Nothing here is applied
automatically.

## About

**Description** (max 350 characters):

> Unofficial Android port of Gameloft's 2009 Java Sonic Unleashed (v1.2.9), built on the AI-made
> Java-Unleashed-Decomp. Touch and controller, widescreen, 60 fps, sharp pixels. Made with AI.
> Bring your own game file: no game data included. Fan project, not affiliated with SEGA or
> Gameloft.

**Website:** the GitHub Pages address, once the site is enabled (leave empty until then).

**Topics:**

`sonic` `sonic-unleashed` `android` `port` `j2me` `java-me` `decompilation` `fan-project`
`gameloft` `retro-gaming` `ai-assisted` `controller-support` `widescreen`

Untick **Packages** and **Deployments** in the About box if they are unused.

## Features

- Issues: on (the bug report form is in `.github/ISSUE_TEMPLATE/`; blank issues off).
- Discussions: optional.
- Wiki: off (docs live in `docs/`).
- Projects: off.
- Sponsorships: off (the project is free and not for sale).

## Security (Settings > Code security)

- Private vulnerability reporting: **on** (SECURITY.md points to it).
- Secret scanning and push protection: **on**.
- Dependabot alerts: on.

## Actions

- Workflow permissions: read-only (the workflow already asks only for `contents: read`).
- Fork pull request workflows: require approval for first-time contributors.
- Signing secrets, only if CI should sign with the release key (app/signing/README.md):
  `UNLEASHED_KEYSTORE_B64`, `UNLEASHED_KEYSTORE_PASSWORD`, `UNLEASHED_KEY_ALIAS`,
  `UNLEASHED_KEY_PASSWORD`. Use a **new** key, never one that was ever committed.

## Branches

- Protect `main`: no force pushes, no deletion.
- Only the branches meant to be public should exist when the visibility changes: every branch and
  tag of a public repository is public.

## Releases

- Release name: `Sonic Unleashed (Java) Android port vX.Y` (the project's own name).
- Attach only the signed APK. No game files.
- Release notes: what changed, the device testing status, the AI disclosure line, and a link to
  the README's install steps.

## GitHub Pages (later)

A site styled like the launcher is prepared separately and is **not** part of this branch. When
it's approved: add it on its own branch or folder, then Settings > Pages > Deploy from a branch.
On a public repository the site is public as soon as Pages is enabled.
