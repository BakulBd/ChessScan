#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export BUILD_BUNDLE=1
bash build-apk.sh
