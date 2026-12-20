# Kanatan

Kanatan is an Android input method for physical keyboards. It translates scan codes using one editable KCM file per layout and supports a subset of Kanata keybindings. The APK contains both layouts and their editor. It works without a companion layout pack, root, Accessibility, or network access.

## Try it

1. Install Kanatan, open it, and enable and select it as your input method. Keep a touch keyboard enabled as well.
2. Use a physical keyboard that sends ordinary QWERTY positions. In Android's physical keyboard settings, choose US QWERTY for Kanatan where available. No custom Android layout assignment is required.
3. Enable layouts in Kanatan. Press Ctrl+Space to cycle through enabled files. In the test field, physical E should type **f** in English. Physical A should type **ง** in Thai, or **ษ** with Shift.
4. Pause for 200 ms, press physical S and D within 50 ms of each other, and hold both. H/J/K/L move the cursor. Release either chord key to exit.

The touch strip has two buttons. **Kanatan** opens settings and **Switch keyboard** opens Android's keyboard picker. Select your usual touch keyboard when you need to type on screen.

## Manage layouts

Use **+ Add layout** to import a KCM or start from either bundled template. Choose a unique name. The app saves a private copy, selects it and opens the editor. Editing or deleting a copy does not change the original document.

- **Manage** offers Use now, Edit or export, Duplicate, and Remove.
- The switch next to each file controls whether Ctrl+Space visits it. Keep at least one enabled. Removing or disabling the active file selects the first remaining enabled file.
- Restore removed defaults using **+ Add layout** and the relevant template. Export edits before deleting.
- Android's picker retains its English and Thai subtype entries. Additional files are selected inside Kanatan. Shortcuts use colemak-dhm.kcm, falling back to the bundled English map if removed. Only colemak-dhm.kcm receives English punctuation overrides.

## Floating bubble

When an external keyboard is attached, Kanatan replaces its two-button panel with a small bubble that shows the active layout. The app behind it keeps its full size.

- Tap the bubble to choose a layout, open Kanatan or switch keyboards. Tap outside, press Back or type to close the menu.
- Drag it to the left or right edge to dock it. Drop it elsewhere for a wider pill, then tap the layout name to go to the next layout. Kanatan remembers the position.
- Disconnect the keyboard to get the panel back. Turn off **Floating bubble with a physical keyboard** to stop using the bubble.

The bubble is drawn in the keyboard's own window, so it appears only while a text field is active and needs no permission to display over other apps.

## Edit on the device

Choose a file in setup. Edit the draft or import UTF-8 text (128 KiB maximum). **Apply** validates the draft and reloads the running IME. **Export** saves the draft, including unsaved edits. **Reset** loads the bundled file into the editor. Apply again to restore it. On custom files, **Revert** reloads the saved copy.

| File | Purpose |
| --- | --- |
| [kanata.kbd](assets/kanata.kbd) | Physical remaps, tap-holds, overrides and timed layer chords |
| [colemak-dhm.kcm](assets/colemak-dhm.kcm) | English, with the custom ZXCDVKH bottom row |
| [manoonchai.kcm](assets/manoonchai.kcm) | Standard Manoonchai on QWERTY positions, including Shift, Caps Lock and Right Alt |

To test a remap, change `h left` to `h home` in the SuperDuper layer and apply. Toggling off Kanata physical keymaps leaves both language translations active. Android stores Kanatan settings separately from any other keyboard app.

## Scope

- The parser supports the bundled defcfg options, defsrc, one positional base deflayer, defalias, defvar, tap-hold-press with equal timeouts and modifier holds, named deflayermap layers, Shift/key defoverrides and first-release defchordsv2 rules with one shared timeout. Chords can hold one layer plus Alt and one extra key. Includes, external commands, arbitrary macros and stacked layers are unsupported.
- Kanata positions use QWERTY scan codes. Shortcuts use the English layout in both languages. English punctuation swaps are disabled in Thai. Alt+Backspace and navigation depend on the editor.
- The KCM reader supports the two bundled overlay formats, including character literals and Unicode escapes. It requires base and Shift characters for the standard printable positions. It is not a complete Android KCM compiler.
- Android can reserve system shortcuts before the IME sees them. Translation is intended for focused text editors. Raw input fields fall back to key events, where Thai text may be unavailable. Games, remote desktops and terminals may bypass the IME.

## Build and test

Use JDK 21, Bash, zip, Android SDK platform 35 and build tools 35.0.0. Set ANDROID_HOME or ANDROID_SDK_ROOT if the SDK is outside ~/Android/Sdk.

```sh
./build.sh
```

The build runs layout, config and chord tests and writes Kanatan.apk. It creates a local debug.keystore on first use. Retain it for test updates. Use a separate private signing key for distribution.

To install the app and its instrumented test package on a test emulator, set ANDROID_SERIAL and run `bash test/run.sh`. The tests send simulated scan codes to the handler and inspect text and shortcut events through a recording Android input connection. Bluetooth hardware and application compatibility require separate testing.

GitHub Actions runs the build and the emulator tests on each pull request and on main. The APK it uploads uses a temporary signing key, so Android will not install it over an existing Kanatan.

## Sources

- [Kanata configuration](https://github.com/narze/dotfiles/blob/a586ace9f841c8427089f4e57e9490cdf1c5aaff/chezmoi/private_dot_config/kanata/kanata.kbd) from narze/dotfiles
- [Colemak Mod-DH](https://github.com/ColemakMods/mod-dh/tree/d9398d57695089658841f3dc62827ae814aef8c4) adapted to the custom Matrix positions, [CC0](assets/Colemak-CC0.txt)
- [Manoonchai Kiimo](https://github.com/Manoonchai/kiimo/tree/c51da722b9d95ed579b47939209c5c96d7888e60) standard Manoonchai v1.0 for the 47 printable positions, [MIT](assets/Kiimo-MIT.txt)
