#!/bin/bash
set -eu
cd "$(dirname "$0")"/../..
a="$PWD/iOS/build/LinkQA.app"
mkdir -p "$a/Contents/MacOS" "$a/Contents/Resources"
cp macOS/Info.plist "$a/Contents/"
plutil -replace CFBundleIdentifier -string com.picwords.linkqa "$a/Contents/Info.plist"
for name in CFBundleName CFBundleExecutable CFBundleDisplayName; do plutil -replace "$name" -string LinkQA "$a/Contents/Info.plist"; done
cp macOS/phone_sync.py "$a/Contents/Resources/"
ditto iOS/Resources "$a/Contents/Resources/Resources"
swiftc -module-cache-path "$PWD/iOS/build/macCache" -target arm64-apple-macosx14.0 -swift-version 5 -enable-bare-slash-regex -parse-as-library macOS/Sources/{Model,Material,Transcript,PhoneArchive}.swift iOS/Sources/{Library,Transfer}.swift iOS/Tests/LinkQA.swift -o "$a/Contents/MacOS/LinkQA"
codesign --force --sign - "$a"
