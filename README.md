<p align="center">
  <img src="docs/images/thimble-hero.png" alt="Thimble: browse the web, thumbs-first. A gaming handheld showing Thimble's start page.">
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/dakingeman/thimble?style=flat-square&color=2A2C35&labelColor=16171D&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-10%2B%20%C2%B7%2064--bit-2A2C35?style=flat-square&labelColor=16171D" alt="Android 10 or newer, 64-bit">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/dakingeman/thimble?style=flat-square&color=2A2C35&labelColor=16171D" alt="Licence: GPL-3.0"></a>
  <img src="https://img.shields.io/badge/engine-Firefox%20(GeckoView)-2A2C35?style=flat-square&labelColor=16171D" alt="Firefox's engine">
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/badge/Download%20the%20APK-3E8E6B?style=flat-square&logo=android&logoColor=FFFFFF&labelColor=3E8E6B" alt="Download the APK" height="34"></a>
  &nbsp;
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/dakingeman/thimble"><img src="https://img.shields.io/badge/Get%20it%20with%20Obtainium-2A2C35?style=flat-square" alt="Get it with Obtainium" height="34"></a>
</p>

<p align="center">
  <a href="#install">Install</a> · <a href="#features">Features</a> · <a href="#controls">Controls</a> · <a href="#privacy">Privacy</a> · <a href="#questions">Questions</a> · <a href="#tested-on">Tested on</a> · <a href="CHANGELOG.md">Changelog</a> · <a href="../../issues/new">Report a problem</a>
</p>

<br>

**Thimble is a free, open-source web browser for Android handhelds that you use with the controller.** Move the pointer with the left stick, scroll with the right, press A to open things, and never reach for the touchscreen. It's made for handhelds like the AYN Odin, Retroid Pocket and Anbernic, and works on any 64-bit Android device with a gamepad.

It runs on Firefox's engine with uBlock Origin built in, so ads, trackers, pop-ups and cookie banners stay out from the first page. The name comes from the thimble that guards your thumb: you browse with your thumbs, Thimble keeps the messy parts of the web away.

Free and open source. No ads, no account, no tracking.

<p align="center"><img src="docs/images/feature-01-wikis-without-junk.png" alt="Ads, trackers and cookie pop-ups kept out"></p>

<p align="center"><img src="docs/images/feature-09-dark-mode.png" alt="Dark mode for every site"></p>

<p align="center"><img src="docs/images/feature-02-snip.png" alt="Snip away a part of the page"></p>

<p align="center"><img src="docs/images/feature-07-right-apk.png" alt="The right APK, picked for your device"></p>

<p align="center"><img src="docs/images/feature-03-no-touchscreen.png" alt="No touchscreen needed"></p>

<details>
<summary><b>More pictures</b></summary>
<br>

<p align="center"><img src="docs/images/feature-05-sites-sort-themselves.png" alt="Sites that sort themselves into groups"></p>

<p align="center"><img src="docs/images/feature-06-groups-your-way.png" alt="Groups with your own icons"></p>

<p align="center"><img src="docs/images/feature-04-one-box.png" alt="One box to search the web or find on the page"></p>

<p align="center"><img src="docs/images/feature-08-downloads.png" alt="Downloads sorted by kind"></p>

<p align="center"><img src="docs/images/feature-10-reader.png" alt="Reader view"></p>

<p align="center"><img src="docs/images/feature-11-page-marks.png" alt="Page marks"></p>

<p align="center"><img src="docs/images/feature-12-find.png" alt="Find on the page"></p>

<p align="center"><img src="docs/images/feature-13-whole-page-screenshots.png" alt="Screenshots of the whole page"></p>

<p align="center"><img src="docs/images/feature-14-plenty-more.png" alt="Plenty more tucked in"></p>

</details>

## Install

1. Download `Thimble-1.0.0.apk` from the [Releases](../../releases/latest) page onto your device.
2. Open it and allow installing from this source when Android asks.
3. Open **Thimble**. A short welcome shows you the buttons; you can take the full tour or skip it.

**Updates:** Thimble can tell you when a new version is out (Settings › About › Tell me about new versions). It asks GitHub once a day and sends nothing else. The free [Obtainium](https://github.com/ImranR98/Obtainium) app can also watch this page and install new versions for you.

**Moving over from Thimble Preview:** the preview is a separate app, so your tabs don't move by themselves.
1. In Thimble Preview, choose Settings › Backup › Save a backup now.
2. In Thimble, choose Settings › Backup › Restore a backup › Find a backup file…, open Download › Thimble › Backups and pick the newest file.
3. Choose what comes back. When everything is there, you can uninstall the preview.

**Requirements:** Android 10 or newer on a 64-bit (arm64) device, and built-in controls or a connected gamepad. The download is about 110 MB, most of it Firefox's engine.

## Features

| Feature | What it does |
|-|-|
| **Made for the controller** | The left stick moves a pointer that catches links (Magnetic), jumps from link to link (Hop) or moves freely (Free). The right stick scrolls, and stops the moment you let go. Every press shows its result straight away. |
| **Ads and trackers stay out** | uBlock Origin is built in and on. Cookie banners close themselves, pop-up windows are kept out, and a short note tells you what Thimble did. You can turn it off for one site. |
| **Private by default** | Firefox's own protections are on too: each site keeps its own cookies, the secure version of a site opens first, tracking tags are taken off links, and known fingerprinters and crypto miners are blocked. See [Privacy](#privacy). |
| **Dark pages** | Bright websites turn dark and soft on the eyes, sites with their own dark look keep it, and nothing flashes white while a page loads. If one part of a page looks wrong, you can fix its colours. |
| **Tabs that look after themselves** | Tabs you haven't touched in a while rest to save memory and battery, and come back where you left them. Sites can sort themselves into groups, and you can make your own groups with icons. Nothing closes for good without you. |
| **One menu for everything** | Y opens the menu: the address, your tabs and groups, search and the page's tools. LB and RB switch tabs anywhere. Hold Y for Settings, hold Start for every button. |
| **Quick search and find** | Press the left stick for quick search: type to search the web in a new tab, with suggestions from your tabs, history and search, or find words on the page you're on. |
| **Downloads that make sense** | See what's downloading and how long is left, open a file straight from the list, and save pictures and video files from a page. On GitHub release pages, Thimble picks the right app file for your device and tells you whether it updates an app you have. |
| **Reader view** | Just the text of an article, in a size and look you choose. |
| **Snip** | Hide a part of a page you never want to see again, like a sticky banner, and Thimble remembers it for that site. |
| **Screenshots** | What you see, the whole page from top to bottom, or just one part. |
| **Page marks** | Hold the right stick to mark a spot; the page opens there next time. |
| **Translate pages** | Pages in other languages can be translated on your device. |
| **Made to fit** | Thimble sizes itself to your device's memory and screen, works on wide, 4:3 and phone screens, and has a pure black look for OLED screens. |
| **Back up and restore** | One file with your tabs, groups and settings. Passwords and sign-ins are never in it. |
| **Quiet sounds** | A soft sound and a short buzz as you move and choose. One press, one sound. Turn them down or off in Settings. |
| **Thread the needle** | When you're offline, the "not connected" page has a small game. You'll find another way in too. |
| **Works with Inlay** | Thimble works with any keyboard, and fits best with [Inlay](https://github.com/dakingeman/inlay), the controller keyboard from the same workshop. |

## Controls

On a page:

| Button | What it does |
|-|-|
| Left stick | Move the pointer · click: quick search (search the web, or find on this page) |
| Right stick | Scroll · click: jump to the top or end · hold: mark this spot |
| A | Open · hold for more on a link (copy, share, download), or to drag |
| B | Back · hold to go forward |
| X | New tab · hold to close tabs, one a second |
| Y | The menu · hold for Settings |
| LB / RB | Switch tabs |
| LT / RT | Page size: smaller or bigger |
| Select | Answer a note, or undo |
| Start | Every button, on one screen |

Thimble shows the buttons in your controller's own icons (Xbox, PlayStation or Switch), and A and B can be swapped in Settings › Controls.

## Privacy

What's on from the first start, with nothing to set up:

- **uBlock Origin** blocks ads and trackers, and **I still don't care about cookies** closes cookie banners.
- **Total Cookie Protection:** each site gets its own cookie jar, so one site can't follow you onto another.
- **HTTPS-First:** the secure version of a site opens whenever there is one.
- **Link cleaning:** click-tracking tags like `fbclid` and `gclid` come off addresses as pages open. Copied and shared links lose campaign tags (`utm_…`) and a few sites' "who shared this" tags too.
- **Global Privacy Control:** every site is told not to sell or share your data.
- **Bounce-tracking protection:** data left by sites that only bounce you through to track you is cleared.
- **Fingerprinters and crypto miners** on Firefox's own lists are blocked.
- **Safe Browsing** warns you before a site known for scams or harmful downloads.

Thimble keeps no passwords itself. Private tabs leave nothing behind, and get no search suggestions. The only thing Thimble ever asks by itself is GitHub's "what's the newest version?", once a day, and you can turn that off.

## Questions

### Which handhelds does it work on?

Anything with Android 10 or newer, a 64-bit chip (arm64) and built-in controls or a gamepad. It's tested on the AYN Odin 2 Portal. Other handhelds should work; if yours doesn't, please [open an issue](../../issues/new) with the model and Android version.

### Can I still use the touchscreen?

Yes. You can tap and scroll as in any browser, and the controller is always there when you pick it up again.

### Do my password manager's logins work?

Thimble hands login boxes to Android's autofill, so the password manager you've set there gets asked. Most password managers only fill website logins in browsers on their own list, and Thimble is new, so it may not be on yours yet. Until then, copy and paste from the password manager works.

### Can I add my own Firefox add-ons?

Not in 1.0. Thimble comes with the add-ons it needs (uBlock Origin, I still don't care about cookies and Dark Reader), checked to work with the controller and kept up to date by themselves.

### Why is it so big?

About 110 MB, and most of that is Firefox's engine. It's the same engine as Firefox for Android, so pages look and work the way they're meant to.

### Is it really free?

Yes. No ads, no in-app purchases, no account. The code is open source under GPL-3.0.

## Tested on

| Device | Android | Result |
|-|-|-|
| AYN Odin 2 Portal | 13 | Everything tested |

## Credits

- Built on [GeckoView](https://mozilla.github.io/geckoview/), Firefox's engine by Mozilla (MPL 2.0).
- Add-ons, installed from Mozilla's add-on site: [uBlock Origin](https://github.com/gorhill/uBlock) (GPL 3.0), [I still don't care about cookies](https://github.com/OhMyGuus/I-Still-Dont-Care-About-Cookies) (GPL 3.0) and [Dark Reader](https://github.com/darkreader/darkreader) (MIT).
- [Readability](https://github.com/mozilla/readability) by Mozilla and [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache 2.0). Icons from [Lucide](https://lucide.dev) (ISC).
- Thanks to forevernolv, Thimble's first tester, who found more in fifteen minutes than I did in a week.

Claude (Anthropic's AI) wrote the code. I came up with the idea, designed it, directed it and tested it on my AYN Odin 2 Portal.

## Licence

Thimble is licensed under the [GNU General Public License v3.0](LICENSE).
