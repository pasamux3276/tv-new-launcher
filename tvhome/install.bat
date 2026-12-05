@echo off
REM Installs the launcher APK on the TV and makes it the default home screen.
REM Usage: put this file in the platform-tools folder next to app-debug.apk and double-click,
REM or run:  install.bat C:\path\to\app-debug.apk
REM The TV must already be connected:  adb connect <TV_IP>:5555
setlocal
set PKG=com.fatih.tvhome
set APK=%~1
if "%APK%"=="" set APK=app-debug.apk
if not exist "%APK%" (
  echo Cannot find %APK%
  pause
  exit /b 1
)
adb devices
adb install -r "%APK%"
adb shell pm grant %PKG% android.permission.ACCESS_COARSE_LOCATION
adb shell cmd package set-home-activity %PKG%/.MainActivity
adb shell input keyevent KEYCODE_HOME
echo.
echo Installed. Press Home on the remote and look at the TV.
pause
endlocal
