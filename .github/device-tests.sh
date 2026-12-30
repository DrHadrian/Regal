#!/bin/bash
# Runs inside the emulator step of build.yml. The app is built by another job at the same time, so this waits for it.
# The exit code says whether every test of this share passed.
for i in $(seq 100); do
  gh run download "$GITHUB_RUN_ID" -R "$GITHUB_REPOSITORY" -n app-for-testing -D apk 2>/dev/null && gh run download "$GITHUB_RUN_ID" -R "$GITHUB_REPOSITORY" -n screen-tests -D apk 2>/dev/null && break
  rm -rf apk
  state=$(gh run view "$GITHUB_RUN_ID" -R "$GITHUB_REPOSITORY" --json jobs -q '.jobs[]|select(.name=="app")|.conclusion' 2>/dev/null)
  [ "$state" = failure ] || [ "$state" = cancelled ] && { echo "The app was not built"; exit 1; }
  sleep 3
done
# The screen has the size of the design, 412 by 892, at two pixels each.
adb shell wm size 824x1784
adb shell wm density 320
# "Something isn't responding" of another app must not lie over the pictures.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null || true
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
adb install -r apk/app-debug.apk && adb install -r apk/app-debug-androidTest.apk || exit 1
# Each test has 45 seconds, all together four minutes: a stuck emulator ends quickly and says where.
out=result-$SHARD.txt
timeout 240 adb shell am instrument -w -r -e timeout_msec 45000 -e numShards "$SHARDS" -e shardIndex "$SHARD" com.drhadrian.ratings.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$out" | grep --line-buffered -E 'test=|^OK|^Error in|Exception|^Tests run|stack=|^Reason|ScreenTest.kt'
adb pull /sdcard/Android/data/com.drhadrian.ratings.debug/files/shots shots || true
grep -qE '^OK \([0-9]+ tests?\)' "$out"
