#!/usr/bin/env bash
# Déverrouille l'émulateur Android puis lance les tests instrumentés E2E.
# Utilisé par le job CI e2e-android (reactivecircus/android-emulator-runner).
set -eu

adb wait-for-device
adb shell svc power stayon true || true
adb shell settings put system screen_off_timeout 2147483647 || true
adb shell input keyevent KEYCODE_WAKEUP || true
adb shell locksettings set-disabled true || true

# Au premier démarrage, SystemUI n'est pas encore prêt quand le script commence :
# on attend le service de verrouillage puis on insiste jusqu'à obtenir la main.
for i in $(seq 1 45); do
  if adb shell dumpsys window policy | grep -m1 'systemIsReady=true' >/dev/null; then
    break
  fi
  echo "[démarrage SystemUI $i] en attente..."
  sleep 1
done

for i in $(seq 1 15); do
  focus=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
  showing=$(adb shell dumpsys window policy | grep -m1 'showing=' | tr -d ' \r' || true)
  echo "[déverrouillage $i] keyguard=$showing $focus"
  if echo "$showing" | grep -q 'showing=false' && ! echo "$focus" | grep -q 'NotificationShade'; then
    break
  fi
  adb shell wm dismiss-keyguard || true
  adb shell input keyevent 82 || true
  # Glissement vers le haut sur l'écran portrait 1080x2400.
  adb shell input swipe 540 2000 540 500 150 || true
  sleep 1
done

final_focus=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
final_showing=$(adb shell dumpsys window policy | grep -m1 'showing=' | tr -d ' \r' || true)
echo "État avant rotation : keyguard=$final_showing $final_focus"
if echo "$final_focus" | grep -q 'NotificationShade' || echo "$final_showing" | grep -q 'showing=true'; then
  echo "Erreur : l'écran de verrouillage est toujours actif." >&2
  exit 1
fi

adb shell settings put system accelerometer_rotation 0
adb shell wm user-rotation lock 1 || adb shell settings put system user_rotation 1
for i in $(seq 1 20); do
  rotation=$(adb shell dumpsys window displays | grep -m1 -o 'mRotation=[0-9]' || true)
  if [ "$rotation" = "mRotation=1" ]; then
    break
  fi
  sleep 1
done
sleep 2

focus_before_tests=$(adb shell dumpsys window | grep -m1 'mCurrentFocus=' || true)
echo "Focus avant tests : $focus_before_tests"
if echo "$focus_before_tests" | grep -q 'NotificationShade'; then
  echo "Erreur : l'écran de verrouillage a repris le focus après rotation." >&2
  exit 1
fi

# Permet de valider uniquement le déverrouillage en local (sans lancer Gradle).
if [ "${CI_E2E_UNLOCK_ONLY:-0}" = "1" ]; then
  exit 0
fi

./gradlew :app:connectedDebugAndroidTest --no-daemon --console=plain
