#!/bin/bash
# Creates a temporary dummy credential in the local login keychain.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/cache
swiftc -module-cache-path "$PWD/build/cache" -parse-as-library Sources/GLMKeychain.swift Tests/KeychainChecks.swift -o build/KeychainChecks
build/KeychainChecks
