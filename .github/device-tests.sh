#!/bin/bash
# Runs inside the emulator step of build.yml: installs the already built test package, runs it and copies the pictures.
# The exit code says whether every test passed. The screen has the size of the design, 412 by 892, at two pixels each.
adb shell wm size 824x1784
adb shell wm density 320
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Each test has 45 seconds, all together four minutes: a stuck emulator ends quickly and says where.
timeout 240 adb shell am instrument -w -r -e timeout_msec 45000 com.drhadrian.ratings.debug.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt | grep --line-buffered -E 'test=|^OK|^Error in|Exception|^Tests run|stack='
adb pull /sdcard/Android/data/com.drhadrian.ratings.debug/files/shots shots || true
grep -qE '^OK \([0-9]+ tests\)' result.txt
