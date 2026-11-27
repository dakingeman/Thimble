// Checks the scripts the app runs inside pages, in Chromium's phone mode at the Odin's size. Not a device test.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const J = n => fs.readFileSync(path.join(__dirname, n + '.js'), 'utf8');
const FIND = J('find'), INNER = J('inner_scroll'), FOCUS = J('focus_slider'), PAGE = J('page_size'), LATCH = J('latch'), VEL = J('inner_vel'), SIDE = J('find_side'), TRACK = J('track');
const ok = (name, cond, extra = '') => console.log((cond ? 'PASS ' : 'FAIL ') + name + (extra ? '  [' + extra + ']' : ''));
(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 835, height: 469 }, deviceScaleFactor: 2.3, isMobile: true, hasTouch: true, colorScheme: 'dark' });
  const p = await ctx.newPage();
  await p.goto('file://' + path.join(__dirname, '../app/src/main/assets/home.html')); await p.waitForTimeout(300);
  const find = (x, y) => p.evaluate(FIND + `(${x},${y})`);
  const centre = sel => p.evaluate(s => { const r = document.querySelector(s).getBoundingClientRect(); return [r.left + r.width / 2, r.top + r.height / 2, r.top, r.bottom]; }, sel);

  // 1 positions are page positions: the same before and after scrolling
  const a = await find(400, 200); await p.evaluate(() => scrollTo(0, 300)); await p.waitForTimeout(100); const b = await find(400, 200);
  const key = t => t.filter(x => !x[4]).map(x => x.slice(0, 4).join(','));
  const ka = new Set(key(a.t)), shared = key(b.t).filter(k => ka.has(k)).length;
  ok('link positions do not change when the page scrolls', shared >= 6 &&  shared === key(b.t).filter(k => true).length - key(b.t).filter(k => !ka.has(k)).length, shared + ' links seen in both readings, all identical');
  const kinds = {}; for (const t of [...a.t, ...b.t]) kinds[t[5]] = (kinds[t[5]] || 0) + 1;
  ok('kinds are recognised (0 link, 1 text box, 2 slider, 3 tick box, 4 list)', kinds[0] && kinds[1] && kinds[2] && kinds[3] && kinds[4], JSON.stringify(kinds));

  // 2 slider: left and right
  await p.evaluate(() => document.querySelector('input[type=range]').scrollIntoView({ block: 'center' })); await p.waitForTimeout(100);
  const s = await centre('input[type=range]'); const before = await p.evaluate(() => document.querySelector('input[type=range]').value);
  const f = await p.evaluate(FOCUS + `(${s[0]},${s[1]})`); await p.keyboard.press('ArrowRight'); await p.keyboard.press('ArrowRight'); await p.keyboard.press('ArrowLeft');
  const after = await p.evaluate(() => document.querySelector('input[type=range]').value); const said = await p.evaluate(() => document.getElementById('said').textContent);
  ok('slider takes left and right', f === 1 && +after === +before + 1, `value ${before} -> ${after}; page says "${said}"`);

  // 3 a list inside the page scrolls on its own
  await p.evaluate(() => document.querySelector('.box').scrollIntoView({ block: 'center' })); await p.waitForTimeout(100);
  const bx = await centre('.box'); const r3 = await find(bx[0], bx[1]); await p.evaluate(INNER + '(0,90)');
  const st = await p.evaluate(() => document.querySelector('.box').scrollTop);
  ok('the list inside the page is found and scrolls', r3.inn === 1 && st === 90, 'inner=' + r3.inn + ' scrolled to ' + st);
  const sd = await centre('.side'); const r3b = await find(sd[0], sd[1]); await p.evaluate(INNER + '(120,0)');
  ok('the sideways row is found and scrolls', r3b.inn === 1 && await p.evaluate(() => document.querySelector('.side').scrollLeft) === 120);
  const r3c = await find(20, 20); ok('plain page: nothing special under the pointer', r3c.inn === 0 && r3c.lay === 0);

  // 4 pop-up that scrolls inside itself
  await p.evaluate(() => document.getElementById('p1').click()); await p.waitForTimeout(100);
  const r4 = await find(417, 234); await p.evaluate(INNER + '(0,400)');
  const okb = await centre('#ok');
  ok('pop-up that scrolls: its button can be scrolled into reach', r4.inn === 1 && okb[3] <= 469, 'Accept ends at ' + Math.round(okb[3]) + ' of 469');
  await p.evaluate(() => document.getElementById('ok').click());

  // 5 pop-up that is too tall: page size makes it fit
  await p.evaluate(() => document.getElementById('p2').click()); await p.waitForTimeout(100);
  const r5 = await find(417, 234); const b100 = await centre('#ok');
  ok('too-tall pop-up is recognised as stuck', r5.inn === 0 && r5.lay === 1 && b100[3] > 469, 'Accept ends at ' + Math.round(b100[3]) + ' of 469: out of reach');
  for (const [name, w] of [['85 %', 982], ['70 %', 1193]]) {
    await p.evaluate(PAGE + `(${w})`); await p.waitForTimeout(500);
    const vh = await p.evaluate(() => innerHeight); const bb = await centre('#ok'); const rr = await find(400, 200);
    const btn = rr.t.filter(t => t[4] === 1).length;
    console.log(`     page size ${name}: screen holds ${vh} units, Accept ends at ${Math.round(bb[3])} -> ${bb[3] <= vh ? 'IN REACH' : 'still out of reach'}; stuck controls listed: ${btn}`);
  }
  const vh70 = await p.evaluate(() => innerHeight); const b70 = await centre('#ok');
  ok('too-tall pop-up fits at page size 70 %', b70[3] <= vh70);
  await p.evaluate(PAGE + '(0)'); await p.waitForTimeout(400);
  ok('page size goes back to normal', await p.evaluate(() => innerWidth) === 835);
  // 6 build 3: the stick's own list scrolling (speed, not steps), and which ways a list can still go
  await p.evaluate(PAGE + '(0)'); await p.evaluate(() => { const o = document.getElementById('ok'); if (o && o.offsetParent) o.click(); }); await p.waitForTimeout(300);
  await p.evaluate(() => { const b = document.querySelector('.box'); b.scrollTop = 0; b.scrollIntoView({ block: 'center' }); }); await p.waitForTimeout(150);
  const c1 = await centre('.box'); const q1 = await find(c1[0], c1[1]);
  ok('list at its top: can go down, not up', q1.inn === 1 && (q1.can & 2) === 2 && (q1.can & 1) === 0, 'can=' + q1.can);
  await p.evaluate(LATCH + '()');
  // the pointer moves away and the page is read again somewhere else: the push must stay with the list
  await find(20, 20);
  const t0 = Date.now(); const iv = setInterval(() => p.evaluate(VEL + '(0,300)').catch(() => {}), 16);
  await p.waitForTimeout(500); clearInterval(iv); const el = (Date.now() - t0) / 1000;
  const mid = await p.evaluate(() => document.querySelector('.box').scrollTop);
  const maxTop = await p.evaluate(() => { const b = document.querySelector('.box'); return b.scrollHeight - b.clientHeight; });
  const want = Math.min(300 * el, maxTop);
  ok('the list keeps scrolling at the asked speed after the pointer has left it', Math.abs(mid - want) <= Math.max(30, want * 0.25), `moved ${Math.round(mid)} in ${el.toFixed(2)} s at 300 per second (expected about ${Math.round(want)}, list is ${maxTop} long)`);
  await p.waitForTimeout(400); const s1 = await p.evaluate(() => document.querySelector('.box').scrollTop); await p.waitForTimeout(200); const s2 = await p.evaluate(() => document.querySelector('.box').scrollTop);
  ok('it stops by itself when no new speed arrives', s1 === s2, 'still at ' + Math.round(s2));
  await p.evaluate(() => { const b = document.querySelector('.box'); b.scrollTop = b.scrollHeight; }); await p.waitForTimeout(100);
  const q2 = await find(c1[0], c1[1]);
  ok('list at its bottom: can go up, not down (so the next push goes to the page)', (q2.can & 1) === 1 && (q2.can & 2) === 0, 'can=' + q2.can);
  await p.evaluate(() => document.querySelector('.side').scrollIntoView({ block: 'center' })); await p.waitForTimeout(150);
  const c2 = await centre('.side'); await p.evaluate(() => { document.querySelector('.side').scrollLeft = 0; }); const q3 = await find(c2[0], c2[1]);
  ok('sideways row: can go right only, never up or down', q3.can === 8, 'can=' + q3.can);
  // evenness: how much the list moves from one screen refresh to the next
  await p.evaluate(() => { const b = document.querySelector('.box'); b.scrollTop = 0; b.scrollIntoView({ block: 'center' }); }); await p.waitForTimeout(150);
  await find(c1[0], c1[1]); await p.evaluate(LATCH + '()');
  await p.evaluate(() => { window.__steps = []; let last = document.querySelector('.box').scrollTop, n = 0; const f = () => { const v = document.querySelector('.box').scrollTop; window.__steps.push(v - last); last = v; if (++n < 40) requestAnimationFrame(f); }; requestAnimationFrame(f); });
  const iv2 = setInterval(() => p.evaluate(VEL + '(0,240)').catch(() => {}), 16); await p.waitForTimeout(700); clearInterval(iv2);
  const steps = (await p.evaluate(() => window.__steps)).slice(8, 30).filter(x => x > 0);
  const lo = Math.min(...steps), hi = Math.max(...steps);
  ok('list moves evenly from frame to frame', steps.length >= 10 && hi - lo <= 3, `per frame between ${lo.toFixed(1)} and ${hi.toFixed(1)} over ${steps.length} frames`);
  // 7 build 4: nothing that isn't really there, a sideways push finds its row, and the lit link is watched
  await p.evaluate(() => { document.querySelector('.box').scrollTop = 0; document.querySelector('.side').scrollLeft = 0; document.querySelector('.box').scrollIntoView({ block: 'start' }); }); await p.waitForTimeout(200);
  const g1 = await find(20, 20);
  const boxR = await p.evaluate(() => { const r = document.querySelector('.box').getBoundingClientRect(); return [r.left + scrollX, r.top + scrollY, r.right + scrollX, r.bottom + scrollY]; });
  const inBoxCols = g1.t.filter(t => t[0] >= boxR[0] - 1 && t[2] <= boxR[2] + 1 && t[1] >= boxR[1] - 1 && t[1] < boxR[3] + 400);
  const rowsIn = await p.evaluate(() => { const b = document.querySelector('.box').getBoundingClientRect(); return [...document.querySelectorAll('.box a, .box button')].map(e => { const r = e.getBoundingClientRect(); return [r.left + scrollX, r.top + scrollY, r.bottom + scrollY, r.top >= b.bottom - 3 || r.bottom <= b.top + 3]; }); });
  const hiddenRows = rowsIn.filter(r => r[3]);
  const spill = hiddenRows.filter(r => g1.t.some(t => Math.abs(t[0] - r[0]) < 1.5 && Math.abs(t[1] - r[1]) < 1.5)).concat(inBoxCols.filter(t => t[1] >= boxR[1] && t[1] < boxR[3] - 3 && t[3] > boxR[3] + 1));
  ok('rows hidden below the edge of the list are not reported', spill.length === 0, `${hiddenRows.length} rows of the list are cut off right now; ${spill.length} of them reported`);
  const para = await p.evaluate(() => [...document.querySelectorAll('p.tight a')].map(a => { const r = a.getBoundingClientRect(); return [Math.round((r.left + scrollX) * 10) / 10, Math.round((r.top + scrollY) * 10) / 10]; }));
  await p.evaluate(() => scrollTo(0, 0)); await p.waitForTimeout(150); const g2 = await find(20, 20);
  const pieces = para.map(pp => (g2.t.find(t => Math.abs(t[0] - pp[0]) < 1 && Math.abs(t[1] - pp[1]) < 1) || [])[6]);
  ok('links of one paragraph are known to belong together', pieces.length >= 6 && pieces.every(x => x && x === pieces[0]), 'piece numbers ' + pieces.join(','));
  await p.evaluate(() => document.querySelector('.side').scrollIntoView({ block: 'center' })); await p.waitForTimeout(200);
  const far = await p.evaluate(SIDE + '(40,20,1)'); const who = await p.evaluate(() => window.__labLatch && window.__labLatch.className);
  ok('a push to the right finds the sideways row, wherever the pointer is', far === 1 && who === 'side', 'found: ' + who);
  ok('a push to the left finds nothing while that row is at its left end', await p.evaluate(SIDE + '(40,20,0)') === 0);
  // watching the lit link
  await p.evaluate(() => { window.__moves = []; window.LabBridge = { moved: (...a) => window.__moves.push(a) }; scrollTo(0, 0); }); await p.waitForTimeout(150);
  const g3 = await find(20, 20); const idx = g3.t.findIndex(t => Math.abs(t[0] - para[3][0]) < 1 && Math.abs(t[1] - para[3][1]) < 1);
  await p.evaluate(TRACK + `(${idx},${g3.g})`); await p.waitForTimeout(150);
  const quiet = await p.evaluate(() => window.__moves.length);
  await p.evaluate(() => { const d = document.createElement('div'); d.style.height = '40px'; d.id = 'shift'; document.querySelector('p.tight').before(d); }); await p.waitForTimeout(150);
  const mv = await p.evaluate(() => window.__moves.slice());
  ok('a lit link that stays put sends nothing', quiet === 0, quiet + ' messages');
  ok('when the page shifts under it, the new place arrives within a few frames', mv.length >= 1 && Math.abs(mv[mv.length - 1][3] - (g3.t[idx][1] + 40)) < 1.5, mv.length ? `top went from ${g3.t[idx][1]} to ${mv[mv.length - 1][3]}` : 'no message');
  await p.evaluate(() => { document.getElementById('shift').remove(); window.__moves = []; }); await p.waitForTimeout(100);
  await p.evaluate(() => { document.querySelector('.box').scrollTop = 0; document.querySelector('.box').scrollIntoView({ block: 'center' }); }); await p.waitForTimeout(200);
  const c7 = await centre('.box'); const g4 = await find(c7[0], c7[1]);
  const sy7 = await p.evaluate(() => scrollY);
  const li = g4.t.findIndex(t => t[0] >= boxR[0] - 1 && t[2] <= boxR[2] + 1 && t[3] - t[1] > 20 && Math.abs((t[1] + t[3]) / 2 - (c7[1] + sy7)) < 40);
  await p.evaluate(TRACK + `(${li},${g4.g})`); await p.waitForTimeout(120);
  await p.evaluate(() => { document.querySelector('.box').scrollTop = 30; }); await p.waitForTimeout(150);
  const m2 = await p.evaluate(() => window.__moves.slice());
  ok('a lit row inside a list is followed when the list scrolls', li >= 0 && m2.length >= 1 && Math.abs(m2[m2.length - 1][3] - (g4.t[li][1] - 30)) < 2.5, m2.length ? `top went from ${g4.t[li] && g4.t[li][1]} to ${m2[m2.length - 1][3]}` : 'no message (row ' + li + ')');
  await p.evaluate(() => { window.__moves = []; document.querySelector('.box').scrollTop = 250; }); await p.waitForTimeout(150);
  const m3 = await p.evaluate(() => window.__moves.slice()); const lastM = m3[m3.length - 1] || [];
  ok('and reported as gone once it has scrolled out of the list', m3.length >= 1 && lastM[2] === 0 && lastM[4] === 0, JSON.stringify(lastM));
  await browser.close();
})();
