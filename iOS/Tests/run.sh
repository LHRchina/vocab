#!/bin/bash
set -eu
cd "$(dirname "$0")"/../..
mkdir -p iOS/build
swiftc -module-cache-path "$PWD/iOS/build/macCache" -enable-bare-slash-regex -swift-version 5 -parse-as-library macOS/Sources/{Model,Transcript,Material}.swift iOS/Sources/{Library,Transfer}.swift iOS/Tests/Checks.swift -o iOS/build/test
iOS/build/test "$@"
