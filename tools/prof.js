const { chromium } = require('playwright');
(async () => {
  const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY } });
  const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, colorScheme: 'dark', hasTouch: true });
  const p = await ctx.newPage();
  await p.goto('https://www.mariowiki.com/Bob-omb_Battlefield', { waitUntil: 'domcontentloaded', timeout: 45000 }); await p.waitForTimeout(6000);
  const r = await p.evaluate(() => {
    const sel = 'a[href],button,input:not([type=hidden]),select,textarea,summary,label[for],[role=button],[role=link],[role=tab],[role=menuitem],[role=checkbox],[role=switch],[role=option],[onclick],[tabindex]:not([tabindex="-1"]),[contenteditable=""],[contenteditable=true],video[controls],audio[controls]';
    const T = f => { const t = performance.now(); let v; for (let i = 0; i < 5; i++) v = f(); return [Math.round((performance.now() - t) / 5 * 10) / 10, v]; };
    const all = T(() => document.querySelectorAll('*').length);
    const q = T(() => document.querySelectorAll(sel).length);
    const els = [...document.querySelectorAll(sel)];
    const bcr = T(() => { let n = 0; for (const e of els) { const r = e.getBoundingClientRect(); if (r.bottom > -160 && r.top < 630) n++; } return n; });
    const gcr = T(() => { let n = 0; for (const e of els) { n += e.getClientRects().length; } return n; });
    const shadow = T(() => { let n = 0; const a = document.querySelectorAll('*'); for (let j = 0; j < a.length; j++) if (a[j].shadowRoot) n++; return n; });
    return { all, q, bcr, gcr, shadow };
  });
  console.log(JSON.stringify(r));
  await browser.close();
})();
