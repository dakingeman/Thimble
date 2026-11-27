# Builds the small built-in add-on that lets Firefox's engine run the same page scripts as Android's engine.
# Run before every build (the build file does it too): it copies the scripts out of Scripts.kt into assets/labext/.
import re, os, json
here = os.path.dirname(os.path.abspath(__file__))
s = open(os.path.join(here, '../app/src/main/java/io/github/dakingeman/browserlab/Scripts.kt')).read()
names = ['FIND', 'FIND_SIDE', 'TRACK', 'INNER_SCROLL', 'FOCUS_SLIDER', 'PAGE_SIZE', 'LATCH', 'INNER_VEL', 'VIDEO_DO', 'KEEP_FIELD', 'LEAVE_FIELD', 'ICON', 'MARK_GET', 'MARK_FIND']
parts = []
for k in names:
    m = re.search(r'const val ' + k + r' = """(.*?)"""', s, re.S); assert m, k
    parts.append('  ' + k + ': ' + m.group(1).strip())
out = os.path.join(here, '../app/src/main/assets/labext'); os.makedirs(out, exist_ok=True)
content = '''// Made by tools/make_ext.py from Scripts.kt. Don't edit by hand.
(function(){
if (window.top !== window) return;
// a site the player set to "its own colours": marked before the dark pages add-on looks at it
try { if (localStorage.getItem('__labDarkLock') === '1') { var m = document.createElement('meta'); m.name = 'darkreader-lock'; (document.head || document.documentElement).appendChild(m); } } catch (e) {}
// R119: Thimble draws its own scroll bar; the page's own one (the root scroller only) is hidden
try { var st = document.createElement('style'); st.textContent = ':root{scrollbar-width:none !important}'; (document.head || document.documentElement).appendChild(st); } catch (e) {}
// R104: the line to the app can drop: going back to a page Firefox kept in memory (back-forward cache) cuts it, and the
// page then came back with nothing lit. The line is made again whenever it is missing: on pageshow, when the page is
// shown again, and once a second as a guard, so steering can never be lost on a page that is still running.
var port = null;
function connect(){ try { port = browser.runtime.connectNative("browserlab"); port.onMessage.addListener(onMsg);
  port.onDisconnect.addListener(function(){ port = null; }); } catch(e) { port = null; } }
function send(o){ if (!port) connect(); try { port && port.postMessage(o); } catch(e) { port = null; } }
var LabBridge = { moved: function(g,i,x0,y0,x1,y1){ send({m:[g,i,x0,y0,x1,y1]}); } };
var F = {
''' + ',\n'.join(parts) + '''
};
function size(){ var se=document.scrollingElement||document.documentElement, vv=window.visualViewport;
  return {dw: se ? se.scrollWidth : 0, dh: se ? se.scrollHeight : 0, pl: vv ? vv.pageLeft : scrollX, pt: vv ? vv.pageTop : scrollY,
          vw: vv ? vv.width : innerWidth, vh: vv ? vv.height : innerHeight}; }
function onMsg(msg){
  if (msg.lock !== undefined) { try { if (msg.lock) localStorage.setItem('__labDarkLock', '1'); else localStorage.removeItem('__labDarkLock'); } catch (e) {} return; }
  var r = null;
  try { r = F[msg.f].apply(null, msg.a || []); if (msg.f === 'FIND' && r) r.size = size(); } catch(e) { r = null; }
  if (msg.id) { var t = null; try { t = r === undefined ? null : JSON.stringify(r); } catch(e) {} send({id: msg.id, r: t}); }
}
connect();
addEventListener('pagehide', function(){ try { port && port.disconnect(); } catch(e) {} port = null; });
addEventListener('pageshow', function(){ if (!port) connect(); tellSize(); });
document.addEventListener('visibilitychange', function(){ if (!document.hidden && !port) { connect(); tellSize(); } });
setInterval(function(){ if (!port && !document.hidden) { connect(); tellSize(); } }, 1000);
var last = 0, sent = 0;
function tellSize(){ var now = Date.now(); if (now - last < 250) { if (!sent) { sent = 1; setTimeout(function(){ sent = 0; tellSize(); }, 260); } return; }
  last = now; send({size: size()}); }
addEventListener('scroll', tellSize, {passive: true}); addEventListener('resize', tellSize); addEventListener('load', tellSize);
document.addEventListener('DOMContentLoaded', tellSize);
})();
'''
open(os.path.join(out, 'content.js'), 'w').write(content)
manifest = {
  "manifest_version": 2, "name": "Browser Lab steering", "version": "1.0",
  "description": "Lets Browser Lab see where links are on the page. Test app only.",
  "browser_specific_settings": {"gecko": {"id": "steering@browserlab.dakingeman.github.io"}},
  "permissions": ["nativeMessaging", "nativeMessagingFromContent", "geckoViewAddons", "<all_urls>"],
  "content_scripts": [{"matches": ["<all_urls>"], "js": ["content.js"], "run_at": "document_start", "all_frames": False}]
}
open(os.path.join(out, 'manifest.json'), 'w').write(json.dumps(manifest, indent=2))
print('add-on written:', len(content), 'characters')
