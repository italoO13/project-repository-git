#!/usr/bin/env bash
# Roda os testes de ponta a ponta no emulador e guarda prints + logs em ci-out/.
set -x
PKG=com.italo.legendatradutor
mkdir -p ci-out
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w -r ${PKG}.test/androidx.test.runner.AndroidJUnitRunner > ci-out/instrument.txt 2>&1
cat ci-out/instrument.txt
adb pull /sdcard/Android/data/${PKG}/files/screens ci-out/ || true
adb logcat -d > ci-out/logcat.txt || true
grep -E "LegendaE2E|AndroidRuntime|FATAL" ci-out/logcat.txt > ci-out/logcat-resumo.txt || true
if grep -q "FAILURES!!!" ci-out/instrument.txt || ! grep -q "^OK (" ci-out/instrument.txt; then
  echo "TESTES NO EMULADOR FALHARAM"
  exit 1
fi
exit 0
