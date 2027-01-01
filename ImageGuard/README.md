# ImageGuard

An Android app that removes explicit/pornographic images from your phone and filters them out of
web searches, websites and ads. Photos are checked on the phone and are never uploaded.

## What it does

- **Auto-protect**: watches the photo library and checks every new photo, screenshot and download as
  soon as it is saved. Explicit images are removed straight away, and you get a notification.
  Restarts by itself after a reboot.
- **Scan all photos**: checks every image already on the phone (Gallery, Downloads, WhatsApp, etc.).
- **Removed images**: flagged images are moved into a private, hidden quarantine, not deleted outright.
  You can restore false alarms (they won't be flagged again) or delete everything permanently.
- **Sensitivity**: choose how strict it is (default: remove anything scoring 60% or higher).
- **Web search, adult site & ad filter** (works in every browser and app):
  - forces **SafeSearch** on Google, Bing and DuckDuckGo, so explicit images are hidden from
    search and image results (YouTube is deliberately left out of Restricted Mode: its lookups
    skip the family DNS and go to Cloudflare 1.1.1.1);
  - blocks ~150,000 adult, advertising, tracker and malware domains (StevenBlack hosts list);
  - looks up every other site through **AdGuard Family DNS**, a second filter for adult sites and ads;
  - optionally blocks **Steam Community images** (Community Hub artwork, screenshots, Workshop and
    guide images, and images shared in Steam chat) while the store, login, Steam Guard and chat
    keep working;
  - blocks common ways apps get around it (Firefox/Chrome encrypted DNS, hard-coded DNS servers).

  It runs as a local VPN that only handles DNS (website-name lookups). Your other traffic is not
  routed through it. AdGuard sees which site names are looked up, not the pages or content.

## Install on a Samsung phone

1. Open the latest **ImageGuard** release on this repository's *Releases* page on your phone and
   download `ImageGuard-N.apk`.
2. Open the file. If asked, allow your browser / My Files to **install unknown apps**.
   (If Samsung **Auto Blocker** is on, turn it off in Settings → Security and privacy → Auto Blocker first.)
3. Open ImageGuard and complete setup:
   - **Allow file access** → switch on *Allow access to manage all files*.
   - **Allow notifications**.
   - **Turn off battery optimisation** → *Allow*. On Samsung also check
     Settings → Battery → Background usage limits and make sure ImageGuard is not in *Sleeping/Deep sleeping apps*.
4. Switch on **Auto-protect**, then tap **Scan all photos now**.
5. Switch on **Filter web searches, adult sites & ads** and accept the VPN request. Then:
   - tap **Make it always-on**, tap ⚙️ next to ImageGuard, and turn on **Always-on VPN** and
     **Block connections without VPN** (keeps it running and makes it harder to switch off);
   - in Chrome: Settings → Privacy and security → **Use secure DNS** → off;
   - in phone Settings → Connections → More connection settings → **Private DNS** → Off or Automatic.

## Only allow Google Chrome

With **Only allow Google Chrome** on, opening any other browser (Samsung Internet, Opera, Opera GX,
Firefox, Brave, Edge, Tor, DuckDuckGo and others, including ones downloaded later) sends you to the
home screen and shows a "blocked" screen with buttons to open Chrome or uninstall the other browser.
It needs **Usage access** (to see which app is on screen) and **Display over other apps** (to
cover it). Android doesn't let an app stop other apps being downloaded, but downloaded browsers
can't be used. Set Chrome as the default browser so links open there.

Search engines that can't be forced into SafeSearch (Brave Search, Yandex, Yahoo, Startpage,
Ecosia, Qwant, Kagi and others) are blocked by the web filter in every browser, so Chrome searches
go through Google, Bing or DuckDuckGo with SafeSearch locked on.

## Reddit

**Block the Reddit app** covers the official Reddit app and third-party Reddit apps (Infinity,
Boost, RedReader, Sync, Relay and others) with the blocking screen when opened, including ones
downloaded later. **Also block the Reddit website** blocks reddit.com and Reddit's image and video
servers in every browser and app.

## X (Twitter)

**Block the X (Twitter) app** covers the X app and X Lite with the blocking screen when opened.
**Also block the X (Twitter) website** blocks x.com, twitter.com, twimg.com (X's images and
videos) and t.co (its link shortener) in every browser and app, so X posts embedded on other sites
and t.co links stop working too.

## Live2D viewers

**Block Live2D viewers** blocks Live2D / Spine model viewer websites (l2d.su, Azur Lane, NIKKE and
Blue Archive viewers, and any site whose name contains "live2dviewer" or similar) plus the
Live2DViewerEX app. Viewers hosted on GitHub Pages can only be blocked per account, because DNS
filtering sees only the site name, not the page path.

## Adult game wikis

**Block adult game wikis** blocks wikis for pornographic games (they each have their own address on
Fandom and Miraheze), adult game stores, forums and databases (Nutaku, F95zone, DLsite, FANZA,
VNDB), explicit image boards, and any site whose address contains hentai, nsfw, r18, eroge, ecchi,
rule34, porn or lewd. Wikis for normal games stay open; a single explicit page on a normal wiki
can't be blocked, because DNS filtering only sees the site's name.

## Screen checking

**Check the screen for nudity** (Android 11+) runs as an accessibility service. About once a second,
or when the screen changes, it takes a private screenshot, scores it on the phone with the same
model as the photo scan (in overlapping square tiles), and covers the screen in black if nudity is
found. Touches pass through the cover so you can scroll away or go back. YouTube and Netflix (the
apps, and their websites in Chrome) are never checked. Screenshots are never saved or sent.
Limits: an image can show for up to about a second before it is covered, small pictures may be
missed, and apps that block screenshots (banking apps, some video apps) can't be checked.

## Lock

**Lock now** (top of the main screen) makes protection hard to switch off:

- Auto-protect and the web filter can't be turned off, and sensitivity can only be made stricter.
- ImageGuard can't be uninstalled (it uses Android's device-admin feature only for this).
- Removed images can't be viewed or restored.
- If the web filter or uninstall protection is switched off in Android's Settings, ImageGuard
  turns the filter straight back on where it can, and otherwise shows a persistent alert and asks
  for it to be re-enabled every time the app is opened.

Unlocking needs a random code that is never shown. **Unlock… → Request code** starts a 7-day wait,
measured with internet time so changing the phone's clock doesn't help, after which the code
appears in the app. The request can be cancelled at any time. Updates to newer versions still
install while locked.

What it can't stop: a factory reset, booting into Safe Mode, or deliberately working through
several Android settings screens (turning off Always-on VPN or device admin). It is designed to
add enough friction to get past a moment of temptation, not to be unbreakable.

## Limits

- The photo scanner checks **image files** saved on the phone, not videos.
- The web filter works per website, not per image: it can't hide individual explicit images on
  general-purpose sites that aren't blocked (e.g. Reddit, X/Twitter), and ads served from the same
  domain as the content (YouTube, Instagram, Facebook in-app ads) still show.
- Only one VPN can run at a time, so it can't be combined with another VPN app.
- No classifier is perfect: some explicit images may be missed and some normal photos
  (e.g. swimwear) may be flagged. Use the sensitivity slider and the Removed-images screen to tune it.

## Building

GitHub Actions builds the APK on every push (`.github/workflows/imageguard-apk.yml`), runs the unit
tests, and publishes the APK as a release. To build locally: install the Android SDK, save the domain
list from the workflow's *Download web blocklist* step as `app/src/main/assets/blocklist.txt`
(optional; without it only AdGuard's filtering applies), and run `./gradlew assembleRelease`.

### Permanent signing key (required for releases)

Android only installs an update over an existing app when both are signed with the same key,
and a locked ImageGuard can't be uninstalled, so every release must use the same key. CI derives
it from one repository secret: in GitHub open **Settings → Secrets and variables → Actions →
New repository secret**, name it `IG_SIGNING_SEED`, and paste a long random phrase (at least
16 characters). Keep a private copy: a different phrase means a different key. Builds without the
secret still compile and run the tests, but are not published as releases.

## Credits

Web blocklist: [StevenBlack/hosts](https://github.com/StevenBlack/hosts) (MIT), downloaded at build
time. Upstream filtering: [AdGuard Family DNS](https://adguard-dns.io/en/public-dns.html).

The classifier is Yahoo's [open_nsfw](https://github.com/yahoo/open_nsfw) model (BSD 2-Clause),
using the TensorFlow Lite conversion from
[devzwy/open_nsfw_android](https://github.com/devzwy/open_nsfw_android) (Apache 2.0).
