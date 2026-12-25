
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
