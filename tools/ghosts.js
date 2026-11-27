// Looks for "ghost" targets: things the page reader reports that are not really there to press.
// For each reported box, the element at its centre must be the reported thing itself. Draws every box on a screenshot.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const FIND = fs.readFileSync(path.join(__dirname, 'find.js'), 'utf8');
const pages = process.argv.slice(2);
(async () => {
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 835, height: 425 }, deviceScaleFactor: 1, isMobile: true, hasTouch: true, colorScheme: 'dark' });
  const p = await ctx.newPage();
  await p.route('**/*', r => { const u = r.request().url(); if (/CentralNotice|doubleclick|googlesyndication/.test(u)) return r.abort(); r.continue(); });
  for (const url of pages) {
    try { await p.goto(url, { waitUntil: 'domcontentloaded', timeout: 30000 }); } catch (e) { console.log('could not open', url); continue; }
    await p.waitForTimeout(1500);
    const name = url.replace(/[^a-z0-9]+/gi, '_').slice(-40);
    const total = await p.evaluate(() => document.documentElement.scrollHeight);
    let ghosts = 0, all = 0, shot = 0;
    for (let y = 0; y < Math.min(total, 425 * 8); y += 300) {
      await p.evaluate(v => scrollTo(0, v), y); await p.waitForTimeout(250);
      const r = await p.evaluate(FIND + '(400,200)');
      // which boxes are on screen now, and is something else painted at their centre?
      const res = await p.evaluate(({ t, sel }) => {
        const out = [];
        for (const k of t) {
          const fx = k[4], x0 = k[0] - (fx ? 0 : scrollX), y0 = k[1] - (fx ? 0 : scrollY), x1 = k[2] - (fx ? 0 : scrollX), y1 = k[3] - (fx ? 0 : scrollY);
          if (y1 < 0 || y0 > innerHeight || x1 < 0 || x0 > innerWidth) continue;
          const cx = Math.min(Math.max((x0 + x1) / 2, 1), innerWidth - 1), cy = Math.min(Math.max((y0 + y1) / 2, 1), innerHeight - 1);
          let top = document.elementFromPoint(cx, cy); while (top && top.shadowRoot) { const d = top.shadowRoot.elementFromPoint(cx, cy); if (!d || d === top) break; top = d; }
          const hit = top && top.closest ? top.closest(sel) : null;
          let ok = false;
          if (hit) { const hr = hit.getBoundingClientRect(); ok = hr.right > x0 - 2 && hr.left < x1 + 2 && hr.bottom > y0 - 2 && hr.top < y1 + 2; }
          out.push({ x0, y0, x1, y1, ok, what: top ? (top.tagName + '.' + (top.className && top.className.baseVal === undefined ? String(top.className).slice(0, 30) : '')) : 'nothing' });
        }
        return out;
      }, { t: r.t, sel: 'a[href],button,input,select,textarea,summary,label,[role],[onclick],[tabindex],[contenteditable],video,audio' });
      all += res.length; const bad = res.filter(x => !x.ok); ghosts += bad.length;
      if (bad.length && shot < 3) {
        await p.evaluate(list => { const d = document.createElement('div'); d.id = '__g'; d.style.cssText = 'position:fixed;inset:0;z-index:2147483647;pointer-events:none'; for (const k of list) { const e = document.createElement('div'); e.style.cssText = `position:absolute;left:${k.x0}px;top:${k.y0}px;width:${k.x1 - k.x0}px;height:${k.y1 - k.y0}px;border:2px solid ${k.ok ? '#32D74B' : '#ff3b30'};box-sizing:border-box`; d.appendChild(e); } document.documentElement.appendChild(d); }, res);
        await p.screenshot({ path: path.join(__dirname, `../shots/ghost-${name}-${shot++}.png`) });
        await p.evaluate(() => document.getElementById('__g').remove());
        console.log(`  at ${y}:`, bad.slice(0, 4).map(k => `${Math.round(k.x0)},${Math.round(k.y0)} ${Math.round(k.x1 - k.x0)}x${Math.round(k.y1 - k.y0)} over ${k.what}`).join(' | '));
      }
    }
    console.log(`${ghosts === 0 ? 'PASS' : 'FAIL'} ${url}: ${ghosts} ghost targets out of ${all} seen while scrolling`);
  }
  await b.close();
})();
