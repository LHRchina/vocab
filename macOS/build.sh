#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export SWIFT_MODULECACHE_PATH="$PWD/build/cache"
export CLANG_MODULE_CACHE_PATH="$PWD/build/cache"
mkdir -p build/AppIcon.iconset
target="$(uname -m)-apple-macosx14.0"
app="build/Vocabulary.app"
mkdir -p "$app/Contents/MacOS"
cp Info.plist "$app/Contents/"
resources="$app/Contents/Resources"
python3 -B pack.py "$resources"
cp podcast.py phone_sync.py "$resources/"
swift Icon.swift "$resources/AppIcon.icns"
swiftc -swift-version 5 -target "$target" -parse-as-library Sources/*.swift -o "$app/Contents/MacOS/Vocabulary"
codesign --force --sign - "$app"
codesign --verify --deep --strict "$app"
swiftc -target "$target" -parse-as-library Sources/Model.swift Sources/Transcript.swift Tests/Tests.swift -o build/tests
TMPDIR="${TMPDIR:-/tmp}" build/tests "$resources"
swiftc -target "$target" -parse-as-library Sources/Model.swift Sources/Transcript.swift Tests/Media.swift -o build/media
build/media "$resources"
echo "$PWD/$app"
