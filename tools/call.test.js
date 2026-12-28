// Vrais appels WebRTC dans Chromium entre deux pages d'appel (faux micro, fausse caméra), voix et vidéo.
// Avec le dépôt iPhone à côté, vérifie aussi iPhone ↔ Android :
//   node tools/call.test.js ../takologs-ios/TakoLogs/Core/Calls.swift
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const pages = { android: fs.readFileSync(path.join(__dirname, '../app/src/main/assets/call.html'), 'utf8') };
if (process.argv[2]) pages.ios = /static let html = """\n([\s\S]*?)\n    """/.exec(fs.readFileSync(process.argv[2], 'utf8'))[1].replace(/\\\\/g, '\\');
const pairs = [['android', 'android'], ...(pages.ios ? [['android', 'ios'], ['ios', 'android']] : [])];
(async () => {
  const b = await chromium.launch({ args: ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', '--autoplay-policy=no-user-gesture-required'] });
  let bad = 0;
  for (const [from, to] of pairs) for (const video of [false, true]) {
    const mk = async (kind) => {
      const ctx = await b.newContext({ permissions: ['microphone', 'camera'] }); const p = await ctx.newPage(); const ev = []; const wait = [];
      const console_ = []; p.on('console', m => console_.push(m.text())); p.on('pageerror', e => console_.push(String(e)));
      const push = m => { ev.push(m); for (const w of [...wait]) if (w.f(m)) { wait.splice(wait.indexOf(w), 1); w.r(m); } };
      await p.exposeFunction('__post', s => push(typeof s === 'string' ? JSON.parse(s) : s));
      await p.addInitScript(k => { if (k === 'ios') window.webkit = { messageHandlers: { tako: { postMessage: m => window.__post(m) } } }; else window.tako = { post: s => window.__post(s) }; }, kind);
      await p.route('https://takologs.com/takoapp-call/', r => r.fulfill({ contentType: 'text/html; charset=utf-8', body: pages[kind] }));
      await p.goto('https://takologs.com/takoapp-call/');
      const on = (f, ms = 15000) => ev.find(f) ? Promise.resolve(ev.find(f)) : new Promise((r, j) => { wait.push({ f, r }); setTimeout(() => j(new Error('attente ' + f + ' ' + JSON.stringify(ev.map(e => e.type + ':' + (e.state || e.message || ''))) + console_.join('|'))), ms); });
      return { p, ev, on, console_ };
    };
    try {
      const A = await mk(from), B = await mk(to);
      await A.p.evaluate(v => { TL.caller(v); }, video);
      const offer = await A.on(m => m.type === 'offer');
      await B.p.evaluate(([v, s]) => { TL.callee(v, s); }, [video, offer.sdp]);
      const ans = await B.on(m => m.type === 'answer');
      await A.p.evaluate(s => { TL.answer(s); }, ans.sdp);
      const [fa, fb] = await Promise.all([A.on(m => m.type === 'fp'), B.on(m => m.type === 'fp')]);
      const same = fa.local === fb.remote && fa.remote === fb.local && fa.local.length === 95;
      await new Promise(r => setTimeout(r, 1500));
      const got = async X => X.p.evaluate(() => { const r = document.getElementById('remote'); return { audio: r.srcObject.getAudioTracks().length, w: r.videoWidth, t: r.currentTime > 0 }; });
      const ga = await got(A), gb = await got(B);
      await A.p.evaluate(() => TL.mute(true)); if (video) { await A.p.evaluate(() => TL.camera(false)); await A.p.evaluate(() => TL.flip()); }
      await A.p.evaluate(() => TL.hangup());
      const ok = same && ga.audio === 1 && gb.audio === 1 && ga.t && gb.t && (!video || (ga.w > 0 && gb.w > 0));
      if (!ok) bad++;
      console.log(ok ? 'OK   ' : 'ÉCHEC', from, '→', to, video ? 'vidéo' : 'voix', 'offre', offer.sdp.length, 'car.', JSON.stringify(ga), JSON.stringify(gb), A.console_.concat(B.console_).join('|').slice(0, 200));
      await A.p.context().close(); await B.p.context().close();
    } catch (e) { bad++; console.log('ÉCHEC', from, to, video, String(e).slice(0, 600)); }
  }
  await b.close(); process.exit(bad ? 1 : 0);
})();
