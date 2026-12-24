// Narrator's home screen: setup steps, quick ways to read, updates.
import { checkUpdate, finishUpdate, currentVersion } from './update.js';

const app = window.narratorApp;
const $ = (id) => document.getElementById(id);

$('ver').textContent = currentVersion();

function render(st) {
  if (!st) return;
  const mark = (id, done, hidden = false) => {
    $(id).classList.toggle('done', !!done);
    $(id).hidden = hidden;
    const b = $(id).querySelector(':scope > .btn');
    if (b && done) b.textContent = 'On';
  };
  mark('stepOverlay', st.overlay);
  mark('stepPick', st.accessibility, !st.pickSupported);
  mark('stepNotify', st.notifications, !st.notificationsNeeded);
  if (!st.accessibility) $('stepPick').querySelector(':scope > .btn').textContent = 'Turn on';
  if (!st.overlay) $('stepOverlay').querySelector(':scope > .btn').textContent = 'Allow';
  if (!st.notifications) $('stepNotify').querySelector(':scope > .btn').textContent = 'Allow';
  $('setupDone').hidden = !(st.overlay && (st.accessibility || !st.pickSupported) && (st.notifications || !st.notificationsNeeded));
  $('pickBtn').disabled = !st.pickSupported;
  $('pickBtn').title = st.accessibility ? '' : 'Turn on Pick text off the screen first';
}

document.addEventListener('click', (e) => {
  const b = e.target.closest('[data-cmd]');
  if (b) {
    e.preventDefault();
    app.cmd(b.dataset.cmd);
  }
});
$('trySample').addEventListener('click', () => app.cmd('readText', { text: $('sample').textContent }));
$('ghLink').addEventListener('click', (e) => {
  e.preventDefault();
  window.NarratorAndroid.openUrl($('ghLink').href);
});

app.on((e) => {
  if (e?.type === 'status') render(e.status);
});
render(app.cmd('status'));

checkUpdate()
  .then((u) => {
    if (!u?.available) return;
    $('upVer').textContent = u.latest;
    $('upNotes').addEventListener('click', (e) => {
      e.preventDefault();
      window.NarratorAndroid.openUrl(u.url);
    });
    $('upGet').addEventListener('click', finishUpdate);
    $('update').hidden = false;
  })
  .catch(() => {});
