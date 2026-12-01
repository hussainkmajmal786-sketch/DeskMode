#!/usr/bin/env python3
"""
DeskMode laptop client - plug your Android phone in over USB and get a desktop.

The phone does all the computing. This script:
  1. waits for the phone to be plugged in,
  2. turns on Android's resizable-window support (first run only),
  3. installs the DeskMode app on the phone if it's missing,
  4. starts scrcpy with a new virtual display sized to this laptop's screen,
     running the DeskMode desktop, with your keyboard, mouse and sound forwarded,
  5. reconnects automatically if the cable is unplugged and plugged back in.

Needs: Python 3.8+, scrcpy 3.1 or newer (it includes adb), USB debugging on.
Author: Ajmal Hussain
"""
import argparse
import os
import re
import shutil
import subprocess
import sys
import threading
import time

PACKAGE = "com.ajmalhussain.deskmode"
HERE = os.path.dirname(os.path.abspath(__file__))
MIN_SCRCPY = (3, 1)
APP_VERSION = 3   # versionCode of the phone app this script expects; older installs are upgraded
APK_URL = "https://github.com/hussainkmajmal786-sketch/DeskMode/releases/latest/download/DeskMode.apk"

# Developer settings that unlock desktop-style windows on stock Android.
FREEFORM_SETTINGS = {
    "enable_freeform_support": "1",
    "force_resizable_activities": "1",
    "force_desktop_mode_on_external_displays": "1",
}


def say(msg):
    print(f"[DeskMode] {msg}", flush=True)


def die(msg):
    say(msg)
    sys.exit(1)


# ---------------------------------------------------------------- tools

def find_tool(name):
    """Look on PATH, then next to this script, then next to scrcpy."""
    exe = name + (".exe" if os.name == "nt" else "")
    for candidate in (shutil.which(name), os.path.join(HERE, exe), os.path.join(HERE, "scrcpy", exe)):
        if candidate and os.path.isfile(candidate):
            return candidate
    scrcpy = shutil.which("scrcpy")
    if scrcpy:
        sibling = os.path.join(os.path.dirname(os.path.realpath(scrcpy)), exe)
        if os.path.isfile(sibling):
            return sibling
    return None


def scrcpy_version(scrcpy):
    out = subprocess.run([scrcpy, "--version"], capture_output=True, text=True).stdout
    m = re.search(r"scrcpy (\d+)\.(\d+)", out)
    return (int(m.group(1)), int(m.group(2))) if m else (0, 0)


class Adb:
    def __init__(self, path, serial=None):
        self.path, self.serial = path, serial

    def run(self, *args, check=False):
        cmd = [self.path] + (["-s", self.serial] if self.serial else []) + list(args)
        r = subprocess.run(cmd, capture_output=True, text=True)
        if check and r.returncode != 0:
            die(f"adb {' '.join(args)} failed:\n{r.stdout}{r.stderr}")
        return (r.stdout + r.stderr).strip()

    def shell(self, *args):
        return self.run("shell", *args)

    def devices(self):
        out = subprocess.run([self.path, "devices"], capture_output=True, text=True).stdout
        rows = [l.split("\t") for l in out.splitlines()[1:] if "\t" in l]
        return [(s, state) for s, state in rows]


# ---------------------------------------------------------------- phone setup

def wait_for_phone(adb):
    shown = False
    while True:
        devs = adb.devices()
        ready = [s for s, st in devs if st == "device"]
        unauthorized = [s for s, st in devs if st == "unauthorized"]
        if adb.serial:
            ready = [s for s in ready if s == adb.serial]
        if ready:
            adb.serial = ready[0]
            return
        if unauthorized and not shown:
            say("Phone found. Tap 'Allow' on the USB debugging prompt on your phone.")
            shown = True
        elif not shown:
            say("Waiting for your phone... plug it in with USB debugging on.")
            shown = True
        time.sleep(1.5)


def phone_info(adb):
    sdk = int(adb.shell("getprop", "ro.build.version.sdk") or 0)
    model = adb.shell("getprop", "ro.product.model")
    release = adb.shell("getprop", "ro.build.version.release")
    return sdk, model, release


def enable_freeform(adb):
    changed = []
    for key, value in FREEFORM_SETTINGS.items():
        if adb.shell("settings", "get", "global", key) != value:
            adb.shell("settings", "put", "global", key, value)
            changed.append(key)
    if changed:
        say("Turned on resizable app windows (" + ", ".join(changed) + ").")
        say("If apps still open full screen, restart your phone once.")


def disable_freeform(adb):
    for key in FREEFORM_SETTINGS:
        adb.shell("settings", "put", "global", key, "0")
    say("Resizable-window settings turned back off.")


def installed_version(adb):
    m = re.search(r"versionCode=(\d+)", adb.shell("dumpsys", "package", PACKAGE))
    return int(m.group(1)) if m else 0


def ensure_app(adb, apk_path, force):
    version = installed_version(adb)
    if version >= APP_VERSION and not force:
        grant_permissions(adb)
        return
    if version:
        say("Updating the DeskMode app on your phone...")
        force = True
    apk = apk_path or next((os.path.join(HERE, f) for f in ("DeskMode.apk", "app-release.apk", "app-debug.apk")
                            if os.path.isfile(os.path.join(HERE, f))), None)
    if not apk or (force and not apk_path):
        apk = download_apk()
    say(f"Installing {os.path.basename(apk)} on the phone...")
    out = adb.run("install", "-r", "-g", apk)
    if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in out or "signatures do not match" in out:
        # an older build signed with a different key: replace it (pins and wallpaper reset)
        say("Replacing an older DeskMode build that was signed differently...")
        adb.run("uninstall", PACKAGE)
        adb.run("install", "-r", "-g", apk, check=True)
    elif "Success" not in out:
        die(f"Couldn't install the app:\n{out}")
    if installed_version(adb) < APP_VERSION and not apk_path:
        # a stale local APK: fetch the latest one and try again
        adb.run("install", "-r", "-g", download_apk(), check=True)
    say("Installed.")
    grant_permissions(adb)


def grant_permissions(adb):
    """Let the taskbar float above app windows (the 'display over other apps' permission)."""
    adb.shell("appops", "set", PACKAGE, "SYSTEM_ALERT_WINDOW", "allow")
    # phone island shows the phone's notifications
    adb.shell("cmd", "notification", "allow_listener", f"{PACKAGE}/{PACKAGE}.NotifListener")


def download_apk():
    """Fetch the latest DeskMode.apk from GitHub Releases into this folder."""
    import urllib.request
    dest = os.path.join(HERE, "DeskMode.apk")
    say("Downloading the latest DeskMode app from GitHub...")
    try:
        urllib.request.urlretrieve(APK_URL, dest)
    except Exception as e:
        die(f"Couldn't download the app ({e}).\n"
            f"  Download it yourself from {APK_URL}\n  and put it next to this script.")
    return dest


# ---------------------------------------------------------------- screen size

def laptop_screen_size():
    """Physical pixel size of the main laptop screen; falls back to 1920x1080."""
    try:
        if os.name == "nt":
            import ctypes
            ctypes.windll.shcore.SetProcessDpiAwareness(2)
            u = ctypes.windll.user32
            return u.GetSystemMetrics(0), u.GetSystemMetrics(1)
        if sys.platform == "darwin":
            out = subprocess.run(["system_profiler", "SPDisplaysDataType"], capture_output=True, text=True).stdout
            m = re.search(r"Resolution: (\d+) x (\d+)", out)
            if m:
                return int(m.group(1)), int(m.group(2))
        out = subprocess.run(["xrandr", "--current"], capture_output=True, text=True).stdout
        m = re.search(r"current (\d+) x (\d+)", out)
        if m:
            return int(m.group(1)), int(m.group(2))
    except Exception:
        pass
    try:
        import tkinter
        t = tkinter.Tk(); t.withdraw()
        size = t.winfo_screenwidth(), t.winfo_screenheight(); t.destroy()
        return size
    except Exception:
        return 1920, 1080


def pick_dpi(width):
    """160 dpi = 1:1 pixels at 1080p, so apps get a real desktop-sized layout."""
    return max(120, min(320, round(160 * max(1.0, width / 1920))))


# ---------------------------------------------------------------- session

def build_scrcpy_cmd(scrcpy, serial, width, height, dpi, args):
    cmd = [
        scrcpy,
        f"--serial={serial}",
        f"--new-display={width}x{height}/{dpi}",
        "--no-vd-destroy-content",       # closing the window moves apps back to the phone
        "--keyboard=uhid",               # real keyboard: all keys, shortcuts, any language
        "--shortcut-mod=rctrl",          # frees the Windows key for the Start menu
        f"--video-bit-rate={args.bitrate or ('8M' if ':' in serial else '16M')}",   # lighter over Wi-Fi
        f"--max-fps={args.fps}",
        "--stay-awake",
        "--window-title=DeskMode",
    ]
    if args.codec:
        cmd.append(f"--video-codec={args.codec}")
    if not args.windowed:
        cmd.append("--fullscreen")
    if args.screen_off:
        cmd.append("--turn-screen-off")
    if args.no_audio:
        cmd.append("--no-audio")
    return cmd


DISPLAY_RE = re.compile(r"New display: .*\(id=(\d+)\)")


def open_desktop(adb, display_id):
    """Start the desktop full screen on the laptop display (not as a small window)."""
    adb.shell("am", "start", "--display", str(display_id), "--windowingMode", "1",
              "-n", f"{PACKAGE}/.DesktopActivity")


def run_session(adb, cmd):
    """Run scrcpy, echo its output, and open the desktop as soon as the virtual display exists."""
    proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                            text=True, errors="replace", bufsize=1)
    opened = False
    for line in proc.stdout:
        print(line, end="", flush=True)
        m = DISPLAY_RE.search(line)
        if m and not opened:
            opened = True
            threading.Thread(target=open_desktop, args=(adb, m.group(1)), daemon=True).start()
    return proc.wait()


def main():
    p = argparse.ArgumentParser(description="Use your Android phone as a desktop computer on this laptop.")
    p.add_argument("--size", help="desktop size, e.g. 1920x1080 (default: this laptop's screen)")
    p.add_argument("--dpi", type=int, help="desktop density (default: auto, 160 at 1080p)")
    p.add_argument("--windowed", action="store_true", help="open in a window instead of full screen")
    p.add_argument("--screen-off", action="store_true", help="turn the phone's own screen off to save battery")
    p.add_argument("--no-audio", action="store_true", help="keep sound on the phone")
    p.add_argument("--bitrate", help="video bit rate (default 16M over USB, 8M over Wi-Fi)")
    p.add_argument("--fps", type=int, default=60, help="max frame rate (default 60)")
    p.add_argument("--codec", choices=["h264", "h265", "av1"], help="video codec (default h264)")
    p.add_argument("--serial", help="phone serial, if several are connected")
    p.add_argument("--apk", help="path to DeskMode.apk to install")
    p.add_argument("--reinstall", action="store_true", help="reinstall the phone app")
    p.add_argument("--once", action="store_true", help="don't wait for reconnects; exit after one session")
    p.add_argument("--undo-setup", action="store_true", help="turn the phone's window settings back off and exit")
    p.add_argument("--dry-run", action="store_true", help="print the scrcpy command and exit")
    args = p.parse_args()

    if args.size:
        m = re.fullmatch(r"(\d+)x(\d+)", args.size)
        if not m:
            die("--size must look like 1920x1080")
        width, height = int(m.group(1)), int(m.group(2))
    else:
        width, height = laptop_screen_size()
    width, height = width - width % 8, height - height % 8   # encoders want multiples of 8
    dpi = args.dpi or pick_dpi(width)

    scrcpy = find_tool("scrcpy")
    if args.dry_run:
        print(" ".join(build_scrcpy_cmd(scrcpy or "scrcpy", args.serial or "<phone>", width, height, dpi, args)))
        return
    if not scrcpy:
        die("scrcpy not found. Install it: https://github.com/Genymobile/scrcpy#get-the-app\n"
            "  Windows: winget install Genymobile.scrcpy   macOS: brew install scrcpy   Linux: see link")
    if scrcpy_version(scrcpy) < MIN_SCRCPY:
        die(f"scrcpy {MIN_SCRCPY[0]}.{MIN_SCRCPY[1]} or newer is needed. Please update it.")
    adb_path = find_tool("adb")
    if not adb_path:
        die("adb not found. It comes with scrcpy; make sure scrcpy's folder is on PATH.")
    adb = Adb(adb_path, args.serial)

    while True:
        wait_for_phone(adb)
        sdk, model, release = phone_info(adb)
        say(f"Connected: {model} (Android {release})")
        if sdk < 29:
            die("DeskMode needs Android 10 or newer.")

        if args.undo_setup:
            disable_freeform(adb)
            return
        enable_freeform(adb)
        ensure_app(adb, args.apk, args.reinstall)
        args.reinstall = False

        say(f"Starting desktop at {width}x{height} ({dpi} dpi). Right Ctrl+F leaves full screen.")
        code = run_session(adb, build_scrcpy_cmd(scrcpy, adb.serial, width, height, dpi, args))

        if code == 1:   # scrcpy error (not an unplug): don't retry in a loop
            die("scrcpy stopped with an error (see above). Try --windowed, --codec h265 or a lower --bitrate.")
        if args.once or code == 0:
            say("Desktop closed. Your apps are back on the phone.")
            return
        say("Phone disconnected. Plug it back in to continue where you left off.")
        if not args.serial:
            adb.serial = None
        time.sleep(1)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print()
        say("Stopped.")
