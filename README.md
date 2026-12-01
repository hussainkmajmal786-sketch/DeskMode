# DeskMode

Plug your Android phone into a laptop and get a full desktop: taskbar, Start menu,
resizable app windows, keyboard, mouse and sound. The phone does all the computing;
the laptop is only the screen and keyboard. Like Samsung DeX, but for any Android 10+ phone.

```
 Phone (Android)                         USB cable              Laptop
 ┌─────────────────────────────┐                      ┌──────────────────────────┐
 │ DeskMode app (desktop UI)   │                      │ deskmode.py              │
 │   on a virtual display ─────┼── H.264 video ──────▶│   scrcpy: decode + show  │
 │   apps in freeform windows  │◀── keyboard/mouse ───┼── full screen            │
 │   audio ────────────────────┼── sound ────────────▶│                          │
 └─────────────────────────────┘                      └──────────────────────────┘
```

## Setup (once)

1. **Phone:** Settings → About phone → tap *Build number* 7 times. Then in
   Developer options turn on **USB debugging**.
2. **Laptop:** install [scrcpy](https://github.com/Genymobile/scrcpy) 3.1 or newer
   - Windows: `winget install Genymobile.scrcpy`
   - macOS: `brew install scrcpy`
   - Linux: see the scrcpy page
3. Install Python 3.8+ on the laptop.
4. Get `DeskMode.apk`: download the **DeskMode** artifact from this repo's
   GitHub Actions tab (it builds on every push), and put it next to `deskmode.py`.

## Use

- **Windows:** double-click `laptop/DeskMode.bat`
- **Linux / macOS:** `./laptop/deskmode.sh`

Plug in the phone. On first run the script turns on Android's resizable-window
setting and installs the app, then the desktop opens full screen. Unplug and
plug back in: it reconnects by itself.

### What you get (v0.3, "dusk glass")

- Floating glass taskbar above every window: Apps button, pinned and open apps
  (a bar under the app you're using, a dot under the others), clock
- **Phone island**: your phone's name, battery ring and notification count.
  Click it for Wi-Fi, Bluetooth, volume and your phone's notifications
- Start menu with search, a pinned row, all apps and quick toggles
- Apps open as laptop-sized windows that zoom out of the icon you clicked
- Right-click menus with the app's name, and the screen dims behind open panels
- Manrope type throughout (SIL Open Font License, see `app/src/main/assets/fonts/OFL.txt`)

| Key / action | What it does |
| --- | --- |
| Windows key | Open / close Start menu |
| Just start typing | Search apps |
| Enter | Open first search result |
| Right-click an app | Open full screen, pin to taskbar/desktop, app info, uninstall |
| Right-click desktop | Change wallpaper, display settings |
| Right Ctrl + F | Leave / enter full screen |
| Right Ctrl + H / B | Home / Back on the phone |

Options: `--windowed`, `--screen-off` (save phone battery), `--size 1920x1080`,
`--dpi 180`, `--codec h265`, `--bitrate 24M`, `--no-audio`, `--undo-setup`.

## If something looks wrong

- **Apps open full screen, not as windows:** restart the phone once after the
  first run (some phones only read the window setting at boot).
- **Laggy:** use a USB 3 cable/port, or try `--codec h265`, or `--fps 30`.
- **Black screen:** try `--windowed` and `--codec h264`. A few phones block
  virtual displays.
- **Clicking the empty desktop hides open windows:** click the app on the taskbar
  to bring it back (Android treats the desktop as a full-screen app).
- **Undo the phone setting:** `deskmode.py --undo-setup`

## Build from source

Open the folder in Android Studio and run, or `./gradlew :app:assembleRelease`.
The app has no libraries: plain Android framework, Kotlin, UI built in code.

## Project layout

```
app/src/main/java/com/ajmalhussain/deskmode/
  DesktopActivity.kt   wallpaper + desktop icons (full screen on the laptop)
  DeskService.kt       taskbar + start menu as always-on-top overlay windows
  TaskbarView.kt       the taskbar
  StartMenuView.kt     the apps panel + shared app grid
  GlassMenu.kt         right-click menus
  WindowLauncher.kt    opens apps as laptop-sized windows with zoom animation
  Desk.kt              shared state: apps, pins, running apps
  AppRepository.kt     installed apps, pins, settings
  Ui.kt                colours, motion curves, glass, hover effects
laptop/
  deskmode.py          connects, sets up the phone, runs scrcpy, reconnects
```

## Roadmap

- Own laptop client (replace scrcpy) with file drag-and-drop and clipboard sync
- Running-apps list on the taskbar, window snapping
- Phone notifications in a desktop notification center
- Wireless mode

© Ajmal Hussain. MIT License.
