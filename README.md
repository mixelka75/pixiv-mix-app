<p align="center">
  <img src="assets/icon.svg" width="128" alt="PixMix icon"/>
</p>
<h1 align="center">PixMix</h1>

<p align="center"><strong>English</strong> · <a href="README.ru.md">Русский</a></p>

<p align="center">
A clean, native pixiv client for Android, Windows, macOS, Linux — and the web.<br/>
No ads, no web wrapper, no Electron — just your art feed.
</p>

<p align="center">
  <a href="https://pixiv.mxl.wtf/"><strong>→ Open in browser</strong></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/mixelka75/pixiv-mix-app/releases/latest"><strong>↓ Download the latest release</strong></a>
</p>

---

## Features

- **For you** shows recommendations from pixiv Discovery when you sign in. Guests see works from the daily ranking.
- **Feed layout** — use the sliders icon above the gallery to switch between masonry, square tiles and one work at a time.
- **Downloads** are available on the artwork page. In the native app you can also press and hold an image in masonry or grid view.
- **Multi-page works swipe inline** — no extra taps to see page 2/3/...
- **Adaptive layout** — phone-style nav on small windows, desktop sidebar on big ones, image grids that follow your window size.
- **Snappy image loading** — full-resolution images preload around the viewport, so scrolling stays smooth.
- **Heart** adds a public pixiv bookmark. Tap again to manage it. Use the separate Like action on the artwork page to rate it.
- **Bookmark icon** opens local collections. To create a private pixiv bookmark, enable sync there and select private visibility.
- **Runs anywhere** — Android, Windows, macOS, Linux native, plus a React web client at [pixiv.mxl.wtf](https://pixiv.mxl.wtf/) with no install at all.
- **Optional self-hosted proxy** — for users behind ISPs that throttle or block pixiv. See [Self-hosted proxy](#self-hosted-proxy-optional) below.

---

## Try it instantly

Just open **<https://pixiv.mxl.wtf/>** in any modern browser — browse daily rankings, search tags and save local collections as a guest. Sign in for recommendations, likes and pixiv bookmarks.
The web client includes masonry, grid and feed views, browsing history and multipage ZIP downloads.

After you sign in, the feed shows pixiv Discovery recommendations. Choose general audiences, all works, or 18+ only above the gallery. These filters respect your [pixiv display settings](https://www.pixiv.net/settings/viewing).

---

## Install (native)

Grab the file for your platform from the [latest release](https://github.com/mixelka75/pixiv-mix-app/releases/latest) (file names below are from `v0.7.0`; the version numbers in filenames change each release):

| Platform | File | What to do |
|---|---|---|
| **Android** | `PixMix-release.apk` | Download to your phone, tap to install. May need *Allow install from unknown sources*. |
| **Windows** | `PixMix-*.msi` (or `.exe`) | Double-click and follow the installer. |
| **macOS** | `PixMix-*.dmg` | Open, drag PixMix.app to Applications. First launch: right-click → Open (unsigned app warning). |
| **Linux (.deb)** | `pixmix_*_amd64.deb` | `sudo apt install ./pixmix_*.deb` — works on Debian/Ubuntu/Mint/Pop. |
| **Linux (AppImage)** | `PixMix-x86_64.AppImage` | `chmod +x PixMix-x86_64.AppImage && ./PixMix-x86_64.AppImage` — works on any distro. |
| **Web** | — | Just open <https://pixiv.mxl.wtf/>. |

---

## First launch

Enter your password only on pixiv. The browser client stores your session in localStorage and sends it through the configured proxy for pixiv API calls. Only use a trusted proxy. Changing its URL in the browser signs you out.

- **Android**: tap *Sign in*, the in-app browser will open the pixiv login page. Sign in like usual.
- **Desktop / Web**: pixiv's WebView login is blocked by Google, so use one of:
  - paste your `PHPSESSID` cookie (the login screen tells you how to grab it from pixiv.net), or
  - click *Open pixiv.net in browser*, sign in there, then come back and paste the cookie.

> **HiDPI on Linux (Hyprland/Sway)**: GUI looks tiny? Run with `PIXMIX_SCALE=2 ./PixMix-x86_64.AppImage`. GNOME and KDE auto-detect.

---

## Self-hosted proxy (optional)

If pixiv is slow or blocked at your ISP, you can route everything through your own VPS — usually faster than VPN, no client-side setup beyond pasting a URL and a token. The repo ships a one-shot nginx template.

See **[DEVELOPMENT.md → Self-hosted proxy](DEVELOPMENT.md#self-hosted-proxy)** for the deployment recipe.

In the app: **Settings → Use proxy** → enter your URL + token. Your pixiv session is preserved when toggling the proxy on or off.

---

## Build from source / contribute

Android and desktop use Kotlin and Compose Multiplatform. The browser client in `web/` uses React and TypeScript. Everything you need to set up the toolchain, run from sources, and ship a release is in **[DEVELOPMENT.md](DEVELOPMENT.md)**.

---

## License

No license set yet — treat as all-rights-reserved.
