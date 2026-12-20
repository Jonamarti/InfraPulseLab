"""Check static isolation of the Android screen; not an instrumentation test."""
import re
import xml.etree.ElementTree as ET
from pathlib import Path
src = Path('app/src/main/java/com/jonamarti/infrapulselab')
manifest = ET.parse('app/src/main/AndroidManifest.xml')
ANDROID = '{http://schemas.android.com/apk/res/android}'
screens = manifest.findall('.//activity')
extras = [x for x in screens if x.get(ANDROID+'name') == '.CustomRemotesActivity']
assert len(extras) == 1, 'Expected one custom-remotes screen'
screen = extras[0]
assert screen.get(ANDROID+'exported') == 'false' and not screen.findall('intent-filter')
ui = (src / 'CustomRemotesActivity.java').read_text()
assert not re.search(r'ConsumerIrManager|\bIrSignal\b|\btransmit\(|SharedPreferences|prefs\.|\.assign\(', ui)
assert 'new AndroidCustomRemoteFile(getApplicationContext())' in ui
assert 'setPositiveButton("Guardar",' in ui
assert ui.count('store.save(') == 1 and 'remote.buttons' in ui
assert 'runOnUiThread' in ui
main = (src / 'MainActivity.java').read_text()
assert main.count('CustomRemotesActivity.class') == 1
assert re.search(r'if\s*\(job\s*==\s*null\)\s*startActivity\(new Intent\(this,\s*CustomRemotesActivity.class\)\);', main)
print('UI boundary check: private entry, explicit create, no emission or legacy preference access')
