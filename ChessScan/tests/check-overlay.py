"""Fast release check for the optional, user-started scanner in the unified app."""
from pathlib import Path
from xml.etree import ElementTree

app = Path(__file__).resolve().parents[1] / 'app/src/main'
namespace = '{http://schemas.android.com/apk/res/android}'
manifest = ElementTree.parse(app / 'AndroidManifest.xml')
permissions = {item.get(namespace + 'name') for item in manifest.findall('uses-permission')}
for name in ('SYSTEM_ALERT_WINDOW', 'FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_MEDIA_PROJECTION'):
    if 'android.permission.' + name not in permissions:
        raise SystemExit('Missing overlay permission ' + name)
services = {item.get(namespace + 'name'): item for item in manifest.findall('application/service')}
service = services.get('.OverlayService')
if (service is None or service.get(namespace + 'exported') != 'false'
        or service.get(namespace + 'foregroundServiceType') != 'mediaProjection'):
    raise SystemExit('Keep the private MediaProjection service in the unified app.')
source = app / 'java/app/boardlight'
for file, actions in {
    'MainActivity': ['Start overlay', 'Show panel', 'this::begin'],
    'ScanActivity': ['Find board', 'Manual', 'createScreenCaptureIntent'],
    'OverlayService': ['Page.STRIP', 'Menu', 'Scan now', 'Why & tools', 'Adjust', 'Pause auto',
                       'New game', 'Auto Play', 'Bot', 'Local board', 'Set position', 'Retry',
                       'Show panel', 'Stop screen sharing'],
}.items():
    code = (source / (file + '.java')).read_text()
    missing = [item for item in actions if item not in code]
    if missing:
        raise SystemExit(file + ' is missing scanner actions ' + ', '.join(missing))
print('PASS overlay manifest, start action, scan controls, recovery and stop actions')
