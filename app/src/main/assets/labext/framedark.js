// R184: dark pages inside pages. A page embedded in another page (a comment box, an embedded post, a form, a preview) is
// its own little page, and the dark engine in the page around it can't reach into it. This runs in every embedded page:
// it asks the page around it "are you dark?" and, if so, darkens itself with the same engine and the same colours, unless
// it is dark by its own design already (a video player) or too small to matter. It follows the page around it live when
// dark pages are switched on or off, and passes the word on to pages embedded in itself.
(function(){
if (window.top === window || typeof DarkReader === 'undefined') return;
var FD = {on: false, active: false, gen: 0};
var THEME = {mode: 1, brightness: 100, contrast: 100, sepia: 0, grayscale: 0, darkSchemeBackgroundColor: '#17181c', darkSchemeTextColor: '#d9d9d9'};
function lsGet(k){ try { return localStorage.getItem(k); } catch (e) { return null; } }
function lsSet(k, v){ try { localStorage.setItem(k, v); } catch (e) {} }
function key(){ return '__thFD:' + (location.pathname.split('/')[1] || '').slice(0, 40); }
function verdict(){ var v = lsGet(key()); if (!v) return null; var p = v.split(':'); return (Date.now() - (+p[1] || 0) > 7 * 864e5) ? null : p[0]; }
function say(s){ try { window.top.postMessage({thDarkLog: (location.hostname || 'blank') + ' ' + s}, '*'); } catch (e) {} }
function rgba(c){ var m = c && c.match(/[\d.]+/g); return m && m.length >= 3 ? [+m[0], +m[1], +m[2], m.length > 3 ? +m[3] : 1] : null; }
function lum(c){ return (0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]) / 255; }
// big enough to be something you read or use (not a counter, a tracker or a one-line widget shell)
function big(){ return innerWidth >= 120 && innerHeight >= 40; }
// dark by its own design: a dark ground of its own, or (see-through, standing on the page around it) light words of its own
function looksDark(){ var b = document.body, h = document.documentElement; if (!b) return false;
  var bg = rgba(getComputedStyle(b).backgroundColor); if (!bg || bg[3] < 0.5) bg = rgba(getComputedStyle(h).backgroundColor);
  if (bg && bg[3] >= 0.5) return lum(bg) < 0.25;
  var c = rgba(getComputedStyle(b).color); return !!c && lum(c) > 0.55; }
function whenReady(cb){ var done = false, go = function(){ if (done) return; done = true; cb(); };
  if (document.readyState === 'complete') return setTimeout(go, 0);
  addEventListener('load', go, {once: true}); document.addEventListener('DOMContentLoaded', function(){ setTimeout(go, 400); }, {once: true}); setTimeout(go, 2500); }
function on(){ if (FD.active) return; try { DarkReader.setFetchMethod(function(u, o){ return fetch(u, o); }); DarkReader.enable(THEME); FD.active = true; say('dark on ' + innerWidth + 'x' + innerHeight); } catch (e) { say('error ' + e); } }
function off(){ if (!FD.active) return; try { DarkReader.disable(); } catch (e) {} FD.active = false; say('dark off'); }
function decide(){ var gen = ++FD.gen;
  if (!FD.on) return off();
  if (FD.active || !big()) return;
  var v = verdict();
  if (v === 'light') return on();          // known from last time: dark from the start
  if (FD.looked) return;                   // looked at once per visit: a page that is dark by design stays as it is
  whenReady(function(){ if (gen !== FD.gen || !FD.on || FD.active || !big() || FD.looked) return; FD.looked = true;
    var d = looksDark(); lsSet(key(), (d ? 'own' : 'light') + ':' + Date.now()); say('verdict ' + (d ? 'own' : 'light')); if (!d) on(); }); }
function tellKids(){ try { for (var i = 0; i < frames.length; i++) frames[i].postMessage({thDark: FD.on ? 1 : 0}, '*'); } catch (e) {} }
function onMsg(ev){ var d = ev.data; if (!d) return;
  if (d.thDark !== undefined && ev.source === window.parent) { FD.told = true; var want = d.thDark === 1; if (want !== FD.on) { FD.on = want; decide(); tellKids(); } return; }
  if (d.thDarkAsk === 1 && ev.source && ev.source !== window.parent) { try { ev.source.postMessage({thDark: FD.on ? 1 : 0}, '*'); } catch (e) {} } }
// a page that gets its size later (it opens, or is laid out late) is looked at again then
function onSize(){ if (FD.on && !FD.active && big()) decide(); }
// Some pages are written into an empty embedded page after it is made (a code preview, many ad and widget shells). Writing
// it wipes everything that was listening in it and every style in it, so the question is asked again a few times, the
// listening is put back (adding it twice does nothing), and a dark page that lost its dark styles gets them again.
function ask(){ try { addEventListener('message', onMsg); addEventListener('resize', onSize);
    if (FD.active && !document.querySelector('.darkreader')) { try { DarkReader.disable(); } catch (e) {} FD.active = false; say('dark styles were wiped, again'); decide(); }
    else if (FD.on && !FD.active) decide();
    if (!FD.told) window.parent.postMessage({thDarkAsk: 1}, '*'); } catch (e) {} }
ask(); [250, 800, 2000, 5000].forEach(function(t){ setTimeout(ask, t); });
})();
