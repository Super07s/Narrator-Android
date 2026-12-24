// The parts of the chrome.* extension API that Narrator's pages use, rebuilt on
// top of the Android app (window.NarratorAndroid), so the player, voice engine
// and settings page run unchanged on a tablet or phone.
(() => {
  const N = window.NarratorAndroid;
  if (!N) return;
  const ROLE = N.role();
  const BASE = new URL('./', document.currentScript ? document.currentScript.src : location.href).href;

  const event = () => {
    const fns = new Set();
    return {
      addListener: (f) => fns.add(f),
      removeListener: (f) => fns.delete(f),
      hasListener: (f) => fns.has(f),
      fire: (...args) => {
        for (const f of [...fns]) {
          try {
            f(...args);
          } catch (e) {
            console.error(e);
          }
        }
      },
    };
  };
  const dual = (p, cb) => {
    if (typeof cb === 'function') {
      p.then((v) => cb(v), () => cb(undefined));
      return undefined;
    }
    return p;
  };
  const parse = (s) => (s ? JSON.parse(s) : undefined);

  // ------------------------------------------------------------ storage ---
  const storageChanged = event();
  window.__narratorStorageChanged = (changes) => storageChanged.fire(changes, 'local');
  const local = {
    get: (keys, cb) => {
      if (typeof keys === 'function') {
        cb = keys;
        keys = null;
      }
      return dual(Promise.resolve(parse(N.storageGet(JSON.stringify(keys === undefined ? null : keys))) || {}), cb);
    },
    set: (obj, cb) => dual(Promise.resolve(N.storageSet(JSON.stringify(obj || {}))).then(() => undefined), cb),
    remove: (keys, cb) => dual(Promise.resolve(N.storageRemove(JSON.stringify(keys))).then(() => undefined), cb),
    clear: (cb) => dual(Promise.resolve(N.storageClear()).then(() => undefined), cb),
  };

  // ------------------------------------------- voice engine, in this page ---
  // Each page that needs voices runs its own copy of the engine, and talks to
  // it through a pair of linked ports, like an extension page talks to its
  // offscreen document.
  const onConnect = event();
  let engine = null;
  const loadEngine = () => (engine ||= import(`${BASE}offscreen.js`).then(() => true));

  // Messages sent before the engine has picked up its end wait in a queue,
  // as Chrome's ports do.
  function makePair(name) {
    const mk = (ready) => ({ name, onMessage: event(), onDisconnect: event(), closed: false, other: null, ready, queue: [] });
    const a = mk(true);
    const b = mk(false);
    a.other = b;
    b.other = a;
    b.open = () => {
      b.ready = true;
      for (const m of b.queue.splice(0)) if (!b.closed) b.onMessage.fire(m, b);
    };
    for (const p of [a, b]) {
      p.postMessage = (msg) => {
        if (p.closed) throw new Error('Attempting to use a disconnected port object');
        const copy = structuredClone(msg);
        setTimeout(() => {
          const t = p.other;
          if (t.closed) return;
          if (t.ready) t.onMessage.fire(copy, t);
          else t.queue.push(copy);
        }, 0);
      };
      p.disconnect = () => {
        if (p.closed) return;
        p.closed = true;
        setTimeout(() => {
          if (p.other.closed) return;
          p.other.closed = true;
          p.other.onDisconnect.fire(p.other);
        }, 0);
      };
    }
    return [a, b];
  }

  const runtime = {
    id: 'narrator-android',
    lastError: undefined,
    getURL: (p) => BASE + String(p || '').replace(/^\/+/, ''),
    getManifest: () => ({ name: 'Narrator', version: N.version() }),
    sendMessage: (msg, cb) => {
      if (msg && msg.type === 'ensureOffscreen') return dual(loadEngine().then(() => ({ ok: true }), (e) => ({ ok: false, error: String(e) })), cb);
      return dual(Promise.resolve(undefined), cb);
    },
    connect: (info = {}) => {
      const [mine, theirs] = makePair(info.name || '');
      loadEngine().then(() => {
        onConnect.fire(theirs);
        theirs.open();
      });
      return mine;
    },
    onConnect,
    onMessage: event(),
    onInstalled: event(),
    openOptionsPage: (cb) => dual(Promise.resolve(N.openSettings('')), cb),
    reload: () => location.reload(),
  };

  const tabs = {
    create: ({ url } = {}, cb) => {
      url = String(url || '');
      if (url.includes('options.html')) N.openSettings(url.split('#')[1] || '');
      else N.openUrl(url);
      return dual(Promise.resolve({}), cb);
    },
    query: (_q, cb) => dual(Promise.resolve([]), cb),
    sendMessage: () => Promise.reject(new Error('No tabs in the app')),
  };

  const api = { runtime, storage: { local, onChanged: storageChanged }, tabs };
  try {
    window.chrome = Object.assign(window.chrome || {}, api);
  } catch {
    Object.defineProperty(window, 'chrome', { value: api, configurable: true });
  }

  // ------------------------------------------- Gemini and Grok requests ---
  // These go through the app, so the voice services answer as they would to
  // the extension. The answer is then read back from the app in one piece.
  const VOICE_HOSTS = /^https:\/\/(generativelanguage\.googleapis\.com|api\.x\.ai)\//;
  const realFetch = globalThis.fetch.bind(globalThis);
  const waiting = new Map();
  let seq = 0;
  window.__narratorFetchReady = (id, status, headersJson, error) => {
    const w = waiting.get(id);
    if (!w) return;
    waiting.delete(id);
    if (error) w.reject(new TypeError(error));
    else w.resolve({ status, headers: JSON.parse(headersJson || '{}') });
  };
  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
    if (!VOICE_HOSTS.test(url)) return realFetch(input, init);
    if (init.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
    const id = `f${Date.now().toString(36)}${++seq}`;
    const headers = {};
    new Headers(init.headers || {}).forEach((v, k) => (headers[k] = v));
    const body = init.body == null ? '' : String(init.body);
    const meta = await new Promise((resolve, reject) => {
      waiting.set(id, { resolve, reject });
      init.signal?.addEventListener(
        'abort',
        () => {
          if (!waiting.has(id)) return;
          waiting.delete(id);
          N.fetchCancel(id);
          reject(new DOMException('Aborted', 'AbortError'));
        },
        { once: true },
      );
      N.fetchStart(id, String(init.method || 'GET').toUpperCase(), url, JSON.stringify(headers), body);
    });
    const r = await realFetch(`${location.origin}/__narrator/fetch/${id}`);
    const buf = await r.arrayBuffer();
    const nullBody = [101, 204, 205, 304].includes(meta.status);
    return new Response(nullBody ? null : buf, { status: meta.status, headers: meta.headers });
  };

  // -------------------------------------------------------- app helpers ---
  window.narratorApp = {
    role: ROLE,
    cmd: (type, data = {}) => parse(N.appCmd(JSON.stringify({ type, ...data }))),
    on: (fn) => appEvents.addListener(fn),
  };
  const appEvents = event();
  window.__narratorAppEvent = (e) => appEvents.fire(e);

  // ------------------------------------------------------ player bridge ---
  // In the browser the player lives in an iframe and posts messages to the
  // page. Here the "page" is the app, so those messages are passed on.
  if (ROLE === 'player') {
    const UP = new Set(['ready', 'size', 'drag', 'dragEnd', 'highlight', 'close', 'pick']);
    window.addEventListener('message', (e) => {
      const m = e.data;
      if (e.source !== window || !m || m.ns !== 'narrator' || !UP.has(m.type)) return;
      N.playerEvent(JSON.stringify(m));
    });
    window.__narratorToPlayer = (m) => window.postMessage({ ns: 'narrator', ...m }, '*');
    // Warm up the voice engine straight away.
    loadEngine().catch((e) => console.error('[Narrator] engine', e));
  }
})();
