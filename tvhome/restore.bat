@echo off
REM Re-enables every package disabled during the debloat of the Xiaomi MiTV-MSSP3.
REM Usage: run from the platform-tools folder with the TV connected (adb connect <TV_IP>:5555).
REM Packages that were already disabled before we started (google.android.music,
REM google.android.tvlauncher, google.android.videos) are intentionally NOT touched.
setlocal
for %%P in (
  com.miui.tv.analytics
  com.xiaomi.statistic
  com.google.android.feedback
  com.google.android.tv.bugreportsender
  com.mitv.gallery
  com.xiaomi.mimusic2
  com.mitv.videoplayer
  com.xm.webcontent
  com.google.android.leanbacklauncher.recommendations
  com.google.android.tvrecommendations
  com.xiaomi.mitv.tvmanager
  com.mitv.tvhome.atv
) do (
  echo Enabling %%P
  adb shell pm enable %%P
)
echo.
echo Done. Remaining disabled packages:
adb shell pm list packages -d
pause
endlocal
