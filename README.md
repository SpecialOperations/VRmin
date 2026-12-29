<div align="center">

<img src="docs/media/obelisk-vr-icon.png" alt="Obelisk VR" width="160">

# Obelisk VR

**Meta Quest companion app for [Obelisk FX](https://github.com/SpecialOperations/Obelisk) on Apple Silicon Macs.**

Based on [VRmin by thevermin](https://github.com/thevermin/vrmin) (GNU GPL v3.0) · Installs side-by-side as `com.specialoperations.obeliskvr`

[**Download APK**](../../releases/latest) · [Desktop overlays & playspace drag](#desktop-overlays-and-playspace-drag) · [Upstream VRmin](https://github.com/thevermin/vrmin)

</div>

> [!IMPORTANT]
> **Obelisk VR (Quest Companion for Obelisk FX):** This fork builds the **Obelisk VR** Meta Quest companion app (`com.specialoperations.obeliskvr`), based on **VRmin by thevermin** ([github.com/thevermin/vrmin](https://github.com/thevermin/vrmin), GNU GPL v3.0). It uses its own application ID, launcher name, and icon so it installs side-by-side alongside upstream VRmin (`com.vrmin.app`) and pairs directly with **[Obelisk FX](https://github.com/SpecialOperations/Obelisk)** on Apple Silicon Macs (including Easy Anti-Cheat PCVR titles like VRChat via Voile's Linux Engine).
>
> **Additions in Obelisk VR (`*-obelisk` releases):**
> - **Side-by-Side Application ID & Branding (`com.specialoperations.obeliskvr`):** Distinct package ID, **Obelisk VR** launcher name, and Obelisk VR icon so it coexists cleanly with upstream VRmin (`com.vrmin.app`).
> - **[Desktop overlays and playspace drag](#desktop-overlays-and-playspace-drag):** XSOverlay-style Layout Mode (double-tap **Y** by default), inner-wrist **Wristwatch**, persistent Layouts 1–3, per-window Pin/Lock/Anchor/Opacity/FPS (`15/30/60`), **Hide all / Restore**, floating **XSOverlay Notifications**, virtual keyboard, and stick-free playspace drag (**Grip + X** / **Grip + A**, plus **L3**/**R3**).
> - **Low-Latency UDP+FEC+LTR & Live Quest SGSR Upscaling:** Batched `recvmmsg()` zero-copy UDP + Reed-Solomon FEC + LTR streaming over USB-C CDC-NCM and Wi-Fi, Display Lock pacing, and live mid-game Snapdragon SGSR headset upscaling.
> - **In-Game Mac VR Gameplay Recording:** Start/stop hardware MP4 recordings directly to your Mac from **Quick Settings**, including resolution, FPS, bitrate, camera view, codec, game audio + Quest mic mixing, and an optional live **Performance HUD Overlay**.
> - **Real Headset Floor & Native VRChat Standing / Seated Play:** Defaults to your real Quest Guardian floor height (`Floor & play height = Real`) so VRChat's Standing and Seated Play modes switch cleanly out of the box, with optional seated height boosts (`1.60–1.90 m`) for games without Seated Play.
> - **Quest Pro / Quest Headset Microphone Fix:** Captures 48 kHz 16-bit mono `UNPROCESSED` audio in `SHARED` + `PERFORMANCE_MODE_NONE` mode so it coexists cleanly with Horizon OS's `com.oculus.micservice` on Quest Pro's single-slot `record_24` input (zero `AudioFlinger` track invalidation loops), with preset rotation on prolonged digital silence and automatic `Obelisk VR Mic` routing in Obelisk FX.
> - **In-VR Floating Mac Desktop & Locked 90 FPS Fix:** Proper 90 Hz game + 30 fps desktop MediaCodec timestamps and dynamic AVC decoder selection prevent Qualcomm Venus `HW_OVERLOAD`, unlocking simultaneous VR game + multi-window Mac Desktop decoding at locked 90 FPS.
> - **1:1 Live Settings Sync with Obelisk FX:** Two-column **Quick Settings** and lobby menus synchronized bidirectionally with Obelisk FX (presets, resolution, refresh rate, HEVC/H.264 codec, bitrates up to 500 Mbps, Mac desktop audio routing, Quest mic, recording, frame generation, performance HUD, USB-C cable-only, floor/play height, Playspace Drag, and Desktop Overlay / Wristwatch controls).
> - **Native 26-Joint Skeletal Hand Tracking (`XR_EXT_hand_tracking`):** Streams all 26 hand joints directly to Obelisk FX / VRChat with per-hand Touch Pro / Touch controller arbitration (set your controllers down to seamlessly switch to bare hands).
> - **Meta Quest Pro Eye & Face Tracking:** Full eye gaze and 70-expression facial tracking for VRChat OSC (`VRCFaceTracking`), including live background passthrough during Obelisk FX's 6-step tongue calibration wizard.
> - **In-App Wi-Fi Self-Updater & USB-C Auto-Upgrade:** Reports installed version and headset model to Obelisk FX, prefers USB-C automatically when plugged in, and downloads APK updates over Wi-Fi with live progress and Horizon OS native installer prompts (plus opt-in silent `su` install on rooted headsets).

> [!NOTE]
> **Yes, VRmin is vibe-coded.** It was built by describing what I wanted to an AI (Claude) and testing every
> version on my own Mac and Quest. [More about that below.](#a-note-on-vibe-coding)

---

## Desktop overlays and playspace drag

With a game running, tap the **gear on your wristwatch** or hold **Left Menu** to open Quick Settings. The menu still works with the watch and controller shortcut turned off. Update both Obelisk FX and VRmin for all bindings.

| Action | Quest Touch controls |
| --- | --- |
| Show or hide Layout Mode | Double-tap **Y** by default, use the watch or choose **Edit** in Quick Settings. Saved shortcuts stay selected. You can switch to double-tap **X**, **Menu**, or **No button**. |
| Add windows | Choose **+ Screen** or an app in the layout toolbar. Switch among Layout 1–3 to recall different sets of windows. |
| Keep a window in view | **Pin** it. **Done** hides the toolbar and unpinned windows. **Lock** lets the laser pass through the window outside Layout Mode. |
| Temporarily hide pinned windows | Choose **Hide all** on the watch or in Quick Settings. **Restore** returns to the prior visibility mode without changing pins. |
| Point and click | Trigger clicks, A/X right-clicks, B/Y middle-clicks. The stick scrolls. The face button assigned to Layout waits up to 450 ms for a second tap before sending a single mouse click. A and B on the right controller stay immediate. |
| Arrange a window | Hold Grip to move. Add the stick to adjust distance, or Trigger and the stick to resize and curve. |

**Playspace drag** starts off. Choose **Grip + X** (left) or **Grip + A** (right) under Movement and controls. Aim away from panels, squeeze Grip first, then hold the face button and move your hand. Release to stop. Keep Grip held and tap the same face button twice without moving to reset. Grip + X takes priority over the X shortcut while dragging.

The original **L3** and **R3** options use a held stick click to drag and two quick clicks to reset. **Reset position** in Quick Settings and Meta recenter also reset the offset.

## What is VRmin?

Macs can't run SteamVR games. VRmin makes it happen: it runs the **Windows version** of your Steam VR games on your
Mac (using Wine and a Metal translation layer), and streams the picture to your **Meta Quest** over Wi‑Fi, with your
head and hand movements going back the other way.

There are also early **Windows** and **Linux** versions (beta) that stream the Steam VR games on your PC to the Quest
in the same way: see [Windows and Linux (beta)](#windows-and-linux-beta).

It is two apps that work together:

| | App | What it does |
|---|---|---|
| 💻 | **VRmin Host** (Mac) | Installs and runs Steam for Windows, opens your VR games, and streams them (plus your Mac's screen, windows and sound) to the headset. |
| 🥽 | **VRmin** (Quest) | Your virtual room: the game stream, your Mac's desktop and windows, menus, hands and controllers. |

## Features

### 🎮 SteamVR games on your Mac
Your SteamVR library, running on Apple Silicon. Tested with games like **SUPERHOT VR**, **Beat Saber**, **Aircar** and **Kayak VR: Mirage** ([full list](../../discussions/6)).
VRmin picks the right way to run each game automatically: OpenXR straight to VRmin, OpenVR through OpenComposite
(lighter), or the **real SteamVR** (beta), with its menu in the headset and its controller profiles, like on a Windows
PC. Games made for other controllers (like The Lab or DOOM VFR) open with SteamVR when it's installed.

<img src="docs/media/library.jpg" alt="Your SteamVR library inside VRmin" width="640">

### 🖥️ Your Mac in your room
Your whole desktop, or any single window, floating wherever you want. Watch, browse and work on a giant screen.

<img src="docs/media/desktop.gif" alt="Mac windows floating in VR" width="640">

### ✋ Your real hands, over every window
Hand tracking with your real (passthrough) hands, so you always see what you're doing. Controllers are always visible
too. Touch windows directly, or point with the laser.

<img src="docs/media/hands.gif" alt="Real hands over the Mac's windows" width="640">

### 🌌 Pick your room
A living room, space, a cinema… or mixed reality with your real desk still there.

<img src="docs/media/rooms.gif" alt="Choosing a virtual room" width="640">

### ⚙️ Game settings without leaving the game
Quality, sharpness, frame rate, codec and more, per game, from a menu inside VR.

<img src="docs/media/settings.gif" alt="In-game settings menu" width="640">

### 🚪 Need the real world? Draw a portal
Draw a circle in the air with your hand and see through to your real room (and pet your cat).

<img src="docs/media/portal.gif" alt="Drawing a passthrough portal" width="640">

### 🛋️ Sentinel Mode: play without wearing the headset
Put the Quest on your monitor: it tracks you with its cameras while the game shows on your Mac's screen.

<img src="docs/media/sentinel.gif" alt="Sentinel Mode: playing Beat Saber without wearing the headset" width="640">

### And more
- **Flat games** on a giant screen, and **side‑by‑side 3D videos** that pop with one tap
- **Direct GPU copy**: game frames go from the game to the video encoder without leaving the GPU
- **Foveated encoding**: sharper in the center, where you look
- **Controller vibration** in your games, and soft taps in VRmin's own menus
- **Your Mac's sound** in the headset, and the **headset keyboard** types on your Mac
- **Your microphone in games**: the Quest's own, or any microphone on your Mac
- **Simple quality settings**: Low, Medium, High or Ultra, with the right one for your Mac marked
- English and Spanish

## How it works

```
 Steam VR game (Windows)                                            Meta Quest
        │                                                               ▲
   Wine + DXMT ── DirectX 11 → Metal                                    │ H.265 / H.264 video + sound (Wi‑Fi)
        │                                                               │
 VRmin OpenXR runtime ── frames (shared GPU textures) ──► VRmin renderer (Mac) ── encoder
 (or SteamVR + VRmin's driver)                                          │
        ▲                                                               │
        └──────────────── head & hand tracking ◄────────────────────────┘
```

## Requirements

- A Mac with **Apple Silicon** (M1 or newer), **macOS 14.2** or newer, and Rosetta 2
- A **Meta Quest 3 or 3S** (recommended). **Quest 2** works too (confirmed by testers); **Quest 1** and **Quest Pro**
  are experimental: see [Older headsets](#older-headsets)
- The Mac and the Quest on the **same Wi‑Fi** network (5/6 GHz, or the Mac on Ethernet, works best)
- A Steam account with your VR games, and space for them (VRmin installs its own Steam for Windows: games are
  downloaded again there)
- **Windows PC (beta):** 64-bit Windows 10 or 11, an NVIDIA, AMD or Intel graphics card, and Steam with your VR games
- **Linux PC (beta):** Steam with your VR games (with Proton), X11, PulseAudio or PipeWire, WebKitGTK 4.1, and a
  graphics card that can encode video (VA-API on AMD and Intel, or NVENC on NVIDIA with driver 520 or newer)
- **Real SteamVR on the Mac (optional, beta):** install SteamVR from VRmin's Steam (Library › Tools)

### Older headsets
VRmin runs on Quest 1, Quest 2 and Quest Pro. Quest 2 has been confirmed working by testers; Quest 1 and Pro haven't been
tested yet, so expect some rough edges. These
features need hardware that older headsets don't have, so they probably won't work (or will work differently):

| Feature | Quest 2 / Pro | Quest 1 |
|---|---|---|
| Passthrough (portal, mixed reality room, seeing your room) | Black and white on Quest 2, color on Pro | Not available |
| Real hands with soft edges | Hard edges (needs Quest 3's camera access) | Not available |
| USB-C cable connection | Works with recent system updates | Probably not (old system) |
| Refresh rate | Up to 120 Hz | 72 Hz only |
| Several Mac windows at once | Works | May be limited (old system) |

Older headsets also have weaker video decoders: if the picture stutters, lower the quality in VRmin Host's settings
(this also makes the Mac work less). If you try VRmin on an older headset, please tell us how it went in an
[Issue](../../issues)!

## Install

### 1. On your Mac
1. Download **`VRmin Host <version>.zip`** from [Releases](../../releases/latest) and double‑click it.
2. Drag **VRmin Host** to your **Applications** folder.
3. The first time, **right‑click → Open** (macOS warns because the app isn't from the App Store). On newer macOS
   versions, if it still won't open, go to **System Settings → Privacy & Security** and click **Open Anyway**.
4. In VRmin Host, click **Install** next to *Windows games engine*, then **Install** next to *Steam*.
5. Open Steam from VRmin Host, sign in, and download your VR games.
6. macOS will ask for **Screen Recording** (to show your desktop and windows) and **Accessibility** (for the pointer
   and keyboard) permissions.

### 2. On your Quest
1. Turn on [developer mode](https://developers.meta.com/horizon/documentation/native/android/mobile-device-setup/)
   on your Quest.
2. Download **`VRmin-<version>.apk`** from [Releases](../../releases/latest) and install it with
   [SideQuest](https://sidequestvr.com) (or `adb install VRmin-<version>.apk`).
3. Find it in **Library → Unknown sources → VRmin**.

Once VRmin Host is set up, it can also install and update the Quest app for you: turn on **Sentinel Mode**'s tools
in VRmin Host, connect the Quest with a USB-C cable and click **Install** next to *Quest app*.

### 3. Play
Open **VRmin Host** on the Mac and **VRmin** on the Quest. The Quest finds your Mac by itself: pick it and connect.
Choose a game from the **Games** tab, and play.

### Updates
VRmin Host checks for new versions by itself: when there's one, click **Update** at the top. The Quest app updates
from VRmin Host too, over the USB-C cable. On Windows and Linux, VRmin Host updates itself the same way.

### Windows and Linux (beta)
There are also early versions for PCs, from the [Releases](../../releases/latest):
- **Windows:** download **VRmin Windows**, unzip it and open **VRmin Host.exe**. It plays your Steam VR games on the
  Quest and shows the Windows desktop in the headset.
- **Linux:** download **VRmin Linux**, extract it and open `vrmin-host`. Your Steam VR games (with Proton) use VRmin
  while VRmin Host is open; when you close it, your VR settings go back to how they were.

The steps are in the `README.txt` file inside each one.

## FAQ

**Which games work?**
Many SteamVR games that use DirectX 11 work, but not all of them. VRmin Host shows what it detected for each game and
lets you try another way to run it (its menu › **VR system**). If a game doesn't work well with OpenComposite, try the
real SteamVR: it's usually the most stable. If the real SteamVR is slow or won't open, try OpenComposite, which uses
less memory. Games with anti‑cheat or DirectX 12 usually don't work yet. Support for Vulkan games is experimental.

**How much latency is there?**
Around 50–60 ms from your head moving to the picture changing, on a good 5 GHz Wi‑Fi network. The first minutes
of a game are slower while it prepares its graphics.

**Is it safe? Does it touch my games?**
VRmin doesn't modify or redistribute game files. It downloads Wine, DXMT, OpenComposite and the official Steam
installer on your Mac, and it doesn't collect any data.

**Something doesn't work.**
Click **"Something's wrong"** in VRmin Host (it collects the logs into a .zip on your Desktop) and open an
[Issue](../../issues/new/choose) with it.

**Does it work on Windows or Linux?**
Yes, in beta: download **VRmin Windows** or **VRmin Linux** from the [Releases](../../releases/latest) (see
[Windows and Linux (beta)](#windows-and-linux-beta)). They haven't been tested much yet, so please tell us how it goes.
The Mac version is still the main one.

**Where can I ask questions, share ideas or tell you which games work?**
In [Discussions](../../discussions). Compatibility reports (even "it works great!") are very welcome as
[Issues](../../issues/new/choose) too.

## A note on vibe coding

I'll be honest: nobody likes vibe-coded projects, and deep down I'm the first one to hate on them. But sometimes
people need a tool that nobody else is willing to make. Mac users have waited years to play SteamVR games, and no one
was going to build this for us. That's the idea VRmin was born from.

So VRmin was written with AI, and tested for hours on real hardware, one game at a time. It is open source so
anyone can read every line, check what it does, and make it better. If you find something ugly, a pull request is
very welcome.

## Building from source

See [docs/BUILDING.md](docs/BUILDING.md).

## Support

VRmin is free. If you enjoy it, you can buy me a coffee: **[☕ ko-fi.com/thevermin](https://ko-fi.com/thevermin)**

## License

VRmin © 2026 thevermin, licensed under the [GNU GPL v3.0](LICENSE) with additional terms
([NOTICE.md](NOTICE.md)): if you share a modified version, keep it open source under the same license, credit the
original (**"Based on VRmin by thevermin"**, with a link to this repository) and use a different name and logo.

Third‑party software: [third-party notices](mac/app/recursos/LICENCIAS_DE_TERCEROS.md). VRmin is an independent project, not
affiliated with Meta, Valve or Apple.
