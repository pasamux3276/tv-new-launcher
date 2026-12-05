@echo off
REM Re-applies the debloat (disables the 12 packages). Undo with restore.bat.
REM Run from the platform-tools folder, TV connected over adb.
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
  echo Disabling %%P
  adb shell pm disable-user --user 0 %%P
)
echo.
echo Done. Disabled packages now:
adb shell pm list packages -d
pause
endlocal
