# Sonivox EAS instruments as a SoundFont (MUSIC SOUND: PHONE on the PC)

`sonivox-eas.sf2` (686 KB) holds the instruments of **Sonivox EAS**, the MIDI synthesizer built into
Android (and into many phones of the game's time), as a SoundFont 2 file for Gervill, the synthesizer
in the PC version's Java runtime. With SETTINGS > SOUND > MUSIC SOUND: PHONE (the default) the PC
plays the game's music with these instruments, so it sounds like Android; MUSIC SOUND: PC plays it
with Gervill's own instruments (docs/PC.md, "Music sound").

**Licence:** Apache License 2.0 ([LICENSE-2.0.txt](LICENSE-2.0.txt)), Copyright (c) 2004-2009 Sonic
Network Inc. ([NOTICE](NOTICE)); not the repository's MIT licence. The file is a derived work of
Sonivox's wavetable: it was converted, not copied as it is (changes: below). No game data.

**Made from:** AOSP `platform/external/sonivox`, branch `main` (commit be2ad9d2), files
`arm-wt-22k/lib_src/wt_22khz.c` (the wavetable "wt_200k_G": 150 samples at 22050 Hz, 377 regions,
185 articulations, the 128 General MIDI programs and one drum kit) and, for the filter's coefficient
tables, `arm-wt-22k/lib_src/eas_wtsynth.c`, with:

    java tools/eas-soundfont/Eas2Sf2.java <sonivox>/arm-wt-22k/lib_src third_party/sonivox-eas/sonivox-eas.sf2

How EAS's envelopes, LFO, pitch, filter and levels are carried over is described in
[tools/eas-soundfont/Eas2Sf2.java](../../tools/eas-soundfont/Eas2Sf2.java). The levels were matched
note by note against Sonivox itself (AOSP's synthesizer built on Linux at 22050 Hz with its embedded
wavetable, as Android builds it): the melodic programs and the kick drum tried came within 0.5 dB, the
closed hi-hat and the side stick 2 to 3 dB louder; 10 s of the game's Chun-Nan music came out at the
same loudness, with the same balance of lows, mids and highs up to 8 kHz. What it can't carry over: EAS's 8-bit-era quirks at the top of the spectrum (some
bright leads have extra fizz above 8 kHz on Android) and its noise generator's exact sound.
