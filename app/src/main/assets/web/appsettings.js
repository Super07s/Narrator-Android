// Turns the extension's settings page into the Android app's: how to start
// reading, the on-screen highlight, and the two Android permissions.
const app = window.narratorApp;
const $ = (id) => document.getElementById(id);

// Browser-only reading options don't apply here.
for (const id of ['showButton', 'follow', 'clickJump']) {
  const label = $(id)?.closest('label');
  if (label) label.hidden = true;
}
const readNote = $('read-h')?.closest('section')?.querySelector('.note');
if (readNote) readNote.hidden = true;

const keysSec = $('keys-h')?.closest('section');
keysSec.id = 'start-reading';
keysSec.innerHTML = `
  <h2 id="keys-h">Ways to start reading</h2>
  <dl class="keys app-ways">
    <div><dt>Select text</dt><dd>Then choose <b>Narrator</b> in the menu that pops up. In some apps it's under <b>⋮</b>.</dd></div>
    <div><dt>Share</dt><dd>Share text from any app and pick <b>Narrator</b>.</dd></div>
    <div><dt>Pick text off the screen</dt><dd>For text you can't select. Tap the <b>accessibility button</b>, the <b>Pick text</b> tile in Quick Settings, or the pick button on the player. Then tap the first word and the last word, or drag a box round the text.</dd></div>
    <div><dt>Copied text</dt><dd>Open Narrator and tap <b>Read what I copied</b>.</dd></div>
  </dl>
  <button type="button" id="shortcuts" hidden></button>
`;

const pcSec = document.createElement('section');
pcSec.className = 'block';
pcSec.setAttribute('aria-labelledby', 'dev-h');
pcSec.innerHTML = `
  <h2 id="dev-h">On this device</h2>
  <div class="perm" id="permOverlay">
    <div><b>Floating player</b><span>Lets the player sit over your other apps.</span></div>
    <button type="button" class="pill-btn" data-cmd="openOverlaySettings"></button>
  </div>
  <div class="perm" id="permPick">
    <div><b>Pick text off the screen</b><span>Uses Android's accessibility setting to look at the screen when you pick text.</span></div>
    <button type="button" class="pill-btn" data-cmd="openAccessibilitySettings"></button>
  </div>
  <label class="toggle"><input type="checkbox" id="appGlow"><span class="sw" aria-hidden="true"></span><span>Highlight the sentence and word on the screen when I pick text</span></label>
`;
keysSec.before(pcSec);

function render(st) {
  if (!st) return;
  const set = (id, on, offLabel) => {
    const b = $(id).querySelector('button');
    b.textContent = on ? 'On' : offLabel;
    b.classList.toggle('on', on);
  };
  set('permOverlay', st.overlay, 'Allow');
  set('permPick', st.accessibility, st.pickSupported ? 'Turn on' : 'Needs Android 11');
  $('permPick').querySelector('button').disabled = !st.pickSupported;
}

pcSec.addEventListener('click', (e) => {
  const b = e.target.closest('[data-cmd]');
  if (b) app.cmd(b.dataset.cmd);
});
chrome.storage.local.get('appGlow').then((s) => ($('appGlow').checked = s.appGlow !== false));
$('appGlow').addEventListener('change', (e) => chrome.storage.local.set({ appGlow: e.target.checked }));
app.on((e) => {
  if (e?.type === 'status') render(e.status);
});
render(app.cmd('status'));
