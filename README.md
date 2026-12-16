<!--
SPDX-FileCopyrightText: 2015 - 2024 Rime community
SPDX-License-Identifier: GPL-3.0-or-later
-->

# xrime

xrime is an independent Android input method based on [Trime](https://github.com/osfans/trime), [X2M7/trime](https://github.com/X2M7/trime), and the [Rime](https://rime.im/) input method engine. Its application ID is `com.x2m7.xrime`: it can be installed alongside Trime, but private data is not migrated automatically.

[简体中文](README_sc.md) · [繁體中文](README_tc.md) · [Website](https://x2m7.github.io/xrime/) · [Downloads](https://github.com/X2M7/xrime/releases)

## Download and status

**[v1.0.10](https://github.com/X2M7/xrime/releases/tag/v1.0.10)** supports Android 5.0 and later. **If you use v1.0.9 or an earlier stable release, install the matching APK to update in place. You can check for future updates in settings.**

### What's new in v1.0.10

- Tap **Check for updates** at the bottom of settings to check for new stable releases of xrime and the LaTeX plugin, if installed. Choose which package to update and confirm installation in Android.
- Turn on **LaTeX formula plugin** in settings. If it is missing, review the notice and tap **Agree and install**. The plugin turns on after installation. Live preview stays off until you tap **Live formula**. You can also [download the plugin APK](https://github.com/X2M7/xrime-latex/releases/download/v1.0.1/xrime-latex-1.0.1.apk).
- The main app now requests internet access and permission to request app installation. It contacts GitHub only for these actions. It verifies downloaded APKs before asking Android to install them. These requests never include what you type. See the [privacy notice](PRIVACY.md).
- Manage **App notifications** in settings. Opening xrime no longer prompts you for notification permission.
- In a LaTeX draft, Pinyin uses `，。` and ABC uses `,.`. Inside formulas, these keys switch to `_` and `\`. [xrime-latex v1.0.1](https://github.com/X2M7/xrime-latex/releases/tag/v1.0.1) centers unnumbered display equations and supports high-resolution JPEG. Older plugins and PNG-only editors use PNG.

### LaTeX input

- Type `/latex` to start a local draft. In **Pinyin**, the keyboard switches to direct input inside formulas and backslash commands. Tap **ABC** to keep typing Latin letters. Put math inside delimiters, even for a single formula such as `$E=mc^2$`. See the [LaTeX guide in Chinese](docs/latex-plugin.md) for shortcuts and examples.
- Tap **Live formula** to send the entire draft, including pasted text, to tex.xumin.net for preview. The plugin resends it after each half-second pause in editing. The URL may be logged or cached. Avoid sensitive content.
- Tap the preview to insert an image in a supported app. Tap **Stop preview** to resume editing offline. Each session starts offline.

### Getting started

- During setup, choose full or nine-key pinyin, Simplified or Traditional Chinese, and a keyboard font. Tap **Done** to start typing. The practice step is optional.
- On the main keyboard, tap the globe to switch between Chinese and English. Long-press it to switch between full and nine-key pinyin.
- Browser address bars and search fields keep your selected layout unless the app explicitly requests ASCII. After typing in an email, password or phone field, return to a regular field to resume your layout.
- In the five-row full pinyin layout, long-press a number to type the symbol in its upper-right corner. Tap `!#1` for a single page of symbols with the same shortcuts across the top.
- On the nine-key keyboard, tap `123` for a number pad aligned with the pinyin keys. Tap `!@#` for four pages of symbols. Scroll vertically or tap the arrows to turn pages.
- Slide the spacebar left or right on either layout to move the cursor, even when other swipe gestures are off.
- Find keyboard controls under **Common settings** and candidate and theme options under **Candidates and style**.
- [Import a local dictionary](docs/user-dictionary-transfer.md) during setup or from **User dictionary**. Both layouts use the same entries.
- Tap **… → Keyboard Colors** to change the palette. Settings, dialogs and built-in theme names follow your choice of Simplified or Traditional Chinese.
- For math and physics terms, [download the optional dictionary (TXT)](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys.txt) and select it under **User dictionary → Import local dictionary**. The [bilingual index (CSV)](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-index.csv) lists input codes and [Math-Phys Wiki](https://math-phys.wiki/dictionary) sources.
  - To keep names such as **Abel群** and **Schrödinger方程** in their original spelling, choose the [original-name dictionary (TXT)](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original.txt) instead. See the [bilingual index (CSV)](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original-index.csv) for pinyin. Imports merge with existing entries.

> [!WARNING]
> **Alpha users must back up their data before uninstalling xrime.** Alpha and stable releases have the same package name (`com.x2m7.xrime`) and different signing keys. Android cannot install a stable release over Alpha.
>
> 1. Enable a backup keyboard. Export your dictionaries and configuration outside xrime’s app folders and verify the backup.
> 2. Uninstall the Alpha version only after checking the backup. Uninstalling deletes private app data.
> 3. Install v1.0.10 and import your backup.

Download the [ARM64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-arm64-v8a.apk) for compatible phones and tablets or the [x86_64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-x86_64.apk) for compatible devices and emulators.

The ARM64 package has not been tested on a physical device. Some upstream issues remain open, and full lint reports build plugin upgrade notices. See the [verification record](docs/xrime-verification.md) and [upstream issue checklist](docs/xrime-upstream-issues.md).

## Source and builds

Clone recursively so native dependencies are included:

```sh
git -c core.autocrlf=false -c core.eol=lf clone --recurse-submodules https://github.com/X2M7/xrime.git xrime
```

See [source checkout and builds](docs/source-checkout.md) for pinned source bytes and this workspace's Windows build setup. The [identity notes](docs/xrime-identity.md) explain the application ID, signing, and historical tooling limitations. The [privacy notice](PRIVACY.md) describes data handling.

## Contributing and license

Please use the [xrime issue tracker](https://github.com/X2M7/xrime/issues) and see [CONTRIBUTING.md](CONTRIBUTING.md). The project is licensed under [GPL-3.0-or-later](LICENSE). We thank the Rime and Trime communities and the contributors listed in [AUTHORS](AUTHORS); third-party notices are retained with the source.
