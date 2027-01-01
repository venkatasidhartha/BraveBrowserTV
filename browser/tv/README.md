# Brave for Android TV

Brave for Android with a mouse cursor driven by the TV remote. Based on
brave-core v1.104.45 (Chromium 160.0.8195.60).

| Key     | Action                                                   |
| ------- | -------------------------------------------------------- |
| Arrows  | Move the cursor; pushing against an edge scrolls         |
| OK      | Click. If the cursor is hidden, the first press shows it |
| Hold OK | Right-click                                              |
| Back    | Close a tooltip, or go back                              |

Menus, dialogs and Settings use the normal highlight of the remote instead.

## What you need

- 64-bit Linux. Ubuntu 26.04 was used.
- About 100 GB of free disk. The source takes about 50 GB and the build 12 GB.
- 16 GB of RAM is recommended. 14 GB plus swap was enough.
- Git, Python 3, curl, Node 26.13.1 or later (but not 27) and pnpm 11.28.11 or
  later.
- These packages:

```bash
sudo apt-get install --no-install-recommends libc6-i386 lib32gcc-s1 lib32stdc++6 lib32z1 gperf
```

Android Studio isn't needed: the download includes the Android SDK, Java and
`adb`.

## 1. Get the source

The repository must be in a folder named `src/brave`. Chromium is then
downloaded around it, which can take more than an hour.

```bash
git clone -b develop https://github.com/venkatasidhartha/BraveBrowserTV.git brave-browser/src/brave
cd brave-browser/src/brave
pnpm run init --target_os=android --target_arch=arm --no-history
```

If the connection drops, run the last command again.

## 2. Build

```bash
browser/tv/build_android_tv.sh
```

The first build takes several hours, later ones a few minutes. If it stops, run
it again: finished steps are kept. If memory runs out, run fewer steps at once:

```bash
SISO_LIMITS=local=4 browser/tv/build_android_tv.sh
```

The result is `src/out/android_Static_arm/apks/BraveMonoarm.apk`, about 330 MB.
It is a 32-bit ARM app, which is what many TVs need.

## 3. Install on the TV

On the TV, turn on Developer options and network (or wireless) debugging. Then,
from `src/brave`, with the address and port that the TV shows:

```bash
export PATH="$PWD/../third_party/android_sdk/public/platform-tools:$PATH"
adb connect <TV address>:<port>
adb install -r ../out/android_Static_arm/apks/BraveMonoarm.apk
```

Accept the question on the TV. The app is called "Brave - Debug" and can be
installed next to the official Brave.

## Tests

```bash
browser/tv/build_android_tv.sh brave_junit_tests
cd ../out/android_Static_arm
PATH="$PWD/../../third_party/depot_tools:$PATH" vpython3 bin/run_brave_junit_tests -f '*Tv*:*BraveLauncherAlias*:*BraveAppIconManager*'
```

## Where the code is

| Part                            | Files                                                                                                               |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Cursor, clicks, scrolling       | `browser/tv/android/`: `TvCursorController`, `TvCursorMotion`, `TvCursorView`                                       |
| Android 14 mouse bug workaround | `TvPointerDispatcher`                                                                                               |
| Tooltips and dialogs            | `TvPopupWindows`, `TvDialogFocus`                                                                                   |
| Where the keys come in          | `BraveActivity`, `WelcomeOnboardingActivity`                                                                        |
| TV home screen entry and banner | `android/java/AndroidManifest.xml`, `brave_tv_banner.xml`, `BraveAppIconManager`                                    |
| Built-in ad-block lists         | `components/brave_shields/bundled_lists/`, `components/brave_shields/core/browser/ad_block_bundled_files_android.*` |

## Ad-block lists

Brave's server only sends list updates to builds with a Brave services key, so
the default lists are packed into the app. They don't update by themselves. To
refresh them, collect the inputs described at the top of
`components/brave_shields/bundled_lists/generate.mjs`, run it, and rebuild.
