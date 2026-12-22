# Gervill for Android (MUSIC SOUND: PC)

This folder is **not under the repository's MIT licence.** It is Gervill, the software MIDI
synthesizer of Java (written by Karl Helgason, part of OpenJDK since Java 7), copied from the
OpenJDK 21.0.13.1 sources (`java.desktop` module, Ubuntu's `openjdk-21-source`
21.0.13.1+2-1~24.04.1 package). Every file keeps its OpenJDK header: GNU General Public License
version 2, with the "Classpath" exception Oracle designates for these files. The licence text is in
[LICENSE](LICENSE). The exception lets this library be linked with the rest of the app (the port's
own code stays MIT); the library itself, as changed here, stays GPL-2.0 with the Classpath exception,
and its source is this folder.

The Android app uses it for **MUSIC SOUND: PC**: the game's MIDI music through the same synthesizer,
with the same instruments, as the PC version (Java has no soundbank file, so Gervill generates its
"emergency" soundbank, `EmergencySoundbank`; the app keeps the generated bank in its cache).
MUSIC SOUND: PHONE (the default) plays the music with Android's own MIDI synthesizer, as before.

## What was changed

Only the classes the synthesizer needs are here (108 files: `SoftSynthesizer` and what it uses,
`EmergencySoundbank`, the SoundFont reader and writer, `StandardMidiFileReader`, and the
`javax.sound.midi` / `javax.sound.sampled` types they use). Every file has a notice after its header.

- Packages renamed: `com.sun.media.sound` to `unleashed.gervill`, `javax.sound.midi` to
  `unleashed.gervill.midi`, `javax.sound.sampled` to `unleashed.gervill.sampled` (and their `spi`
  packages), so nothing clashes with any `javax` class on a device.
- `AudioSystem.NOT_SPECIFIED` written as its value, -1, and imports that were left unused removed,
  so `AudioSystem` and `MidiSystem` (Java Sound's device and file-format providers) are not needed.
- `SoftSynthesizer`: `getDefaultSoundbank()` generates the emergency soundbank (no search for
  soundbank files on the system, no `~/.gervill` cache); `setDefaultSoundbank(Soundbank)` added, for
  the app's cached copy; no `java.util.prefs` settings (`getStoredProperties()` returns none);
  `open()` without a line throws (there are no Java Sound lines on Android: the app reads
  `openStream()` and plays it with `AudioTrack`); `sun.awt.OSInfo` and `AccessController` removed.
- `AudioFloatInputStream`: no format conversion through Java Sound (an unsupported format throws)
  and no URL / File / InputStream readers; `Objects.checkFromIndexSize` (Android 11+) written out.
- `ModelByteBufferWavetable`: no encoded (compressed) samples, which need Java Sound's file readers.
- `ModelByteBuffer`: `InputStream.transferTo` (Android 13+) written as a copy loop.
- `SoftAudioPusher`, `SoftJitterCorrector`, `SoftSynthesizer`: threads made with the four-argument
  `Thread` constructor (the five-argument one is not on Android).
- `Printer`: no `sun.security.action`; never prints (it only did on "internal" JDK builds).
