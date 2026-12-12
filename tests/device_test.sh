#!/usr/bin/env bash
# Roda dentro do emulador do GitHub Actions. Resultados em ci-out/.
set -x
mkdir -p ci-out
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
gradle :app:connectedDebugAndroidTest --console=plain > ci-out/testes.log 2>&1
status=$?
adb logcat -d -s PDTEST AndroidRuntime DEBUG TestRunner > ci-out/logcat-testes.txt
mkdir -p ci-out/relatorio ci-out/kits
for f in $(adb shell 'ls /data/local/tmp/kit-*.png'); do adb pull "$(echo "$f" | tr -d '\r')" ci-out/kits/; done
cp -r app/build/outputs/androidTest-results/connected/. ci-out/relatorio/ 2>/dev/null

# Instala o APK final (o mesmo que vai para o celular), abre e fotografa.
adb uninstall com.prodrums.mobile
adb install app/build/outputs/apk/release/app-release.apk || status=1
adb logcat -c
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n com.prodrums.mobile/.MainActivity > ci-out/abertura.txt
sleep 25
adb exec-out screencap -p > ci-out/vertical.png
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 8
adb exec-out screencap -p > ci-out/horizontal.png
adb logcat -d -s AndroidRuntime DEBUG > ci-out/logcat-release.txt
adb shell pidof com.prodrums.mobile || status=1
exit $status
