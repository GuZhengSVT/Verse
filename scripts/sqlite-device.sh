#!/bin/sh
# Installs only the dedicated lab and its instrumentation on the specified device.
set -eu
cd "$(dirname "$0")/.."
serial=${1:?Supply the Android device serial}
lab=org.verse.app.sandbox
device() { adb -s "$serial" "$@"; }
python3 -B tools/build_sqlite_packs.py
python3 -B tools/sqlite_device_cases.py
./gradlew --offline --console=plain --project-cache-dir .gradle/sqliteSandbox \
    -PverseSqliteSandbox=true :app:assembleDebug :app:assembleDebugAndroidTest
apk=app/build/sqliteSandbox/outputs/apk
device install -r "$apk/debug/app-debug.apk"
device install -r "$apk/androidTest/debug/app-debug-androidTest.apk"
device shell run-as "$lab" mkdir -p files
for case in zh en broken schema digest short late; do
    device shell -T "run-as $lab sh -c 'cat > files/$case.sqlite'" < "build/sqlite-device-cases/$case.sqlite"
done
report=build/sqlite-device-cases/result.txt
device shell am instrument -w "$lab.test/org.verse.app.SqliteDeviceRun" > "$report" &
runner=$!
# HyperOS may block a background activity start or freeze the test process.
sleep 2
device shell am start -W -n "$lab/org.verse.app.MainActivity"
wait "$runner"
cat "$report"
grep -q 'INSTRUMENTATION_RESULT: result=PASS' "$report"
