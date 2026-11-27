// How long one reading of a page takes (the cost the page pays every time the app looks for links).
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const files = process.argv.slice(2);
(async () => {
  const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY } });
  const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, colorScheme: 'dark', hasTouch: true, userAgent: 'Mozilla/5.0 (Linux; Android 13; AYN Odin2 Portal) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36' });
  for (const url of ['https://www.mariowiki.com/Bob-omb_Battlefield', 'https://en.wikipedia.org/wiki/Ayn_Odin', 'https://www.reddit.com/r/SBCGaming/']) {
    const p = await ctx.newPage();
    try { await p.goto(url, { waitUntil: 'domcontentloaded', timeout: 45000 }); await p.waitForTimeout(5000); } catch (e) { console.log('ERR', url); continue; }
    const n = await p.evaluate(() => document.querySelectorAll('*').length);
    for (const f of files) {
      const src = fs.readFileSync(f, 'utf8');
      const ms = await p.evaluate(s => { const fn = eval(s); const t = []; for (let i = 0; i < 8; i++) { const a = performance.now(); fn(417, 234); t.push(performance.now() - a); } t.sort((x, y) => x - y); return [t[0], t[4], t[7]]; }, src);
      console.log(url.split('/')[2].padEnd(20), String(n).padStart(6), 'elements |', path.basename(path.dirname(path.dirname(f))).padEnd(10), 'best', ms[0].toFixed(1), 'typical', ms[1].toFixed(1), 'worst', ms[2].toFixed(1), 'ms');
    }
    await p.close();
  }
  await browser.close();
})();
