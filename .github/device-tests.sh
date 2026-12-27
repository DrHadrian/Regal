#!/bin/bash
# Runs the already built test package and copies the pictures; exit code says whether every test passed.
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Each test has 45 seconds, all together three minutes: a stuck emulator ends quickly and says where.
timeout 180 adb shell am instrument -w -r -e timeout_msec 45000 com.drhadrian.ratings.debug.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt | grep --line-buffered -E 'test=|^OK|^Error in|Exception|^Tests run|stack='
adb pull /sdcard/Android/data/com.drhadrian.ratings.debug/files/shots shots || true
grep -qE '^OK \([0-9]+ tests\)' result.txt
# Runs inside the emulator step of build.yml.
