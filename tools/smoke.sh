#!/bin/bash
# Release-equivalent smoke test: install the R8 build, import an export through "Open with", look at key screens.
OUT=ui-results/smoke; mkdir -p $OUT
shot() { adb exec-out screencap -p > $OUT/$1.png; }
adb uninstall com.afterglow.app >/dev/null 2>&1
adb install -r app/build/outputs/apk/smoke/app-smoke.apk > $OUT/result.txt 2>&1 || { echo "INSTALL FAILED" >> $OUT/result.txt; exit 0; }
adb logcat -c
adb push /tmp/export.zip /sdcard/Download/afterglow-smoke.zip
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/afterglow-smoke.zip >/dev/null
sleep 6
ID=$(adb shell content query --uri content://media/external/file --projection _id:_display_name | grep afterglow-smoke | sed -E 's/.*_id=([0-9]+).*/\1/' | head -1)
echo "media id: $ID" >> $OUT/result.txt
adb shell am start -W -a android.intent.action.VIEW -t application/zip -d "content://media/external/file/$ID" --grant-read-uri-permission -n com.afterglow.app/.MainActivity >> $OUT/result.txt 2>&1
sleep 25; shot 01_after_import
Y=2265
adb shell input tap 540 $Y; sleep 5; shot 02_messages
adb shell input tap 540 700; sleep 5; shot 03_chat
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input tap 972 $Y; sleep 5; shot 04_profile
adb shell input swipe 540 1800 540 500 120; sleep 3; shot 05_profile_scrolled
adb shell input tap 108 $Y; sleep 4; shot 06_home
echo "alive: $(adb shell pidof com.afterglow.app)" >> $OUT/result.txt
adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime" | head -40 > $OUT/crashes.txt
cat $OUT/result.txt $OUT/crashes.txt
