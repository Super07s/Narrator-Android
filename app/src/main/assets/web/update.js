// Checks GitHub for a newer Narrator for Android, at most every few hours, and
// only when you open Narrator or its settings. Nothing is sent but the request
// for the latest version number.

export const REPO = 'Super07s/Narrator-Android';
export const RELEASES_URL = `https://github.com/${REPO}/releases/latest`;
const API = `https://api.github.com/repos/${REPO}/releases/latest`;
const EVERY = 6 * 3600 * 1000;

export const currentVersion = () => chrome.runtime.getManifest().version;

export function newer(a, b) {
  const pa = String(a).split('.').map((n) => parseInt(n, 10) || 0);
  const pb = String(b).split('.').map((n) => parseInt(n, 10) || 0);
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
    if ((pa[i] || 0) !== (pb[i] || 0)) return (pa[i] || 0) > (pb[i] || 0);
  }
  return false;
}

let lastApk = null;

export async function checkUpdate({ force = false } = {}) {
  const current = currentVersion();
  let { updateInfo: info } = await chrome.storage.local.get('updateInfo');
  if (force || !info || !info.checked || Date.now() - info.checked > EVERY) {
    try {
      const r = await fetch(API, { headers: { Accept: 'application/vnd.github+json' }, cache: 'no-store' });
      if (!r.ok) throw new Error(`GitHub said ${r.status}`);
      const j = await r.json();
      const latest = String(j.tag_name || '').replace(/^v/i, '');
      if (!/^\d+(\.\d+)*$/.test(latest)) throw new Error('no version');
      const apk = (j.assets || []).find((a) => /\.apk$/i.test(a.name || ''));
      info = { latest, url: j.html_url || RELEASES_URL, apk: apk ? apk.browser_download_url : null, checked: Date.now() };
    } catch (e) {
      info = { ...(info || {}), checked: Date.now(), failed: String(e.message || e) };
    }
    await chrome.storage.local.set({ updateInfo: info });
  }
  lastApk = info.apk || null;
  return { current, latest: info.latest || null, url: info.url || RELEASES_URL, apk: info.apk || null, failed: info.failed || null, available: !!info.latest && newer(info.latest, current) };
}

// Downloads the new version in the browser; opening it installs the update.
export function finishUpdate() {
  window.NarratorAndroid.openUrl(lastApk || RELEASES_URL);
}
