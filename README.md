<div align="center">

<img src="docs/mockups/hero.jpg" width="100%" alt="SoundPad's piano roll on a black RG477V">

# SoundPad for Android

**A groovebox and small DAW for handhelds with built-in controls.**

Clips and a song timeline, piano roll and step grid, synths, drums, effects, a mixer and tape.

![Android 14+](https://img.shields.io/badge/Android-14%2B-8BD17C?style=flat-square&labelColor=1c1c1c) ![Made for RG477V](https://img.shields.io/badge/made%20for-RG477V-FFAD56?style=flat-square&labelColor=1c1c1c) ![Screen 1280x960](https://img.shields.io/badge/screen-1280%C3%97960-4FC1E0?style=flat-square&labelColor=1c1c1c)

[The family](#the-soundpad-family) · [Device requirements](#device-requirements) · [On the RG477V](#on-the-rg477v) · [Screenshots](#screenshots) · [Features](#what-is-in-it) · [Controls](#controls) · [Recording](#recording) · [Build from source](#build-from-source)

</div>

> [!NOTE]
> **This project is in no way associated with Ableton, Image-Line (FL Studio), Roland, Anbernic or any other maker of music gear, software or handhelds.** Names such as 303, 808, 909 and JP only describe the kind of sound. Everything was written for this app; no outside samples are included.

## The SoundPad family

| | Runs on | What it is |
|---|---|---|
| **SoundPad for Android** (this one) | RG477V and other Android 14+ handhelds | The full app, for touch and built-in controls |
| **[SoundPad for Windows, SteamOS and Mac](https://github.com/mcalapurge/SoundPad-Desktop)** | ROG Ally and other Windows PCs, SteamOS, Linux, Mac | The full app, for gamepad, touch, mouse and keyboard |
| **[SoundPad for the FM-1](https://github.com/mcalapurge/SoundPad-FM1)** | M-VAVE FM-1 (experimental, only tested on an emulator) | A small version for the synth's own knobs and keys |

<img src="docs/mockups/family.jpg" width="100%" alt="SoundPad on a ROG Ally, an FM-1 and an RG477V">
<p align="center"><sub>3D mockup with real app screenshots. Sizes are approximate.</sub></p>

All three use the same `.soundpad` project files:

- **Android and desktop** open each other's projects complete, samples included.
- **The FM-1** takes the clips, notes, sounds and mixer. Samples, the song timeline, tape and phaser stay in the original file and are still there when the project comes back.

A change to the project format or the sound engine has to be made in all three.

## Device requirements

- Needs Android 14 or newer and a 64-bit ARM processor.
- Made for a 1280x960 screen.
- Tested on an RG477V (GammaOS, Android 14) and on the Android 14 emulator. Bluetooth audio has not been tried; expect extra delay there.

## On the RG477V

<img src="docs/mockups/lineup.jpg" width="100%" alt="Four RG477V handhelds showing steps, pads, mixer and tape">
<p align="center"><sub>Steps, pads, mixer and tape</sub></p>

<table>
<tr>
<td width="50%"><img src="docs/mockups/pair.jpg" alt="Black RG477V with clips, gray RG477V with the filter page"></td>
<td width="50%"><img src="docs/mockups/closeup.jpg" alt="Close view of the drum pads"></td>
</tr>
<tr>
<td align="center">Clips, and the acid filter</td>
<td align="center">Drum pads, by touch or buttons</td>
</tr>
</table>

<img src="docs/mockups/desk.jpg" width="100%" alt="Two RG477V handhelds on an orange surface with the song timeline and chord maker">
<p align="center"><sub>Song timeline and chord maker</sub></p>

<p align="center">
<img src="docs/mockups/front-black.png" width="40%" alt="Front of a black RG477V with clips">
&nbsp;&nbsp;
<img src="docs/mockups/front-gray.png" width="40%" alt="Front of a gray RG477V with the oscillators">
</p>

<sub>These are 3D mockups with real app screenshots on the screen, not photos. The handheld is modelled by eye and is not an official Anbernic image.</sub>

## Screenshots

| <img src="docs/screenshots/clips.png" width="400" alt="Clips"><br>Clips | <img src="docs/screenshots/song.png" width="400" alt="Song"><br>Song |
|---|---|
| <img src="docs/screenshots/steps.png" width="400" alt="Steps"><br>Steps | <img src="docs/screenshots/piano-roll.png" width="400" alt="Piano roll"><br>Piano roll |
| <img src="docs/screenshots/suggestions.png" width="400" alt="Note suggestions"><br>Note suggestions | <img src="docs/screenshots/pads.png" width="400" alt="Pads"><br>Pads |
| <img src="docs/screenshots/chord-pads.png" width="400" alt="Chord pads"><br>Chord pads | <img src="docs/screenshots/oscillators.png" width="400" alt="Oscillators"><br>Oscillators |
| <img src="docs/screenshots/filter.png" width="400" alt="Filter and envelopes"><br>Filter and envelopes | <img src="docs/screenshots/lfo-arp.png" width="400" alt="LFO and arpeggiator"><br>LFO and arpeggiator |
| <img src="docs/screenshots/drum-sound.png" width="400" alt="Drum sound"><br>Drum sound | <img src="docs/screenshots/effects.png" width="400" alt="Effects"><br>Effects |
| <img src="docs/screenshots/mixer.png" width="400" alt="Mixer"><br>Mixer | <img src="docs/screenshots/tape.png" width="400" alt="Tape"><br>Tape |
| <img src="docs/screenshots/chord-maker.png" width="400" alt="Chord maker"><br>Chord maker | <img src="docs/screenshots/melody-maker.png" width="400" alt="Melody maker"><br>Melody maker |
| <img src="docs/screenshots/groove-maker.png" width="400" alt="Groove maker"><br>Groove maker | <img src="docs/screenshots/buttons.png" width="400" alt="Button mapping"><br>Button mapping |
| <img src="docs/screenshots/project.png" width="400" alt="Project and export"><br>Project and export | |

## What is in it

- **8 tracks**, each a synth or a drum kit, with 16 scenes of clips. CLIPS starts them on the bar, SONG lines them up on a timeline; the CLIPS / SONG button at the top chooses which one plays.
- **Synth**: two oscillators (normal waveforms, 16 wavetables, super saw), sub, noise, FM, ring modulation, two envelopes, two LFOs and an arpeggiator. Eight voices, mono or legato.
- **Filters**: low and high pass at 12 and 24 dB, band, notch, ladder, four JP types and acid 303, plus a separate high pass with resonance.
- **Drums**: 16 pads with 17 calculated drum sounds or your own samples, and choke groups.
- **Effects**: 15 kinds, four slots on every track, on both returns and on the master.
- **Tape** on the master: drive, bias, wow, flutter, hiss, age, speed and a tape stop. A limiter follows it.
- **24 synth presets, 5 drum kits** and a demo song.

## Controls

D-pad or left stick moves, A selects or edits, B goes back, X deletes or resets, Y is fine steps or the second action, L1/R1 change page, L2/R2 change track,
START plays, L3 records, R3 undoes. A + left/right or the right stick turns the chosen knob.

SELECT switches to play mode: the D-pad, A B X Y and the shoulder buttons play pads or notes, and L3/R3 change the octave. Press SELECT again to leave.

Everything on screen can also be touched: tap to choose or open, drag knobs, faders and the XY pad, paint steps, and draw or drag notes.

The bottom line always shows what the buttons do. SETUP > Buttons changes any of them: choose an action, then press the button you want. If A and B seem swapped, check the handheld's own ABXY setting first.

## Recording

1. In CLIPS, choose a place for the clip. An empty one is fine.
2. Press L3, or touch the red button. From standstill there is a one-bar count-in (SETUP > Options turns it off).
3. Press SELECT for play mode and play the buttons, or touch the pads.

Press L3 before SELECT, because in play mode L3 changes the octave. Turning a knob while recording writes automation, shown in red and editable below the notes. Notes snap to the grid chosen in SETUP > Options.

## Your own samples

PADS or SOUND on a drum track, then LOAD SAMPLE > IMPORT A FILE. WAV and compressed files such as M4A work. The sound is copied into the app, so the original can be deleted, and it can be used again on other pads.

## Help with writing

- **Lock** keeps pads and notes in the chosen key and scale.
- **Suggest** in the piano roll marks the notes that fit best. Y + A adds the best one.
- **Chord pads** play whole chords of the scale.
- **IDEAS** makes chords, melodies, bass lines and grooves. Listen first, then write the result into a clip.

## Saving and export

The open project is kept when you leave the app. SETUP > Project saves it under a name and exports 24-bit, 48 kHz WAV files to `Music/SoundPad`: the whole song, or the song plus one file per track.

**Save to a file...** writes a `.soundpad` file with the project and its samples, for another device or for [SoundPad on Windows, SteamOS and Mac](https://github.com/mcalapurge/SoundPad-Desktop) or [on the FM-1](https://github.com/mcalapurge/SoundPad-FM1#moving-projects). **Open a file...** reads one.

Projects, autosaves and samples are excluded from Android cloud backup in builds from this source. Direct device transfer is still allowed. Export each project to a separate .soundpad file before uninstalling. Save any unused samples separately from their original sources.

## Project file limits

A .soundpad project can contain up to 128 WAV samples. The expanded project must fit in 256 MiB, including at most 64 MiB of JSON and 128 MiB per sample. Keep the original if a larger project needs to be split.

## Build from source

Use JDK 17 and Android Studio. In SDK Manager install Android SDK Platform 37, Android SDK Platform-Tools, the side-by-side NDK and CMake 3.22.1.

```sh
git clone https://github.com/mcalapurge/SoundPad-Android.git SoundPad
cd SoundPad
```

Open `SoundPad` in Android Studio and let Gradle sync. Select an ARM64 device or emulator running Android 14 or newer and press **Run**.

To build from a terminal, set `ANDROID_HOME` to your SDK directory or let Android Studio create `local.properties`. Run these commands from the project folder.

```sh
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

The second command installs the app on a connected device or running emulator. On Windows use `gradlew.bat`. If Android reports a signing conflict, export your projects before uninstalling the existing app.

### Development notes

- The sound engine is C++ in `app/src/main/cpp` and plays through AAudio. The app is Kotlin in `app/src/main/java/app/soundpad`.
- `Params.kt` and `core.h` must use the same parameter numbers; a unit test checks the main ones.

## Tests

`tools/test.sh` runs everything in about two minutes. Start an emulator first (Android Studio > Device Manager). A real device is never used: the tests refuse to start on one.

- **Sound engine**, on this computer: tuning, aliasing, filters, drums, effects, arpeggios, timing, automation, impossible samples and the heaviest load (`tools/native/check.cpp`).
- **Logic**: scales, chords, makers, saving, values and WAV files.
- **The app on the emulator**: playing, piano roll, steps, knobs, button mapping, recording, samples, song, export, every menu and question of every page, and 6000 random inputs.

GitHub runs the first two on every pull request, the engine with memory checks, and builds the app. The emulator tests need an arm64 emulator, so they run on your computer only. `ANDROID_SERIAL=emulator-5554 ./gradlew -Pcoverage :app:createDebugCoverageReport` shows which lines they reach.

The emulator tests replace the installed SoundPad on the emulator and erase its projects there.

## Licence

[MIT](LICENSE).
