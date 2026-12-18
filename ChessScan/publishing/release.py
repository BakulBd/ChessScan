"""Shared version and paths for local Android builds and store packaging."""
from pathlib import Path
from xml.etree import ElementTree

root = Path(__file__).resolve().parents[1]
manifest = ElementTree.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
android = '{http://schemas.android.com/apk/res/android}'
version = manifest.attrib[android + 'versionName']
code = manifest.attrib[android + 'versionCode']
name = 'ChessScan-Move-Analyzer-' + version
build = root / 'build'
out = build / name
captures = root / 'publishing/screens'

if __name__ == '__main__':
    print(version)
