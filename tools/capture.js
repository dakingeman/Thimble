// Runs the app's own page-reading script in a desktop Chromium at the Odin's size, to check it and to feed the reach test.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const FIND = fs.readFileSync(path.join(__dirname, 'find.js'), 'utf8');
const pages = [['home', 'file://' + path.join(__dirname, '../app/src/main/assets/home.html')], ['wikipedia', 'https://en.wikipedia.org/wiki/Ayn_Odin'], ['mariowiki', 'https://www.mariowiki.com/Bob-omb_Battlefield'], ['reddit', 'https://www.reddit.com/r/SBCGaming/']];
(async () => {
  const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY } });
  for (const [name, url] of pages) {
    const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, colorScheme: 'dark', hasTouch: true, userAgent: 'Mozilla/5.0 (Linux; Android 13; AYN Odin2 Portal) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36' });
    const p = await ctx.newPage();
    try { await p.goto(url, { waitUntil: 'domcontentloaded', timeout: 45000 }); await p.waitForTimeout(name === 'home' ? 300 : 5000);
      await p.evaluate(FIND + '(417,234)'); const t0 = Date.now(); let r; for (let k = 0; k < 5; k++) r = await p.evaluate(FIND + '(417,234)'); const ms = Math.round((Date.now() - t0) / 5);
      fs.writeFileSync(path.join(__dirname, '../app/src/test/resources/pages', name + '.json'), JSON.stringify(r));
      const on = r.t.filter(b => b[2] > 0 && b[0] < r.w && b[3] > 0 && b[1] < r.h);
      const small = on.filter(b => Math.min(b[2] - b[0], b[3] - b[1]) < 24).length;
      console.log(name.padEnd(10), 'viewport', r.w + 'x' + r.h, '| found', r.t.length, '| on screen', on.length, '| under 24 units', small, '| fixed', r.t.filter(b => b[4]).length, '| took', ms, 'ms');
    } catch (e) { console.log(name, 'ERR', e.message.split('\n')[0]); }
    await ctx.close();
  }
  await browser.close();
})();
