#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/apk
archive="$PWD/build/apk/ChessScan-Source-${1:-$(python3 publishing/release.py)}.zip"
# Whitelist distributable source. Keep local signing material and fixtures out.
python3 - "$archive" <<'PY'
from pathlib import Path
import sys, zipfile
files = ['README.md','OVERLAY.md','LICENSE','.gitignore','app/src','build-apk.sh','build-play.sh','build-source.sh','build-engines.sh','engine','fetch-model.py','pieces.py','tests','store','publishing']
with zipfile.ZipFile(sys.argv[1],'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for name in files:
        item=Path(name)
        if not item.exists(): continue
        for f in sorted(item.rglob('*')) if item.is_dir() else [item]:
            if not f.is_file() or f.is_symlink() or {'__pycache__','jniLibs'} & set(f.parts): continue
            if f.suffix in ('.nnue','.apk','.so','.jks','.p12','.aab','.pyc','.mp4','.png','.jpg'): continue
            z.write(f)
PY
