// For maintainers: copies the Narrator browser extension's player, voice engine
// and settings page into the Android app's web folder, with the few changes the
// app needs. Files that belong to the Android app itself (shim.js, update.js,
// home.*, appsettings.*) are left alone.
// Usage: node tools/sync-ext.js <path to the extension folder>
const fs = require('fs');
const path = require('path');

const SRC = process.argv[2];
if (!SRC) {
  console.error('Usage: node tools/sync-ext.js <path to the extension folder>');
  process.exit(1);
}
const DST = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'web');

const FILES = [
  'player.html', 'player.css', 'player.js', 'themes.css',
  'offscreen.js', 'gemini.js', 'xai.js', 'spend.js', 'spend.css',
  'options.html', 'options.css', 'options.js',
];
const DIRS = ['fonts', 'icons', 'ort'];

function patch(file, text, pairs) {
  for (const [a, b] of pairs) {
    if (!text.includes(a)) throw new Error(`${file}: patch target not found: ${a.slice(0, 90)}`);
    text = text.split(a).join(b);
  }
  return text;
}

fs.mkdirSync(DST, { recursive: true });
for (const d of DIRS) {
  fs.rmSync(path.join(DST, d), { recursive: true, force: true });
  fs.cpSync(path.join(SRC, d), path.join(DST, d), { recursive: true });
}

for (const f of FILES) {
  const binary = f === 'offscreen.js';
  let t = fs.readFileSync(path.join(SRC, f), binary ? null : 'utf8');
  if (f === 'player.js') {
    t = patch(f, t, [
      [
        "    case 'toggle':\n      togglePlay();\n      break;\n",
        "    case 'toggle':\n      togglePlay();\n      break;\n" +
          "    case 'hint':\n      if (!doc) showHint(String(m.html || ''));\n      break;\n" +
          "    case 'close':\n      $('closeBtn').click();\n      break;\n" +
          "    case 'notice':\n      showNotice(String(m.text || ''), m.pick ? [{ label: 'Pick text off the screen', run: () => toParent({ type: 'pick' }) }] : [], m.kind || 'info');\n      break;\n",
      ],
      ["showHint('Highlight text on the page, then select <b>Read</b>.');", "showHint('Select text and choose <b>Narrator</b> in the menu, or pick it off the screen.');"],
      ["showHint('There are no words to read in that selection. Highlight some story text and select <b>Read</b>.');", "showHint('There are no words to read in that. Select some story text and choose <b>Narrator</b>.');"],
    ]);
  }
  if (f === 'player.html') {
    t = patch(f, t, [['title="Pick other text on the page to read (Alt+Shift+S)"', 'title="Pick text off the screen"']]);
  }
  if (f === 'options.html') {
    t = patch(f, t, [
      ['stored only in this browser', 'stored only on this device'],
      [
        '<li>Open your Narrator folder (the one you chose in <b>Load unpacked</b>) and double-click <b>Update Narrator</b>. It downloads the new version into the same folder.</li>\n        <li>Come back here and click <b>Finish update</b>, then refresh your story tabs.</li>',
        '<li>Tap <b>Download update</b>. Your browser downloads the new version.</li>\n        <li>Open the download and tap <b>Update</b>. Your voices, keys and settings are kept.</li>',
      ],
      ['id="aboutFinish">Finish update</button>', 'id="aboutFinish">Download update</button>'],
      ['href="https://github.com/Super07s/Narrator-Extension/releases"', 'href="https://github.com/Super07s/Narrator-Android/releases"'],
      ['<script type="module" src="options.js"></script>', '<script type="module" src="options.js"></script>\n<link rel="stylesheet" href="appsettings.css">\n<script type="module" src="appsettings.js"></script>'],
    ]);
  }
  fs.writeFileSync(path.join(DST, f), t);
}
console.log('synced', FILES.length, 'files and', DIRS.join(', '), 'into', DST);
