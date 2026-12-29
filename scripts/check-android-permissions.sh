#!/usr/bin/env bash
# Looks into the finished Android app: a library can bring its own permissions, and then the app
# would have them too. Only the ones listed here are allowed.
#
# Usage: scripts/check-android-permissions.sh [apk]      (needs ANDROID_HOME)
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

apk="${1:-android/build/outputs/apk/debug/android-debug.apk}"
tools="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)"
# The last one is made by Android's own library, for messages inside the app.
allowed='android\.permission\.INTERNET|android\.permission\.USE_BIOMETRIC|android\.permission\.RECORD_AUDIO|io\.github\.geeree04\.tokas\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'

permissions="$("$tools/aapt2" dump permissions "$apk")"
used="$(grep '^uses-permission' <<<"$permissions" | sed "s/.*name='\([^']*\)'.*/\1/")"
if unexpected="$(grep -vxE "$allowed" <<<"$used")"; then
    echo "The app asks for more than it should:"
    echo "$unexpected"
    exit 1
fi

# The text reader wants to send statistics. This service names the place, so it must not be there.
if "$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk" | grep -q TransportBackendDiscovery; then
    echo "The app could send statistics."
    exit 1
fi
echo "Permissions are as expected, and nothing sends statistics."
