#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/smoke
target="$(uname -m)-apple-macosx14.0"
app="build/Smoke.app"
mkdir -p "$app/Contents/MacOS"
cp Info.plist "$app/Contents/"
plutil -replace CFBundleIdentifier -string com.picwords.vocabulary.mac.smoke "$app/Contents/Info.plist"
plutil -replace CFBundleName -string VocabularySmoke "$app/Contents/Info.plist"
ditto build/Vocabulary.app/Contents/Resources "$app/Contents/Resources"
swiftc -target "$target" -swift-version 5 -module-cache-path "$PWD/build/cache" -D SMOKE -parse-as-library Sources/*.swift Tests/Smoke.swift "$@" -o "$app/Contents/MacOS/Vocabulary"
codesign --force --sign - "$app"
"$app/Contents/MacOS/Vocabulary" "$PWD/build/smoke"
