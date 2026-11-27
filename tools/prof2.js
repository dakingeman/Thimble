const { chromium } = require('playwright'); const fs = require('fs');
const FIND = fs.readFileSync(__dirname + '/find.js', 'utf8');
(async () => {
  const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY } });
  const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, colorScheme: 'dark', hasTouch: true });
  const p = await ctx.newPage();
  await p.goto('https://www.mariowiki.com/Bob-omb_Battlefield', { waitUntil: 'domcontentloaded', timeout: 45000 }); await p.waitForTimeout(6000);
  const variants = { full: FIND, noHit: FIND.replace(/if\(cy>0&&cy<innerHeight\)\{.*?continue;\}/, ''), noFixed: FIND.replace(/var fx=0;for\(.*?\}\}/, 'var fx=0;'), noStyle: FIND.replace(/var st=getComputedStyle\(e\);.*?continue;/, '') };
  for (const [k, js] of Object.entries(variants)) {
    const ms = await p.evaluate(async (js) => { const f = new Function('return ' + js); f(); const t = performance.now(); let r; for (let i = 0; i < 5; i++) r = f(); return [Math.round((performance.now() - t) / 5 * 10) / 10, r.t.length]; }, js);
    console.log(k.padEnd(8), ms[0], 'ms', ms[1], 'targets');
  }
  await browser.close();
})();
