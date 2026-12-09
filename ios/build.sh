#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

case "${1:-simulator}" in
    simulator) sdk=iphonesimulator; target=arm64-apple-ios18.0-simulator; kotlin=IosSimulatorArm64 ;;
    device) sdk=iphoneos; target=arm64-apple-ios18.0; kotlin=IosArm64 ;;
    *) echo "Usage: ios/build.sh [simulator|device]" >&2; exit 1 ;;
esac

./gradlew ":shared:linkDebugFramework$kotlin"
frameworks="$PWD/shared/build/bin/$(tr '[:upper:]' '[:lower:]' <<< "${kotlin:0:1}")${kotlin:1}/debugFramework"
app="$PWD/ios/build/$sdk/OrbitaQR.app"
mkdir -p "$app/Frameworks"
xcrun --sdk "$sdk" swiftc -parse-as-library -target "$target" -sdk "$(xcrun --sdk "$sdk" --show-sdk-path)" \
    -F "$frameworks" -framework OrbitaShared -Xlinker -rpath -Xlinker @executable_path/Frameworks \
    ios/*.swift -o "$app/OrbitaQR"
cp ios/Info.plist "$app/Info.plist"
ditto "$frameworks/OrbitaShared.framework" "$app/Frameworks/OrbitaShared.framework"

if [[ "$sdk" == iphonesimulator ]]; then
    codesign --force --sign - "$app/Frameworks/OrbitaShared.framework"
    codesign --force --sign - "$app"
fi
printf '%s\n' "$app"
