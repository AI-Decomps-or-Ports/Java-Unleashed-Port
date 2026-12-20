# Roadmap to public releases

Set by the owner on 2026-12-20. Work happens in this order.

## 1. Now: finish Unleashed Advance 2 (Sonic Advance 2 Redux with the Unleashed stages), privately
Private repo AI-Decomps-or-Ports/Unleashed-Advance-2-Redux. Stage polish, music, menus and theme, HUD,
Unleashed moves. Not published until step 4.

## 2. The main port (this repo: the full Java game on Android), then a public release
Why public: to show that the public decomp (Java-Unleashed-Decomp) really works. Once it's out, the
decomp's README "Verified and works" section can link to it and drop "real-device testing not done".
- [ ] Bug fixes until flawless (device play-tests on the owner's phone and Retroid Pocket Duo)
- [ ] AI disclosure warning in the launcher, plus a note asking YouTubers and anyone showcasing the
      game to disclose that it was made with AI too
- [ ] Auto update for the launcher
- [ ] Bug report button
- [ ] Before the repo goes public (it stays in the AI-Decomps-or-Ports org, next to the decomp):
      a new release signing key kept only in GitHub secrets (the throwaway key in app/signing/ and its
      password are in git history, so public builds must not use it), and an audit of the whole history
      for game data, keys and private paths
- [ ] Public release, published by the owner

## 3. The stage editor, then publish
- [ ] Make sure it works with the main port
- [ ] Bug fixes, a few extra quality-of-life features (more planned)
- [ ] Later: community-made levels and sections. Players share and download stages or single sections
      made in the editor. Stage files hold only ids, positions and params (no game data), so they can be
      shared freely; needs a place to host them, a browser in the editor, and checks on what's uploaded.
- [ ] Auto update for the editor
- [ ] Publish

## 4. Unleashed Advance 2: waits for feedback on the main port
Published only after opinions on the main port are in. Before that, check publishing permission and
licences (KillerBunny12's Redux, the SAT-R/sa2 policy).

### Future ideas for Unleashed Advance 2 (not scheduled)
- **RUSH STYLE!** On dual-screen devices (Retroid Pocket Duo) a new option, available from the start:
  play like Sonic Rush, with the game across both screens and special levels / bosses using the bottom
  screen, or keep the bottom-screen minimap. On normal phones Rush Style is unlocked by finishing the
  story or by a secret code on the title screen (owner's choice), and the player picks how it looks:
  landscape (Rush-style HUD and trick gauge) or portrait (the tall screen split into a top and bottom
  half, like a DS). Both stay optional.
