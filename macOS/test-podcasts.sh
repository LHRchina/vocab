#!/bin/bash
# Run after build.sh. Only local audio and installed Whisper weights are used.
set -euo pipefail
cd "$(dirname "$0")"
python3 -B -m unittest discover -s Tests -p 'test_podcast.py'
app=build/PodcastChecks.app
mkdir -p "$app/Contents/MacOS"
cp Info.plist "$app/Contents/"
plutil -replace CFBundleIdentifier -string com.picwords.vocabulary.mac.checks "$app/Contents/Info.plist"
ditto build/Vocabulary.app/Contents/Resources "$app/Contents/Resources"
swiftc -target "$(uname -m)-apple-macosx14.0" -swift-version 5 -module-cache-path "$PWD/build/cache" \
    -D SMOKE -parse-as-library Sources/*.swift Tests/PodcastChecks.swift -o "$app/Contents/MacOS/Vocabulary"
codesign --force --sign - "$app"
ffmpeg -nostdin -loglevel error -y -i "$app/Contents/Resources/episodes/podcast_p01.mp3" -t "${CLIP_SECONDS:-29}" -c copy build/clip.mp3
"$app/Contents/MacOS/Vocabulary" "$PWD/build/clip.mp3" "${1:-base}" "${@:2}"
