"""Bundle the existing web app; native installs never need a service-worker cache."""
from pathlib import Path
import shutil
import sys

source, destination = map(Path, sys.argv[1:])
if destination.exists():
    shutil.rmtree(destination)
shutil.copytree(source, destination, ignore=shutil.ignore_patterns('sw.js'))
app = destination / 'app.js'
text = app.read_text(encoding='utf-8')
text = '\n'.join(line for line in text.splitlines() if "navigator.serviceWorker.register('sw.js')" not in line)
if source.name == 'campo':
    text = text.replace("const b=$('#offlineBadge');b.textContent=", "const b=$('#offlineBadge');if(window.Android&&window.Android.isNativeApp){b.textContent='Offline pronto · dados neste aparelho';return}b.textContent=")
app.write_text(text + '\n', encoding='utf-8')
native = '''
if (!window.structuredClone) window.structuredClone = value => JSON.parse(JSON.stringify(value));
document.addEventListener('DOMContentLoaded', () => {
  ['installBtn', 'installHeroBtn'].forEach(id => {
    const button = document.getElementById(id);
    if (button) { button.hidden = true; button.style.display = 'none'; }
  });
  const note = document.createElement('p');
  note.textContent = 'ROVAN Android 1.1.0 · Funciona sem internet. Faça backups para guardar seus registros fora do aplicativo.';
  note.style.cssText = 'padding:12px 20px;color:#526779;font:14px/1.5 sans-serif;text-align:center';
  document.body.appendChild(note);
});
'''
(destination / 'native.js').write_text(native, encoding='utf-8')
index = destination / 'index.html'
html = index.read_text(encoding='utf-8').replace('</head>', '<script src="native.js"></script>\n</head>')
index.write_text(html, encoding='utf-8')
assert 'serviceWorker.register' not in app.read_text(encoding='utf-8')
print(f'Offline: {source.name}, {len(list(destination.rglob("*")))} entries bundled')
