# TV Home – Apple TV style launcher for Xiaomi MiTV-MSSP3 (Android 9)

Pitch-black home screen: dock with your apps, 4-column grid below, one glass highlight,
clock/greeting top left, Inputs / Wi-Fi / Settings pills top right. No blur, no video,
no polling (clock and Wi-Fi name update from system broadcasts).

## 1. Build the APK (no Android Studio needed)

1. Create a free account at github.com and a new empty repository (private is fine).
2. Upload the *contents* of this folder to it ("Add file" > "Upload files"; keep the
   `.github` folder and `app` folder structure).
3. Open the **Actions** tab. The "Build APK" workflow runs by itself (about 3-5 minutes).
4. Open the finished run, scroll to **Artifacts**, download **TvHome-apk**, unzip it:
   you get `app-debug.apk`.

## 2. Install

Put `app-debug.apk` and `install.bat` into your `platform-tools` folder, connect the TV
(`adb connect 192.168.1.55:5555`), then run `install.bat`. It installs the APK, grants the
permission that lets the Wi-Fi pill show the network name, and sets the launcher as home.

AT4K and FLauncher also claim HOME. If the Home button still opens one of them, disable it:

    adb shell pm disable-user --user 0 com.overdevs.at4k
    adb shell pm disable-user --user 0 me.efesser.flauncher

(Undo with `pm enable` on the same package.)

## 3. Change the dock order or apps

The dock list is `dock.txt`: one package name per line, left to right. Two ways:

* Without rebuilding: edit `dock.txt` on your PC, then

      adb push dock.txt /sdcard/Android/data/com.fatih.tvhome/files/dock.txt
      adb shell am force-stop com.fatih.tvhome
      adb shell input keyevent KEYCODE_HOME

  (Start the launcher once before the first push so the folder exists.)
* Or edit `app/src/main/assets/dock.txt` in the GitHub repo; Actions rebuilds the APK.

Find package names with `adb shell pm list packages -3`.
To hide apps from the grid use `hidden.txt` the same way.

## 4. Change the wallpaper

Default is pitch black. To use a picture, push a JPEG (1920x1080 is plenty):

    adb push wallpaper.jpg /sdcard/Android/data/com.fatih.tvhome/files/wallpaper.jpg
    adb shell am force-stop com.fatih.tvhome
    adb shell input keyevent KEYCODE_HOME

Remove it with `adb shell rm /sdcard/Android/data/com.fatih.tvhome/files/wallpaper.jpg`.

## 5. Re-enable a disabled app

    adb shell pm enable <package.name>

`restore.bat` re-enables everything the debloat disabled; `debloat.bat` disables it again.
List what is disabled: `adb shell pm list packages -d`.

Back to the old home screen: `adb uninstall com.fatih.tvhome`, and if you want PatchWall
back, `adb shell pm enable com.mitv.tvhome.atv`.

## 6. When you are finished

Turn **USB debugging** off again on the TV (Settings > Device Preferences > Developer options).

## Fonts

Outfit (SIL Open Font License 1.1), in `app/src/main/assets/fonts/`. License text included.
