// Does widening the page's viewport give a taller page area (so tall pop-ups fit)? Checked in Chromium's phone mode.
const { chromium } = require('playwright');
(async () => {
  const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY } });
  const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, isMobile: true, hasTouch: true, colorScheme: 'dark' });
  const p = await ctx.newPage();
  await p.goto('https://www.mariowiki.com/Bob-omb_Battlefield', { waitUntil: 'domcontentloaded', timeout: 45000 }); await p.waitForTimeout(3000);
  const read = () => p.evaluate(() => ({ iw: innerWidth, ih: innerHeight, vw: Math.round(visualViewport.width), vh: Math.round(visualViewport.height), meta: (document.querySelector('meta[name=viewport]') || {}).content }));
  console.log('before', JSON.stringify(await read()));
  for (const w of [982, 1193]) {
    await p.evaluate((w) => { let m = document.querySelector('meta[name=viewport]'); if (!m) { m = document.createElement('meta'); m.name = 'viewport'; document.head.appendChild(m); } m.setAttribute('content', 'width=' + w); }, w);
    await p.waitForTimeout(800); console.log('width=' + w, JSON.stringify(await read()));
  }
  await p.evaluate(() => document.querySelector('meta[name=viewport]').setAttribute('content', 'width=device-width, initial-scale=1')); await p.waitForTimeout(800);
  console.log('restored', JSON.stringify(await read()));
  await browser.close();
})();
