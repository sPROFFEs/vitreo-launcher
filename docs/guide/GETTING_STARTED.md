# Get started

[Documentation](../README.md) · [Troubleshooting](TROUBLESHOOTING.md)

Vitreo runs on Android 12 and newer. Its interface is in English. No Google
account, Google Play services, root or accessibility service is required.

## Install and choose Home

1. Download the `.apk` asset from the [latest stable release](https://github.com/sPROFFEs/vitreo-launcher/releases/latest).
   The source-code ZIP is not an installable app.
2. Open the APK and allow installation for the downloading app if Android asks.
3. Choose **Vitreo** in Android's default Home-app settings. You can also use
   **Settings → Default launcher** inside Vitreo.

Keep Android's original launcher installed. Change the default Home app in
Android Settings whenever you want to switch back.

## Find your way around

| Action | Result |
| --- | --- |
| Swipe right from the first Home page | Today: widgets and suggestions, or optional news |
| Swipe left past the last Home page | App Library |
| Tap Search or pull down outside a panel gesture zone | Local app search |
| Hold an app | App actions; start moving it to arrange Home |
| Tap the gear in Today or Edit Home Screen | Settings |
| Pull down below Android's status bar on the right | Control Center, when enabled |

Use **Settings → Themes & Icons** for iOS 26, iOS 16 Classic or Cyberpunk.
[Themes & wallpapers](THEMES.md) explains character palettes, motion and icon packs.

## Optional integrations

Control Center starts enabled. Connected media, Notification Center, the custom
status bar, notification island, custom Lock Screen, depth and news are optional.
Enabling a feature does not grant its Android permissions automatically.

- [Panels](PANELS.md): controls, notification access and gesture zones.
- [Island](NOTIFICATION_ISLAND.md): alert overlay and placement.
- [Lock Screen](LOCK_SCREEN.md): preview first; Android keeps authentication.
- [News & updates](NEWS_AND_UPDATES.md): sources and installation consent.

## Keep your layout

Use **Settings → Layout & Backup → Export Layout** before a reset or device change.
Import restores the app arrangement and appearance. Photos, Android widget IDs,
recent-app suggestions and device-local activation/permissions are not transferred.
Choose the photo again and add widgets on the destination device.

Release APK updates preserve data when the app ID and signing identity match.
Debug and Preview have separate app IDs and temporary development signatures;
they do not update a release installation. See [signing](../development/SIGNING.md).

## Optional system keyboard

Open **Settings → Keyboard → Manage keyboards**, enable **Vitreo Keyboard**
in Android and return to **Choose keyboard**. Android asks for confirmation
because a keyboard can enter text across apps. You can switch back via the
globe or the system keyboard picker. No companion app is needed.

Search **Languages** for a language or layout. Select several to cycle with
the globe, or clear the selection to follow Android (English fallback).
Hold the globe for the system picker. There are 294 profiles, including
regional and alternate layouts. Hold letters for accents and additional
characters on compact layouts. The **Offline dictionary** label marks profiles
with a bundled frequency list. Other alphabetic profiles can still suggest
your own words and words already in the field. Chinese uses Zhengma codes and a candidate strip. Japanese
uses kana without kanji conversion. Korean and Vietnamese include basic
Hangul and Telex composition. Choose Home, Light, Dark or Cyber.
Adjust the number row, spacing, height, haptics, capitalization, double-space
period and hold delay. Reopen the keyboard to apply changes. Hold Space and
drag horizontally to move the cursor, hold a vowel and slide for accents,
or double-tap Shift for Caps Lock. Tap the smiley to open Recents. Choose
one of the nine emoji categories and scroll vertically. Hold an emoji to see available
skin tones, then tap a variant. The clock tab shows up to 48 recently used
emojis, including the variants you chose. Private fields hide the tab and skip
recording. Tap ABC to return to typing. Only glyphs
supported by your device are shown. If the smiley is hidden, set the utility
key to Emoji in Keyboard settings.

Open **Settings → Keyboard → Offline typing**. **Offline word suggestions**
controls both the suggestion bar and automatic edits. Tap a suggestion to
complete a word or fix a typo. The 54 built-in frequency lists work offline.
Next-word phrases are available in Arabic, Dutch, English, French, German,
Italian, Polish, Portuguese, Russian, Spanish and Turkish. Turn off **Next word
suggestions** to see suggestions only while typing a word.

While Vitreo is active, it asks Android to suppress system spell-check
underlines, even with suggestions off. Apps with their own spell checker
can still mark text. Chinese composition candidates remain available.

The keyboard can use up to 192 preceding characters
from the current field in memory. Private fields and fields that disable
suggestions skip prediction.

- **Auto-correct on Space** fixes common typos, swapped letters and accidental
  double letters when there is a single match.
- **Complete on Space** finishes a unique dictionary match after 3–8 letters
  (default 5). Both automatic edits are off by default. Press Backspace
  immediately to restore your original word, then Space to keep it.
- **Personal dictionary** accepts up to 500 words, one per line, with up to
  40 characters each, including accents and apostrophes. Edit or remove lines and tap Save. Saved words take priority
  in completions and are exempt from correction. The dictionary is shared
  across supported layouts on this device and survives a typing settings reset.

Tap **123** for decimal separators and arithmetic operators. Numeric fields
can restrict which symbols the app accepts. PIN entry keeps a digits-only pad.

### Keyboard size and feedback

Choose **Portrait** or **Landscape** in Size & position to adjust height
and letter size (50–150%) and add a bottom offset (0–60 dp) independently.
Vitreo limits row height on small screens to keep the editor visible. Enable
the landscape full-screen editor if desired and the target app allows it.
Set horizontal and vertical gaps separately (0–10 dp). One-handed mode
aligns the keys left or right at 70–90% of the available width.

Choose what appears on Space, whether Space leaves the symbols layer and
whether to show Emoji, a comma or neither next to it. Enable number or
symbol hints to insert them with a long press. Turning off merged hints
gives the hinted character priority over accents. Number hints hide when
the dedicated number row is enabled. Adjust the hold time (100–700 ms),
key previews, haptics, click sounds and capital labels under Keyboard.
Previews and click sounds are disabled for password and private editors.
Resetting the keyboard appearance and typing preferences keeps your languages.
