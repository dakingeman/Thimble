// Captures the practice page at the Odin's size, as a backdrop for the overlay pictures. A desktop browser, not the device.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const FIND = fs.readFileSync(path.join(__dirname, 'find.js'), 'utf8');
(async () => {
  const b = await chromium.launch();
  for (const h of [425, 469]) {
    const ctx = await b.newContext({ viewport: { width: 835, height: h }, deviceScaleFactor: 2.3, isMobile: true, hasTouch: true, colorScheme: 'dark' });
    const p = await ctx.newPage(); await p.goto('file://' + path.join(__dirname, '../app/src/main/assets/home.html')); await p.waitForTimeout(300);
    await p.screenshot({ path: path.join(__dirname, `../shots/page-${h}.png`) });
    if (h === 425) { const r = await p.evaluate(FIND + '(100,100)'); const t = r.t.filter(x => x[5] === 0 && x[1] > 120 && x[3] < 400)[3] || r.t[0]; fs.writeFileSync(path.join(__dirname, '../shots/link.txt'), t.slice(0, 4).map(v => v * 2.3).join(',')); const tiny = r.t.filter(x => x[5] === 0 && x[1] > 120 && x[3] < 400).sort((a, b) => (a[2] - a[0]) - (b[2] - b[0]))[0]; fs.writeFileSync(path.join(__dirname, '../shots/tiny.txt'), tiny.slice(0, 4).map(v => v * 2.3).join(',')); }
    await ctx.close();
  }
  await b.close();
})();
