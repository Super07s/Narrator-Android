# Third-party software

Narrator for Android is released under the GNU General Public License v3.0 or later
(see `LICENSE`). It includes or downloads the following, each under its own
licence.

## Bundled in the app

| What | Where | Licence | Source |
|---|---|---|---|
| Transformers.js (3.8.1) | inside `app/src/main/assets/web/offscreen.js` | Apache-2.0 | https://github.com/huggingface/transformers.js |
| ONNX Runtime Web (1.21.0) | `app/src/main/assets/web/ort/` and inside `app/src/main/assets/web/offscreen.js` | MIT | https://github.com/microsoft/onnxruntime |
| kokoro-js | inside `app/src/main/assets/web/offscreen.js` | Apache-2.0 | https://github.com/hexgrad/kokoro/tree/main/kokoro.js |
| phonemizer (eSpeak NG compiled to WebAssembly) | inside `app/src/main/assets/web/offscreen.js` | phonemizer: Apache-2.0; eSpeak NG: GPL-3.0-or-later | https://github.com/xenova/phonemizer, https://github.com/espeak-ng/espeak-ng |
| Google ML Kit Text Recognition | the app (on-device text recognition for picking text off the screen) | ML Kit Terms of Service (https://developers.google.com/ml-kit/terms) | https://developers.google.com/ml-kit/vision/text-recognition/v2 |
| Alegreya, Alegreya Sans, DotGothic16, Pixelify Sans, VT323, Barlow Condensed, Rubik, Doto, Hanken Grotesk | `app/src/main/assets/web/fonts/` | SIL Open Font License 1.1 (`LICENSE-OFL.txt`, `LICENSE-OFL-themes.txt`) | Google Fonts, via Fontsource |

`app/src/main/assets/web/offscreen.js` is a single built file. Narrator's own part of it is in
`engine-src/engine.readable.js` in the [Narrator-Extension](https://github.com/Super07s/Narrator-Extension) repository; the libraries' sources are at the links above.

## Downloaded when you use it

| What | When | Licence |
|---|---|---|
| Kokoro-82M voice model and voices | the first time the free voice is used, from Hugging Face | Apache-2.0 (https://huggingface.co/hexgrad/Kokoro-82M) |

## Used through the internet, only if you add your own key

- Google Gemini speech (Google's terms apply: https://ai.google.dev/gemini-api/terms)
- xAI Grok voices (xAI's terms apply: https://x.ai/legal)

## Update checks

When you open Narrator or its settings (at most every few hours), Narrator
asks GitHub's public API for the newest release of this repository. Narrator
adds nothing about you to that request; GitHub sees it like any web request.
