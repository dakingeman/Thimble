// Made by tools/make_ext.py from Scripts.kt. Don't edit by hand.
(function(){
if (window.top !== window) return;
// (R142) a site set to "its own colours" is read straight from the site's note by the dark pages engine below; no marker in the page
// R119: Thimble draws its own scroll bar; the page's own one (the root scroller only) is hidden
try { var st = document.createElement('style'); st.textContent = ':root{scrollbar-width:none !important}'; (document.head || document.documentElement).appendChild(st); } catch (e) {}
// R154: cookie pop-ups never flash up. The usual consent windows are see-through and untouchable from the very first frame,
// while Firefox's own rules and the cookie add-on answer them in the background (they can still find and press the buttons:
// nothing is removed, only made invisible). Pages they lock while the window is up are unlocked. Cookie banners "Shown" turns it off.
var CMP=['#onetrust-consent-sdk','#onetrust-banner-sdk','.onetrust-pc-dark-filter','#CybotCookiebotDialog','#CybotCookiebotDialogBodyUnderlay',
  '#didomi-host','.didomi-popup-backdrop','.qc-cmp2-container','#qc-cmp2-container','#usercentrics-root','#usercentrics-cmp-ui',
  '#truste-consent-track','#consent_blackbar','.truste_overlay','.truste_box_overlay','div[id^="sp_message_container_"]',
  '#cmpbox','#cmpbox2','.cmpboxBG','#cmplz-cookiebanner-container','.osano-cm-window','.cky-consent-container','.cky-overlay',
  '#iubenda-cs-banner','.fc-consent-root','#BorlabsCookieBox','.cc-window','#cookie-law-info-bar','.cli-modal-backdrop',
  '#moove_gdpr_cookie_info_bar','#axeptio_overlay','#cookiescript_injected','#ccc'];
var CMP_SEL=CMP.join(','), cmpStyle=null;
function cmpHide(on){ try {
  if (on && !cmpStyle) { cmpStyle=document.createElement('style');
    cmpStyle.textContent=CMP_SEL+'{opacity:0!important;transition:none!important;animation:none!important}'+CMP.map(function(x){return x+','+x+' *'}).join(',')+'{pointer-events:none!important}'
      +'html.sp-message-open,html.sp-message-open body,body.didomi-popup-open{overflow:auto!important}';
    (document.head||document.documentElement).appendChild(cmpStyle); }
  else if (!on && cmpStyle) { cmpStyle.remove(); cmpStyle=null; } } catch (e) {} }
cmpHide(lsGet('__thCk')!=='0');
try { browser.storage.local.get('thCk').then(function(r){ if (r && r.thCk===false) cmpHide(false); }, function(){}); } catch (e) {}
// one count per page that had one, for the "kept out" line on the start page
var cmpSeen=false;
function cmpLook(){ if (cmpSeen || !cmpStyle) return; try { if (document.querySelector(CMP_SEL)) { cmpSeen=true; send({cmp:1}); } } catch (e) {} }
// watched from the start (a pop-up the add-on answers quickly may only be there for a moment), for the first 8 seconds
try { var cmpQ=0, cmpObs=new MutationObserver(function(){ if (cmpSeen) { cmpObs.disconnect(); return; } if (!cmpQ) cmpQ=setTimeout(function(){ cmpQ=0; cmpLook(); }, 120); });
  cmpObs.observe(document.documentElement, {childList:true, subtree:true}); setTimeout(function(){ cmpObs.disconnect(); }, 8000); } catch (e) {}
addEventListener('DOMContentLoaded', function(){ cmpLook(); setTimeout(cmpLook,1500); });
// R104: the line to the app can drop: going back to a page Firefox kept in memory (back-forward cache) cuts it, and the
// page then came back with nothing lit. The line is made again whenever it is missing: on pageshow, when the page is
// shown again, and once a second as a guard, so steering can never be lost on a page that is still running.
// R163: what embedded players (a YouTube video in an article) say their buttons are; FIND adds them to the page's list
var TH_FR = {}; window.__thFR = TH_FR;
addEventListener('message', function(ev){ var d = ev.data;
  // R184: pages embedded in this one ask whether it is dark (framedark.js), and say what they did
  // R321: Thimble's own start page takes the screen for the way into the game: Thimble's frame steps aside
  if (d && d.thimbleQuiet === 1 && ev.source === window && /^http:\/\/127\.0\.0\.1:\d+\/start\.html/.test(location.href)) { send({quiet: 1}); return; }
  if (d && d.thDarkAsk === 1 && ev.source) { try { ev.source.postMessage({thDark: DK.active ? 1 : 0}, '*'); } catch (x) {} return; }
  if (d && typeof d.thDarkLog === 'string') { dkLog('frame ' + d.thDarkLog.slice(0, 120)); return; }
  if (d && d.thStepped !== undefined) { try { send({dkl: 'frame slider step ' + d.thStepped}); } catch (x) {} return; } if (d && d.thFrame === 1 && typeof d.id === 'string' && Array.isArray(d.t)) TH_FR[d.id] = {t: d.t.slice(0, 120), at: Date.now()}; });
var port = null;
function connect(){ try { port = browser.runtime.connectNative("browserlab"); port.onMessage.addListener(onMsg);
  port.onDisconnect.addListener(function(){ port = null; }); } catch(e) { port = null; } }
function send(o){ if (!port) connect(); try { port && port.postMessage(o); } catch(e) { port = null; } }
var LabBridge = { moved: function(g,i,x0,y0,x1,y1){ send({m:[g,i,x0,y0,x1,y1]}); } };
var F = {
  FIND: (function(px,py){try{
var W=window,D=document,vv=W.visualViewport,vw=vv?vv.width:innerWidth,vh=vv?vv.height:innerHeight,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,pl=vv?vv.pageLeft:scrollX,pt=vv?vv.pageTop:scrollY;
var up=function(n){return n.parentElement||(n.getRootNode&&n.getRootNode()&&n.getRootNode().host)||null;};
var q=function(v){return Math.round(v*10)/10;};
var mk=function(){var memo=new Map(),ids=new Map();var info=function(n){
if(!n||n===D.documentElement||n===D.body)return {l:-1e9,t:-1e9,r:1e9,b:1e9,fx:0,hid:0,sf:0,blk:0};
var m=memo.get(n);if(m)return m;var cs=getComputedStyle(n),p=info(up(n)),pos=cs.position,dsp=cs.display;
m={l:p.l,t:p.t,r:p.r,b:p.b,fx:p.fx,hid:p.hid,sf:0,blk:p.blk};
if(pos==='fixed'){m.l=-1e9;m.t=-1e9;m.r=1e9;m.b=1e9;m.fx=1;m.sf=1;}
else if(pos==='sticky'&&!m.fx){var tp=parseFloat(cs.top);if(!isNaN(tp)&&Math.abs(n.getBoundingClientRect().top-tp)<2)m.fx=1;}
if(parseFloat(cs.opacity)===0)m.hid=1;
if(dsp.indexOf('inline')!==0&&dsp!=='contents'){var id=ids.get(n);if(!id){id=ids.size+1;ids.set(n,id);}m.blk=id;}
var cx=cs.overflowX!=='visible',cy=cs.overflowY!=='visible';
if(cx||cy){var g=n.getBoundingClientRect();
if(cx){m.l=Math.max(m.l,g.left+n.clientLeft);m.r=Math.min(m.r,g.left+n.clientLeft+n.clientWidth);}
if(cy){m.t=Math.max(m.t,g.top+n.clientTop);m.b=Math.min(m.b,g.top+n.clientTop+n.clientHeight);}}
memo.set(n,m);return m;};return info;};
var picOf=function(e){var pm=e.querySelector?e.querySelector('img,picture,svg,video,canvas'):null;if(!pm)return null;var q=pm.getBoundingClientRect();return(q.width>=8&&q.height>=8)?q:null;};
var boxOf=function(e,info){var rs=e.getClientRects(),pq0=picOf(e);if(!rs.length&&!pq0)return null;
var lines=[];for(var k=0;k<rs.length;k++){var c=rs[k];if(c.width<=0||c.height<=0)continue;var g=null;
for(var j=0;j<lines.length;j++){var L=lines[j];if(Math.min(L.bottom,c.bottom)-Math.max(L.top,c.top)>=0.5*Math.min(L.bottom-L.top,c.height)){g=L;break;}}
if(g){g.left=Math.min(g.left,c.left);g.top=Math.min(g.top,c.top);g.right=Math.max(g.right,c.right);g.bottom=Math.max(g.bottom,c.bottom);}
else lines.push({left:c.left,top:c.top,right:c.right,bottom:c.bottom});}
if(!lines.length){if(!pq0)return null;lines.push({left:pq0.left,top:pq0.top,right:pq0.right,bottom:pq0.bottom});}var r=lines[0];for(var k2=1;k2<lines.length;k2++){var n=lines[k2];if((n.right-n.left)*(n.bottom-n.top)>(r.right-r.left)*(r.bottom-r.top))r=n;}
var pic=0;if(pq0&&pq0.width*pq0.height>(r.right-r.left)*(r.bottom-r.top)*0.6){r={left:pq0.left,top:pq0.top,right:pq0.right,bottom:pq0.bottom};pic=1;}
r.width=r.right-r.left;r.height=r.bottom-r.top;
if(r.width<3||r.height<3)return null;var me=info(e);if(me.hid)return null;var c=me.sf?null:info(up(e));
var o={l:r.left,t:r.top,r:r.right,b:r.bottom,fx:me.fx,blk:c?c.blk:0,cut:0,pic:pic};
if(c){var l2=Math.max(o.l,c.l),t2=Math.max(o.t,c.t),r2=Math.min(o.r,c.r),b2=Math.min(o.b,c.b);if(r2-l2>=3&&b2-t2>=3){o.l=l2;o.t=t2;o.r=r2;o.b=b2;}else o.cut=1;}
return o;};
var sel='a[href],button,input:not([type=hidden]),select,textarea,summary,label[for],[role=button],[role=link],[role=tab],[role=menuitem],[role=checkbox],[role=switch],[role=option],[role=slider],[onclick],[tabindex]:not([tabindex="-1"]),[contenteditable=""],[contenteditable=true],video,audio[controls]';
var hosts=W.__labHosts,nowT=performance.now();
if(!hosts||nowT-W.__labHostsAt>2000){hosts=[];(function walk(root,depth){var all=root.querySelectorAll('*');for(var j=0;j<all.length;j++){if(all[j].shadowRoot){hosts.push(all[j]);if(depth<3)walk(all[j].shadowRoot,depth+1);}}})(D,0);W.__labHosts=hosts;W.__labHostsAt=nowT;}
var els=[],add=function(root){var a=root.querySelectorAll(sel);for(var i=0;i<a.length;i++)els.push(a[i]);};add(D);for(var hh=0;hh<hosts.length;hh++){if(hosts[hh].isConnected&&hosts[hh].shadowRoot)add(hosts[hh].shadowRoot);}
var info=mk(),out=[],kept=[],off={};
for(var i=0;i<els.length&&out.length<300;i++){var e=els[i];if(e.disabled)continue;
var r0=e.getBoundingClientRect(),pr0=(r0.width<3||r0.height<3)&&e.tagName==='A'?picOf(e):null;if(pr0)r0=pr0;if(r0.width<3||r0.height<3||r0.bottom<oy+1||r0.top>oy+vh-1||r0.right<ox+1||r0.left>ox+vw-1)continue;
var bx=boxOf(e,info);if(!bx)continue;
var st=getComputedStyle(e);if(st.visibility==='hidden'||st.pointerEvents==='none')continue;
var tg=e.tagName,ty=(e.type||'').toLowerCase(),ro=e.getAttribute('role')||'';
if(e.hasAttribute('tabindex')&&!/^(A|BUTTON|INPUT|SELECT|TEXTAREA|SUMMARY|LABEL|VIDEO|AUDIO)$/.test(tg)&&!/^(button|link|tab|menuitem|checkbox|switch|option|slider|radio|combobox|textbox|searchbox)$/.test(ro)&&!e.hasAttribute('onclick')&&!e.isContentEditable&&st.cursor!=='pointer')continue;
var sl=Math.max(bx.l,ox),stp=Math.max(bx.t,oy),sr2=Math.min(bx.r,ox+vw),sb=Math.min(bx.b,oy+vh);
if(sr2-sl<3||sb-stp<3)continue;
var tg0=e.tagName,rt=e.getRootNode(),sc=(rt&&rt!==D&&rt.elementFromPoint)?rt:D,ok=0,my=(stp+sb)/2,xs=[(sl+sr2)/2,sl+(sr2-sl)*0.2,sl+(sr2-sl)*0.8];
if(tg0==='VIDEO')ok=1;for(var h=0;h<3&&!ok;h++){var top=sc.elementFromPoint(xs[h],my);
if(!top)ok=(sc!==D)?1:0;else if(top===e||e.contains(top))ok=1;else if(sc!==D&&(top===rt.host||top.contains(e)))ok=1;}
if(!ok)continue;
var kd=0;
if(tg==='INPUT'){kd=ty==='range'?2:(ty==='checkbox'||ty==='radio')?3:(ty==='button'||ty==='submit'||ty==='reset'||ty==='image'||ty==='file'||ty==='color')?0:1;}
else if(tg==='TEXTAREA'||e.isContentEditable)kd=1;else if(tg==='SELECT')kd=4;else if(tg==='VIDEO'||tg==='AUDIO')kd=5;else if(ro==='slider')kd=2;else if(ro==='checkbox'||ro==='switch')kd=3;else if(bx.pic)kd=6;if(e.hasAttribute('data-thquiet'))kd=8;
var ax=(bx.fx?0:pl)-ox,ay=(bx.fx?0:pt)-oy;
out.push([q(bx.l+ax),q(bx.t+ay),q(bx.r+ax),q(bx.b+ay),bx.fx,kd,bx.blk,0]);kept.push(e);
if(tg==='VIDEO'&&e.controls&&bx.r-bx.l>=200&&bx.b-bx.t>=120){var vl=bx.l,vr=bx.r,vb=bx.b,wide=vr-vl>=400,P=function(l,t,r,b,k,pt){off[out.length]=[l-bx.l,t-bx.b,r-bx.l,b-bx.b];out.push([q(l+ax),q(t+ay),q(r+ax),q(b+ay),bx.fx,k,bx.blk,pt]);kept.push(e);};
if(e.paused){var mx=(vl+vr)/2,my=(bx.t+vb)/2;P(mx-36,my-41,mx+36,my+31,0,1);}
P(vl+10,vb-46,vl+50,vb-6,0,1);P(vl+62,vb-40,wide?vr-262:vr-62,vb-12,2,2);
if(wide){P(vr-158,vb-42,vr-126,vb-10,0,3);P(vr-122,vb-38,vr-54,vb-14,2,4);}
P(vr-46,vb-44,vr-12,vb-8,0,5);}}
try{var FR=W.__thFR,ifs=D.querySelectorAll('iframe'),now2=Date.now();for(var fi=0;fi<ifs.length&&out.length<300;fi++){var ifr=ifs[fi],g=ifr.getBoundingClientRect();if(g.width<160||g.height<90||g.bottom<oy+1||g.top>oy+vh-1||g.right<ox+1||g.left>ox+vw-1)continue;if(!ifr.__thId)ifr.__thId='f'+Math.random().toString(36).slice(2,9);try{ifr.contentWindow.postMessage({thAsk:ifr.__thId},'*');}catch(x){}var c=FR&&FR[ifr.__thId];if(!c||now2-c.at>2500)continue;var fb=boxOf(ifr,info);if(!fb||fb.cut)continue;var cs2=getComputedStyle(ifr),L0=g.left+ifr.clientLeft+(parseFloat(cs2.paddingLeft)||0),T0=g.top+ifr.clientTop+(parseFloat(cs2.paddingTop)||0),fax=(fb.fx?0:pl)-ox,fay=(fb.fx?0:pt)-oy;var fA=(fb.r-fb.l)*(fb.b-fb.t);for(var fk=0;fk<c.t.length&&out.length<300;fk++){var a4=c.t[fk];if((a4[2]-a4[0])*(a4[3]-a4[1])>fA*0.8)continue;/* R164: the player itself (its whole box) is not a button */var l3=Math.max(L0+a4[0],fb.l,ox),t3=Math.max(T0+a4[1],fb.t,oy),r3=Math.min(L0+a4[2],fb.r,ox+vw),b3=Math.min(T0+a4[3],fb.b,oy+vh);if(r3-l3<3||b3-t3<3)continue;off[out.length]=[l3-fb.l,t3-fb.b,r3-fb.l,b3-fb.b];out.push([q(l3+fax),q(t3+fay),q(r3+fax),q(b3+fay),fb.fx,a4[4]||0,fb.blk||0,0]);kept.push(ifr);}}}catch(fe){}
W.__labGen=(W.__labGen||0)+1;W.__labEls=kept;W.__labOff=off;W.__labBase=out.map(function(r){return r.slice(0,4).join(',');});
W.__labBox=function(e){var b=boxOf(e,mk());if(!b||b.cut)return null;var v2=W.visualViewport,x2=v2?v2.offsetLeft:0,y2=v2?v2.offsetTop:0,ax2=(b.fx?0:(v2?v2.pageLeft:scrollX))-x2,ay2=(b.fx?0:(v2?v2.pageTop:scrollY))-y2;return [q(b.l+ax2),q(b.t+ay2),q(b.r+ax2),q(b.b+ay2)];};
var inn=0,lay=0,can=0;W.__labScroller=null;
var el=D.elementFromPoint(px+ox,py+oy);while(el&&el.shadowRoot){var d2=el.shadowRoot.elementFromPoint(px+ox,py+oy);if(!d2||d2===el)break;el=d2;}
for(var n2=el;n2&&n2!==D.documentElement&&n2!==D.body;n2=up(n2)){var c2=getComputedStyle(n2),oyv=c2.overflowY,oxv=c2.overflowX;
var yk=(oyv==='auto'||oyv==='scroll')&&n2.scrollHeight>n2.clientHeight+1,xk=(oxv==='auto'||oxv==='scroll')&&n2.scrollWidth>n2.clientWidth+1;
if(yk||xk){W.__labScroller=n2;inn=1;
if(yk){if(n2.scrollTop>0.5)can|=1;if(n2.scrollTop<n2.scrollHeight-n2.clientHeight-1)can|=2;}
if(xk){if(n2.scrollLeft>0.5)can|=4;if(n2.scrollLeft<n2.scrollWidth-n2.clientWidth-1)can|=8;}
break;}
if(c2.position==='fixed')lay=1;}
return {w:vw,h:vh,inn:inn,lay:lay,can:can,g:W.__labGen,t:out};}catch(err){return {w:0,h:0,inn:0,lay:0,can:0,g:0,t:[]};}}),
  FIND_SIDE: (function(px,py,right){try{var W=window,vv=W.visualViewport,vw=vv?vv.width:innerWidth,vh=vv?vv.height:innerHeight,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,best=null,bd=1e9,y=py+oy;
(function walk(root,depth){var all=root.querySelectorAll('*');for(var j=0;j<all.length;j++){var n=all[j];
if(n.clientWidth>120&&n.scrollWidth>n.clientWidth+8){var cs=getComputedStyle(n);
if((cs.overflowX==='auto'||cs.overflowX==='scroll')&&(right?n.scrollLeft<n.scrollWidth-n.clientWidth-1:n.scrollLeft>0.5)){var g=n.getBoundingClientRect();
if(g.bottom>oy+8&&g.top<oy+vh-8&&g.right>ox+8&&g.left<ox+vw-8){var d=y<g.top?g.top-y:(y>g.bottom?y-g.bottom:0);if(d<bd){bd=d;best=n;}}}}
if(depth<3&&n.shadowRoot)walk(n.shadowRoot,depth+1);}})(document,0);
if(best){W.__labLatch=best;return 1;}return 0;}catch(err){return 0;}}),
  TRACK: (function(i,g){var W=window;W.__labTrack=[i,g];if(W.__labTrk||i<0)return;W.__labTrk=1;var last=null;
var f=function(){var t=W.__labTrack,E=W.__labEls;if(!t||t[0]<0||!E||W.__labGen!==t[1]||!W.__labBox){W.__labTrk=0;return;}
if(last===null||last[0]!==t[0]){last=[t[0],(W.__labBase&&W.__labBase[t[0]])||''];}
var e=E[t[0]],b=(e&&e.isConnected)?W.__labBox(e):null,o=W.__labOff&&W.__labOff[t[0]];if(b&&o)b=[Math.round((b[0]+o[0])*10)/10,Math.round((b[3]+o[1])*10)/10,Math.round((b[0]+o[2])*10)/10,Math.round((b[3]+o[3])*10)/10];var k=b?b.join(','):'gone';
if(k!==last[1]){last[1]=k;try{if(b)LabBridge.moved(t[1],t[0],b[0],b[1],b[2],b[3]);else LabBridge.moved(t[1],t[0],0,0,0,0);}catch(x){}}
if(k==='gone'){W.__labTrk=0;return;}
requestAnimationFrame(f);};requestAnimationFrame(f);}),
  INNER_SCROLL: (function(a,b){var n=window.__labScroller;if(n&&n.isConnected){n.scrollLeft+=a;n.scrollTop+=b;}}),
  FOCUS_SLIDER: (function(x,y){var vv=window.visualViewport,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0;var e=document.elementFromPoint(x+ox,y+oy);while(e&&e.shadowRoot){var d=e.shadowRoot.elementFromPoint(x+ox,y+oy);if(!d||d===e)break;e=d;}if(e&&e.tagName==='IFRAME')return 2;/* R163: a slider inside an embedded player; FRAME_STEP moves it */var t=e&&e.closest?e.closest('input[type=range],[role=slider]'):null;if(!t)return 0;t.focus({preventScroll:true});return 1;}),
  PAGE_SIZE: (function(w,f){var m=document.querySelector('meta[name=viewport]');if(!m){if(!w)return;m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}if(m.getAttribute('data-lab-orig')===null)m.setAttribute('data-lab-orig',m.getAttribute('content')||'');var o=m.getAttribute('data-lab-orig')||'';if(w&&f){var x=/(^|[,;\s])width\s*=\s*(\d+)/i.exec(o);w=Math.round((x?+x[2]:(screen.width||w))*100/f);}m.setAttribute('content',w?('width='+w):(o||'width=device-width, initial-scale=1'));}),
  FRAME_STEP: (function(x,y,d){try{var vv=window.visualViewport,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,e=document.elementFromPoint(x+ox,y+oy);if(!e||e.tagName!=='IFRAME')return 0;var g=e.getBoundingClientRect(),cs=getComputedStyle(e);e.contentWindow.postMessage({thStep:[x+ox-g.left-e.clientLeft-(parseFloat(cs.paddingLeft)||0),y+oy-g.top-e.clientTop-(parseFloat(cs.paddingTop)||0),d]},'*');return 1;}catch(z){return 0;}}),
  // R166, R169: app files on the page. Each with its size (MB or MiB), the version its row names, and the chip its row names
  // when the file name doesn't (F-Droid lists "native code: arm64-v8a" under a plain app_123.apk); plus the page's own app name.
  // R283 (Emre: "does it require me to scroll to it or can it read the whole page"): GitHub fills a release's file list only
  // when it scrolls into view, and shows only the first few of a long list ('Show all 34 assets'). The topmost release's full
  // list is fetched straight away (once; the first in page order is the newest), so the right file is found without
  // scrolling; its links join the page's own on the next look.
  // R289 (Emre: Report only for people signed in to GitHub): GitHub's pages name who is signed in in a meta tag (empty when
  // nobody is). Only yes or no leaves the page; never the name.
  GH_LOGIN: (function(){var h=location.hostname;if(!(h==='github.com'||/\.github\.com$/.test(h)))return '';var m=document.querySelector('meta[name="user-login"]');if(!m)return '';return m.getAttribute('content')?'1':'0';}),
  APK_MORE: (function(){if(window.__thApkMore)return;window.__thApkMore=[];window.__thApkWait=0;var f=document.querySelector('include-fragment[data-deferred-src*="/releases/expanded_assets/"],include-fragment[src*="/releases/expanded_assets/"]');if(!f||!f.isConnected)return;window.__thApkWait=1;setTimeout(function(){window.__thApkWait=0;},6000);fetch(f.getAttribute('data-deferred-src')||f.getAttribute('src'),{credentials:'same-origin'}).then(function(r){return r.text();}).then(function(t){var d=new DOMParser().parseFromString(t,'text/html'),L=d.querySelectorAll('a[href]');for(var i=0;i<L.length;i++){try{window.__thApkMore.push({h:new URL(L[i].getAttribute('href'),location.href).href,t:((L[i].closest('li,.Box-row')||L[i]).textContent||'').replace(/\s+/g,' ')});}catch(z){}}window.__thApkWait=0;}).catch(function(){window.__thApkWait=0;});}),
  APK_LINKS: (function(){var r=[],seen={};try{F.APK_MORE();}catch(z){}
function add(h,tx){if(r.length>=60||!/\.(apk|apks|xapk|apkm)(\?|#|$)/i.test(h)||seen[h])return;seen[h]=1;var m=tx.match(/(\d+(?:[.,]\d+)?)\s?(KB|MB|GB|KiB|MiB|GiB)\b/i),n=h.split('?')[0].split('#')[0].split('/').pop();try{n=decodeURIComponent(n);}catch(z){}
var v=tx.match(/\bversion\s+v?(\d+(?:\.\d+)+[\w.+-]*)/i),ab=tx.match(/arm64-v8a|armeabi-v7a|x86_64|\bx86\b/gi);
r.push({u:h,n:n,s:m?m[1].replace(',','.')+' '+m[2].toUpperCase().replace('I',''):'',v:v?v[1]:'',a:(ab&&ab.length===1)?ab[0].toLowerCase():''});}
var as=document.querySelectorAll('a[href]');for(var i=0;i<as.length;i++){var a=as[i];if(!/\.(apk|apks|xapk|apkm)(\?|#|$)/i.test(a.href))continue;var row=a.closest('li,tr,.Box-row,.package-version,article')||a.parentElement;add(a.href,((row&&row.textContent)||'').replace(/\s+/g,' '));}
var more=window.__thApkMore||[];for(var k=0;k<more.length;k++)add(more[k].h,more[k].t);
var t='',og=document.querySelector('meta[property="og:title"]');t=(og&&og.content)||((document.querySelector('h1,h2,h3.package-name')||{}).textContent)||document.title||'';t=t.replace(/\s+/g,' ').trim().split(/ \| | - | · | — |: /)[0].slice(0,40);
return JSON.stringify({t:t,f:r,p:window.__thApkWait?1:0});}),
  // R172 (Emre's idea): the site's own page in language [l], from the links sites give search engines (hreflang) and
  // Wikipedia's language links. Not the page itself, not x-default, and not just a home page while you're deep in the site.
  OWN_LANG: (function(l){try{var here=location.href.split('#')[0],c=[];document.querySelectorAll('link[rel~="alternate"][hreflang]').forEach(function(e){c.push([e.getAttribute('hreflang'),e.href])});document.querySelectorAll('a.interlanguage-link-target[hreflang],a[hreflang][lang]').forEach(function(e){c.push([e.getAttribute('hreflang'),e.href])});
// R191: a site with one page per country lists many pages in the same language (IKEA: English for Australia, the UK, Austria...).
// The right one is the page for the country you are on: the same region as this page, else one without a region, else the
// one whose address is closest to this one. An English page of another country's shop is not this site's own English page.
var deep=location.pathname.split('/').filter(Boolean).length,reg='',hp=location.pathname.split('/').filter(Boolean),best='',bs=-1;
var dl=(document.documentElement.getAttribute('lang')||'').toLowerCase().replace('_','-').split('-');if(dl.length>1)reg=dl[1];
for(var k=0;k<c.length&&!reg;k++){try{if(new URL(c[k][1],location.href).href.split('#')[0]===here){var sp=(c[k][0]||'').toLowerCase().split('-');if(sp.length>1)reg=sp[1]}}catch(e){}}
// one page in your language for another country is still the site's page in your language; several are a choice of countries
var alt={},nalt=0;for(var n=0;n<c.length;n++){var tt=(c[n][0]||'').toLowerCase().split('-');if(tt[0]===l&&tt[1]&&reg&&tt[1]!==reg&&!alt[c[n][1]]){alt[c[n][1]]=1;nalt++}}
for(var i=0;i<c.length;i++){var t=(c[i][0]||'').toLowerCase(),u=c[i][1];if(!u||t==='x-default'||t.split('-')[0]!==l)continue;var q;try{q=new URL(u,location.href)}catch(e){continue}if(!/^https?:$/.test(q.protocol)||q.href.split('#')[0]===here)continue;var parts=q.pathname.split('/').filter(Boolean);
if(deep>1&&(parts.length===0||(parts.length===1&&/^[a-z]{2}([-_][a-z]{2})?$/i.test(parts[0]))))continue;
var tr=t.split('-')[1]||'',sc=(q.host===location.host?2:0)+(tr&&reg&&tr===reg?6:0)+(!tr?3:0);for(var m=0;m<Math.min(parts.length,hp.length)&&parts[m]===hp[m];m++)sc++;
if(tr&&reg&&tr!==reg&&nalt>1)sc-=4;if(sc>bs){bs=sc;best=q.href}}
return bs>=0?best:''}catch(e){return ''}}),
  LATCH: (function(){window.__labLatch=window.__labScroller||null;}),
  INNER_VEL: (function(vx,vy){var W=window;W.__labV=[vx,vy,performance.now()];if(W.__labRun)return;var n=W.__labLatch;if(!n||!n.isConnected||(!vx&&!vy))return;
W.__labRun=1;var last=performance.now(),ax=0,ay=0,d=W.devicePixelRatio||1;
var f=function(t){var v=W.__labV,m=W.__labLatch;if(!m||!m.isConnected||(!v[0]&&!v[1])||performance.now()-v[2]>250){W.__labRun=0;return;}
var dt=Math.max(0,Math.min((t-last)/1000,0.05));last=t;ax+=v[0]*dt;ay+=v[1]*dt;var ix=Math.round(ax*d)/d,iy=Math.round(ay*d)/d;
if(ix){m.scrollLeft+=ix;ax-=ix;}if(iy){m.scrollTop+=iy;ay-=iy;}requestAnimationFrame(f);};requestAnimationFrame(f);}),
  VIDEO_DO: (function(i,part,d){try{var e=window.__labEls&&window.__labEls[i];if(!e||e.tagName!=='VIDEO')return '';
if(part===2){if(!d){if(e.paused){e.play();return 'play';}e.pause();return 'pause';}var len=isFinite(e.duration)?e.duration:0;var st=len>600?10:5;e.currentTime=Math.max(0,Math.min(len||1e9,e.currentTime+d*st));var c=Math.round(e.currentTime);return 't'+Math.floor(c/60)+':'+('0'+(c%60)).slice(-2);}
if(part===4){if(!d){e.muted=!e.muted;return e.muted?'muted':'sound';}e.muted=false;e.volume=Math.round(Math.max(0,Math.min(1,e.volume+d*0.1))*10)/10;return 'v'+Math.round(e.volume*100);}
return '';}catch(x){return '';}}),
  // R157: the match you're on goes to the middle of what you can see (above the find bar, [pad] page units tall)
  // R157 + R159: the match goes a little above the middle of what's visible above the find bar. R159 (Emre: "I would prefer not
  // having the text highlighter (the purple one) show up"): a match inside a link woke the long-press handles through the
  // link's focus, whatever the settings. So Thimble now marks the current match itself (a Pine box) and folds the page's own
  // selection to a point at the match's far edge: no selection, nothing for handles or a Copy bubble to hold on to, and the
  // next find carries on from there.
  FIND_CENTER: (function(arg){try{var a=String(arg).split('|'),pad=+a[0]||0,back=a[1]==='1';var s=getSelection();if(!s||!s.rangeCount)return 'none';var rg=s.getRangeAt(0);if(rg.collapsed)return 'collapsed';
    var q=rg.getClientRects();if(!q.length)return 'norect';
    // the marker lives in a closed shadow root, so dark pages (and the site) can't recolour or hide it
    var host=document.getElementById('__thfm');if(!host){host=document.createElement('div');host.id='__thfm';host.style.cssText='position:absolute!important;left:0!important;top:0!important;width:0!important;height:0!important;pointer-events:none!important;z-index:2147483646!important;filter:none!important';(document.body||document.documentElement).appendChild(host);DK.fm=host.attachShadow({mode:'closed'})}
    var root=DK.fm;// R160: a ring only, so the word keeps the amber highlight and its dark text (about 10:1 on any page); the ring has a dark edge for light pages and a pale inner line for dark ones
    root.innerHTML='<style>div{position:absolute;pointer-events:none;box-sizing:border-box;border-radius:7px;box-shadow:inset 0 0 0 1.5px rgba(255,255,255,.55),0 0 0 3px #3DB89F,0 0 0 5px #111216}</style>';
    for(var i=0;i<q.length&&i<8;i++){var c=q[i];if(!c.width||!c.height)continue;var m=document.createElement('div');m.style.cssText='left:'+(c.left+scrollX-3)+'px;top:'+(c.top+scrollY-2)+'px;width:'+(c.width+6)+'px;height:'+(c.height+4)+'px';root.appendChild(m)}
    var centre=function(){var r=root.querySelector('div');if(!r)return;r=r.getBoundingClientRect();var vv=window.visualViewport,h=vv?vv.height:innerHeight,w=vv?vv.width:innerWidth,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,use=Math.max(100,h-pad);
      var dy=(r.top+r.height/2)-(oy+use*0.45),dx=(r.left<ox+16||r.right>ox+w-16)?(r.left+r.width/2)-(ox+w/2):0;if(Math.abs(dy)>use*0.12||dx)window.scrollBy({left:dx,top:dy,behavior:'instant'})};
    centre();var low=0;var f=root.querySelector('div');if(f){var fr=f.getBoundingClientRect(),vh=window.visualViewport?window.visualViewport.height:innerHeight;if(fr.bottom>vh-pad-6)low=1}if(back)s.collapseToStart();else s.collapseToEnd();
    clearTimeout(DK.fmT);DK.fmT=setTimeout(centre,180);       // the engine's own "show the match" can land after ours
    return low?'low':'ok'}catch(e){return 'err '+e}}),
  FIND_UNSELECT: (function(){try{var s=getSelection();if(s)s.removeAllRanges();var b=document.getElementById('__thfm');if(b){b.remove();DK.fm=null}return 1}catch(e){return 0}}),
  // R157: a whole-page screenshot: bars fixed to the screen show once (mode 1 hides only those in the lower half, mode 2 all of them)
  SHOT_PREP: (function(mode){try{var all=document.querySelectorAll('body *'),h=innerHeight,n=0;for(var i=0;i<all.length;i++){var e=all[i],p=getComputedStyle(e).position;
    if(p!=='fixed'&&p!=='sticky')continue;var r=e.getBoundingClientRect();if(+mode===2||r.top>h/2){if(!e.hasAttribute('data-thshot')){e.setAttribute('data-thshot',e.style.getPropertyValue('visibility')+'|'+e.style.getPropertyPriority('visibility'));e.style.setProperty('visibility','hidden','important');n++}}}return n}catch(x){return -1}}),
  SHOT_DONE: (function(){try{document.querySelectorAll('[data-thshot]').forEach(function(e){var v=e.getAttribute('data-thshot').split('|');e.removeAttribute('data-thshot');if(v[0])e.style.setProperty('visibility',v[0],v[1]);else e.style.removeProperty('visibility')});return 1}catch(x){return 0}}),
  KEEP_FIELD: (function(cut){try{var e=document.activeElement;if(!e||e===document.body)return 0;var vv=window.visualViewport,h=vv?vv.height:innerHeight,r=e.getBoundingClientRect(),lim=h-cut-16;if(r.bottom>lim){var by=Math.min(r.bottom-lim,Math.max(0,r.top-16));(document.scrollingElement||document.documentElement).scrollBy(0,by);return 1}return 0}catch(x){return 0}}),
  LEAVE_FIELD: (function(x){try{var e=document.activeElement;if(e&&e!==document.body&&e.blur)e.blur();return 1}catch(_){return 0}}),
  // R135: tells Thimble's own start page that the protection changed, so its logo moves to the new state where it stands
  PROT: (function(n){try{if(location.pathname.indexOf('/start.html')<0)return 0;window.postMessage({thimbleProt:+n},location.origin);return 1}catch(e){return 0}}),
  ICON: (function(x){try{var best=null,bs=-1,L=document.querySelectorAll('link[rel~="icon"],link[rel="apple-touch-icon"],link[rel="apple-touch-icon-precomposed"]');for(var i=0;i<L.length;i++){var l=L[i],h=l.href;if(!h||/\.svg(\?|$)/i.test(h)||/^data:image\/svg/i.test(h))continue;var s=0,m=(l.getAttribute('sizes')||'').match(/(\d+)x/);if(m)s=+m[1];else if(/apple/i.test(l.rel))s=180;else s=16;if(s>bs&&s<=256){bs=s;best=h}}return best}catch(e){return null}}),
  MARK_GET: (function(){try{var vh=innerHeight,y0=vh*0.12,el=null,xs=[0.3,0.5,0.7,0.15],N=function(s){return(s||'').replace(/\s+/g,' ').trim()};var ys=[0.12,0.22,0.34,0.46];for(var yi=0;yi<ys.length&&!el;yi++)for(var i=0;i<xs.length&&!el;i++){var e=document.elementFromPoint(innerWidth*xs[i],vh*ys[yi]);while(e&&e!==document.body&&e!==document.documentElement){var d=getComputedStyle(e).display;if(e.textContent.length<20000&&N(e.textContent).length>=12&&d!=='inline'&&d!=='contents'){el=e;break}e=e.parentElement}}var t='',f='',off=0;if(el){var r=el.getBoundingClientRect();if(r.height<vh*1.5){t=N(el.textContent).slice(0,90);off=r.top;var w=document.createTreeWalker(el,NodeFilter.SHOW_TEXT),n;while(n=w.nextNode()){var dd=N(n.data);if(dd){f=dd.slice(0,60);var rg=document.createRange();rg.selectNodeContents(n);var q=rg.getClientRects();if(q.length)off=q[0].top;break}}}}var H=document.querySelectorAll('h1,h2,h3,h4,h5,h6'),h='',ho=0;for(var j=0;j<H.length;j++){var hr=H[j].getBoundingClientRect();if(hr.height>0&&hr.top<=y0+4){h=N(H[j].textContent).slice(0,90);ho=hr.top}}return{t:t,f:f,off:off,h:h,ho:ho}}catch(e){return null}}),
  MARK_FIND: (function(j){try{var o=JSON.parse(j),t=o.t||'',off=+o.off||0,f=o.f||'',h=o.h||'',ho=+o.ho||0,N=function(s){return(s||'').replace(/\s+/g,' ').trim()},k=t.slice(0,40);if(f&&k.length>=12){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT),n,c=0;while((n=w.nextNode())&&c<400){var d=n.data;if(d.length<f.length)continue;d=N(d);if(d.indexOf(f)!==0)continue;c++;var e=n.parentElement;while(e&&e!==document.body){var x=e.textContent;if(x.length>4000)break;if(N(x).indexOf(k)===0){var rg=document.createRange();rg.selectNodeContents(n);var q=rg.getClientRects();if(q.length)return[q[0].top+scrollY-off,scrollY];break}e=e.parentElement}}}if(h){var H=document.querySelectorAll('h1,h2,h3,h4,h5,h6');for(var j=0;j<H.length;j++){if(N(H[j].textContent).slice(0,90)===h){var hr=H[j].getBoundingClientRect();if(hr.height>0)return[hr.top+scrollY-ho,scrollY]}}}return -1}catch(e){return -1}})
};
function size(){ var se=document.scrollingElement||document.documentElement, vv=window.visualViewport;
  return {dw: se ? se.scrollWidth : 0, dh: se ? se.scrollHeight : 0, pl: vv ? vv.pageLeft : scrollX, pt: vv ? vv.pageTop : scrollY,
          vw: vv ? vv.width : innerWidth, vh: vv ? vv.height : innerHeight}; }
// R141: Thimble's dark pages, built on Dark Reader's engine (MIT, bundled with two small changes). Only light sites are darkened;
// a site with its own dark design keeps it. The verdict is remembered per site, so a known light site is dark from its first frame.
var DK = {on: false, own: false, fix: null, active: false, hold: null, told: false, wait: 0, applied: null, settle: 0, live: false};
var DK_THEME = {mode: 1, brightness: 100, contrast: 100, sepia: 0, grayscale: 0, darkSchemeBackgroundColor: '#17181c', darkSchemeTextColor: '#d9d9d9'};
var DK_T0 = Date.now(); function dkLog(s){ try { send({dkl: location.hostname + ' +' + (Date.now() - DK_T0) + 'ms ' + s}); } catch (e) {} }
function lsGet(k){ try { return localStorage.getItem(k); } catch (e) { return null; } }
function lsSet(k, v){ try { if (v == null) localStorage.removeItem(k); else localStorage.setItem(k, v); } catch (e) {} }
// R223: snips and colour fixes also go to Thimble, which keeps a copy for backups (SiteKeep); a site with none of its own gets the copy back
var KEEP = ['__thSnips', '__thSnipsOff', '__thParts'], keepQuiet = false;
function lsSetKept(k, v){ var was = lsGet(k); lsSet(k, v); if (!keepQuiet && KEEP.indexOf(k) >= 0 && was !== (v == null ? null : String(v)) && /^https?:/.test(location.protocol)) send({keep: {o: location.origin, k: k, v: v == null ? null : String(v)}}); }
function keepSet(give){ keepQuiet = true; try { KEEP.forEach(function(k){ lsSet(k, give[k] == null ? null : String(give[k])); }); } finally { keepQuiet = false; }
  try { snWrite(); } catch (x) {} try { ptApplySaved(); } catch (x) {} }
// R145: the verdict is kept per section of a site, not for the whole site: GitHub's front page is light, while its repository
// and topic pages come in GitHub's own dark design. Sections are the first part of the address (github.com/dakingeman).
function dkKey(){ var seg = (location.pathname.split('/')[1] || '').slice(0, 40); return '__thDV:' + seg; }
function dkVerdict(){ var v = lsGet(dkKey()); if (!v) return null; var p = v.split(':'); return (Date.now() - (+p[1] || 0) > 7 * 864e5) ? null : p[0]; }
function dkSetVerdict(v){ lsSet(dkKey(), v + ':' + Date.now()); }
// R267 (Emre: "if the website already offers their own dark mode, ... choose that automatically"): Wikipedia has its own dark
// look behind its Appearance menu (light for readers who aren't signed in). With dark pages on, Thimble picks Wikipedia's own
// "Automatic" (which follows the dark setting Thimble already gives every site), on this page only and nothing saved; a look
// chosen in Wikipedia's own menu always wins. Wikipedia's first script writes the page's classes, so they are watched until load.
function wpChosen(){ return /(?:^|; )\w*mwclientpreferences=[^;]*skin-theme-clientpref-/.test(document.cookie || ''); }
function wpDark(on){
  if (!/(^|\.)wikipedia\.org$/.test(location.hostname)) return;
  var de = document.documentElement; if (!de) return;
  var apply = function(){ if (!DK.wpOn || wpChosen() || !de.classList.contains('skin-theme-clientpref-day')) return;
    de.classList.replace('skin-theme-clientpref-day', 'skin-theme-clientpref-os'); de.setAttribute('data-th-wp', '1');
    if (!DK.wpSaid) { DK.wpSaid = 1; dkLog('wikipedia: its own dark look (Automatic)');
      if (dkVerdict() === 'light' && lsGet('__thWP') !== '1') { lsSet('__thWP', '1'); lsSet(dkKey(), null); } } };
  DK.wpOn = on;
  if (on) { apply(); if (!DK.wpWatch && document.readyState !== 'complete') { DK.wpWatch = new MutationObserver(apply); DK.wpWatch.observe(de, {attributes: true, attributeFilter: ['class']});
      addEventListener('load', function(){ if (DK.wpWatch) { DK.wpWatch.disconnect(); DK.wpWatch = null; } }, {once: true}); } }
  else if (de.getAttribute('data-th-wp')) { de.classList.replace('skin-theme-clientpref-os', 'skin-theme-clientpref-day'); de.removeAttribute('data-th-wp'); }
}
function dkLocked(){ return DK.own || lsGet('__labDarkLock') === '1' || !!document.querySelector('meta[name="darkreader-lock"]'); }
// R143: until the engine has really coloured the page, a graphite veil sits over it (no white flash, and no flat
// in-between look); once the page reads dark the veil fades away in 0.18 s (eased at both ends), so the page simply
// appears, already dark.
var DK_VEIL = ':root{background-color:#17181c!important}:root::after{content:""!important;display:block!important;position:fixed!important;' +
  'left:0!important;top:0!important;right:0!important;bottom:0!important;z-index:2147483647!important;background:#17181c!important;' +
  'pointer-events:none!important;transition:opacity .18s cubic-bezier(.4,0,.6,1)!important;opacity:';
// R364 (Emre: "a brief flicker after returning from the game"): Thimble's own pages (the start page, the game, the tour, reader view)
// are already dark and never get the engine, but at document start they can't say so yet, so the veil went up and faded away again:
// a graphite frame that only shows against Pure black. Thimble's own pages never get the veil.
function dkOwnPage(){ try { return location.hostname === '127.0.0.1' && /^\/[a-z0-9_.-]+\.html$/.test(location.pathname); } catch (e) { return false; } }
function dkHold(){ if (DK.hold || DK.active || dkOwnPage()) return; try { var st = document.createElement('style'); st.id = 'thimble-dark-hold'; st.className = 'darkreader';   // the class keeps the engine from treating it as one of the page's own sheets
  st.textContent = DK_VEIL + '1!important}'; (document.head || document.documentElement).appendChild(st); DK.hold = st; DK.holdAt = performance.now(); dkWatch(); } catch (e) {} try { send({dkv: 1}); } catch (e) {} }
// R282 (Emre: going back to a page reopened from yesterday showed a black screen until a reload): the veil waited for Thimble
// to say "go" (with the site's fixes) and had no time limit of its own, so when that word never came the page stayed covered.
// Now the veil always gives way: after 2.5 s it turns the engine on without fixes, or simply lifts. Also on a page brought back
// from the back/forward memory, a veil left over from before is dealt with at once.
function dkWatch(){ if (DK.watch) clearTimeout(DK.watch); DK.watch = setTimeout(function(){ DK.watch = 0; if (!DK.hold || DK.settle) return;
  dkLog('veil watchdog: no go after 2.5 s (active=' + DK.active + ' told=' + DK.told + ')');
  if (DK.on && !DK.active && !dkLocked() && typeof DarkReader !== 'undefined') dkOn(); else dkUnhold(); }, 2500); }
addEventListener('pageshow', function(e){ if (e.persisted && DK.hold) { dkLog('veil left from before (back/forward memory)'); dkWatch(); } });
function dkUnhold(){ var h = DK.hold; DK.hold = null; if (!h) return;
  try { h.textContent = DK_VEIL + '0!important}'; } catch (e) {}
  // R272: told once the veil has fully faded, so Thimble keeps a woken tab's picture up until then
  setTimeout(function(){ try { h.remove(); } catch (e) {} try { send({dkv: 0}); } catch (e) {} }, 240); }
function dkOn(){ dkBy('thimble'); try { if (typeof DarkReader === 'undefined') return dkUnhold();
    var f = JSON.stringify(DK.fix || null); if (DK.active && DK.applied === f) return dkSettle();
    if (RD.on) rdStop();   // a new palette: the readability check starts over
    // the add-on's own fetch (not the page's): it may read style sheets from other sites (CDNs), so those get darkened too
    DarkReader.setFetchMethod(function(u, o){ return fetch(u, o); });
    DarkReader.enable(DK_THEME, DK.fix || undefined); DK.active = true; DK.applied = f; dkLog('engine on' + (DK.fix ? ' with fixes' : '')); } catch (e) { dkLog('engine error ' + e); return dkUnhold(); } dkTellFrames(); dkSettle(); }
// R184: the pages embedded in this one follow it: dark when it is, their own colours when it isn't
function dkTellFrames(){ try { for (var i = 0; i < frames.length; i++) frames[i].postMessage({thDark: DK.active ? 1 : 0}, '*'); } catch (e) {} }
// the engine works through the page's style sheets, some of them fetched later; the hold stays until the page really reads dark
function dkSettle(){ if (!DK.hold) { if (DK.active) setTimeout(function(){ if (DK.active) rdStart(false); }, 400); return; } if (DK.settle) return; var t0 = performance.now(), n = 0, okSince = 0;
  var tick = function(){ if (!DK.hold || !DK.active) { DK.settle = 0; return; } n++;
    var now = performance.now(), ms = now - t0;
    // not before the page's own style sheets are in (a sheet that lands later would flash light), and the page has to read
    // dark for a steady 200 ms: the engine fills big sheets in over a few frames
    // (a style sheet that never finishes, such as one held back by the page, is waited for 0.5 s at most)
    if (n % 2 === 0) { if (document.readyState !== 'loading' && !DK.dcl) DK.dcl = now;
      var ready = document.readyState === 'complete' || (document.readyState !== 'loading' && (dkStylesReady() || now - DK.dcl > 500));
      if (ready && dkLooksDark()) { if (!okSince) okSince = now; } else okSince = 0; }
    // the veil never stays longer than 1.4 s in all: after that the engine's own stand-in colours cover what is still loading
    var late = now - (DK.holdAt || t0) > 1400 && ms > 120;
    if ((okSince && now - okSince >= 200) || late) { DK.settle = 0; dkLog('settled in ' + Math.round(ms) + 'ms' + (late && !(okSince && now - okSince >= 200) ? ' (veil time up)' : ''));
      rdStart(true); dkUnhold(); }
    else DK.settle = requestAnimationFrame(tick); };
  DK.settle = requestAnimationFrame(tick); }
function dkBy(w){ if (DK.by === w) return; DK.by = w; try { send({dks: w}); } catch (e) {} }   // R267: 'own' (the site's own dark look), 'thimble', 'off'
function dkOff(){ if (DK.active || DK.hold) dkLog('engine off'); rdStop(); try { if (DK.active) DarkReader.disable(); } catch (e) {} DK.active = false; DK.applied = null; if (DK.settle) { cancelAnimationFrame(DK.settle); DK.settle = 0; } dkUnhold(); dkTellFrames(); }
// test only (R143): what is at a point on the screen, and why it looks the way it does
F.INPUTS = function(){ try { var out = [];
  document.querySelectorAll('input[placeholder],textarea[placeholder]').forEach(function(e){ var r = e.getBoundingClientRect(); if (!r.width || r.bottom < 0 || r.top > innerHeight) return;
    var ph = getComputedStyle(e, '::placeholder'), cs = getComputedStyle(e), lab = e.id ? document.querySelector('label[for="' + e.id + '"]') : null, ls = lab ? getComputedStyle(lab) : null, lr = lab ? lab.getBoundingClientRect() : null;
    out.push('input ph="' + e.placeholder + '" ph.color=' + ph.color + ' ph.op=' + ph.opacity + ' ph.fill=' + ph.webkitTextFillColor + ' bg=' + cs.backgroundColor + ' fill=' + cs.webkitTextFillColor +
      (lab ? ' | label "' + lab.textContent.trim().slice(0, 24) + '" color=' + ls.color + ' op=' + ls.opacity + ' pos=' + ls.position + ' z=' + ls.zIndex + ' bg=' + ls.backgroundColor + ' top=' + Math.round(lr.top - r.top) + ' thr=' + lab.getAttribute('data-thr') + ' cls=' + lab.className : ' | no label'));
    // which style sheet rules mention ::placeholder for this input
    var hits = []; for (var i = 0; i < document.styleSheets.length && hits.length < 6; i++) { var rs; try { rs = document.styleSheets[i].cssRules; } catch (x) { continue; }
      for (var j = 0; j < rs.length && hits.length < 6; j++) { var t = rs[j].cssText || ''; if (/placeholder/.test(t) && /TextInput|placeholder-shown/.test(t)) hits.push((document.styleSheets[i].ownerNode && document.styleSheets[i].ownerNode.className || 'page') + ': ' + t.slice(0, 160)); } }
    out.push('rules: ' + hits.join(' ## ')); });
  return out.join(' |||| ') || 'no inputs'; } catch (x) { return 'inputs error ' + x; } };
F.STACK = function(fx, fy){ try { var x = fx * innerWidth, y = fy * innerHeight, all = document.elementsFromPoint(x, y).slice(0, 6);
  return 'verdict ' + dkVerdict() + ' active ' + DK.active + ' scheme ' + matchMedia('(prefers-color-scheme: dark)').matches + ' || ' + all.map(function(e){ var cs = getComputedStyle(e);
    return e.tagName.toLowerCase() + (typeof e.className === 'string' ? '.' + e.className.split(/\s+/)[0].slice(-40) : '') + ' "' + (e.textContent || '').trim().slice(0, 20) + '" bg=' + cs.backgroundColor + ' fg=' + cs.color +
      ' op=' + cs.opacity + ' pos=' + cs.position + ' z=' + cs.zIndex + ' clip=' + cs.clip + ' cp=' + cs.clipPath + ' w=' + Math.round(e.getBoundingClientRect().width) + (e.getAttribute('data-thr') ? ' THR' : '') + (e.getAttribute('data-ths') ? ' THS' : ''); }).join(' || '); } catch (x) { return 'stack error ' + x; } };
// R264, test only: how many things on screen are still hard to read in dark pages (pictures, drawn icons, words), with names
F.VIS_AUDIT = function(){ try {
  if (!RD.on) return Promise.resolve('dark pages not active');
  var H = innerHeight, W = innerWidth, vis = function(e){ var r = e.getBoundingClientRect(); return r.width > 2 && r.height > 2 && r.bottom > 0 && r.top < H && r.right > 0 && r.left < W; };
  var name = function(e){ return e.tagName.toLowerCase() + (typeof e.className === 'string' && e.className ? '.' + e.className.split(/\s+/)[0].slice(0, 24) : '') + (e.getAttribute('data-thi') ? '[thi' + e.getAttribute('data-thi') + ']' : ''); };
  var out = {pics: 0, poorPics: [], svgs: 0, poorSvgs: [], words: 0, poorWords: []}, jobs = [];
  var judgeUrl = function(e, url, g, place){ jobs.push(rxLoad(url).then(function(im){ var iw = im.naturalWidth, ih = im.naturalHeight, pl = place ? place(iw, ih) : {sx: 0, sy: 0, sw: iw, sh: ih}; if (!pl) return;
      var st = rxStats(im, pl.sx, pl.sy, pl.sw, pl.sh, g); if (rxWants(st)) out.poorPics.push(name(e) + ' ' + Math.round(100 * st.poor / st.ink) + '%'); }, function(){})); };
  document.querySelectorAll('img').forEach(function(e){ if (!vis(e)) return; var g = rdGround(e.parentElement || e); if (!g || ThimbleTone.Y(g) > 0.18) return; out.pics++;
    var t = e.getAttribute('data-thi'); if (t === '1' || t === '2' || t === '3') return; var cs = getComputedStyle(e), cu = (cs.content || '').match(/url\(["']?([^"')]+)/);
    judgeUrl(e, cu ? cu[1] : (e.currentSrc || e.src), g); });
  document.querySelectorAll('body *').forEach(function(e){ if (e.tagName === 'IMG' || !vis(e)) return; var cs = getComputedStyle(e), m = (cs.backgroundImage || '').match(/url\(["']?([^"')]+)/); if (!m) return;
    var r = e.getBoundingClientRect(); if (r.width > 640 && r.height > 240) return; var own = rdRGBA(cs.backgroundColor); if (own && own[3] > 0.5) return;
    var g = rdGround(rdUp(e) || e); if (!g || ThimbleTone.Y(g) > 0.18) return; out.pics++; if (cs.filter && cs.filter !== 'none') return;
    judgeUrl(e, m[1], g, function(iw, ih){ return rxPlace(e, cs, iw, ih); }); });
  document.querySelectorAll('svg').forEach(function(e){ if (!vis(e) || e.getBoundingClientRect().width > 320) return; var g = rdGround(e.parentElement || e); if (!g || ThimbleTone.Y(g) > 0.18) return; out.svgs++;
    var t = e.getAttribute('data-thi'); if (t === '1') return; var parts = [e].concat([].slice.call(e.querySelectorAll('path,circle,rect,polygon,text'), 0, 80)), bad = 0, all = 0;
    parts.forEach(function(p){ var c = rdRGBA(getComputedStyle(p).fill); if (!c || c[3] < 0.2) return; all++; if (rxPoor(c, g)) bad++; });
    if (all && bad / all > 0.5) out.poorSvgs.push(name(e)); });
  var w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null), t;
  while ((t = w.nextNode())) { var p = t.parentElement; if (!p || !/\S/.test(t.data) || !vis(p)) continue; var cs = getComputedStyle(p); if (cs.visibility === 'hidden' || +cs.opacity < 0.3) continue;
    var g = rdGround(p); if (!g) continue; var c = rdRGBA(cs.color); if (!c || c[3] < 0.3) continue; out.words++;
    var need = parseFloat(cs.fontSize) >= 24 || +cs.fontWeight >= 600 ? 30 : 45; if (Math.abs(ThimbleTone.apca(c, g)) < need && out.poorWords.length < 12) out.poorWords.push(name(p) + ' "' + t.data.trim().slice(0, 16) + '"'); }
  return Promise.all(jobs).then(function(){ return 'audit pictures ' + out.pics + ' poor ' + out.poorPics.length + (out.poorPics.length ? ' [' + out.poorPics.slice(0, 8).join(', ') + ']' : '') +
    ' | icons ' + out.svgs + ' poor ' + out.poorSvgs.length + (out.poorSvgs.length ? ' [' + out.poorSvgs.slice(0, 8).join(', ') + ']' : '') +
    ' | words ' + out.words + ' poor ' + out.poorWords.length + (out.poorWords.length ? ' [' + out.poorWords.join(', ') + ']' : ''); });
} catch (x) { return 'audit error ' + x; } };
// R264, test only: everything that could be changing how one thing looks (filters, swapped pictures, fills, Dark Reader's marks)
F.LOOKS = function(fx, fy){ try { var all = document.elementsFromPoint(fx * innerWidth, fy * innerHeight).slice(0, 3);
  return all.map(function(e){ var cs = getComputedStyle(e), at = [].slice.call(e.attributes).map(function(a){ return a.name + '=' + String(a.value).slice(0, 40); }).join(' ');
    return e.tagName + ' {' + at + '} filter=' + cs.filter + ' content=' + String(cs.content).slice(0, 30) + ' fill=' + cs.fill + ' bgimg=' + String(cs.backgroundImage).slice(0, 30) + ' mix=' + cs.mixBlendMode + ' op=' + cs.opacity + ((e.openOrClosedShadowRoot || e.shadowRoot) ? ' SHADOW ' + [].slice.call((e.openOrClosedShadowRoot || e.shadowRoot).querySelectorAll('svg,svg *,img,span,i'), 0, 8).map(function(k){ var c = getComputedStyle(k); return k.tagName + '[' + (k.getAttribute('fill') || '') + '|' + (k.getAttribute('stroke') || '') + '|' + String(k.getAttribute('class') || '').slice(0, 20) + '] f=' + c.fill + ' s=' + c.stroke + ' col=' + c.color + ' filt=' + c.filter + ' thi=' + k.getAttribute('data-thi') + ' bgimg=' + String(c.backgroundImage).slice(0, 40) + ' mask=' + String(c.maskImage).slice(0, 30); }).join(' ; ') : '') + (e.tagName === 'svg' ? ' PARTS ' + [].slice.call(e.querySelectorAll('*'), 0, 12).map(function(k){ var c = getComputedStyle(k); return k.tagName + '[' + (k.getAttribute('fill') || '') + '|' + (k.getAttribute('style') || '').slice(0, 50) + '] f=' + c.fill + ' s=' + c.stroke + ' fo=' + c.fillOpacity + ' vis=' + c.visibility + ' op=' + c.opacity; }).join(' ; ') : ''); }).join(' || '); } catch (x) { return 'looks error ' + x; } };
// R265, test only: why a drawn icon inside a web component at this point was or wasn't fixed
F.ICONWHY = function(fx, fy){ try { var e = document.elementFromPoint(fx * innerWidth, fy * innerHeight), out = [];
  for (var n = 0; e && n < 4; n++, e = e.parentElement) { var sr = e.openOrClosedShadowRoot || e.shadowRoot; var svgs = sr ? sr.querySelectorAll('svg') : e.querySelectorAll('svg');
    [].slice.call(svgs, 0, 4).forEach(function(v){ var r = v.getBoundingClientRect(), bg = rdGround(v.parentElement || v), cnt = v.querySelectorAll('*').length;
      out.push(e.tagName + '>svg ' + Math.round(r.width) + 'x' + Math.round(r.height) + ' seen=' + RD.seen.has(v) + ' roots=' + (sr ? RD.roots.has(sr) : '-') + ' thi=' + v.getAttribute('data-thi') + ' filt=' + getComputedStyle(v).filter + ' bg=' + bg + ' kids=' + cnt + ' use=' + v.querySelectorAll('use').length + ' on=' + RD.on); }); if (out.length) break; }
  return out.join(' || ') || 'none'; } catch (x) { return 'iconwhy error ' + x; } };
// R265, test only: how the first piece of text containing a word is drawn (colour, see-through, clipping, size, up the chain)
F.TEXTLOOK = function(word){ try { var w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null), t, hit = null;
  while ((t = w.nextNode())) { if (t.data.indexOf(word) >= 0) { hit = t.parentElement; break; } } if (!hit) return 'not found';
  var out = [], e = hit, n = 0; while (e && e.nodeType === 1 && n++ < 6) { var c = getComputedStyle(e), r = e.getBoundingClientRect();
    out.push(e.tagName + '.' + String(e.className).slice(0, 30) + ' color=' + c.color + ' bg=' + c.backgroundColor + ' op=' + c.opacity + ' vis=' + c.visibility + ' clip=' + c.clip + ' clipPath=' + c.clipPath + ' pos=' + c.position + ' fs=' + c.fontSize + ' ov=' + c.overflow + ' fill=' + c.webkitTextFillColor + ' bgclip=' + c.backgroundClip + ' r=' + Math.round(r.left) + ',' + Math.round(r.top) + ',' + Math.round(r.width) + 'x' + Math.round(r.height) + ' thf=' + e.getAttribute('data-thf'));
    e = e.parentElement; } return out.join(' || '); } catch (x) { return 'textlook error ' + x; } };
// R265, test only: what's on screen, for the pixel check. Every visible piece of text (its line boxes), picture, drawn icon and
// background picture, with where it is. Covered things (under a pop-up) are left out: only what you can see counts.
F.VIS_RECTS = function(){ try {
  var H = innerHeight, W = innerWidth, out = [], seen = new Set();
  // is e what you see at (x, y)? Layers you can see through (an empty link stretched over a card, a clear box) are looked past;
  // parts inside a web component count as inside their host
  var up = function(n){ return n.parentNode || n.host || null; };
  var within = function(a, b){ for (var n = a; n; n = up(n)) if (n === b) return true; return false; };
  var clear = function(l){ if (l.tagName === 'IFRAME' || l.tagName === 'IMG' || l.tagName === 'VIDEO' || l.tagName === 'CANVAS' || l.tagName === 'svg') return false;
    var c = getComputedStyle(l), bg = rdRGBA(c.backgroundColor); if ((bg && bg[3] > 0.05) || (c.backgroundImage && c.backgroundImage !== 'none') || c.boxShadow !== 'none' || (c.backdropFilter && c.backdropFilter !== 'none')) return false;
    for (var ps = 0; ps < 2; ps++) { var pc = getComputedStyle(l, ps ? '::after' : '::before'), pb = rdRGBA(pc.backgroundColor); if (pc.content && pc.content !== 'none' && pb && pb[3] > 0.05) return false; }
    for (var k = l.firstChild; k; k = k.nextSibling) if (k.nodeType === 3 && /\S/.test(k.data)) return false; return true; };
  var top = function(e, x, y){ var ls = document.elementsFromPoint(x, y);
    for (var i = 0; i < ls.length && i < 12; i++) { var t = ls[i]; if (t === e || within(t, e) || within(e, t)) return true;
      var sr = t.openOrClosedShadowRoot || t.shadowRoot;
      if (sr && sr.elementsFromPoint) { var d = sr.elementsFromPoint(x, y);
        for (var j = 0; j < d.length && j < 8; j++) { if (d[j] === e || within(d[j], e) || within(e, d[j])) return true; if (!clear(d[j])) break; } }
      if (!clear(t)) return false; } return false; };
  var why = {small: 0, off: 0, under: 0, hidden: 0};
  var add = function(k, r, e, extra){ if (out.length >= 500) return; if (r.width < 4 || r.height < 4) { if (k === 't' && why.small < 2) why['s' + why.small] = Math.round(r.width) + 'x' + Math.round(r.height) + '>' + (extra.s || ''); why.small++; return; } if (r.top < 1 || r.bottom > H - 1 || r.left < 1 || r.right > W - 1) { if (r.bottom > 0 && r.top < H) why.off++; return; }     // only what's fully on screen (the rest is measured once scrolled in)
    var cx = Math.min(W - 1, Math.max(0, r.left + r.width / 2)), cy = Math.min(H - 1, Math.max(0, r.top + r.height / 2)); if (!top(e, cx, cy)) { if (k === 't' && why.under < 3) { var ls0 = document.elementsFromPoint(cx, cy)[0]; why['u' + why.under] = (ls0 ? ls0.tagName + '.' + String(ls0.className).slice(0, 20) : '-') + '>' + (extra.s || ''); } why.under++; return; }
    var o = {k: k, x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height)}; for (var q in extra) o[q] = extra[q]; out.push(o); };
  // text hidden on purpose (for screen readers only: clipped to a dot) is not on screen for anyone, so it is left out
  var clipped = function(e){ for (var n = 0; e && e.nodeType === 1 && n < 5; n++, e = e.parentElement) { var c = getComputedStyle(e), b;
      if (/rect\(0/.test(c.clip) || /^inset\(50%/.test(c.clipPath)) return 'clip ' + e.tagName;
      if (c.overflow !== 'visible' && (b = e.getBoundingClientRect()) && (b.width <= 2 || b.height <= 2)) return 'tiny ' + e.tagName + ' ' + Math.round(b.width) + 'x' + Math.round(b.height); } return ''; };
  // every root: the page and each web component's own inside (closed ones too: an add-on may look in)
  var roots = [document.body];
  for (var ri = 0; ri < roots.length && roots.length < 200; ri++) { try { roots[ri].querySelectorAll('*').forEach(function(e){ var sr = e.openOrClosedShadowRoot || e.shadowRoot; if (sr && roots.indexOf(sr) < 0) roots.push(sr); }); } catch (x) {} }
  for (var R = 0; R < roots.length; R++) { var w = document.createTreeWalker(roots[R], NodeFilter.SHOW_TEXT, null), t;
  while ((t = w.nextNode()) && out.length < 500) { var p = t.parentElement; if (!p || !/\S/.test(t.data)) continue; var tag = p.tagName; if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT') continue;
    var cs = getComputedStyle(p), cl = cs.visibility === 'hidden' ? 'vis' : +cs.opacity < 0.05 ? 'op' : clipped(p); if (cl) { if (why.hidden < 4) why['h' + why.hidden] = cl + '>' + t.data.trim().slice(0, 14); why.hidden++; continue; }
    var rg = document.createRange(); rg.selectNodeContents(t); var rs = rg.getClientRects();
    if (!rs.length && why.small < 200) why.norect = (why.norect || 0) + 1;
    for (var i = 0; i < rs.length && i < 6; i++) add('t', rs[i], p, {fs: Math.round(parseFloat(cs.fontSize)), b: +cs.fontWeight >= 600 ? 1 : 0, s: t.data.trim().slice(0, 24)}); } }
  roots.forEach(function(rt){ try { rt.querySelectorAll('img,svg,video,canvas').forEach(function(e){ if (seen.has(e)) return; seen.add(e); add(e.tagName === 'IMG' ? 'i' : e.tagName.toLowerCase() === 'svg' ? 's' : 'v', e.getBoundingClientRect(), e, {}); }); } catch (x) {} });
  document.querySelectorAll('body *').forEach(function(e){ if (out.length >= 500 || e.tagName === 'IMG') return; var bi = getComputedStyle(e).backgroundImage; if (!bi || bi.indexOf('url(') < 0) return;
    var r = e.getBoundingClientRect(); if (r.width > 640 && r.height > 240) return; add('b', r, e, {}); });
  why.roots = roots.length; return {W: W, H: H, dpr: devicePixelRatio * (window.visualViewport ? visualViewport.scale : 1), items: out, why: JSON.stringify(why)}; } catch (x) { return {err: String(x)}; } };
F.PROBE = function(fx, fy){ try {
  var el = document.elementFromPoint(fx * innerWidth, fy * innerHeight), deep = 0;
  while (el && (el.openOrClosedShadowRoot || el.shadowRoot)) { var inner = (el.openOrClosedShadowRoot || el.shadowRoot).elementFromPoint(fx * innerWidth, fy * innerHeight); if (!inner || inner === el) break; el = inner; deep++; }
  var out = ['shadow ' + deep], e = el, n = 0;
  for (; e && e.nodeType === 1 && n < 9; e = e.parentElement || (e.getRootNode && e.getRootNode().host) || null, n++) { var cs = getComputedStyle(e), b = getComputedStyle(e, '::before');
    out.push(e.tagName.toLowerCase() + (e.id ? '#' + e.id : '') + (typeof e.className === 'string' && e.className ? '.' + e.className.split(/\s+/).slice(0, 2).join('.') : '') +
      ' bg=' + cs.backgroundColor + (cs.backgroundImage !== 'none' ? ' img=' + cs.backgroundImage.slice(0, 40) : '') + ' fg=' + cs.color +
      (b.content && b.content !== 'none' ? ' before.bg=' + b.backgroundColor : '') + (e.getAttribute('data-ths') ? ' ths' : '') + (e.getAttribute('data-thr') ? ' thr' : '')); }
  var sh = document.styleSheets, bad = 0; for (var i = 0; i < sh.length; i++) { try { sh[i].cssRules.length; } catch (x) { bad++; } }
  out.push('sheets ' + sh.length + ' unreadable ' + bad + ' dr-styles ' + document.querySelectorAll('.darkreader').length);
  return out.join(' | '); } catch (x) { return 'probe error ' + x; } };
// R143: the readability check. Colours are set for the page as a whole, but text sits on many grounds (a box, a banner, a
// button). Every piece of text is checked against the colour really behind it, with APCA (how readable light text on a dark
// ground actually is). Where it falls short, only that text is lifted to a lighter shade of its own colour. Text over
// pictures or gradients is left alone (what's behind it can't be known), and text is never made darker.
var RD = {on: false, sheet: null, ids: {}, n: 0, seen: null, ground: null, queue: [], idle: 0, obs: null, checked: 0, fixed: 0, ms: 0, again: 0};
// R265 (wien.gv.at stayed white): colours a site writes as oklch(), lab() or color() are read as their numbers, which are not red,
// green and blue: oklch(1 0 0), pure white, read as black. Any colour that isn't plain rgb is first turned into rgb by the
// browser itself (a 1-pixel canvas paints it), and remembered.
var RGBC = new Map(), rgbCtx = null;
function rdToRgb(c){
  // only real colour functions are converted: 'none', 'currentcolor' or url(#…) are not colours and must stay unreadable
  if (!c || !/^(oklch|oklab|lab|lch|color|hwb|hsla?)\(/i.test(c)) return c; var hit = RGBC.get(c); if (hit !== undefined) return hit;
  var out = null; try { if (!rgbCtx) { var cv = document.createElement('canvas'); cv.width = cv.height = 1; rgbCtx = cv.getContext('2d', {willReadFrequently: true}); }
    var a = 1, am = c.match(/\/\s*([\d.]+)(%?)\s*\)$/); if (am) a = am[2] ? +am[1] / 100 : +am[1];
    rgbCtx.clearRect(0, 0, 1, 1); rgbCtx.fillStyle = '#000'; rgbCtx.fillStyle = c; rgbCtx.globalAlpha = 1; rgbCtx.fillRect(0, 0, 1, 1);
    var d = rgbCtx.getImageData(0, 0, 1, 1).data; out = d[3] === 0 ? 'rgba(0, 0, 0, 0)' : 'rgba(' + d[0] + ', ' + d[1] + ', ' + d[2] + ', ' + (a * d[3] / 255) + ')'; } catch (e) { out = c; }
  if (RGBC.size > 500) RGBC.clear(); RGBC.set(c, out); return out; }
function rdRGBA(c){ c = rdToRgb(c); var m = c && c.match(/[\d.]+/g); return m && m.length >= 3 ? [+m[0], +m[1], +m[2], m.length > 3 ? +m[3] : 1] : null; }
// one step out, also from inside a web component (shadow DOM) to the element that holds it
function rdUp(e){ return e.parentElement || (e.parentNode && e.parentNode.host) || null; }
// R265 speed: every box walked on the way up is remembered (with the box that gives the solid ground), not only the first one,
// so the next word in the same box costs one lookup instead of a walk to the top of the page
function rdGround(el){
  var chain = [], e = el, base = null, src = null, hit = false; RD.src = null;
  for (; e && e.nodeType === 1; e = rdUp(e)) {
    var known = RD.ground.get(e); if (known !== undefined) { if (known === null) { for (var a = 0; a < chain.length; a++) RD.ground.set(chain[a][0], null); return null; } base = known.b; src = known.s; hit = true; break; }
    var cs = getComputedStyle(e); if (cs.backgroundImage && cs.backgroundImage !== 'none') { RD.ground.set(e, null); for (var z = 0; z < chain.length; z++) RD.ground.set(chain[z][0], null); return null; }
    var c = rdRGBA(cs.backgroundColor);
    if (c && c[3] >= 0.98) { base = [c[0], c[1], c[2]]; src = e; RD.ground.set(e, {b: base, s: e}); break; }
    chain.push([e, c && c[3] > 0.02 ? c : null]); }
  if (!base) base = [23, 24, 28];
  for (var i = chain.length - 1; i >= 0; i--) { var L = chain[i][1]; if (L) base = [L[0] * L[3] + base[0] * (1 - L[3]), L[1] * L[3] + base[1] * (1 - L[3]), L[2] * L[3] + base[2] * (1 - L[3])]; RD.ground.set(chain[i][0], {b: base, s: src}); }
  RD.src = src; return base; }
// a box changed colour: only what's inside it needs its ground worked out again (a big box: start over)
function rdForget(box){ try { RD.ground.delete(box); var all = box.querySelectorAll('*'); if (all.length > 3000) { RD.ground = new WeakMap(); return; }
  for (var i = 0; i < all.length; i++) RD.ground.delete(all[i]); } catch (e) { RD.ground = new WeakMap(); } }
function rdCheck(el){
  if (RD.seen.has(el)) return; RD.seen.add(el); RD.checked++;
  var cs = getComputedStyle(el); if (cs.visibility === 'hidden' || cs.display === 'none') return;
  var fill = cs.webkitTextFillColor, fg = rdRGBA(fill && fill !== cs.color ? fill : cs.color); if (!fg || fg[3] < 0.15) return;
  var bg = rdGround(el); if (!bg) return;                                                  // over a picture: leave it
  if (RD.src && rdAccent(RD.src)) { bg = rdGround(el); if (!bg) return; }
  // a light box the engine couldn't reach (a style it never saw): it gets a dark surface of its own colour, then the text is checked on it
  // R265 (IMDb's gold rank tags): a mid-tone ground (a brand colour kept, a tag) isn't darkened; its words just get the ink that reads
  if (ThimbleTone.Y(bg) > 0.18 && !(RD.src && RD.src.hasAttribute('data-tha'))) { var box = RD.src, tagx = box && box.tagName;
    if (box && box !== document.body && box !== document.documentElement && !box.hasAttribute('data-ths') && ThimbleTone.Y(bg) >= 0.4 && tagx !== 'IMG' && tagx !== 'VIDEO' && tagx !== 'CANVAS' && tagx !== 'IFRAME' && tagx !== 'svg') {
    var p = ThimbleTone.lch(bg[0], bg[1], bg[2]), dk = ThimbleTone.surface(ThimbleTone.rgbOf(0.2 + (1 - p[0]) * 0.5, p[1], p[2])), dkk = dk.join(',');
    var sid = RD.ids['s' + dkk]; if (sid === undefined) { sid = RD.ids['s' + dkk] = ++RD.n;
      try { RD.sheet.sheet.insertRule(':root [data-ths="' + sid + '"][data-ths]{background-color:rgb(' + dkk + ')!important}', RD.sheet.sheet.cssRules.length); } catch (e) {} }
    box.setAttribute('data-ths', sid); rdInline(box, {'background-color': 'rgb(' + dkk + ')'}); RD.boxes = (RD.boxes || 0) + 1; rdForget(box);
    // everything already looked at inside the box was judged on the old light ground: look again
    var inside = []; rdCollect(box, inside); for (var q = 0; q < inside.length; q++) { if (inside[q] !== el) { RD.seen.delete(inside[q]); (RD.front = RD.front || []).push(inside[q]); } }
    bg = rdGround(el); if (!bg) return; } }
  if (fg[3] < 1) fg = [fg[0] * fg[3] + bg[0] * (1 - fg[3]), fg[1] * fg[3] + bg[1] * (1 - fg[3]), fg[2] * fg[3] + bg[2] * (1 - fg[3])];
  var px = parseFloat(cs.fontSize) || 16, bold = (parseInt(cs.fontWeight, 10) || 400) >= 600;
  var need = (px >= 24 || (px >= 18.5 && bold)) ? 55 : px < 13 ? 75 : 68;                  // APCA: big words need less, small words more
  if (Math.abs(ThimbleTone.apca(fg, bg)) >= need) return;
  var c = ThimbleTone.readable(fg, bg, need + 8), k = c.join(',');
  // R265 speed: the colour goes on the element itself (the site's own value saved for putting back). A new style-sheet rule for
  // every new colour made the browser re-check the whole page each time
  var vr = DK.hold ? null : el.getBoundingClientRect();   // read before writing: where it is decides whether it eases in
  el.setAttribute('data-thr', '1'); rdSet(el, 'color', 'rgb(' + k + ')'); rdSet(el, '-webkit-text-fill-color', 'rgb(' + k + ')'); RD.fixed++; rdFresh(el, vr); }
// a change made after the page is already showing (a part that arrived late) eases in over 0.2 s instead of popping
// R265 speed: only what's on screen eases in. Hundreds of fades running below the screen made every colour read slow (Wikipedia)
function rdFresh(el, r){ if (DK.hold || !r || r.bottom < 0 || r.top > innerHeight || !r.width) return; el.setAttribute('data-thf', ''); setTimeout(function(){ try { el.removeAttribute('data-thf'); } catch (e) {} }, 450); }
// R145: small parts keep the site's look. A button, tag, badge or label (a box with its own colour, at most a few lines
// tall) gets the site's own colour back instead of the dark version; light yellow stays light with dark words; a grey tag
// that melted into the page gets a step of its own. Big areas stay dark. The words inside are then checked on the new colour.
function rdAccent(box){ var t0 = performance.now(); try { return rdAccent0(box); } finally { RD.ams = (RD.ams || 0) + performance.now() - t0; } }
function rdAccent0(box){
  if (RD.acc.has(box)) return false; RD.acc.add(box); var P = RD.prof = RD.prof || {}, a0 = performance.now(); P.acalls = (P.acalls || 0) + 1;
  if (box === document.body || box === document.documentElement || box.hasAttribute('data-ths') || box.hasAttribute('data-tha')) return false;
  var tag = box.tagName; if (tag === 'IMG' || tag === 'VIDEO' || tag === 'CANVAS' || tag === 'IFRAME' || tag === 'svg' || tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return false;
  var r = box.getBoundingClientRect(), W = innerWidth, H = innerHeight; P.arect = (P.arect || 0) + performance.now() - a0;
  if (!r.width || !r.height || r.height > 120 || r.width * r.height > 0.1 * W * H || (r.height > 64 && r.width > 0.6 * W)) return false;
  var cs = getComputedStyle(box), cur = rdRGBA(cs.backgroundColor); if (!cur || cur[3] < 0.98) return false;
  var around = rdGround(rdUp(box) || document.body); if (!around) return false;
  var src = ThimbleTone.original(cur), col = src ? ThimbleTone.accent(src, around) : null;
  if (RD.dbg < 6 && (r.height < 60)) { RD.dbg++; dkLog('part ' + box.tagName + '.' + String(box.className).slice(0, 30) + ' cur=' + cur.slice(0, 3) + ' src=' + src + ' -> ' + col); }
  // R152: only something shaped like a tag (rounded, padded or edged) is lifted off a ground it melted into. Plain text,
  // headings and captions that happen to carry the page's own colour behind them are not tags: lifting those drew grey
  // boxes behind Wikipedia's headings and bold words (Emre, 14 Nov)
  var shaped = parseFloat(cs.borderTopLeftRadius) > 0 || parseFloat(cs.paddingLeft) >= 4 || parseFloat(cs.borderTopWidth) > 0;
  if (!col && r.width <= 0.6 * W && shaped && (cs.display !== 'inline' || parseFloat(cs.borderTopLeftRadius) > 0)) col = ThimbleTone.lift(cur, around);                // a melted-in tag, never a whole bar
  P.apre = (P.apre || 0) + performance.now() - a0;
  if (!col) return false; var a1 = performance.now(); P.aok = (P.aok || 0) + 1;
  var k = col.join(',');
  box.setAttribute('data-tha', '1'); rdSet(box, 'background-color', 'rgb(' + k + ')'); RD.acnt = (RD.acnt || 0) + 1; rdFresh(box, r);
  // words and icons inside that were already judged on the old colour: look again (an icon turned light for the dark
  // ground goes back to how the site drew it)
  var inside = []; rdCollect(box, inside); for (var q = 0; q < inside.length; q++) { var n = inside[q];
    if (n.hasAttribute && n.hasAttribute('data-thi')) { n.removeAttribute('data-thi'); try { if (n.getRootNode() !== document) n.style.removeProperty('filter'); } catch (e) {} }
    RD.seen.delete(n); }
  // R265 (IMDb's "Use app" stayed light on its yellow): the words inside are judged again at once, on the new colour, not later
  var a2 = performance.now(); P.awrite = (P.awrite || 0) + a2 - a1;
  rdForget(box);
  // R265 speed: they go to the front of the list (checked right after, in the same quiet moment) instead of one by one in here:
  // reading a colour straight after writing one makes the browser redo its styling each time (5 s on Wikipedia)
  RD.front = RD.front || []; for (var w = Math.min(inside.length, 40) - 1; w >= 0; w--) RD.front.push(inside[w]);
  P.ainside = (P.ainside || 0) + performance.now() - a2;
  return true; }
// Thimble's style sheet can't reach inside a web component, so there the colour is set on the element itself
function rdInline(el, props){ if (el.getRootNode() === document) return; RD.inl = RD.inl || [];
  for (var k in props) { el.style.setProperty(k, props[k], 'important'); RD.inl.push([el, k]); } }
// R264: like rdInline, but for any element, keeping what the site had set itself so dark pages off puts it back exactly
function rdSet(el, k, v){ RD.inl = RD.inl || []; RD.inl.push([el, k, el.style.getPropertyValue(k), el.style.getPropertyPriority(k)]); el.style.setProperty(k, v, 'important'); }
// R264 (Emre: "allow for any website to get perfectly adapted… especially if its a transparent background image… never
// produces a poor visibility website"). Pictures are judged by how readable their ink is on the ground actually behind
// them (APCA), not by how dark it is: a mid-grey logo on a dark header is as lost as a black one. Only the ink that
// can't be read is redrawn, a lighter shade of its own hue; colours that already read, photos and badges stay as they are.
var RX = {poor: 40, want: 62, seen: null, cache: new Map(), n: 0};
// pictures and drawn shapes follow the rule for graphics and big lettering (WCAG 1.4.11: at least 3 to 1 against what's next to
// them): a strong red or blue reads on dark as it is and keeps its exact colour; grey, navy and near-black ink don't
function rxPoor(c, g){ var a = ThimbleTone.Y(c), b = ThimbleTone.Y(g); return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05) < 3; }
// read a picture's pixels (any origin: the add-on fetches its own copy) and hand back a drawable
function rxLoad(url){ return fetch(url).then(function(r){ return r.blob(); }).then(function(b){ return new Promise(function(ok, no){
  var u = URL.createObjectURL(b), im = new Image(); im.onload = function(){ ok(im); setTimeout(function(){ URL.revokeObjectURL(u); }, 5000); }; im.onerror = no; im.src = u; }); }); }
// what a picture shows, sampled small: how much of its ink is hard to read on ground g, and whether that ink sits on the
// see-through part (it will vanish) or on light parts of the picture itself (a badge: fine as it is)
function rxStats(src, sx, sy, sw, sh, g){
  var N = 40, c = document.createElement('canvas'); c.width = c.height = N; var x = c.getContext('2d');
  x.drawImage(src, sx, sy, sw, sh, 0, 0, N, N); var d = x.getImageData(0, 0, N, N).data, kind = new Uint8Array(N * N), cols = new Set();
  var st = {clear: 0, ink: 0, poor: 0, light: 0, onClear: 0, onLight: 0, uniq: 0, tint: 0};
  for (var i = 0, q = 0; i < d.length; i += 4, q++) { if (d[i + 3] < 26) { st.clear++; kind[q] = 1; continue; } if (d[i + 3] < 128) continue; st.ink++;
    var p = [d[i], d[i + 1], d[i + 2]]; cols.add((d[i] >> 4) + ',' + (d[i + 1] >> 4) + ',' + (d[i + 2] >> 4));
    st.tint += Math.max(p[0], p[1], p[2]) - Math.min(p[0], p[1], p[2]);
    if (rxPoor(p, g)) { st.poor++; kind[q] = 2; } else if (ThimbleTone.Y(p) > 0.45) { st.light++; kind[q] = 3; } }
  for (var y = 0; y < N; y++) for (var xx = 0; xx < N; xx++) { if (kind[y * N + xx] !== 2) continue;
    [[0, 1], [0, -1], [1, 0], [-1, 0], [0, 2], [0, -2], [2, 0], [-2, 0]].forEach(function(o){ var yy = y + o[0], x2 = xx + o[1]; if (yy < 0 || yy >= N || x2 < 0 || x2 >= N) { st.onClear++; return; }
      var k = kind[yy * N + x2]; if (k === 1) st.onClear++; else if (k === 3) st.onLight++; }); }
  // light ink with hard-to-read ink on all four sides is a symbol on the icon's own plate (a white minus on a dark disc)
  for (var q2 = 0; q2 < N * N; q2++) { if (kind[q2] !== 3) continue; var yy0 = (q2 / N) | 0, xx0 = q2 % N, hits = 0;
    [[0, 1], [0, -1], [1, 0], [-1, 0]].forEach(function(o){ for (var s2 = 1; s2 < N; s2++) { var y3 = yy0 + o[0] * s2, x3 = xx0 + o[1] * s2; if (y3 < 0 || y3 >= N || x3 < 0 || x3 >= N) return;
      var k3 = kind[y3 * N + x3]; if (k3 === 3 || k3 === 0) continue; if (k3 === 2) hits++; return; } });     // soft edge pixels are stepped over
    if (hits === 4) st.held = (st.held || 0) + 1; }
  st.uniq = cols.size; st.N = N * N; return st; }
// should it be redrawn? Mostly see-through, enough hard-to-read ink, that ink on the see-through part, and drawn (few colours), not a photo
// light ink on top of the hard-to-read ink (a white symbol on a dark disc) means the dark part is the icon's own plate: the symbol reads, leave it
function rxWants(st){ return st.ink >= 0.02 * st.N && st.clear >= 0.15 * st.N && st.poor >= 0.06 * st.ink && st.onClear >= 2 * st.onLight && st.light < 0.15 * st.ink && !((st.held || 0) >= 0.5 * st.light && st.light >= 0.02 * st.ink) && st.uniq <= 72; }
// the picture redrawn: each hard-to-read colour becomes the gentlest shade of its own hue that reads on g (kept per colour)
function rxRedraw(src, w, h, g){
  var c = document.createElement('canvas'); c.width = w; c.height = h; var x = c.getContext('2d'); x.drawImage(src, 0, 0, w, h);
  var im = x.getImageData(0, 0, w, h), d = im.data, gk = g.join(','), changed = 0;
  for (var i = 0; i < d.length; i += 4) { if (d[i + 3] < 8) continue;
    var k = gk + '|' + (d[i] >> 2) + ',' + (d[i + 1] >> 2) + ',' + (d[i + 2] >> 2), v = RX.cache.get(k);
    if (v === undefined) { var p = [d[i], d[i + 1], d[i + 2]]; v = rxPoor(p, g) ? ThimbleTone.readable(p, g, RX.want) : null; if (RX.cache.size < 20000) RX.cache.set(k, v); }
    if (v) { d[i] = v[0]; d[i + 1] = v[1]; d[i + 2] = v[2]; changed++; } }
  if (!changed) return null; x.putImageData(im, 0, 0); return c.toDataURL('image/png'); }
// the part of a background picture the box shows, and at what size (background-size and -position, first layer)
function rxPlace(el, cs, iw, ih){
  var w = el.clientWidth, h = el.clientHeight; if (!w || !h || !iw || !ih) return null;
  var sz = (cs.backgroundSize || 'auto').split(',')[0].trim().split(/\s+/), dw, dh;
  var len = function(t, of){ return /%$/.test(t) ? parseFloat(t) / 100 * of : /px$/.test(t) ? parseFloat(t) : null; };
  if (sz[0] === 'contain' || sz[0] === 'cover') { var s0 = (sz[0] === 'contain' ? Math.min : Math.max)(w / iw, h / ih); dw = iw * s0; dh = ih * s0; }
  else { dw = len(sz[0], w); dh = sz[1] ? len(sz[1], h) : null; if (dw == null && dh == null) { dw = iw; dh = ih; } else if (dw == null) dw = dh * iw / ih; else if (dh == null) dh = dw * ih / iw; }
  var pos = function(t, room){ t = (t || '0px').split(',')[0].trim(); return /%$/.test(t) ? parseFloat(t) / 100 * (room) : parseFloat(t) || 0; };
  var px = pos(cs.backgroundPositionX, w - dw), py = pos(cs.backgroundPositionY, h - dh);
  var l = Math.max(0, px), t = Math.max(0, py), r = Math.min(w, px + dw), b = Math.min(h, py + dh); if (r - l < 4 || b - t < 4) return null;
  return {dw: dw, dh: dh, sx: (l - px) * iw / dw, sy: (t - py) * ih / dh, sw: (r - l) * iw / dw, sh: (b - t) * ih / dh}; }
function riBg(el){
  if (!RD.on || !el || el.nodeType !== 1) return; RX.seen = RX.seen || new WeakSet(); if (RX.seen.has(el)) return; RX.seen.add(el);
  var cs = getComputedStyle(el), bi = cs.backgroundImage; if (!bi || bi.indexOf('url(') < 0 || (cs.filter && cs.filter !== 'none')) return;
  var m = bi.match(/url\(["']?([^"')]+)["']?\)/); if (!m || /^data:image\/svg\+xml.*thimble/.test(m[1])) return;
  var r = el.getBoundingClientRect(); if (!r.width || !r.height || (r.width > 640 && r.height > 240)) return;    // a hero or a page-wide picture is a photo, not ink
  var own = rdRGBA(cs.backgroundColor); if (own && own[3] > 0.5) return;                                     // it has a solid ground of its own
  var g = rdGround(rdUp(el) || el); if (!g || ThimbleTone.Y(g) > 0.18) return;
  if (++RX.n > 300) return;
  rxLoad(m[1]).then(function(im){ if (!RD.on || !el.isConnected) return;
    var iw = im.naturalWidth, ih = im.naturalHeight, pl = rxPlace(el, cs, iw, ih); if (!pl) return;
    var st = rxStats(im, pl.sx, pl.sy, pl.sw, pl.sh, g); if (!rxWants(st)) return;
    // big icon sheets are redrawn smaller (never under the size shown on this screen), so the work and memory stay small
    var k = Math.min(1, 1024 / Math.max(iw, ih)), need = Math.max(pl.dw / iw, pl.dh / ih) * (devicePixelRatio || 1); if (k < need) k = Math.min(1, need); if (iw * k * ih * k > 4e6) return;
    var url = rxRedraw(im, Math.round(iw * k), Math.round(ih * k), g); if (!url) return;
    rdSet(el, 'background-image', 'url("' + url + '")'); rdSet(el, 'background-size', pl.dw + 'px ' + pl.dh + 'px');
    el.setAttribute('data-thi', '4'); RD.icons = (RD.icons || 0) + 1; }, function(){}); }
// an <img> with hard-to-read ink: its redrawn copy is shown in its place (the element, its size and its links stay the site's)
function riImgRedraw(img, g){ if (++RX.n > 300) return;
  var undo = function(){ if (img.getAttribute('data-thi') === '5') img.removeAttribute('data-thi'); };
  rxLoad(img.currentSrc || img.src).then(function(im){ if (!RD.on || !img.isConnected) return;
    var iw = im.naturalWidth, ih = im.naturalHeight; var st = rxStats(im, 0, 0, iw, ih, g); if (!rxWants(st)) return undo();
    var k = Math.min(1, 1024 / Math.max(iw, ih)), need = Math.max(img.clientWidth / iw, img.clientHeight / ih) * (devicePixelRatio || 1); if (k < need) k = Math.min(1, need); if (iw * k * ih * k > 4e6) return undo();
    var url = rxRedraw(im, Math.round(iw * k), Math.round(ih * k), g); if (!url) return undo();
    rdSet(img, 'content', 'url("' + url + '")'); img.setAttribute('data-thi', '4'); RD.icons = (RD.icons || 0) + 1; }, undo); }
// Dark icons and logos drawn as pictures (a black arrow, a black logo on a see-through ground) vanish on a dark page.
// A small picture is read pixel by pixel: if it is mostly see-through and what's drawn is dark and grey, it is shown light
// instead (the same soft white as the text). Coloured pictures and photos are never touched.
var RI = {n: 0, big: 0};
// R185 (Emre: "intelligently trace around certain elements"): the picture is read at any size now, and gets one of three answers.
//  1  all dark and grey line art (an icon, a drawing, a formula): shown light instead
//  2  a logo that mixes dark letters with colour or white (dark letters straight on the see-through ground): only the dark
//     ink is turned light, the colours stay (an SVG filter, #thimble-lift)
//  3  a bigger picture with colour and dark ink (a chart, a cut-out photo): it gets its light ground back, as a plate behind it
// A photo that fills its frame, a white badge with dark words on it, and anything over a light ground are never touched.
function riLook(img){
  if (RI.n > 240 || !img.isConnected || img.hasAttribute('data-thi')) return;
  var w = img.clientWidth, h = img.clientHeight; if (!w || !h) return;
  var big = w > 160 || h > 160; if (big && (h < 24 || RI.big > 40)) return;
  var cs = getComputedStyle(img); if (cs.filter && cs.filter !== 'none') return;          // already handled (a site fix)
  var own = rdRGBA(cs.backgroundColor); if (own && own[3] > 0.5) return;                    // it has a ground of its own
  var bg = rdGround(img.parentElement || img); if (!bg || ThimbleTone.Y(bg) > 0.18) return;
  RI.n++; if (big) RI.big++;
  var N = big ? 40 : 24;
  var judge = function(src){ try { var c = document.createElement('canvas'); c.width = c.height = N; var x = c.getContext('2d');
      x.drawImage(src, 0, 0, N, N); var d = x.getImageData(0, 0, N, N).data, clear = 0, ink = 0, lum = 0, tint = 0, dark = 0, black = 0, light = 0, onClear = 0, onLight = 0;
      var kind = new Uint8Array(N * N);                    // 0 other, 1 see-through, 2 dark ink, 3 light ink
      for (var i = 0, q = 0; i < d.length; i += 4, q++) { if (d[i + 3] < 26) { clear++; kind[q] = 1; continue; } if (d[i + 3] < 128) continue; ink++;
        var l = (0.2126 * d[i] + 0.7152 * d[i + 1] + 0.0722 * d[i + 2]) / 255, t = Math.max(d[i], d[i + 1], d[i + 2]) - Math.min(d[i], d[i + 1], d[i + 2]);
        lum += l; tint += t; if (l < 0.18) { dark++; kind[q] = 2; if (l < 0.1 && t < 40) black++; } else if (l > 0.75) { light++; kind[q] = 3; } }
      if (ink < 0.02 * N * N || clear < 0.2 * N * N) return;
      // R264: a light symbol on the icon's own dark plate (a white minus on a dark disc) reads as it is: leave the picture alone
      var iw0 = src.naturalWidth || src.width, ih0 = src.naturalHeight || src.height, st = rxStats(src, 0, 0, iw0, ih0, bg);
      if ((st.held || 0) >= 0.5 * st.light && st.light >= 0.02 * st.ink) return;
      var flat = lum / ink < 0.3 && tint / ink < 40;
      if (flat && (!big || black / ink > 0.9)) { img.setAttribute('data-thi', '1'); rdInline(img, {'filter': 'invert(1) hue-rotate(180deg) brightness(.86)'}); RD.icons = (RD.icons || 0) + 1; return; }
      // R264: hard to read on this ground (not only near black): mid-grey, navy, dim brand ink. Redrawn in its own hues
      if (rxWants(st) && (!big || st.uniq <= 40)) { img.setAttribute('data-thi', '5'); riImgRedraw(img, bg); return; }
      var share = dark / ink; if (share < 0.06) return;
      // what does the dark ink sit on: the see-through ground (it will vanish), or light parts of the picture itself (a badge: fine as it is)?
      for (var y = 0; y < N; y++) for (var xx = 0; xx < N; xx++) { if (kind[y * N + xx] !== 2) continue;
        [[0, 1], [0, -1], [1, 0], [-1, 0], [0, 2], [0, -2], [2, 0], [-2, 0]].forEach(function(o){ var yy = y + o[0], x2 = xx + o[1]; if (yy < 0 || yy >= N || x2 < 0 || x2 >= N) { onClear++; return; }
          var k = kind[yy * N + x2]; if (k === 1) onClear++; else if (k === 3) onLight++; }); }
      if (onClear < 2 * onLight) return;
      // a logo: plenty of dark ink, and small or carrying light ink too (a plate would hide that). A small picture with only
      // a little dark ink (an outline) is left alone; a bigger one gets the plate, which changes nothing in the picture itself
      var small = (w * h <= 30000 && h <= 110) || light / ink >= 0.1, logo = small && share >= 0.25; if (small && !logo) return;
      img.setAttribute('data-thi', logo ? '2' : '3'); RD.icons = (RD.icons || 0) + 1;
      if (logo) { if (img.getRootNode() !== document) { img.setAttribute('data-thi', '1'); rdInline(img, {'filter': 'invert(1) hue-rotate(180deg) brightness(.86)'}); } } else rdInline(img, {'background-color': 'rgb(222,223,226)'});
    } catch (e) { return 'tainted'; } };
  var go = function(){ if (!RD.on) return; if (judge(img) !== 'tainted') return;
    // a picture from another site can't be read directly; Thimble fetches its own copy (the add-on may, the page may not)
    try { fetch(img.currentSrc || img.src).then(function(r){ return r.blob(); }).then(function(b){ return createImageBitmap(b); })
      .then(function(bm){ if (RD.on) judge(bm); }, function(){}); } catch (e) {} };
  if (img.complete && img.naturalWidth) go(); else img.addEventListener('load', go, {once: true}); }
// R185: ink drawn as a box. A menu button made of three black bars, a black rule, a black dot: the engine reads those as
// grounds and makes them as dark as the page, so they vanish. A thin or tiny box with nothing in it that was dark on a
// light ground before, and has melted into the dark ground now, is shown light instead. The same for an icon drawn with
// a gradient, and for bars drawn in ::before and ::after.
var RI_SKIP = {BR: 1, HR: 1, INPUT: 1, SCRIPT: 1, STYLE: 1, LINK: 1, META: 1, IFRAME: 1, VIDEO: 1, AUDIO: 1, CANVAS: 1, SOURCE: 1, TEMPLATE: 1, NOSCRIPT: 1, OPTION: 1, WBR: 1, TEXTAREA: 1, SELECT: 1, IMG: 1, PICTURE: 1, OBJECT: 1, EMBED: 1};
function riLeaf(el){ return el.namespaceURI === 'http://www.w3.org/1999/xhtml' && !RI_SKIP[el.tagName] && !el.firstElementChild && !/\S/.test(el.textContent); }
// the solid ground under an element: its colour now, and whether it was light before the page went dark (no solid ground at
// all means the page's own, which was white). Null when a picture or a see-through layer makes that unknowable.
function riUnder(e){ for (; e && e.nodeType === 1; e = rdUp(e)) { var cs = getComputedStyle(e); if (cs.backgroundImage && cs.backgroundImage !== 'none') return null;
    var c = rdRGBA(cs.backgroundColor); if (!c || c[3] <= 0.02) continue; if (c[3] < 0.98) return null;
    var was = ThimbleTone.original(c); return {now: [c[0], c[1], c[2]], light: !!was && ThimbleTone.Y(was) >= 0.4}; }
  return {now: [23, 24, 28], light: true}; }
function riWasInk(cur, g){
  if (!g || !g.light || ThimbleTone.Y(g.now) > 0.18) return null;                          // its ground wasn't light before, or isn't dark now
  if (Math.abs(ThimbleTone.apca(cur, g.now)) >= 15) return null;                          // still stands out: leave it
  var src = ThimbleTone.original(cur); if (!src || ThimbleTone.Y(src) > 0.05) return null; // it wasn't dark ink before
  return ThimbleTone.ink(src); }
function riRule(sel, col){ var k = sel + col.join(','), id = RD.ids[k]; if (id !== undefined) return id; id = RD.ids[k] = ++RD.n;
  try { RD.sheet.sheet.insertRule(sel.replace('#', id) + '{background-color:rgb(' + col.join(',') + ')!important}', RD.sheet.sheet.cssRules.length); } catch (e) {} return id; }
function riBar(el){
  if (RD.seen.has(el)) return; RD.seen.add(el); if (el.hasAttribute('data-tha') || el.hasAttribute('data-thi')) return;
  var r = el.getBoundingClientRect(); if (!r.width || !r.height || r.width > 400 && r.height > 400) return;
  var cs = getComputedStyle(el); if (cs.visibility === 'hidden' || cs.display === 'none') return;
  // R266 (Booking's rating stars): an icon cut out of a mask is painted in its background colour; when that colour vanishes on
  // the ground behind it, it gets a readable version of itself (same hue)
  var mk = cs.maskImage || cs.webkitMaskImage;
  if (mk && mk !== 'none' && r.width <= 96 && r.height <= 96) { var mc = rdRGBA(cs.backgroundColor), mg = rdGround(rdUp(el) || el);
    if (mc && mc[3] >= 0.3 && mg && rxPoor(mc, mg)) { rdSet(el, 'background-color', 'rgb(' + ThimbleTone.readable([mc[0], mc[1], mc[2]], mg, RX.want).join(',') + ')'); el.setAttribute('data-thi', '8'); RD.icons = (RD.icons || 0) + 1; }
    return; }
  var bi = cs.backgroundImage;
  if (bi && bi !== 'none') {                                 // an icon drawn with a gradient, dark all over
    if (/url\(/.test(bi)) { riBg(el); return; }                // R264: a picture drawn as a background (a logo, an icon sheet)
    if (r.width > 72 || r.height > 72 || /url\(/.test(bi) || !/gradient/.test(bi) || (cs.filter && cs.filter !== 'none')) return;
    var cols = bi.match(/rgba?\([^)]+\)/g) || [], seen = 0, dk = 0;
    for (var i = 0; i < cols.length; i++) { var v = rdRGBA(cols[i]); if (!v || v[3] < 0.2) continue; seen++; if (ThimbleTone.Y(v) < 0.06) dk++; }
    if (!seen || dk !== seen) return;
    var g0 = rdGround(rdUp(el) || el); if (!g0 || ThimbleTone.Y(g0) > 0.18) return;
    el.setAttribute('data-thi', '1'); rdInline(el, {'filter': 'invert(1) hue-rotate(180deg) brightness(.86)'}); RD.icons = (RD.icons || 0) + 1; return; }
  var up = rdUp(el); if (!up) return;
  var thin = function(w, h){ return w > 0 && h > 0 && (Math.min(w, h) <= 4.5 || (w <= 14 && h <= 14)); };
  var g, ground = function(){ if (g === undefined) g = riUnder(up); return g; };
  if (thin(r.width, r.height)) { var cur = rdRGBA(cs.backgroundColor);
    if (cur && cur[3] >= 0.9 && ground()) { var col = riWasInk(cur, g); if (col) { el.setAttribute('data-tha', riRule(':root [data-tha="#"][data-tha]', col)); rdInline(el, {'background-color': 'rgb(' + col.join(',') + ')'}); RD.bars = (RD.bars || 0) + 1; } } }
  if (r.width > 64 || r.height > 64) return;
  ['::before', '::after'].forEach(function(ps){ try { var pc = getComputedStyle(el, ps); if (!pc || pc.content === 'none' || pc.display === 'none') return;
      var pb = rdRGBA(pc.backgroundColor); if (!pb || pb[3] < 0.9 || !thin(parseFloat(pc.width), parseFloat(pc.height)) || !ground()) return;
      var c2 = riWasInk(pb, g); if (!c2) return; var at = ps === '::before' ? 'data-thb' : 'data-thc';
      el.setAttribute(at, riRule(':root [' + at + '="#"]' + ps, c2)); RD.bars = (RD.bars || 0) + 1; } catch (e) {} }); }
// drawn icons (SVG) that are dark all over sit invisibly on a dark page too: they are shown light, keeping their hue
// the nearest box above (up to 6 steps) that is turned upside down in colour by a filter (an invert), if any
function rdInvAnc(e){ for (var n = 0; e && e.nodeType === 1 && n < 6; n++, e = rdUp(e)) { var f = getComputedStyle(e).filter; if (f && f !== 'none' && /invert\((1|0\.9\d*|100%|9\d%)\)/.test(f) && !e.hasAttribute('data-thi')) return e; } return null; }
function riSvg(svg){
  if (svg.hasAttribute('data-thi') || RD.seen.has(svg)) return; RD.seen.add(svg);
  var r = svg.getBoundingClientRect(); if (!r.width || r.width > 320 || r.height > 160) return;
  var cs = getComputedStyle(svg); if (cs.filter && cs.filter !== 'none') return;
  // R265: a light ground counts too (a brand-yellow button Thimble kept, with an icon Dark Reader made light): then ink goes dark
  var bg = rdGround(svg.parentElement || svg); if (!bg) return; var lightGround = ThimbleTone.Y(bg) > 0.18;
  // R265 (Booking.com's wordmark): an old per-site fix can invert a whole logo box. The drawing is then judged as it is seen; when the
  // flip is what makes it unreadable and its own colours would read, the flip is undone for this drawing only
  var inv = rdInvAnc(svg.parentElement);
  if (inv) { var own = 0, seenAs = 0, ps = [svg].concat([].slice.call(svg.querySelectorAll('path,circle,rect,polygon,ellipse,text'), 0, 40));
    ps.forEach(function(e){ var c = rdRGBA(getComputedStyle(e).fill); if (!c || c[3] < 0.2) return; if (!rxPoor(c, bg)) own++; if (rxPoor([255 - c[0], 255 - c[1], 255 - c[2]], bg)) seenAs++; });
    if (seenAs && own >= seenAs) { rdSet(svg, 'filter', 'invert(1) hue-rotate(180deg)'); svg.setAttribute('data-thi', '7'); RD.icons = (RD.icons || 0) + 1; return; } }
  var parts = [svg].concat([].slice.call(svg.querySelectorAll('path,circle,rect,polygon,ellipse,line,polyline,use,text,tspan'), 0, 80)), fix = [], seen = 0, dark = 0;
  for (var i = 0; i < parts.length; i++) { var pc = getComputedStyle(parts[i]);
    ['fill', 'stroke'].forEach(function(k){ var v = pc[k], c = rdRGBA(v); if (!c || c[3] < 0.2 || /url/.test(v) || pc[k + 'Opacity'] === '0') return; seen++;
      if (ThimbleTone.Y(c) < 0.06) dark++;
      // R264: any part hard to read on this ground (mid-grey letters, a navy mark), not only all-dark icons
      if (rxPoor(c, bg)) fix.push([parts[i], k, ThimbleTone.readable([c[0], c[1], c[2]], bg, RX.want)]); }); }
  if (!seen || !fix.length) return;
  // R265: a part drawn on top of a light shape of the same drawing (a dark symbol on a white disc) is read against that shape, not the page
  var plates = []; for (var q = 1; q < parts.length; q++) { var pq = getComputedStyle(parts[q]), qc = rdRGBA(pq.fill); if (qc && qc[3] >= 0.9 && ThimbleTone.Y(qc) > 0.45) plates.push([parts[q], parts[q].getBoundingClientRect(), qc]); }
  if (plates.length) fix = fix.filter(function(f){ if (f[0] === svg) return true; var b = f[0].getBoundingClientRect();
    return !plates.some(function(P){ var L = P[1]; return P[0] !== f[0] && (P[0].compareDocumentPosition(f[0]) & 4) && b.left >= L.left - 1 && b.right <= L.right + 1 && b.top >= L.top - 1 && b.bottom <= L.bottom + 1; }); });
  if (!fix.length) return;
  // a hard-to-read shape with light parts drawn inside it is the icon's own plate (a dark disc behind a white symbol): leave it
  var lights = []; for (var j = 0; j < parts.length; j++) { var pj = getComputedStyle(parts[j]), lc = rdRGBA(pj.fill); if (lc && lc[3] >= 0.5 && ThimbleTone.Y(lc) > 0.45 && parts[j] !== svg) lights.push(parts[j].getBoundingClientRect()); }
  if (lights.length) fix = fix.filter(function(f){ var b = f[0].getBoundingClientRect(); return !lights.some(function(L){ return L.left >= b.left - 1 && L.right <= b.right + 1 && L.top >= b.top - 1 && L.bottom <= b.bottom + 1 && b.width * b.height > 1.5 * L.width * L.height; }); });
  if (!fix.length) return;
  // R265 (wien.gv.at): an icon that draws a shape kept elsewhere (<use>) can't be judged by its own parts: what it shows may
  // already be light. Flipping it would turn it dark. Its colours are set to a readable one instead, never flipped.
  var borrowed = !!svg.querySelector('use');
  if (borrowed) { var ink = ThimbleTone.readable([128, 128, 128], bg, RX.want), ic = 'rgb(' + ink.join(',') + ')';
    rdSet(svg, 'fill', ic); rdSet(svg, 'color', ic); [].forEach.call(svg.querySelectorAll('use'), function(u){ rdSet(u, 'fill', ic); rdSet(u, 'color', ic); });
    svg.setAttribute('data-thi', '6'); RD.icons = (RD.icons || 0) + 1; return; }
  if (!lightGround && dark === seen && r.width <= 96 && r.height <= 96) { svg.setAttribute('data-thi', '1'); rdInline(svg, {'filter': 'invert(1) hue-rotate(180deg) brightness(.86)'}); RD.icons = (RD.icons || 0) + 1; return; }
  // a part that only paints a solid plate behind the rest (a white square, a badge) is the logo's own ground: then it reads already
  fix.forEach(function(f){ if (f[0] === svg && f[1] === 'fill' && fix.length > 1) return; rdSet(f[0], f[1], 'rgb(' + f[2].join(',') + ')'); });
  svg.setAttribute('data-thi', '6'); RD.icons = (RD.icons || 0) + 1; }
// R265: a small label laid over a picture (a video's length, a photo credit, a tag on a thumbnail) sits on a see-through strip.
// Dark Reader keeps the strip as see-through as the site drew it, which on a bright photo leaves light words on a light ground.
// The strip is made dark enough to carry its words on any photo: its own colour, at least 72 % covering.
function riScrim(el){
  for (var n = 0, b = el; b && n < 2; n++, b = b.parentElement) {
    if (b.hasAttribute('data-ths') || b.hasAttribute('data-thm')) return; var c = getComputedStyle(b), bg = rdRGBA(c.backgroundColor); if (!bg || bg[3] < 0.05 || bg[3] >= 0.72) continue;
    var r = b.getBoundingClientRect(); if (!r.width || r.width > 260 || r.height > 90) return;
    var ink = rdRGBA(getComputedStyle(el).color); if (!ink || ThimbleTone.Y(ink) < 0.3) return;       // only light words need a dark strip
    // is there a picture right behind it?
    var cx = r.left + r.width / 2, cy = r.top + r.height / 2, pic = false;
    if (cy > 0 && cy < innerHeight) { var ls = document.elementsFromPoint(cx, cy); for (var i = 0; i < ls.length && i < 10 && !pic; i++) { var l = ls[i]; if (l === b || b.contains(l)) continue;
      pic = l.tagName === 'IMG' || l.tagName === 'VIDEO' || l.tagName === 'PICTURE' || l.tagName === 'CANVAS' || (getComputedStyle(l).backgroundImage || 'none').indexOf('url(') >= 0; } }
    else { var host = b.parentElement; for (var u = 0; host && u < 3 && !pic; u++, host = host.parentElement) pic = !!host.querySelector('img,video,picture'); }
    if (!pic) return;
    var col = 'rgba(' + Math.round(bg[0]) + ',' + Math.round(bg[1]) + ',' + Math.round(bg[2]) + ',.72)';
    b.setAttribute('data-thm', ''); rdSet(b, 'background-color', col); RD.boxes = (RD.boxes || 0) + 1; return; } }
function rdCollect(root, out){ var t0 = performance.now(); try { rdCollect0(root, out); } finally { RD.cms = (RD.cms || 0) + performance.now() - t0; } }
function rdCollect0(root, out){
  try { var imgs = root.tagName === 'IMG' || root.tagName === 'svg' ? [root] : root.querySelectorAll ? root.querySelectorAll('img,svg') : [];
    for (var k = 0; k < imgs.length; k++) out.push(imgs[k]); } catch (e) {}
  var w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null), t;
  while ((t = w.nextNode())) { var p = t.parentElement; if (!p || !/\S/.test(t.data)) continue;
    var tag = p.tagName; if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT' || tag === 'TEMPLATE') continue; out.push(p); }
  // web components keep their text in a shadow of their own: those are looked into too
  try { var all = root.querySelectorAll ? root.querySelectorAll('*') : [];
    for (var i = 0; i < all.length; i++) { if (riLeaf(all[i]) && !RD.seen.has(all[i])) out.push(all[i]);
      var sr = all[i].openOrClosedShadowRoot || all[i].shadowRoot; if (sr && !RD.roots.has(sr)) { RD.roots.add(sr); rdCollect(sr, out);
      if (RD.obs) RD.obs.observe(sr, {childList: true, subtree: true}); } } } catch (e) {} }
// what's on screen first, at once (before the veil lifts, with a time limit); the rest a little at a time when the page is idle
function rdRun(onScreenOnly, budget){
  // R265 speed: read the list by position (taking from the front of a long list re-copies it every time); parts already judged
  // are passed over at once; boxes that changed colour put their words in a small list that goes first
  var t0 = performance.now(), q = RD.queue, i = 0, H = innerHeight, rest = []; RD.front = RD.front || [];
  while (RD.front.length || i < q.length) { var el = RD.front.length ? RD.front.pop() : q[i++]; if (!el.isConnected) continue;
    if (el.tagName !== 'IMG' && el.tagName !== 'svg' && RD.seen.has(el)) continue;
    if (onScreenOnly) { var r = el.getBoundingClientRect(); if (r.bottom < 0 || r.top > H) { rest.push(el); continue; } }
    var P = RD.prof = RD.prof || {}, tA = performance.now(), tB, tC, tD;
    try { if (el.tagName === 'IMG') { riLook(el); P.img = (P.img || 0) + performance.now() - tA; } else if (el.tagName === 'svg') { riSvg(el); P.svg = (P.svg || 0) + performance.now() - tA; } else if (riLeaf(el)) { riBar(el); P.bar = (P.bar || 0) + performance.now() - tA; }
      else { riBg(el); var pu = rdUp(el); if (pu && pu.childElementCount <= 3) riBg(pu); tB = performance.now(); P.bg = (P.bg || 0) + tB - tA; riScrim(el); tC = performance.now(); P.scrim = (P.scrim || 0) + tC - tB; rdCheck(el); P.chk = (P.chk || 0) + performance.now() - tC; } } catch (e) {}
    if (performance.now() - t0 > budget) break; }
  var left = RD.queue === q ? q.slice(i) : RD.queue; RD.queue = rest.length ? rest.concat(left) : left;
  RD.ms += performance.now() - t0; }
// R265 (IMDb's "Use app"): a part that gets its brand colour back late (after the page re-draws itself) can leave words inside it
// that were judged on the old dark ground. When the queue runs dry, the words inside every brand part are looked at once more;
// only when the number of brand parts has changed since the last look, so it costs nothing on a quiet page.
function rdAccentSweep(){ try { var boxes = document.querySelectorAll('[data-tha]'); if (boxes.length === RD.thaSeen) return; RD.thaSeen = boxes.length;
  for (var i = 0; i < boxes.length && i < 300; i++) { var inside = []; rdCollect(boxes[i], inside);
    for (var j = 0; j < inside.length && j < 20; j++) { RD.seen.delete(inside[j]); RD.queue.push(inside[j]); } rdForget(boxes[i]); }
  } catch (e) {} }
function rdSheetSig(){ try { var n = 0, st = document.querySelectorAll('style,link[rel~="stylesheet"]'); for (var i = 0; i < st.length; i++) n += st[i].tagName === 'STYLE' ? (st[i].textContent || '').length + 1 : 7;
  return st.length + ':' + n + ':' + (document.adoptedStyleSheets ? document.adoptedStyleSheets.length : 0) + ':' + document.styleSheets.length; } catch (e) { return Math.random(); } }
function rdIdle(){ if (RD.idle || !RD.on) return;
  var go = function(d){ RD.idle = 0; if (!RD.on) return; rdRun(false, d && d.timeRemaining ? Math.max(4, Math.min(12, d.timeRemaining())) : 8);
    if (!RD.queue.length && !(RD.front && RD.front.length)) rdAccentSweep();
    if (RD.queue.length || (RD.front && RD.front.length)) rdIdle(); else if (RD.fixed + (RD.acnt || 0) + (RD.icons || 0) + (RD.bars || 0) !== RD.logged && (RD.logged = RD.fixed + (RD.acnt || 0) + (RD.icons || 0) + (RD.bars || 0), true)) dkLog('readability r264: checked ' + RD.checked + ', lifted ' + RD.fixed + ', icons ' + (RD.icons || 0) + ', bars ' + (RD.bars || 0) + ', boxes ' + (RD.boxes || 0) + ', brand parts ' + (RD.acnt || 0) + ' in ' + Math.round(RD.ms) + ' ms' + (RD.prof ? ' [' + Object.keys(RD.prof).map(function(k){ return k + ' ' + Math.round(RD.prof[k]); }).join(', ') + ', collect ' + Math.round(RD.cms || 0) + ', accent ' + Math.round(RD.ams || 0) + ']' : '')); };
  RD.idle = window.requestIdleCallback ? requestIdleCallback(go, {timeout: 600}) : setTimeout(go, 50); }
function rdStart(beforeReveal){
  if (typeof ThimbleTone === 'undefined' || !document.body) return;
  if (!RD.on) { RD.dbg = 0; RD.on = true; RD.seen = new WeakSet(); RD.ground = new WeakMap(); RD.roots = new WeakSet(); RD.acc = new WeakSet(); RD.queue = []; RD.front = []; RD.checked = RD.fixed = 0; RD.ms = 0; RD.prof = {}; RD.cms = RD.ams = 0; RD.thaSeen = -1;
    if (!RD.sheet) { var st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-readable';
      st.textContent = ':root [data-thi="1"]{filter:invert(1) hue-rotate(180deg) brightness(.86)!important}' +
        ':root [data-thi="2"]{filter:url(#thimble-lift)!important}:root img[data-thi="3"]{background-color:rgb(222,223,226)!important;border-radius:6px}' +
        ':root [data-thf]{transition:background-color .2s cubic-bezier(.2,0,0,1),color .2s cubic-bezier(.2,0,0,1)!important}'; (document.head || document.documentElement).appendChild(st); RD.sheet = st;
      // the filter that turns only dark ink light: what is near black becomes soft white, everything else is left alone
      try { var fx = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); fx.setAttribute('class', 'darkreader'); fx.id = 'thimble-fx'; fx.setAttribute('width', '0'); fx.setAttribute('height', '0'); fx.setAttribute('aria-hidden', 'true');
        fx.style.cssText = 'position:absolute!important;width:0!important;height:0!important;pointer-events:none!important';
        fx.innerHTML = '<filter id="thimble-lift" color-interpolation-filters="sRGB" x="0" y="0" width="100%" height="100%"><feColorMatrix in="SourceGraphic" type="matrix" values="0 0 0 0 0.85  0 0 0 0 0.85  0 0 0 0 0.86  -0.85 -2.86 -0.29 1 0" result="d"/><feComposite in="SourceGraphic" in2="d" operator="out" result="s"/><feMerge><feMergeNode in="s"/><feMergeNode in="d"/></feMerge></filter>';
        document.documentElement.appendChild(fx); RD.fx = fx; } catch (e) {} }
    // new parts of the page (more comments, a menu) are checked as they arrive
    RD.obs = new MutationObserver(function(ms){ if (!RD.on) return; for (var i = 0; i < ms.length; i++) { var a = ms[i].addedNodes;
        for (var j = 0; j < a.length; j++) { var n = a[j]; if (n.nodeType === 1) rdCollect(n, RD.queue); else if (n.nodeType === 3 && n.parentElement) RD.queue.push(n.parentElement); } }
      if (RD.queue.length) rdIdle(); });
    RD.obs.observe(document.body, {childList: true, subtree: true});
    // style sheets that arrive late can change colours: one more full look once the page has settled
    // web components fill themselves in a moment later (that adds nothing the observer sees), so two quick looks for new parts
    // follow, then one full look once late style sheets have landed
    clearTimeout(RD.again); RD.early = [700, 1600, 4500, 7000, 10000].map(function(ms){ return setTimeout(function(){ if (RD.on) { rdCollect(document.body, RD.queue); rdIdle(); } }, ms); });
    // R265 speed: the full second look runs only when style sheets actually changed since the first (else it finds the same)
    RD.sig = rdSheetSig();
    RD.again = setTimeout(function(){ if (!RD.on) return; if (rdSheetSig() === RD.sig) { dkLog('readability: sheets unchanged, no second pass'); return; } RD.seen = new WeakSet(); RD.ground = new WeakMap(); RD.roots = new WeakSet(); RD.acc = new WeakSet(); rdCollect(document.body, RD.queue); rdIdle(); }, 3000); }
  rdCollect(document.body, RD.queue);
  if (beforeReveal) rdRun(true, 40);
  rdIdle(); ptLater(); }
function rdStop(){ ptClear(); if (!RD.on && !RD.sheet) return; RD.on = false; clearTimeout(RD.again); (RD.early || []).forEach(clearTimeout);
  if (RD.idle) { try { (window.cancelIdleCallback || clearTimeout)(RD.idle); } catch (e) {} RD.idle = 0; }
  if (RD.obs) { RD.obs.disconnect(); RD.obs = null; }
  (RD.inl || []).reverse().forEach(function(p){ try { if (p.length > 2 && p[2]) p[0].style.setProperty(p[1], p[2], p[3] || ''); else p[0].style.removeProperty(p[1]); } catch (e) {} }); RD.inl = []; RX.seen = null; RX.n = 0;
  try { document.querySelectorAll('[data-thr],[data-thi],[data-ths],[data-tha],[data-thb],[data-thc],[data-thm]').forEach(function(e){ e.removeAttribute('data-thm'); e.removeAttribute('data-thr'); e.removeAttribute('data-thi'); e.removeAttribute('data-ths'); e.removeAttribute('data-tha'); e.removeAttribute('data-thb'); e.removeAttribute('data-thc'); }); } catch (e) {} RI.n = 0; RI.big = 0; RD.icons = 0; RD.boxes = 0; RD.acnt = 0; RD.bars = 0;
  if (RD.fx) { try { RD.fx.remove(); } catch (e) {} RD.fx = null; }
  if (RD.sheet) { try { RD.sheet.remove(); } catch (e) {} RD.sheet = null; } RD.ids = {}; RD.n = 0; RD.queue = []; RD.front = []; }
// does the page bring its own dark design? Nine points across the screen, read with Thimble's own hold switched off
function dkLooksDark(){
  if (DK.active) return false;      // R156: Thimble's own dark colours never count as the site's
  // the engine's own stand-in sheet is set aside too: only the page's real, finished colours count
  var h = DK.hold, fb = [].slice.call(document.querySelectorAll('style.darkreader--fallback')).filter(function(e){ return !e.disabled; });
  if (h) h.disabled = true; fb.forEach(function(e){ e.disabled = true; });
  try {
    var lumOf = function(e){ for (; e && e.nodeType === 1; e = e.parentElement) { var c = rdToRgb(getComputedStyle(e).backgroundColor), m = c && c.match(/[\d.]+/g);
        if (m && (m.length < 4 || +m[3] > 0.5)) return (0.2126 * m[0] + 0.7152 * m[1] + 0.0722 * m[2]) / 255; } return null; };
    var de = document.documentElement, root = lumOf(document.body); if (root == null) root = lumOf(de);
    if (root == null) root = /dark/.test(getComputedStyle(de).colorScheme || '') ? 0.1 : 1;
    var dark = 0, W = innerWidth, H = innerHeight;
    for (var i = 0; i < 3; i++) for (var j = 0; j < 3; j++) {
      var el = document.elementFromPoint(W * (0.2 + 0.3 * i), H * (0.2 + 0.3 * j)), l = el ? lumOf(el) : null;
      if ((l == null ? root : l) < 0.3) dark++; }
    // a dark banner on a light page (a big hero picture) is not a dark design: the page's own ground must be dark too
    return dark >= 5 && root < 0.3;
  } catch (e) { return false; } finally { if (h) h.disabled = false; fb.forEach(function(e){ e.disabled = false; }); }
}
function dkStylesReady(){ var L = document.querySelectorAll('link[rel~="stylesheet"]'); for (var i = 0; i < L.length; i++) { if (!L[i].sheet && !L[i].disabled && L[i].media !== 'print') return false; } return true; }
function dkWhenReady(cb){ var done = false, go = function(){ if (done) return; done = true; cb(); };
  var check = function(){ if (document.readyState === 'complete' || (document.readyState !== 'loading' && dkStylesReady())) go(); };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', function(){ check(); if (!done) setTimeout(go, 500); }, {once: true});
  addEventListener('load', go, {once: true}); check(); setTimeout(go, 2500); }
// R156 (Emre: a page stayed light until reloaded): the check for "this site brings its own dark design" could run twice on one
// page, the second time on the page Thimble had already darkened. It then saw a dark page, saved "own", and turned dark pages off.
// Only the newest check counts now, and a page Thimble has darkened is never measured as the site's own design.
function dkDecide(){
  var gen = DK.gen = (DK.gen || 0) + 1;
  wpDark(DK.on && !dkLocked());
  if (!DK.on || dkLocked()) { dkBy(DK.on ? 'kept' : 'off'); dkOff(); return; }
  var v = dkVerdict(); dkLog('decide on=' + DK.on + ' told=' + DK.told + ' cached=' + v + ' active=' + DK.active);
  if (v === 'light') { if (!DK.live) dkHold(); if (DK.told) dkOn(); return; }   // switched on live: the engine alone, no flat moment   // known light site: graphite at once, the engine as soon as its fixes arrive
  if (v === 'own') { dkBy('own'); dkOff(); dkWhenReady(function(){ if (gen !== DK.gen) return; if (DK.on && !DK.active && !dkLocked() && !dkLooksDark()) { dkSetVerdict('light'); dkLog('was own, now light'); dkOn(); } else dkRecheckOwn(gen); }); return; }
  dkHold(); dkWhenReady(function(){ if (gen !== DK.gen || DK.active) return; if (!DK.on || dkLocked()) { dkOff(); return; }
    var d = dkLooksDark(); dkSetVerdict(d ? 'own' : 'light'); dkLog('verdict ' + (d ? 'own' : 'light') + ' ready=' + document.readyState); if (d) { dkBy('own'); dkOff(); dkRecheckOwn(gen); } else dkOn(); });
}
// R265 (wien.gv.at stayed white): "this site is dark by itself" can be judged too early, on a page that is still painting its
// first dark loading screen. It is looked at again once the page has fully loaded, and once more a little later; a page that
// turns out light gets Thimble's dark pages after all.
function dkRecheckOwn(gen){
  var again = function(why){ if (gen !== DK.gen || !DK.on || DK.active || dkLocked() || dkVerdict() !== 'own') return;
    if (!dkLooksDark()) { dkSetVerdict('light'); dkLog('was own, now light (' + why + ')'); dkOn(); } };
  if (document.readyState === 'complete') setTimeout(function(){ again('loaded'); }, 300); else addEventListener('load', function(){ setTimeout(function(){ again('loaded'); }, 300); }, {once: true});
  setTimeout(function(){ again('later'); }, 2500); }
// the first frame: what this site was last time, before the line to Thimble is even up
function dkEarly(){ DK.on = true; dkDecide(); clearTimeout(DK.wait); DK.wait = setTimeout(function(){ if (!DK.told && DK.hold && dkVerdict() === 'light') dkOn(); }, 150); }
if (lsGet('__thDOn') === '1') dkEarly();
// the site's own note can be out of date (dark pages switched on or off while elsewhere): Thimble's own copy, shared by every
// site, corrects it within a few milliseconds, still before the line to the app is up
try { browser.storage.local.get('thDOn').then(function(r){ if (DK.told || !r || r.thDOn === undefined) return;
  if (r.thDOn && !DK.on) { dkLog('on, from the shared note'); dkEarly(); }
  else if (!r.thDOn && DK.on) { DK.on = false; clearTimeout(DK.wait); dkLog('off, from the shared note'); dkDecide(); } }, function(){}); } catch (e) {}
// R176: fix the colours of one part of a page. Dark pages stay on; one part (a banner, a box, a menu) can look Dark (the
// usual), keep Its own colour (the site's colour, made deep enough for light words, or a light island with dark words for
// yellows that can't go dark), or look As the site made it. The site's own colours are read with Thimble's sheets switched
// off for one moment (nothing is drawn in between), so "as the site made it" is exact, not a guess. Choices are kept per site.
var PT = {cands: null, cur: -1, ring: null, nbrs: [], app: [], n: 0, sheet: null, ui: null, snap: null, minLc: 0};
function ptRgba(s){ if (!s || s === 'transparent') return null; s = rdToRgb(String(s)); var m = String(s).match(/-?[\d.]+/g); if (!m || m.length < 3) return null; return [+m[0], +m[1], +m[2], m.length > 3 ? +m[3] : 1]; }
function ptHex(c){ return c ? '#' + [0, 1, 2].map(function(i){ var h = Math.max(0, Math.min(255, Math.round(c[i]))).toString(16); return h.length < 2 ? '0' + h : h; }).join('') : ''; }
function ptCss(c){ return 'rgb(' + Math.round(c[0]) + ',' + Math.round(c[1]) + ',' + Math.round(c[2]) + ')'; }
function ptStyles(){ var st = document.getElementById('thimble-parts'); if (!st) { st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-parts'; (document.head || document.documentElement).appendChild(st); } PT.sheet = st; return st; }
function ptUi(){ if (!PT.ui || !PT.ui.isConnected) { var st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-parts-ui';
    st.textContent = '#thimble-part-ring{position:fixed!important;pointer-events:none!important;z-index:2147483646!important;box-sizing:border-box!important;margin:0!important;padding:0!important;' +
      'border:3px solid #3DB89F!important;background:none!important;box-shadow:0 0 0 2px rgba(17,18,22,.85),inset 0 0 0 1px rgba(17,18,22,.6)!important;display:block!important}' +
      ':root [data-thpn]{outline:1.5px dashed rgba(170,174,182,.6)!important;outline-offset:-2px!important}';
    (document.head || document.documentElement).appendChild(st); PT.ui = st; } return PT.ui; }
// the site's own colours for a part and everything inside it, read with every Thimble and engine sheet set aside
function ptRead(root, deep){ var ss = [].slice.call(document.querySelectorAll('style.darkreader,link.darkreader')).filter(function(s){ return !s.disabled; });
  ss.forEach(function(s){ s.disabled = true; }); var out = [];
  try { var all = deep ? [root].concat([].slice.call(root.querySelectorAll('*'), 0, 900)) : [root];
    for (var i = 0; i < all.length; i++) { var e = all[i], c = getComputedStyle(e);
      out.push({e: e, bg: c.backgroundColor, bgi: c.backgroundImage, fg: c.color, bt: c.borderTopColor, br: c.borderRightColor, bb: c.borderBottomColor, bl: c.borderLeftColor,
        fill: c.fill, stroke: c.stroke, svg: e instanceof SVGElement}); } }
  finally { ss.forEach(function(s){ s.disabled = false; }); }
  return out; }
// Its own colour for a surface: the same hue, as colourful as it can stay, just deep enough that soft white reads on it at
// APCA 80 (a step past the level for body text, so a big coloured area sits calmly on a dark page). Light yellows and golds stay light (a dark yellow is what the eye calls olive), softened
// a step, with dark words. Greys have no colour of their own: they stay dark.
var PT_SOFT = [239, 240, 242];
function ptOwnBg(c){ var p = ThimbleTone.lch(c[0], c[1], c[2]), L = p[0], C = p[1], h = p[2];
  if (C < 0.03) return null;
  if (h >= 70 && h < 125 && L > 0.72) return {bg: ThimbleTone.rgbOf(Math.min(L, 0.86), Math.min(C, 0.15), h), light: true};
  C = Math.min(C, 0.15); var l = Math.min(L, 0.5), bg = ThimbleTone.rgbOf(l, C, h);
  while (l > 0.3 && Math.abs(ThimbleTone.apca(PT_SOFT, bg)) < 80) { l -= 0.01; bg = ThimbleTone.rgbOf(l, C, h); }
  return {bg: bg, light: false}; }
// words on an own-colour ground: their own hue, readable at APCA 75; white words stay Thimble's soft white
function ptInk(fg, g){ var p = ThimbleTone.lch(fg[0], fg[1], fg[2]), lc = function(t){ return Math.abs(ThimbleTone.apca(t, g.bg)); };
  if (g.light) { if (lc(fg) >= 75) return fg; var d = ThimbleTone.rgbOf(0.2, Math.min(p[1], 0.08), p[2]); return lc(d) >= 60 ? d : [17, 18, 22]; }
  if (p[1] < 0.04 && p[0] > 0.8 && lc(PT_SOFT) >= 75) return PT_SOFT;
  return ThimbleTone.readable(fg, g.bg, 75); }
function ptStop(s, f){ return String(s).replace(/rgba?\([^)]*\)/g, function(m){ var c = ptRgba(m); if (!c) return m; var o = f(c); return o ? 'rgba(' + Math.round(o[0]) + ',' + Math.round(o[1]) + ',' + Math.round(o[2]) + ',' + c[3] + ')' : m; }); }
function ptSig(e){ return e.tagName + '.' + ((e.classList && e.classList[0]) || ''); }
function ptSel(e){ var segs = [];
  for (var n = e; n && n !== document.body && n !== document.documentElement && segs.length < 30; n = n.parentElement) {
    var id = n.id; if (id && /^[A-Za-z][\w-]{0,60}$/.test(id) && !/\d{4,}/.test(id)) { try { if (document.querySelectorAll('#' + CSS.escape(id)).length === 1) { segs.unshift('#' + CSS.escape(id)); return segs.join('>'); } } catch (x) {} }
    var k = 1, s = n; while ((s = s.previousElementSibling)) if (s.tagName === n.tagName) k++;
    segs.unshift(n.tagName.toLowerCase() + ':nth-of-type(' + k + ')'); }
  return 'body>' + segs.join('>'); }
function ptSaved(){ try { var v = JSON.parse(lsGet('__thParts') || '[]'); return Array.isArray(v) ? v : []; } catch (x) { return []; } }
function ptSave(list){ lsSetKept('__thParts', list.length ? JSON.stringify(list.slice(-30)) : null); }
function ptFind(root){ for (var i = 0; i < PT.app.length; i++) if (PT.app[i].root === root) return i; return -1; }
function ptWrite(){ if (PT.hold) { PT.dirty = true; return; } PT.dirty = false; ptStyles().textContent = PT.app.map(function(a){ return a.css; }).join(''); }
function ptDrop(root){ var i = ptFind(root); if (i < 0) return; var a = PT.app[i]; PT.app.splice(i, 1);
  a.els.forEach(function(e){ if (e.getAttribute('data-thp') && a.ids.indexOf(e.getAttribute('data-thp')) >= 0) e.removeAttribute('data-thp'); }); ptWrite(); }
function ptLookOf(root){ var i = ptFind(root); return i < 0 ? 'dark' : PT.app[i].look; }
// puts a look on a part (and everything inside it); 'dark' gives it back to the engine
// the dark ground a part sits on right now (the engine's colours), remembered per element while one look is worked out
function ptNowGround(e, memo){ var path = [], g = null;
  for (var n = e; n; n = n.parentElement) { if (memo.has(n)) { g = memo.get(n); break; } path.push(n); var b = ptRgba(getComputedStyle(n).backgroundColor); if (b && b[3] > 0.5) { g = b; break; } }
  g = g || [23, 24, 28]; path.forEach(function(x){ memo.set(x, g); }); return g; }
function ptApply(root, look, snap){ ptDrop(root); if (look === 'dark' || !DK.active) return 0;
  snap = snap || ptRead(root, true); var css = '', els = [], ids = [], ground = new Map(), minLc = 999, cur = PT.memo || new Map();
  var rule = function(e, body){ if (!body) return; var id = 'p' + (++PT.n); e.setAttribute('data-thp', id); els.push(e); ids.push(id);
    css += ':root:root:root [data-thp="' + id + '"][data-thp]{' + body + '}'; };
  for (var i = 0; i < snap.length; i++) { var it = snap[i], e = it.e, b = '';
    if (look === 'site') {
      b = 'background-color:' + it.bg + '!important;color:' + it.fg + '!important;border-top-color:' + it.bt + '!important;border-right-color:' + it.br +
        '!important;border-bottom-color:' + it.bb + '!important;border-left-color:' + it.bl + '!important';
      if (it.bgi && it.bgi !== 'none') b += ';background-image:' + it.bgi + '!important';
      if (it.svg) b += ';fill:' + it.fill + '!important;stroke:' + it.stroke + '!important';
      rule(e, b); continue; }
    // its own colour
    var g = i === 0 ? null : ground.get(e.parentElement), bg = ptRgba(it.bg);
    if (bg && bg[3] > 0.5) { var o = ptOwnBg(bg); g = o; if (o) b += 'background-color:' + ptCss(o.bg) + '!important;'; }
    if (it.bgi && it.bgi !== 'none') {
      if (/gradient/.test(it.bgi)) b += 'background-image:' + ptStop(it.bgi, function(c){ var o2 = ptOwnBg(c); return o2 ? o2.bg : ThimbleTone.surface(c); }) + '!important;';
      else if (/url\(/.test(it.bgi)) b += 'background-image:' + it.bgi + '!important;'; }
    ground.set(e, g);
    // coloured words with no ground of their own (a red price, a blue link) keep their colour, made readable on the dark page
    if (!g) { var fw = ptRgba(it.fg); if (fw && ThimbleTone.lch(fw[0], fw[1], fw[2])[1] >= 0.04 && ptWords(e)) { var cg = ptNowGround(e, cur);
        var ink2 = ThimbleTone.readable(fw, cg, 75); b += 'color:' + ptCss(ink2) + '!important;'; minLc = Math.min(minLc, Math.abs(ThimbleTone.apca(ink2, cg))); } }
    if (g) { var fg = ptRgba(it.fg); if (fg) { var ink = ptInk(fg, g); b += 'color:' + ptCss(ink) + '!important;'; minLc = Math.min(minLc, Math.abs(ThimbleTone.apca(ink, g.bg))); }
      if (it.svg) { var fl = ptRgba(it.fill), sk = ptRgba(it.stroke);
        if (fl && fl[3] > 0) b += 'fill:' + ptCss(ptInk(fl, g)) + '!important;';
        if (sk && sk[3] > 0) b += 'stroke:' + ptCss(ptInk(sk, g)) + '!important;'; } }
    rule(e, b); }
  PT.app.push({root: root, look: look, els: els, ids: ids, css: css}); ptWrite(); PT.minLc = minLc === 999 ? 0 : Math.round(minLc);
  return els.length; }
function ptClear(){ if (!PT) return; PT.app.forEach(function(a){ a.els.forEach(function(e){ e.removeAttribute('data-thp'); }); }); PT.app = []; if (PT.sheet) { try { PT.sheet.remove(); } catch (x) {} PT.sheet = null; } }
// the parts kept for this site come back once the page is dark (and again as late parts of the page arrive)
// R178: "all like it" — every element of the same kind with the same colours as the site made them (all the Guardian's red
// links, say). Read in one go with Thimble's sheets set aside once, so a few hundred parts cost one look at the page.
function ptReadMany(els, deep){ var ss = [].slice.call(document.querySelectorAll('style.darkreader,link.darkreader')).filter(function(x){ return !x.disabled; });
  ss.forEach(function(x){ x.disabled = true; }); var out = [];
  try { els.forEach(function(root){ var all = deep ? [root].concat([].slice.call(root.querySelectorAll('*'), 0, 60)) : [root], snap = [];
      for (var i = 0; i < all.length; i++) { var e = all[i], c = getComputedStyle(e);
        snap.push({e: e, bg: c.backgroundColor, bgi: c.backgroundImage, fg: c.color, bt: c.borderTopColor, br: c.borderRightColor, bb: c.borderBottomColor, bl: c.borderLeftColor,
          fill: c.fill, stroke: c.stroke, svg: e instanceof SVGElement}); }
      out.push(snap); }); }
  finally { ss.forEach(function(x){ x.disabled = false; }); }
  return out; }
// words are matched by the colour of their words wherever they sit (a red kicker, a red link); other parts by kind and ground
function ptAlike(tag, fg, bg, skip, words){
  var els = (words ? [].slice.call(document.body.querySelectorAll('*'), 0, 6000).filter(ptWords) : [].slice.call(document.body.getElementsByTagName(tag), 0, 2000))
    .filter(function(e){ return e !== skip && !(skip && (skip.contains(e) || e.contains(skip))) && e.getClientRects().length; });
  var snaps = ptReadMany(els, false), out = [];
  for (var i = 0; i < els.length && out.length < 400; i++) { var o = snaps[i][0]; if (o.fg === fg && (words || o.bg === bg)) out.push(els[i]); }
  return out; }
// many parts at once: the page's style is rewritten once at the end, not once per part (53 red links took 3 s before)
function ptApplyMany(els, look){ if (!els.length) return 0; PT.hold = true;
  try { if (look === 'dark') els.forEach(ptDrop); else { var snaps = ptReadMany(els, true), memo = new Map(); PT.memo = memo; els.forEach(function(e, i){ ptApply(e, look, snaps[i]); }); } }
  finally { PT.hold = false; PT.memo = null; ptWrite(); }
  return els.length; }
function ptApplySaved(){ if (!DK.active || !document.body) return; var list = ptSaved(), n = 0;
  list.forEach(function(s){ if (!s.all) return; var els = ptAlike(s.t, s.fg, s.bg, null, s.w).filter(function(e){ return ptLookOf(e) !== s.k; }); n += ptApplyMany(els, s.k); });
  list.forEach(function(s){ if (s.all) return; var e = null; try { e = document.querySelector(s.s); } catch (x) {}
    if (!e || ptSig(e) !== s.g || ptLookOf(e) === s.k) return; ptApply(e, s.k); n++; });
  if (n) dkLog('parts: ' + n + ' fixed from before'); }
function ptLater(){ if (!PT) return; clearTimeout(PT.later1); clearTimeout(PT.later2); clearTimeout(PT.later3); ptApplySaved();
  PT.later1 = setTimeout(ptApplySaved, 900); PT.later2 = setTimeout(ptApplySaved, 2500); PT.later3 = setTimeout(ptApplySaved, 6000); }

// ---- picking (R177, Emre: "should really be able to fine-tune and select certain aspects"). Not the link highlight: every
// part you can see is reachable, from a whole band down to one line of words, a button, a picture or an icon. The D-pad goes to the
// nearest part of a similar size that way; LB and RB step out to the part around it or in to the parts inside it.
var PT_SKIP = /^(SCRIPT|STYLE|NOSCRIPT|BR|HEAD|META|LINK|TEMPLATE|OPTION|SOURCE|TRACK|PARAM|TITLE|DEFS|DESC)$/;
var PT_MEDIA = /^(IMG|SVG|svg|PICTURE|VIDEO|CANVAS|BUTTON|INPUT|SELECT|TEXTAREA|A)$/;
var PT_BLOCKS = /^(HEADER|NAV|FOOTER|ASIDE|FORM|TABLE|MAIN|SECTION|ARTICLE|UL|OL|LI|FIGURE)$/;
function ptWords(e){ for (var n = e.firstChild; n; n = n.nextSibling) if (n.nodeType === 3 && /\S/.test(n.nodeValue)) return true; return false; }
// R182: the parts are gathered around where you are on the page (six screens up and down), not from its top: on a long page
// the first 1,500 parts ended halfway down and nothing below could be picked. They are gathered again as you travel (ptFresh).
function ptCands(){ var out = [], idx = new Map(), all = document.body.querySelectorAll('*'), sx = scrollX, sy = scrollY, vw = innerWidth, vh = innerHeight, lo = -6 * vh, hi = 7 * vh;
  PT.builtY = sy;
  for (var i = 0; i < all.length && out.length < 2500; i++) { var e = all[i]; if (PT_SKIP.test(e.tagName)) continue;
    if (e instanceof SVGElement && e.ownerSVGElement) continue;              // the parts of an icon are the icon
    var r = e.getBoundingClientRect(); if (r.width < 14 || r.height < 10 || r.right < 0 || r.left > vw || r.bottom < lo || r.top > hi) continue;
    var c = getComputedStyle(e); if (c.visibility === 'hidden' || +c.opacity < 0.1 || c.display === 'contents') continue;
    var bg = ptRgba(c.backgroundColor), has = (bg && bg[3] > 0.5) || c.backgroundImage !== 'none' || PT_MEDIA.test(e.tagName) || PT_BLOCKS.test(e.tagName) ||
      e.getAttribute('role') === 'button' || ptWords(e) ||
      (parseFloat(c.borderTopWidth) > 0 && parseFloat(c.borderBottomWidth) > 0 && parseFloat(c.borderLeftWidth) > 0);
    if (!has) continue;
    // a see-through layer (a card's link stretched over the card, with no words or picture of its own) paints nothing:
    // snipping or colouring it would change nothing you can see, so the part under it is the one that's offered
    if ((!(bg && bg[3] > 0.05) || /^(absolute|fixed)$/.test(c.position)) && c.backgroundImage === 'none' && !/^(IMG|SVG|svg|PICTURE|VIDEO|CANVAS|INPUT|SELECT|TEXTAREA)$/.test(e.tagName) && ptBare(e) &&
        !e.querySelector('img,svg,video,canvas,picture,iframe') && !(parseFloat(c.borderTopWidth) > 0 && parseFloat(c.borderBottomWidth) > 0 && parseFloat(c.borderLeftWidth) > 0)) continue;
    var o = {e: e, l: r.left + sx, t: r.top + sy, w: r.width, h: r.height, par: -1, kids: [], depth: 0};
    for (var p = e.parentElement; p && p !== document.body; p = p.parentElement) if (idx.has(p)) { o.par = idx.get(p); break; }
    // a part that fills (almost) all of the part around it stands for both: the inner one is what carries what you see
    if (o.par >= 0) { var q = out[o.par]; if (o.w * o.h >= q.w * q.h * 0.85 && !q.kids.length) { q.e = e; q.l = o.l; q.t = o.t; q.w = o.w; q.h = o.h; idx.set(e, o.par); continue; } }
    idx.set(e, out.length); o.depth = o.par >= 0 ? out[o.par].depth + 1 : 0; if (o.par >= 0) out[o.par].kids.push(out.length); out.push(o); }
  return out; }
// nothing of its own to see: no words drawn on it and nothing inside bigger than a dot (a hidden label for screen readers is 1 px)
function ptBare(e){ for (var n = e.firstChild; n; n = n.nextSibling) if (n.nodeType === 3 && n.textContent.trim()) return false;
  var k = e.querySelectorAll('*'); for (var i = 0; i < k.length && i < 60; i++) { var r = k[i].getBoundingClientRect(); if (r.width >= 4 && r.height >= 4) return false; }
  return k.length < 60; }
function ptUnder(a, b){ for (var p = PT.cands[a].par; p >= 0; p = PT.cands[p].par) if (p === b) return true; return false; }
// the ring is drawn above the page (a part's own children can paint over an outline), following the part as the page
// scrolls, kept inside the screen so a part bigger than the screen still shows its ring at the edges
// where the part starts to be seen from the top: anything drawn over its top edge (a pinned header) is stepped past
function ptSeen(e){ var r = e.getBoundingClientRect(), vh = innerHeight, top = Math.max(r.top, 0), end = Math.min(r.bottom, vh * 0.6);
  // the part counts as seen where it is hit at three points across (a see-through gap in a header lets one point through)
  for (var y = top + 3; y < end; y += 6) { var all = true;
    for (var k = 1; k <= 3 && all; k++) { var h = document.elementFromPoint(r.left + r.width * k / 4, y); if (!h || !(h === e || e.contains(h))) all = false; }
    if (all) return Math.max(0, y - 3); }
  return 0; }
function ptFollow(){ if (!PT.ring || !PT.ring.isConnected) { PT.raf = 0; if (PT.box) PT.box.style.setProperty('display', 'none', 'important'); return; }
  // looked at again when the page scrolls, and every quarter second (a header can pin itself a moment after a scroll)
  var now = performance.now(); if (scrollY !== PT.sy || now - (PT.pt || 0) > 250) { PT.sy = scrollY; PT.pt = now; PT.pin = ptSeen(PT.ring); }
  var d = PT.box; if (!d || !d.isConnected) { d = PT.box = document.createElement('div'); d.id = 'thimble-part-ring'; document.documentElement.appendChild(d); }
  if (SN.peek) { d.style.setProperty('display', 'none', 'important'); PT.rk = ''; PT.raf = requestAnimationFrame(ptFollow); return; }
  var r = PT.ring.getBoundingClientRect(), vw = innerWidth, vh = innerHeight, l = Math.max(r.left, 2), t = Math.max(r.top, PT.pin + 2), w = Math.min(r.right, vw - 2) - l, h = Math.min(r.bottom, vh - 2) - t;
  var k = l + ',' + t + ',' + w + ',' + h; if (k !== PT.rk) { PT.rk = k; d.style.cssText = 'left:' + l + 'px;top:' + t + 'px;width:' + Math.max(0, w) + 'px;height:' + Math.max(0, h) + 'px;border-radius:' + (PT.rad || '0px'); }
  PT.raf = requestAnimationFrame(ptFollow); }
function ptMark(){ ptUi(); var C = PT.cands, cur = C[PT.cur];
  // a part under a pinned header shows its ring below the header (the header stays on top of it on screen too)
  var pinned = false; for (var n = cur.e; n && n !== document.body; n = n.parentElement) { var ps = getComputedStyle(n).position; if (ps === 'fixed' || ps === 'sticky') { pinned = true; break; } }
  PT.pinned = pinned; PT.sy = -1;
  PT.ring = cur.e; PT.rk = ''; try { PT.rad = getComputedStyle(cur.e).borderTopLeftRadius; } catch (x) { PT.rad = '0px'; } if (!PT.raf) PT.raf = requestAnimationFrame(ptFollow);
  PT.nbrs.forEach(function(e){ e.removeAttribute('data-thpn'); }); PT.nbrs = [];
  // the parts the D-pad reaches next to it (its neighbours at the same level) show faintly
  var sib = cur.par >= 0 ? C[cur.par].kids : C.map(function(c, i){ return c.par < 0 ? i : -1; }).filter(function(i){ return i >= 0; });
  sib.forEach(function(i){ if (i !== PT.cur && PT.nbrs.length < 24) { C[i].e.setAttribute('data-thpn', ''); PT.nbrs.push(C[i].e); } }); }
// the part is brought into view below whatever stays pinned at the top of the page (a sticky header) and above the bar
function ptTop(){ var vh = innerHeight, vw = innerWidth, best = 0, seen = new Set();
  [0.1, 0.5, 0.9].forEach(function(fx){ [2, 24, 48, 72].forEach(function(y){ var e = document.elementFromPoint(vw * fx, y);
    for (var n = e; n && n !== document.body && n !== document.documentElement; n = n.parentElement) { if (seen.has(n)) break; seen.add(n);
      var p = getComputedStyle(n).position; if (p === 'fixed' || p === 'sticky') { var r = n.getBoundingClientRect();
        if (r.top <= 4 && r.width >= vw * 0.5 && r.bottom < vh * 0.4) best = Math.max(best, r.bottom); break; } } }); });
  return best; }
function ptShow(){ var c = PT.cands[PT.cur], r = c.e.getBoundingClientRect(), vh = innerHeight, top = ptTop() + vh * 0.04, bottom = vh * (PT.barF || 0.78) - 16;
  // a part taller than the screen shows the end of it nearest to where you were: its top when it lies below, its bottom when
  // it lies above (R182: going up onto a long list used to jump screens away, to the list's top)
  if (r.height > bottom - top) { if (r.top > bottom - 40) scrollBy(0, r.top - top); else if (r.bottom < top + 40) scrollBy(0, r.bottom - bottom); }
  else if (r.top < top) scrollBy(0, r.top - top); else if (r.bottom > bottom) scrollBy(0, r.bottom - bottom); }
var PT_NAMES = {HEADER: 'top bar', NAV: 'menu', FOOTER: 'footer', ASIDE: 'side panel', FORM: 'form', TABLE: 'table', BUTTON: 'button', UL: 'list', OL: 'list',
  A: 'link', IMG: 'picture', PICTURE: 'picture', VIDEO: 'video', CANVAS: 'picture', SVG: 'icon', svg: 'icon', INPUT: 'box', SELECT: 'box', TEXTAREA: 'box', LI: 'list item'};
function ptHue(c){ if (!c || c[3] < 0.5) return ''; var p = ThimbleTone.lch(c[0], c[1], c[2]), h = p[2];
  if (p[1] < 0.035) return p[0] > 0.75 ? 'Light' : p[0] < 0.3 ? 'Dark' : 'Grey';
  return h < 20 || h >= 350 ? 'Pink' : h < 45 ? 'Red' : h < 70 ? 'Orange' : h < 110 ? 'Yellow' : h < 160 ? 'Green' : h < 200 ? 'Teal' : h < 270 ? 'Blue' : h < 320 ? 'Purple' : 'Pink'; }
// named by the colours you see right now (a black heading shown light on a dark page is "light words", not black ones)
function ptInfo(){ var c = PT.cands[PT.cur], o = getComputedStyle(c.e), bg = ptRgba(o.backgroundColor), look = ptLookOf(c.e), tag = c.e.tagName;
  var kind = PT_NAMES[tag] || (ptWords(c.e) && !(bg && bg[3] > 0.5) ? 'words' : c.w >= innerWidth * 0.9 ? 'band' : 'block');
  // words and links are named by the colour of their words, everything else by its ground; pictures and icons by what they are
  var hue = /^(picture|video|icon)$/.test(kind) ? '' : (kind === 'words' || kind === 'link') && !(bg && bg[3] > 0.5) ? ptHue(ptRgba(o.color)) : ptHue(bg);
  var name = hue ? hue + ' ' + kind : kind.charAt(0).toUpperCase() + kind.slice(1);
  var out = {ok: 1, i: PT.cur, name: name, look: look, bigger: c.par >= 0, smaller: c.kids.length > 0, fixed: ptSaved().length};
  if (PT.kind === 'snip') { out.can = snCan(c.e) ? 1 : 0; out.below = c.h > innerHeight * 0.9 ? 1 : 0; out.snips = snSaved().length; out.off = snOff() ? 1 : 0; out.gone = snGone().length; }
  return out; }
F.PART_START = function(kind){ try { PT.kind = kind === 'snip' ? 'snip' : 'fix'; if ((PT.kind === 'fix' && !DK.active) || !document.body) return {ok: 0, why: 'dark'};
  var t0 = performance.now(); PT.cands = ptCands(); PT.ms = Math.round(performance.now() - t0); if (!PT.cands.length) return {ok: 0, why: 'none'};
  // start on the smallest part around the middle of the screen that is still a good size
  var mid = document.elementFromPoint(innerWidth / 2, innerHeight * 0.4), best = -1, va = innerWidth * innerHeight;
  for (var i = 0; i < PT.cands.length; i++) { var c = PT.cands[i]; if (mid && c.e.contains(mid) && c.w * c.h >= va * 0.03) { if (best < 0 || c.w * c.h < PT.cands[best].w * PT.cands[best].h) best = i; } }
  if (best < 0) { var sy = scrollY, bd = 1e9; for (var j = 0; j < PT.cands.length; j++) { var d = Math.abs(PT.cands[j].t - sy - innerHeight * 0.3); if (d < bd) { bd = d; best = j; } } }
  PT.cur = best; ptMark(); ptShow(); var inf = ptInfo(); inf.ms = PT.ms; inf.n = PT.cands.length; return inf; } catch (x) { return {ok: 0, why: String(x)}; } };
// R181: where the app's bar starts, as a part of the page's height: a lit part is always brought out from under it
F.PART_BAR = function(f){ var v = parseFloat(f); if (v > 0.3 && v <= 1) PT.barF = v; return {ok: 1}; };
// R181: after the right stick scrolled the page: the ring stays if its part is still in sight, else it goes to the part in the middle
F.PART_NEAR = function(){ try { if (!PT.cands) return {ok: 0}; var kept = ptFresh(), vh = innerHeight, bot = vh * (PT.barF || 0.78), c = kept ? PT.cands[PT.cur] : null, tp = ptTop();
  var r = c && c.e.isConnected ? c.e.getBoundingClientRect() : null;
  if (r && r.height > 0 && r.bottom > tp + 24 && r.top < bot - 24) { var inf0 = ptInfo(); inf0.stay = 1; return inf0; }
  var depth = c ? c.depth : 0, mid = document.elementFromPoint(innerWidth / 2, (tp + bot) / 2), best = -1, bs = 1e12;
  for (var i = 0; i < PT.cands.length; i++) { var q = PT.cands[i], qr = q.e.getBoundingClientRect(); if (qr.height <= 0 || qr.bottom < tp || qr.top > bot) continue;
    // a part you can see whole beats one that runs off the screen
    var sc = Math.abs(q.depth - depth) * 40 + Math.abs(qr.top + qr.height / 2 - (tp + bot) / 2) * 0.5 + (mid && q.e.contains(mid) ? 0 : 300) +
      (qr.top < tp - 4 || qr.bottom > bot + 4 ? 600 : 0) + (qr.width * qr.height < innerWidth * vh * 0.02 ? 200 : 0);
    if (sc < bs) { bs = sc; best = i; } }
  if (best >= 0) { PT.cur = best; PT.step = null; ptMark(); }
  return ptInfo(); } catch (x) { return {ok: 0, why: String(x)}; } };
// R182 (Emre: going out with the bumper and back in didn't return to the part he started on): every part remembers the part
// inside it that you last had, and where the page stood then, so More then Less always retraces your steps exactly; and a D-pad
// step straight back (down, then up) returns to the part you came from, whatever else lies that way
function ptIdx(e){ var C = PT.cands; for (var i = 0; i < C.length; i++) if (C[i].e === e) return i; return -1; }
// where the parts are is read again when the page has grown or shrunk since (pictures arriving late push everything down)
function ptRects(){ var C = PT.cands, sx = scrollX, sy = scrollY; for (var i = 0; i < C.length; i++) { var r = C[i].e.getBoundingClientRect(); C[i].l = r.left + sx; C[i].t = r.top + sy; C[i].w = r.width; C[i].h = r.height; } }
var PT_BACK = {u: 'd', d: 'u', l: 'r', r: 'l'};
// three screens away from where the parts were last gathered: gather them again around here; the ring keeps its part
function ptFresh(){ if (!PT.cands || Math.abs(scrollY - (PT.builtY || 0)) < innerHeight * 3) return true;
  var e = PT.cands[PT.cur] && PT.cands[PT.cur].e; PT.cands = ptCands(); PT.docH = document.documentElement.scrollHeight;
  var i = e ? ptIdx(e) : -1; PT.cur = i >= 0 ? i : 0; return i >= 0; }
F.PART_MOVE = function(d){ try { if (!PT.cands) return {ok: 0}; if (!ptFresh()) return F.PART_NEAR(); var C = PT.cands, cur = C[PT.cur], next = -1, toY = null;
  var dh = document.documentElement.scrollHeight; if (dh !== PT.docH) { PT.docH = dh; ptRects(); }
  if (!PT.trail) PT.trail = new WeakMap();
  if (d === 'big') { next = cur.par; if (next >= 0) PT.trail.set(C[next].e, {e: cur.e, y: scrollY}); PT.step = null; }
  else if (d === 'small') { var vy = scrollY, vb = vy + innerHeight, ba = -1, was = PT.trail.get(cur.e), wi = was && was.e.isConnected ? ptIdx(was.e) : -1;
    if (wi >= 0 && C[wi].par === PT.cur && C[wi].h > 0) { next = wi; toY = was.y; }
    else cur.kids.forEach(function(k){ var c = C[k], vis = Math.max(0, Math.min(c.t + c.h, vb) - Math.max(c.t, vy)) * c.w; if (vis > ba) { ba = vis; next = k; } });
    PT.step = null; }
  // the way you came is kept step by step: up, up, then down, down ends exactly where you began
  else if (PT.step && PT.step.length && (function(t){ return t.to === cur.e && PT_BACK[t.d] === d && t.from.isConnected && ptIdx(t.from) >= 0 && t.from.getBoundingClientRect().height > 0; })(PT.step[PT.step.length - 1])) {
    next = ptIdx(PT.step.pop().from); }
  else { var cx = cur.l + cur.w / 2, cy = cur.t + cur.h / 2, bs = 1e12, ca = Math.max(1, cur.w * cur.h);
    // R181 (Emre: the jumps were confusing): first the parts beside it at the same level (the ones shown faintly), in a
    // straight line that way; only when there are none that way does it step out to the nearest part of a similar size
    var sib = cur.par >= 0 ? C[cur.par].kids : C.map(function(c, i){ return c.par < 0 ? i : -1; }).filter(function(i){ return i >= 0; });
    var pass = [sib.filter(function(i){ return i !== PT.cur; }), null];
    for (var ps = 0; ps < 2 && next < 0; ps++) { var list = pass[ps];
    for (var k = 0; k < (list ? list.length : C.length); k++) { var i = list ? list[k] : k;
      if (i === PT.cur || ptUnder(i, PT.cur) || ptUnder(PT.cur, i)) continue; var c = C[i], ok, gap, off, lap; if (c.w <= 0 || c.h <= 0) continue;
      if (d === 'd') { ok = c.t >= cur.t + cur.h * 0.5 - 1; gap = c.t - (cur.t + cur.h); off = Math.abs(c.l + c.w / 2 - cx); lap = Math.min(c.l + c.w, cur.l + cur.w) - Math.max(c.l, cur.l); }
      else if (d === 'u') { ok = c.t + c.h <= cur.t + cur.h * 0.5 + 1; gap = cur.t - (c.t + c.h); off = Math.abs(c.l + c.w / 2 - cx); lap = Math.min(c.l + c.w, cur.l + cur.w) - Math.max(c.l, cur.l); }
      else if (d === 'r') { ok = c.l >= cur.l + cur.w * 0.5 - 1; gap = c.l - (cur.l + cur.w); off = Math.abs(c.t + c.h / 2 - cy); lap = Math.min(c.t + c.h, cur.t + cur.h) - Math.max(c.t, cur.t); }
      else { ok = c.l + c.w <= cur.l + cur.w * 0.5 + 1; gap = cur.l - (c.l + c.w); off = Math.abs(c.t + c.h / 2 - cy); lap = Math.min(c.t + c.h, cur.t + cur.h) - Math.max(c.t, cur.t); }
      if (!ok) continue;
      // the nearest part that way wins; one in line with it (overlapping across) beats one off to the side, and a much
      // bigger or smaller part, or one at another level, counts as further
      var s = Math.max(0, gap) + (lap > 0 ? off * 0.25 : off * 1.5 + 200) + Math.abs(Math.log(Math.max(1, c.w * c.h) / ca)) * 60 + Math.abs(c.depth - cur.depth) * 30;
      if (s < bs) { bs = s; next = i; } } }
    if (next >= 0) { if (!PT.step) PT.step = []; PT.step.push({d: d, from: cur.e, to: C[next].e}); if (PT.step.length > 40) PT.step.shift(); } }
  if (next < 0) { var inf = ptInfo(); inf.edge = 1; return inf; }
  PT.cur = next; ptMark();
  // back on a part you had before: the page goes back to where it stood then, as long as that still shows the part
  // (ptShow, right after, still brings it out from under a header or the bar if the page has changed since)
  if (toY != null && Math.abs(toY - scrollY) > 1) scrollTo(scrollX, toY);
  ptShow(); return ptInfo(); } catch (x) { return {ok: 0, why: String(x)}; } };
// the choice bar: what each look would be, as small colour samples, and whether the part has a colour of its own
F.PART_CHOOSE = function(){ try { var c = PT.cands[PT.cur]; if (!c) return {ok: 0}; var snap = ptRead(c.e, true); PT.snap = snap;
  var main = null, ma = 0, site = null, dark = null;
  snap.forEach(function(it, i){ var b = ptRgba(it.bg); if (!b || b[3] < 0.5) return; if (i === 0) site = b;
    var p = ThimbleTone.lch(b[0], b[1], b[2]); if (p[1] < 0.03) return; var r = it.e.getBoundingClientRect(), a = r.width * r.height; if (a > ma) { ma = a; main = b; } });
  for (var n = c.e; n && !site; n = n.parentElement) { var s = ptRead(n, false)[0]; site = ptRgba(s.bg); if (site && site[3] < 0.5) site = null; }
  for (var m = c.e; m && !dark; m = m.parentElement) { dark = ptRgba(getComputedStyle(m).backgroundColor); if (dark && dark[3] < 0.5) dark = null; }
  if (ptLookOf(c.e) !== 'dark') { var a = PT.app[ptFind(c.e)]; a.els.forEach(function(e){ e.removeAttribute('data-thp'); }); dark = null;
    for (var k = c.e; k && !dark; k = k.parentElement) { dark = ptRgba(getComputedStyle(k).backgroundColor); if (dark && dark[3] < 0.5) dark = null; }
    a.els.forEach(function(e, j){ e.setAttribute('data-thp', a.ids[j]); }); }
  var own = main ? ptOwnBg(main) : null, ownHex = own ? ptHex(own.bg) : '';
  if (!own) { var wc = null, wa = 0; snap.forEach(function(it){ var f = ptRgba(it.fg); if (!f || !ptWords(it.e) || ThimbleTone.lch(f[0], f[1], f[2])[1] < 0.04) return;
      var r2 = it.e.getBoundingClientRect(), a2 = r2.width * r2.height; if (a2 > wa) { wa = a2; wc = f; } });
    if (wc) ownHex = ptHex(ThimbleTone.readable(wc, dark || [23, 24, 28], 75)); }
  // a part that is only words: the samples show the colour of its words in each look
  var r0 = ptRgba(snap[0].bg); if (!main && !(r0 && r0[3] > 0.5) && ptWords(c.e)) {
    var was = ptFind(c.e) >= 0 ? PT.app[ptFind(c.e)] : null; if (was) was.els.forEach(function(e){ e.removeAttribute('data-thp'); });
    dark = ptRgba(getComputedStyle(c.e).color); if (was) was.els.forEach(function(e, j){ e.setAttribute('data-thp', was.ids[j]); });
    site = ptRgba(snap[0].fg); }
  var wordsOnly = !main && !(r0 && r0[3] > 0.5) && ptWords(c.e);
  PT.allOn = false; PT.alike = ptAlike(c.e.tagName, snap[0].fg, snap[0].bg, c.e, wordsOnly); PT.sig = {t: c.e.tagName, fg: snap[0].fg, bg: snap[0].bg, w: wordsOnly ? 1 : 0};
  PT.alikeWas = PT.alike.map(ptLookOf);
  return {ok: 1, alike: PT.alike.length + 1, look: ptLookOf(c.e), dark: ptHex(dark || [23, 24, 28]), own: ownHex, site: ptHex(site || [255, 255, 255]), name: ptInfo().name}; } catch (x) { return {ok: 0, why: String(x)}; } };
// the others put back the way they were before this choice started
function ptAlikeBack(){ var by = {dark: [], own: [], site: []};
  (PT.alike || []).forEach(function(e, i){ var w = PT.alikeWas[i] || 'dark'; if (ptLookOf(e) !== w) by[w].push(e); });
  ptApplyMany(by.dark, 'dark'); ptApplyMany(by.own, 'own'); ptApplyMany(by.site, 'site'); }
F.PART_SCOPE = function(on){ try { PT.allOn = String(on) === '1'; var look = PT.look || 'dark';
  if (PT.allOn) ptApplyMany((PT.alike || []).filter(function(e){ return ptLookOf(e) !== look; }), look); else ptAlikeBack();
  return {ok: 1, all: PT.allOn, n: (PT.alike || []).length + 1}; } catch (x) { return {ok: 0, why: String(x)}; } };
F.PART_LOOK = function(look){ try { var c = PT.cands[PT.cur]; if (!c) return {ok: 0}; PT.look = look; var n = ptApply(c.e, look, look === 'dark' ? null : PT.snap);
  if (PT.allOn) ptApplyMany((PT.alike || []).filter(function(e){ return ptLookOf(e) !== look; }), look);
  return {ok: 1, look: look, els: n, lc: look === 'own' ? PT.minLc : 0}; } catch (x) { return {ok: 0, why: String(x)}; } };
F.PART_KEEP = function(look){ try { var c = PT.cands[PT.cur]; if (!c) return {ok: 0}; if (ptLookOf(c.e) !== look) ptApply(c.e, look, look === 'dark' ? null : PT.snap);
  var sel = ptSel(c.e), list = ptSaved().filter(function(s){ return s.s !== sel; }), g = PT.sig;
  if (PT.allOn && g) { list = list.filter(function(s){ return !(s.all && s.t === g.t && s.fg === g.fg && s.bg === g.bg); });
    if (look !== 'dark') list.push({all: 1, t: g.t, fg: g.fg, bg: g.bg, w: g.w, k: look}); }
  else if (look !== 'dark') list.push({s: sel, g: ptSig(c.e), k: look});
  ptSave(list); PT.alikeWas = (PT.alike || []).map(ptLookOf);
  return {ok: 1, fixed: list.length}; } catch (x) { return {ok: 0, why: String(x)}; } };
F.PART_END = function(){ try { if (SN.tour) snTourEnd(); PT.ring = null; if (PT.box) { try { PT.box.remove(); } catch (x) {} PT.box = null; } PT.nbrs.forEach(function(e){ e.removeAttribute('data-thpn'); }); PT.nbrs = [];
  if (PT.ui) { try { PT.ui.remove(); } catch (x) {} PT.ui = null; } PT.cands = null; PT.snap = null; PT.cur = -1; PT.trail = null; PT.step = null; PT.docH = 0; return {ok: 1, fixed: ptSaved().length}; } catch (x) { return {ok: 0}; } };
// R323: Thimble's pointer rests on a hidden thing of its own (the start page's thimble): the page shows its own small hint
F.QUIET_LIT = function(on){ try { var e = document.querySelector('[data-thquiet]'); if (!e) return 0; if (on) e.setAttribute('data-thlit', ''); else e.removeAttribute('data-thlit'); return 1; } catch (x) { return 0; } };
F.PART_RESET = function(){ try { ptClear(); ptSave([]); return {ok: 1, fixed: 0}; } catch (x) { return {ok: 0}; } };
// test only (R177): things on screen that look clickable (a pointer cursor) but aren't among the steering targets
F.PART_MISSED = function(){ try { var E = window.__labEls || [], set = new Set(E), out = [], vh = innerHeight, vw = innerWidth;
  document.body.querySelectorAll('*').forEach(function(e){ if (out.length >= 25) return; var c = getComputedStyle(e); if (c.cursor !== 'pointer' || c.visibility === 'hidden') return;
    var p = e.parentElement; if (p && getComputedStyle(p).cursor === 'pointer') return;
    var r = e.getBoundingClientRect(); if (r.width < 10 || r.height < 10 || r.bottom < 0 || r.top > vh || r.right < 0 || r.left > vw) return;
    for (var n = e; n; n = n.parentElement) if (set.has(n)) return;
    for (var k = 0; k < E.length; k++) if (E[k] && e.contains(E[k])) return;
    var top = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2); if (!top || !(top === e || e.contains(top))) return;
    out.push(ptSig(e) + ' ' + Math.round(r.left) + ',' + Math.round(r.top) + ' ' + Math.round(r.width) + 'x' + Math.round(r.height) + ' "' + (e.textContent || e.getAttribute('aria-label') || '').trim().slice(0, 30) + '" role=' + (e.getAttribute('role') || '') + ' tab=' + e.getAttribute('tabindex')); });
  return {n: E.length, missed: out}; } catch (x) { return {err: String(x)}; } };
// test only: the colours a part shows right now, and the contrast of its words
F.PART_PROBE = function(){ try { var c = PT.cands && PT.cands[PT.cur]; if (!c) return null; var cs = getComputedStyle(c.e), t = null;
  var w = document.createTreeWalker(c.e, NodeFilter.SHOW_TEXT), n; while ((n = w.nextNode())) if (n.nodeValue.trim().length > 2 && n.parentElement) { t = n.parentElement; break; }
  var bg = null; for (var k = t || c.e; k && !bg; k = k.parentElement) { bg = ptRgba(getComputedStyle(k).backgroundColor); if (bg && bg[3] < 0.5) bg = null; }
  var fg = t ? ptRgba(getComputedStyle(t).color) : null;
  var rr = c.e.getBoundingClientRect();
  var hits = [0.25, 0.5, 0.75].map(function(f){ var h = document.elementFromPoint(rr.left + rr.width * f, Math.max(rr.top, 0) + 6); if (!h) return 'none'; var ch = []; for (var n = h; n && ch.length < 4; n = n.parentElement) ch.push(ptSig(n) + ':' + getComputedStyle(n).position + ':' + getComputedStyle(n).pointerEvents); return (c.e.contains(h) ? 'IN ' : 'OUT ') + ch.join('<'); });
  return {bare: ptBare(c.e), bt: cs.borderTopWidth + ' ' + cs.borderBottomWidth + ' ' + cs.borderLeftWidth, pos: cs.position, bgc: cs.backgroundColor, bgi: cs.backgroundImage.slice(0, 50), kids: c.e.querySelectorAll('*').length, pin: PT.pin, seen: ptSeen(c.e), sy: scrollY, psy: PT.sy, hits: hits, tag: ptSig(c.e), box: [Math.round(rr.left), Math.round(rr.top), Math.round(rr.width), Math.round(rr.height)], n: PT.cands.length, bg: ptHex(ptRgba(cs.backgroundColor)), textBg: ptHex(bg), text: ptHex(fg), lc: fg && bg ? Math.round(ThimbleTone.apca(fg, bg)) : null, words: t ? t.textContent.trim().slice(0, 40) : '', look: ptLookOf(c.e)}; } catch (x) { return {err: String(x)}; } };
// R179: Snip (R88/R90): hide a part of a page for good, picked with the same picker as Fix a part. A snip is kept per site as a
// selector built from what the part is (its tag and steady class names, an id when it has a steady one), written into one style
// sheet, so the part stays hidden as soon as it appears, on every visit, before anything is drawn. The page closes up after a snip;
// a part in a grid keeps its place (hidden but not removed), so the grid doesn't shuffle.
var SN = {sheet: null, peek: null, tour: null};
function snSaved(){ try { var v = JSON.parse(lsGet('__thSnips') || '[]'); return Array.isArray(v) ? v : []; } catch (x) { return []; } }
function snSave(l){ lsSetKept('__thSnips', l.length ? JSON.stringify(l.slice(-60)) : null); snWrite(); }
// R180 (Emre): a site's snips can be switched off and on again (the original page, or the page without its snipped parts); kept per site
function snOff(){ return lsGet('__thSnipsOff') === '1'; }
// R185 (Emre: "is there a way to kind of clear all the SNPs"): every snip on a site can be removed in one go. The removed ones are
// kept for this tab (not on disk for good) so Select can put them back, until something new is snipped here
function snGone(){ try { var v = JSON.parse(sessionStorage.getItem('__thSnipsGone') || '[]'); return Array.isArray(v) ? v : []; } catch (x) { return []; } }
function snGoneSet(l){ try { if (l && l.length) sessionStorage.setItem('__thSnipsGone', JSON.stringify(l)); else sessionStorage.removeItem('__thSnipsGone'); } catch (x) {} }
// a change to what is hidden, with what you are looking at kept where it is on the screen and the ring kept on a part
function snKeep(fn){ var anchor = PT.ring && PT.ring.isConnected ? PT.ring : document.elementFromPoint(innerWidth / 2, innerHeight * 0.35), at = anchor ? anchor.getBoundingClientRect().top : 0;
  fn();
  if (anchor && anchor.isConnected) { var nr = anchor.getBoundingClientRect(); if (nr.height > 0) scrollBy(0, nr.top - at); }
  if (PT.cands && PT.ring) { var keep = PT.ring; PT.cands = ptCands(); var ix = -1; for (var i = 0; i < PT.cands.length; i++) if (PT.cands[i].e === keep) { ix = i; break; }
    PT.step = null;
    if (ix >= 0) { PT.cur = ix; ptMark(); } else { PT.cur = Math.max(0, Math.min(PT.cur, PT.cands.length - 1)); ptMark(); F.PART_NEAR(); }
    var inf = ptInfo(); inf.ok = 1; return inf; }
  return {ok: 1, snips: snSaved().length, off: snOff() ? 1 : 0, gone: snGone().length}; }
function snWrite(){ try { var l = snSaved(), st = document.getElementById('thimble-snips');
    l = l.filter(function(x){ return !x.off; });                 // R189: a single snip can be switched off on its own
    if (!l.length || snOff() || SN.tour) { if (st) st.remove(); return; }
    if (!st) { st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-snips'; (document.head || document.documentElement).appendChild(st); }
    st.textContent = l.map(function(x){ return x.s + (x.gap ? '{visibility:hidden!important}' : '{display:none!important}'); }).join(''); } catch (x) {} }
snWrite();
document.addEventListener('DOMContentLoaded', snWrite);
// every open tab of the site follows a snip or the switch at once (the change is written in the site's own storage)
addEventListener('storage', function(e){ if (e.key === '__thSnips' || e.key === '__thSnipsOff' || e.key == null) snWrite(); });
// steady class names only: no long numbers or hash-like runs (css-1x2y3z), which change with every site update
function snCls(e){ return [].slice.call(e.classList || []).filter(function(c){ return /^[A-Za-z][\w-]{1,40}$/.test(c) && !/\d{3,}/.test(c) && !/^(css|sc|jsx|dcr|emotion)-/.test(c) && !/[A-Z].*[0-9]|[0-9].*[A-Z]/.test(c); }).slice(0, 2); }
function snSel(e){ var parts = [];
  for (var n = e, k = 0; n && n !== document.body && n !== document.documentElement && k < 6; n = n.parentElement, k++) {
    var id = n.id, seg;
    if (id && /^[A-Za-z][\w-]{0,60}$/.test(id) && !/\d{3,}/.test(id)) seg = '#' + CSS.escape(id);
    else { var cl = snCls(n); seg = n.tagName.toLowerCase() + cl.map(function(c){ return '.' + CSS.escape(c); }).join(''); }
    parts.unshift(seg); var sel = parts.join('>');
    try { var all = document.querySelectorAll(sel); if (all.length === 1 && all[0] === e) return sel; } catch (x) {}
    if (seg.charAt(0) === '#') break; }
  return ptSel(e); }
// the page itself (its article), boxes you type in and Thimble's own parts are never snipped
function snCan(e){ if (/^(BODY|HTML|MAIN|ARTICLE|INPUT|TEXTAREA|SELECT)$/.test(e.tagName) || e.isContentEditable || /^thimble-/.test(e.id || '')) return false;
  var m = document.querySelectorAll('main,article,[role=main]'); for (var i = 0; i < m.length; i++) if (e === m[i] || e.contains(m[i])) return false;
  return true; }
function snGap(e){ var p = e.parentElement; if (!p) return false; var d = getComputedStyle(p).display; return /grid/.test(d) && !!getComputedStyle(p).gridTemplateAreas && getComputedStyle(p).gridTemplateAreas !== 'none'; }
F.SNIP_DO = function(){ try { var c = PT.cands && PT.cands[PT.cur]; if (!c) return {ok: 0}; if (!snCan(c.e)) return {ok: 0, why: 'cant'};
  var was = snOff(); if (was) lsSetKept('__thSnipsOff', null);      // snipping while they're off switches the site's snips back on
  var sel = snSel(c.e), l = snSaved().filter(function(x){ return x.s !== sel; }), cx = c.l + c.w / 2, cy = c.t + c.h / 2;
  l.push({s: sel, gap: snGap(c.e) ? 1 : 0, n: ptInfo().name}); snGoneSet(null); snSave(l);
  // the parts around it moved up: read them again and stay where the snipped part was
  PT.cands = ptCands(); var best = -1, bd = 1e12;
  // the ring goes to what moved up into its place: a part starting about where it started, of a similar size
  for (var i = 0; i < PT.cands.length; i++) { var q = PT.cands[i]; if (q.t < c.t - 8 || q.w * q.h > innerWidth * innerHeight * 3) continue;
    var d = Math.abs(q.t - c.t) + Math.abs(q.l + q.w / 2 - cx) * 0.5 + Math.abs(Math.log(Math.max(1, q.w * q.h) / Math.max(1, c.w * c.h))) * 40; if (d < bd) { bd = d; best = i; } }
  // R181 (Emre: after a snip the ring sometimes vanished and the D-pad did nothing): nothing below it, so the nearest part anywhere
  if (best < 0) for (var j = 0; j < PT.cands.length; j++) { var q2 = PT.cands[j]; if (q2.w * q2.h > innerWidth * innerHeight * 3) continue;
    var d2 = Math.hypot(q2.l + q2.w / 2 - cx, q2.t + q2.h / 2 - cy); if (d2 < bd) { bd = d2; best = j; } }
  PT.cur = best >= 0 ? best : 0; PT.step = null; ptMark(); ptShow();
  var inf = ptInfo(); inf.snipped = 1; if (was) inf.backOn = 1; return inf; } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIP_UNDO = function(){ try { var l = snSaved(); if (!l.length) return {ok: 0}; l.pop(); if (!l.length) lsSetKept('__thSnipsOff', null); snSave(l); if (PT.cands) { PT.cands = ptCands(); PT.cur = Math.min(PT.cur, PT.cands.length - 1); ptMark(); return ptInfo(); } return {ok: 1, snips: l.length}; } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIP_RESET = function(){ try { lsSetKept('__thSnipsOff', null); snSave([]); if (PT.cands) { PT.cands = ptCands(); PT.cur = Math.min(PT.cur, PT.cands.length - 1); ptMark(); return ptInfo(); } return {ok: 1, snips: 0}; } catch (x) { return {ok: 0}; } };
F.SNIP_CLEAR = function(){ try { var l = snSaved(); if (!l.length) return {ok: 0};
  var o = snKeep(function(){ snGoneSet(l); lsSetKept('__thSnipsOff', null); snSave([]); }); o.cleared = l.length; return o; } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIP_RESTORE = function(){ try { var g = snGone(); if (!g.length) return {ok: 0};
  var o = snKeep(function(){ var now = snSaved(), have = {}; now.forEach(function(x){ have[x.s] = 1; });
    snSave(g.filter(function(x){ return !have[x.s]; }).concat(now)); snGoneSet(null); }); o.restored = g.length; return o; } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIP_STATE = function(){ try { return {ok: 1, snips: snSaved().length, off: snOff() ? 1 : 0}; } catch (x) { return {ok: 0}; } };
// the switch: on shows the page without its snipped parts, off shows the original page; the snips are kept either way
F.SNIP_SET = function(on){ try {
  // R181 (Emre: the ring should stay on the same spot): what you are looking at stays where it is on the screen while parts above
  // it come back or go; the ring keeps its part
  var anchor = PT.ring && PT.ring.isConnected ? PT.ring : document.elementFromPoint(innerWidth / 2, innerHeight * 0.35), at = anchor ? anchor.getBoundingClientRect().top : 0;
  lsSetKept('__thSnipsOff', String(on) === '1' ? null : '1'); snWrite();
  if (anchor && anchor.isConnected) { var nr = anchor.getBoundingClientRect(); if (nr.height > 0) scrollBy(0, nr.top - at); }
  if (PT.cands && PT.ring) { var keep = PT.ring; PT.cands = ptCands(); var ix = -1; for (var i = 0; i < PT.cands.length; i++) if (PT.cands[i].e === keep) { ix = i; break; }
    if (ix >= 0) { PT.cur = ix; ptMark(); } else { PT.cur = Math.min(PT.cur, PT.cands.length - 1); ptMark(); F.PART_NEAR(); }
    var inf = ptInfo(); inf.ok = 1; return inf; }
  return {ok: 1, snips: snSaved().length, off: snOff() ? 1 : 0}; } catch (x) { return {ok: 0}; } };
// hold Y: the page as it would look without the ringed part (the ring steps aside meanwhile)
F.SNIP_PEEK = function(on){ try { var c = PT.cands && PT.cands[PT.cur]; if (!c) return {ok: 0};
  if (String(on) === '1') { SN.peek = c.e; c.e.setAttribute('data-thpeek', ''); if (!document.getElementById('thimble-peek')) { var st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-peek'; st.textContent = ':root [data-thpeek]{display:none!important}'; (document.head || document.documentElement).appendChild(st); } }
  else { if (SN.peek) SN.peek.removeAttribute('data-thpeek'); SN.peek = null; }
  return {ok: 1}; } catch (x) { return {ok: 0}; } };
// R186: where the start page's search box is on screen (fractions), so the app can tap it for the quick-search button
// R189 (R188-B, Emre's pick): "Your snips". The page shows as it was, every snipped part outlined (faded if it is hidden when
// you leave); the ring steps from one to the next. Stop -1 is "all of them". Hide or show, and remove, act on the stop you are on.
function snTourPaint(){ var T = SN.tour; if (!T) return;
  document.querySelectorAll('[data-thsn]').forEach(function(e){ e.removeAttribute('data-thsn'); });
  var l = snSaved(), allOff = snOff(); T.stops = [];
  l.forEach(function(x, k){ var els = []; try { els = [].slice.call(document.querySelectorAll(x.s)); } catch (e) {} if (els.length) T.stops.push({k: k, els: els}); });
  T.stops.forEach(function(st){ var hid = !allOff && !l[st.k].off; st.els.forEach(function(e){ e.setAttribute('data-thsn', hid ? 'h' : 's'); }); });
  if (T.i >= T.stops.length) T.i = T.stops.length - 1;
  var cur = T.i >= 0 ? T.stops[T.i] : null;
  PT.nbrs.forEach(function(e){ e.removeAttribute('data-thpn'); }); PT.nbrs = [];
  PT.ring = cur ? cur.els[0] : null; PT.rk = '';
  if (PT.ring) { if (!PT.raf) PT.raf = requestAnimationFrame(ptFollow); } else if (PT.box) PT.box.style.setProperty('display', 'none', 'important'); }
// the stop you are on, brought into the room between the site's own top bar and Thimble's bar: centred if it fits, else its top
function snTourGo(){ try { var T = SN.tour, c = T && T.i >= 0 && T.stops[T.i] ? T.stops[T.i].els[0] : null; if (!c) return;
  var r = c.getBoundingClientRect(), top = ptTop() + 12, free = innerHeight * (PT.barF || 0.78) - 16;
  var want = r.height >= free - top ? top : top + (free - top - r.height) / 2; if (Math.abs(r.top - want) > 2) scrollBy(0, r.top - want); } catch (e) {} }
function snTourInfo(){ var T = SN.tour, l = snSaved(), cur = T && T.i >= 0 ? T.stops[T.i] : null;
  return {ok: 1, tour: 1, i: T ? T.i : -1, here: T ? T.stops.length : 0, snips: l.length, off: snOff() ? 1 : 0, gone: snGone().length, name: cur ? (l[cur.k].n || 'Part') : '', one: cur && l[cur.k].off ? 1 : 0}; }
F.SNIPS_OPEN = function(){ try { if (!snSaved().length && !snGone().length) return {ok: 0};
  var a = PT.ring && PT.ring.isConnected ? PT.ring : null, at = a ? a.getBoundingClientRect().top : 0;
  SN.tour = {i: -1, stops: []}; snWrite();
  if (!document.getElementById('thimble-snips-tour')) { var st = document.createElement('style'); st.className = 'darkreader'; st.id = 'thimble-snips-tour';
    st.textContent = ':root [data-thsn]{outline:3px dashed rgba(170,174,182,.85)!important;outline-offset:-3px!important}:root [data-thsn="h"]{opacity:.42!important}'; (document.head || document.documentElement).appendChild(st); }
  if (a && a.isConnected) scrollBy(0, a.getBoundingClientRect().top - at);
  snTourPaint(); return snTourInfo(); } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIPS_STEP = function(d){ try { var T = SN.tour; if (!T) return {ok: 0}; var n = T.stops.length; T.i += (+d > 0 ? 1 : -1); if (T.i >= n) T.i = -1; if (T.i < -1) T.i = n - 1;
  snTourPaint(); snTourGo(); return snTourInfo(); } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIPS_TOGGLE = function(){ try { var T = SN.tour; if (!T) return {ok: 0}; var l = snSaved(); if (!l.length) return {ok: 0};
  if (T.i < 0) lsSetKept('__thSnipsOff', snOff() ? null : '1');
  else { var x = l[T.stops[T.i].k];
    // they were all switched off: hiding this one means only this one, so the others are switched off one by one
    if (snOff()) { l.forEach(function(y){ y.off = 1; }); lsSetKept('__thSnipsOff', null); }
    x.off = x.off ? 0 : 1; snSave(l); }
  snTourPaint(); return snTourInfo(); } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIPS_REMOVE = function(){ try { var T = SN.tour; if (!T) return {ok: 0}; var l = snSaved(), n = 0; if (!l.length) return {ok: 0};
  if (T.i < 0) { snGoneSet(l); n = l.length; lsSetKept('__thSnipsOff', null); snSave([]); }
  else { var k = T.stops[T.i].k; snGoneSet([l[k]]); l.splice(k, 1); n = 1; snSave(l); }
  snTourPaint(); snTourGo(); var o = snTourInfo(); o.removed = n; return o; } catch (x) { return {ok: 0, why: String(x)}; } };
F.SNIPS_BACK = function(){ try { var T = SN.tour, g = snGone(); if (!T || !g.length) return {ok: 0}; var now = snSaved(), have = {}; now.forEach(function(x){ have[x.s] = 1; });
  snSave(now.concat(g.filter(function(x){ return !have[x.s]; }))); snGoneSet(null); snTourPaint();
  // one snip put back: the ring goes to it
  if (g.length === 1) { var l2 = snSaved(); for (var j = 0; j < T.stops.length; j++) if (l2[T.stops[j].k].s === g[0].s) { T.i = j; snTourPaint(); break; } }
  snTourGo();
  var o = snTourInfo(); o.back = g.length; return o; } catch (x) { return {ok: 0, why: String(x)}; } };
function snTourEnd(){ SN.tour = null; try { document.querySelectorAll('[data-thsn]').forEach(function(e){ e.removeAttribute('data-thsn'); }); var st = document.getElementById('thimble-snips-tour'); if (st) st.remove(); } catch (e) {} snWrite(); }
F.SNIPS_CLOSE = function(){ try { snTourEnd();
  if (PT.cands) { PT.cands = ptCands(); PT.cur = Math.max(0, Math.min(PT.cur, PT.cands.length - 1)); PT.step = null; ptMark(); F.PART_NEAR(); var inf = ptInfo(); inf.ok = 1; return inf; }
  return {ok: 1, snips: snSaved().length, off: snOff() ? 1 : 0, gone: snGone().length}; } catch (x) { return {ok: 0, why: String(x)}; } };
// R191: a site that doesn't list its other languages for search engines (IKEA Austria) often still keeps them side by side in
// the address: /at/de/ and /at/en/. If the address has this page's language in it, the same address with yours is tried; it
// counts only if it opens, isn't just this page again, and says it is in your language. Answers within four seconds or not at all.
F.OWN_LANG2 = function(l){ try { var first = F.OWN_LANG(l); if (first) return first;
  var from = (document.documentElement.getAttribute('lang') || '').toLowerCase().split(/[-_]/)[0]; if (!from || from === l) return '';
  var segs = location.pathname.split('/'), hit = -1;
  for (var i = 1; i < Math.min(segs.length, 4); i++) { var g = segs[i].toLowerCase(); if (g === from || (/^[a-z]{2}[-_][a-z]{2}$/.test(g) && g.slice(0, 2) === from)) { hit = i; break; } }
  if (hit < 0) return '';
  segs[hit] = segs[hit].length === 2 ? l : l + segs[hit].slice(2);
  var url = location.origin + segs.join('/') + location.search, here = location.href.split('#')[0];
  var look = fetch(url, {redirect: 'follow'}).then(function(r){ if (!r.ok) return ''; var fin = r.url.split('#')[0]; if (fin === here) return '';
      return r.text().then(function(t){ var m = t.slice(0, 4000).match(/<html[^>]*\blang=["']?([a-zA-Z_-]+)/i); return m && m[1].toLowerCase().split(/[-_]/)[0] === l ? fin : ''; }); }).catch(function(){ return ''; });
  return Promise.race([look, new Promise(function(done){ setTimeout(function(){ done(''); }, 4000); })]);
} catch (e) { return ''; } };
F.START_BOX = function(){ try { var q = document.getElementById('q'); if (!q || !/\/start\.html$/.test(location.pathname)) return {ok: 0};
  scrollTo(0, 0); var r = q.getBoundingClientRect(); return {ok: 1, x: (r.left + r.width * 0.4) / innerWidth, y: (r.top + r.height / 2) / innerHeight}; } catch (e) { return {ok: 0}; } };
// R232 (Emre: suggestions in the start page box too): the box says what's typed; the app shows its suggestions under it
(function(){ if (!/^http:\/\/127\.0\.0\.1:\d+\/start\.html/.test(location.href)) return;
  var hook = function(){ var q = document.getElementById('q'); if (!q || q.__thSq) return; q.__thSq = 1;
    q.addEventListener('input', function(){ send({sq: q.value}); });
    q.addEventListener('blur', function(){ setTimeout(function(){ if (document.activeElement !== q) send({sq: null}); }, 150); }); };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', hook); else hook(); })();
// R234 (R5: tabs holding typed text never rest): the first thing typed into a page's own box tells the app, once per page
(function(){ if (window.top !== window || /^http:\/\/127\.0\.0\.1/.test(location.href)) return; var told = 0;
  document.addEventListener('input', function(e){ if (told) return; var el = e.target; if (!el) return;
    if (!(el.isContentEditable || el.tagName === 'TEXTAREA' || (el.tagName === 'INPUT' && !/^(search|checkbox|radio|range|button|submit|color|file)$/i.test(el.type || '')))) return;
    told = 1; send({typed: 1}); }, true); })();
F.START_SET = function(t){ try { var q = document.getElementById('q'); q.value = String(t); q.setSelectionRange(q.value.length, q.value.length); return 1; } catch (e) { return 0; } };
F.START_RECT = function(){ try { var r = document.getElementById('q').closest('form').getBoundingClientRect(); return {l: r.left / innerWidth, w: r.width / innerWidth, b: r.bottom / innerHeight}; } catch (e) { return null; } };
F.SNIP_COUNT = function(){ return {snips: snSaved().length, off: snOff() ? 1 : 0}; };
// R231 (R230-C1/C2): reader view. Mozilla's Readability (Apache 2.0) finds the article; Thimble shows it on its own reader page.
// R243 (R242-B, Emre: "B just make sure the button hints are easy to follow and clean"): picking text with the controller.
// Hold A on a word: the piece you most likely meant lights up (a bold name, a code, a number, else the word). LB and RB step
// smaller or bigger (word, piece, sentence, paragraph); the D-pad moves the end (left, right) or the start (up, down) a word.
var TX = null;
var txSeg = function(g){ try { return new Intl.Segmenter(undefined, {granularity: g}); } catch (e) { return null; } };
function txFlat(blk){
  var w = document.createTreeWalker(blk, NodeFilter.SHOW_TEXT, {acceptNode: function(n){ var p = n.parentElement; return (!p || p.closest('script,style,noscript,textarea,template')) ? 2 : 1; }});
  var a = [], s = 0, n; while ((n = w.nextNode())) { a.push({n: n, s: s}); s += n.nodeValue.length; }
  return {nodes: a, text: a.map(function(x){ return x.n.nodeValue; }).join('')};
}
function txOff(node, off){ var a = TX.nodes; for (var i = 0; i < a.length; i++) if (a[i].n === node) return a[i].s + off; return -1; }
function txPos(off){ var a = TX.nodes; for (var i = a.length - 1; i >= 0; i--) if (off >= a[i].s) return [a[i].n, Math.min(off - a[i].s, a[i].n.nodeValue.length)]; return [a[0].n, 0]; }
function txWords(t){
  var out = [], sg = txSeg('word');
  if (sg) { for (var it of sg.segment(t)) if (it.isWordLike) out.push([it.index, it.index + it.segment.length]); }
  else { var re = /[\p{L}\p{N}_]+/gu, m; while ((m = re.exec(t))) out.push([m.index, m.index + m[0].length]); }
  return out;
}
function txTrim(s, e){ var t = TX.text; while (s < e && /[\s.,;:!?)\]}"'”’»(\[{“‘«]/.test(t[s])) s++; while (e > s && /[\s.,;:!?)\]}"'”’»(\[{“‘«]/.test(t[e - 1])) e--; return [s, e]; }
function txTrimWs(s, e){ var t = TX.text; while (s < e && /\s/.test(t[s])) s++; while (e > s && /\s/.test(t[e - 1])) e--; return [s, e]; }
function txRange(el){ var w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT), f = null, l = null, n; while ((n = w.nextNode())) { if (!f) f = n; l = n; }
  if (!f) return null; var a = txOff(f, 0), b = txOff(l, l.nodeValue.length); return (a < 0 || b < 0) ? null : txTrim(a, b); }
function txShow(){
  var p = txPos(TX.s), q = txPos(TX.e), r = document.createRange(); r.setStart(p[0], p[1]); r.setEnd(q[0], q[1]);
  var sel = getSelection(); sel.removeAllRanges(); sel.addRange(r);
  // the page's own dark styles may colour a selection too: Thimble's style goes last so its Pine wins
  var cs = document.getElementById('__thtx'); if (cs && cs !== document.documentElement.lastElementChild) document.documentElement.appendChild(cs);
  // keep what is picked in sight above Thimble's bar (the lower part of the screen)
  try { var b = r.getBoundingClientRect(), vh = innerHeight, lim = vh * (TX.bar || 0.72);
    if (b.bottom > lim && b.height < lim) scrollBy({top: b.bottom - lim + 16, behavior: 'smooth'}); else if (b.top < 0) scrollBy({top: b.top - 16, behavior: 'smooth'}); } catch (e) {}
  var t = TX.text.slice(TX.s, TX.e).replace(/\s+/g, ' ').trim(), n = txWords(t).length;
  var L = TX.levels, cur = TX.li;
  return {ok: 1, t: t.slice(0, 4000), w: n, lvl: TX.own ? 'words' : L[cur][2], small: cur > 0 ? 1 : 0, big: cur < L.length - 1 ? 1 : 0};
}
F.TPICK_START = function(x, y, bar){ try {
  var vv = window.visualViewport, X = x + (vv ? vv.offsetLeft : 0), Y = y + (vv ? vv.offsetTop : 0);
  var cp = document.caretPositionFromPoint ? document.caretPositionFromPoint(X, Y) : null;
  if (!cp || !cp.offsetNode || cp.offsetNode.nodeType !== 3) return {ok: 0, why: 'no text'};
  var node = cp.offsetNode, el = node.parentElement;
  if (!el || el.closest('a[href],img,picture,video,canvas,svg,input,textarea,select,button,[contenteditable=""],[contenteditable=true],[contenteditable=plaintext-only]')) return {ok: 0, why: 'field'};
  // the point must really be on the text, not beside it
  var v = node.nodeValue, o = cp.offset, i0 = Math.max(0, Math.min(o, v.length - 1)), rr = document.createRange(); rr.setStart(node, i0); rr.setEnd(node, Math.min(v.length, i0 + 1));
  var hit = false, rs = rr.getClientRects(); for (var k = 0; k < rs.length; k++) { var q = rs[k]; if (x >= q.left - 14 && x <= q.right + 14 && y >= q.top - 8 && y <= q.bottom + 8) hit = true; }
  if (!hit) return {ok: 0, why: 'off text'};
  var blk = el; while (blk && blk !== document.body && /^(inline|contents)$/.test(getComputedStyle(blk).display)) blk = blk.parentElement;
  if (!blk) return {ok: 0, why: 'no block'};
  TX = txFlat(blk); TX.blk = blk; TX.bar = +bar || 0.72; TX.own = false;
  var off = txOff(node, o), W = txWords(TX.text), wd = null;
  for (var j = 0; j < W.length; j++) if (off >= W[j][0] && off <= W[j][1]) { wd = W[j]; if (off < W[j][1]) break; }
  if (!wd) { TX = null; return {ok: 0, why: 'not a word'}; }
  var lv = [[wd[0], wd[1], 'word']];
  // a piece: a short bold, code, kbd, link or marked run around the word; else a code-like run (digits, dots, dashes…)
  var piece = null, p = el;
  while (p && p !== blk) { if (/^(B|STRONG|CODE|KBD|SAMP|MARK|EM|I|A|CITE|DFN|VAR|TIME|ABBR|Q)$/.test(p.tagName)) { var g = txRange(p); if (g && g[1] - g[0] <= 80 && g[1] - g[0] > wd[1] - wd[0] && g[0] <= wd[0] && g[1] >= wd[1] && txWords(TX.text.slice(g[0], g[1])).length <= 10) piece = [g[0], g[1], 'piece']; } p = p.parentElement; }
  if (!piece) { var s = wd[0], e = wd[1], t = TX.text; while (s > 0 && !/\s/.test(t[s - 1])) s--; while (e < t.length && !/\s/.test(t[e])) e++; var tr = txTrim(s, e);
    var tk = t.slice(tr[0], tr[1]); if (tr[1] - tr[0] > wd[1] - wd[0] && tr[1] - tr[0] <= 80 && /[0-9\-_.\/@:#+]/.test(tk)) piece = [tr[0], tr[1], 'piece']; }
  if (piece) lv.push(piece);
  var ss = txSeg('sentence'), last = lv[lv.length - 1];
  if (ss) for (var it of ss.segment(TX.text)) { if (off >= it.index && off < it.index + it.segment.length) { var st = txTrimWs(it.index, it.index + it.segment.length);
    if (st[0] <= last[0] && st[1] >= last[1] && (st[1] - st[0]) > (last[1] - last[0])) lv.push([st[0], st[1], 'sentence']); break; } }
  var all = txTrimWs(0, TX.text.length); last = lv[lv.length - 1];
  if (all[1] - all[0] > last[1] - last[0]) lv.push([all[0], all[1], 'paragraph']);
  TX.levels = lv; TX.li = piece ? 1 : 0; TX.s = lv[TX.li][0]; TX.e = lv[TX.li][1];
  if (!document.getElementById('__thtx')) { var css = document.createElement('style'); css.id = '__thtx'; css.textContent = 'html *::selection,html::selection{background-color:rgba(61,184,159,.5)!important;color:#fff!important}'; document.documentElement.appendChild(css); }
  return txShow();
} catch (e) { TX = null; return {ok: 0, why: String(e)}; } };
F.TPICK_SIZE = function(d){ try { if (!TX) return {ok: 0}; var n = Math.max(0, Math.min(TX.levels.length - 1, TX.li + (+d))); var edge = n === TX.li && !TX.own;
  TX.li = n; TX.own = false; TX.s = TX.levels[n][0]; TX.e = TX.levels[n][1]; var r = txShow(); r.edge = edge ? 1 : 0; return r; } catch (e) { return {ok: 0}; } };
F.TPICK_NUDGE = function(d){ try { if (!TX) return {ok: 0}; var W = txWords(TX.text), s = TX.s, e = TX.e, k;
  if (d === 'r') { for (k = 0; k < W.length; k++) if (W[k][1] > e) { e = W[k][1]; break; } }
  else if (d === 'l') { var best = -1; for (k = 0; k < W.length; k++) if (W[k][1] < e && W[k][0] >= s) best = W[k][1]; if (best > s) e = best; }
  else if (d === 'u') { for (k = W.length - 1; k >= 0; k--) if (W[k][0] < s) { s = W[k][0]; break; } }
  else if (d === 'd') { for (k = 0; k < W.length; k++) if (W[k][0] > s && W[k][1] <= e) { s = W[k][0]; break; } }
  var edge = s === TX.s && e === TX.e; TX.s = s; TX.e = e; if (!edge) TX.own = true; var r = txShow(); r.edge = edge ? 1 : 0; return r; } catch (er) { return {ok: 0}; } };
F.TPICK_END = function(){ try { TX = null; var s = getSelection(); if (s) s.removeAllRanges(); var c = document.getElementById('__thtx'); if (c) c.remove(); return 1; } catch (e) { return 0; } };
// R247 (R246-S1 to S3): hold A on a picture or a video. What is under the point is looked through, layer by layer (a
// player's see-through buttons sit over its video, a link's box over its picture), and the best version the site has is
// found: the biggest size in its list, or the full picture a thumbnail links to. A video sent in small pieces (most big
// video sites) is said plainly to be one that can't be saved. Nothing is fetched here; sizes come after (MEDIA_INFO).
var MD_PIC = /\.(jpe?g|png|webp|gif|avif|bmp|jxl|heic)(?:[?#]|$)/i, MD_VID = /\.(mp4|m4v|webm|mov|ogv)(?:[?#]|$)/i, MD_STREAM = /\.(m3u8|mpd)(?:[?#]|$)/i;
function mdFmt(u, ct){ var t = String(ct || '').toLowerCase(), m = /\.([a-z0-9]{2,5})(?:[?#]|$)/i.exec(String(u || '').split('#')[0]), x = t ? t.split(';')[0].split('/')[1] || '' : (m ? m[1].toLowerCase() : '');
  return ({jpg: 'JPEG', jpeg: 'JPEG', pjpeg: 'JPEG', png: 'PNG', webp: 'WebP', gif: 'GIF', avif: 'AVIF', bmp: 'BMP', jxl: 'JPEG XL', heic: 'HEIC', 'svg+xml': 'SVG', svg: 'SVG',
    mp4: 'MP4', m4v: 'MP4', webm: 'WebM', quicktime: 'MOV', mov: 'MOV', ogg: 'Ogg', ogv: 'Ogg'})[x] || ''; }
function mdBig(e){ var r = e.getBoundingClientRect(); return r.width >= 48 && r.height >= 48; }
function mdHas(e, X, Y){ var r = e.getBoundingClientRect(); return X >= r.left && X <= r.right && Y >= r.top && Y <= r.bottom; }
function mdLink(e){ var a = e.closest && e.closest('a[href]'); return a && /^https?:/.test(a.href) ? a : null; }
function mdSet(ss, out, scale){ String(ss || '').split(/,\s+/).forEach(function(it){ var p = it.trim().split(/\s+/); if (!p[0]) return;
  var u; try { u = new URL(p[0], document.baseURI).href; } catch (x) { return; } if (!/^https?:/.test(u)) return;
  var d = p[1] || '1x', n = parseFloat(d); out.push({u: u, w: /w$/.test(d) ? n : 0, x: /x$/.test(d) ? n : 0, gw: /w$/.test(d) ? n : (n || 1) * scale}); }); }
function mdPic(img){
  var cur = img.currentSrc || img.src, nw = img.naturalWidth || 0, nh = img.naturalHeight || 0, c = [], seen = {};
  if (/^https?:/.test(cur)) c.push({u: cur, w: nw, h: nh, gw: nw || img.getBoundingClientRect().width, own: 1});
  var css = img.getBoundingClientRect().width || nw || 1;
  mdSet(img.getAttribute('srcset'), c, css);
  var pic = img.parentElement && img.parentElement.tagName === 'PICTURE' ? img.parentElement : null;
  if (pic) pic.querySelectorAll('source[srcset]').forEach(function(s){ var ty = (s.getAttribute('type') || '').toLowerCase(); if (ty && !/^image\/(jpe?g|png|webp|gif|avif)$/.test(ty)) return; mdSet(s.getAttribute('srcset'), c, css); });
  ['data-orig-file', 'data-large-file', 'data-full-url', 'data-zoom-image', 'data-src-large', 'data-hires', 'data-original'].forEach(function(k){ var v = img.getAttribute(k);
    if (v) { try { var u = new URL(v, document.baseURI).href; if (/^https?:/.test(u)) c.push({u: u, w: 0, gw: css * 1.5}); } catch (x) {} } });
  var a = mdLink(img), file = a && MD_PIC.test(a.href) ? a.href : '';
  if (file) c.push({u: file, w: 0, gw: 1e9, file: 1});
  c = c.filter(function(x){ if (seen[x.u]) return false; seen[x.u] = 1; return true; });
  if (!c.length) return null;
  var best = c.reduce(function(m, x){ return x.gw > m.gw ? x : m; }, c[0]), w = 0, h = 0;
  if (best.own) { w = nw; h = nh; } else if (best.w && nw && nh) { w = best.w; h = Math.round(best.w * nh / nw); }
  return {kind: 'pic', src: best.u, show: cur, w: w, h: h, many: c.length > 1 ? 1 : 0, fmt: mdFmt(best.u), link: file ? '' : (a ? a.href : ''), alt: (img.alt || img.title || '').trim().slice(0, 120)};
}
function mdBg(e, u){ try { u = new URL(u, document.baseURI).href; } catch (x) { return null; } if (!/^https?:/.test(u)) return null;
  var a = mdLink(e); return {kind: 'pic', src: u, show: u, w: 0, h: 0, many: 0, fmt: mdFmt(u), link: a ? a.href : '', alt: (e.getAttribute('aria-label') || e.title || '').trim().slice(0, 120)}; }
function mdVid(v){
  var src = v.currentSrc || v.src || ''; if (!src) { var s = v.querySelector('source[src]'); if (s) src = s.src; }
  var stream = !src || !!v.srcObject || /^(blob|mediasource|data):/.test(src) || MD_STREAM.test(src) || !/^https?:/.test(src);
  var a = mdLink(v);
  return {kind: stream ? 'stream' : 'vid', src: stream ? '' : src, show: v.poster || '', w: v.videoWidth || 0, h: v.videoHeight || 0, dur: isFinite(v.duration) ? Math.round(v.duration) : 0,
    fmt: stream ? '' : mdFmt(src), many: 0, link: a ? a.href : '', alt: (v.title || v.getAttribute('aria-label') || '').trim().slice(0, 120)};
}
// where the thing is on screen (parts of the window), so the app can take its picture from the screen when the site has none
function mdBox(r, el){ if (r && el) { var b = el.getBoundingClientRect(); r.box = [b.left / innerWidth, b.top / innerHeight, b.width / innerWidth, b.height / innerHeight]; } return r; }
function mdAt(X, Y){
  if (!/^https?:$/.test(location.protocol) || (location.hostname === '127.0.0.1' && !/\/test-/.test(location.pathname))) return null;
  var all = document.elementsFromPoint(X, Y);
  for (var i = 0; i < all.length && i < 16; i++) { var e = all[i], t = e.tagName;
    if (e === document.body || e === document.documentElement) break;
    if (t === 'VIDEO' && mdBig(e)) return mdBox(mdVid(e), e);
    if (t === 'IMG' && mdBig(e)) { var p = mdPic(e); if (p) return mdBox(p, e); }
    if (t === 'PICTURE') { var im = e.querySelector('img'); if (im && mdBig(im)) { var pp = mdPic(im); if (pp) return mdBox(pp, im); } }
    var cs = getComputedStyle(e), bg = cs.backgroundImage, m = bg && bg !== 'none' ? /url\(["']?([^"')]+)["']?\)/.exec(bg) : null;
    if (m && mdBig(e) && !/(\.svg(\?|#|$)|^data:)/i.test(m[1])) { var b = mdBg(e, m[1]); if (b) return mdBox(b, e); }
    // an opaque layer: anything under it can't be seen, so it isn't what was meant
    var c = rdRGBA(cs.backgroundColor); if (c && c[3] > 0.85) break;
  }
  // a picture or a video that lets presses through (pointer-events: none) sits next to what was hit: looked for close by
  for (var p2 = all[0], k = 0; p2 && k < 3 && p2 !== document.body && p2 !== document.documentElement; p2 = p2.parentElement, k++) {
    var q = p2.querySelectorAll('video,img'); if (q.length > 40) break;
    for (var j = 0; j < q.length; j++) if (mdBig(q[j]) && mdHas(q[j], X, Y)) { var r2 = q[j].tagName === 'VIDEO' ? mdVid(q[j]) : mdPic(q[j]); if (r2) return mdBox(r2, q[j]); } }
  return null;
}
// what is under A when it is held: text to pick first (R243), else a picture or a video, else nothing (the engine's own hold)
F.HOLD_AT = function(x, y, bar){ try {
  var r = F.TPICK_START(x, y, bar); if (r && r.ok) return r;
  var vv = window.visualViewport, X = x + (vv ? vv.offsetLeft : 0), Y = y + (vv ? vv.offsetTop : 0), m = mdAt(X, Y);
  return m ? {ok: 0, media: m} : (r || {ok: 0});
} catch (e) { return {ok: 0, why: String(e)}; } };
// the size of a file and, for a picture whose size isn't known yet, its pixels; within a second or not at all
F.MEDIA_INFO = function(u, kind, needPx){ try {
  var out = {}, jobs = [];
  jobs.push(fetch(u, {method: 'HEAD', credentials: 'omit', redirect: 'follow'}).then(function(r){ if (!r.ok) return;
    var n = +r.headers.get('content-length'); if (n > 0) out.bytes = n; var ct = r.headers.get('content-type'); if (ct) out.fmt = mdFmt(u, ct); }).catch(function(x){ MD_ERR.push('head ' + String(x).slice(0, 60)); }));
  if (kind === 'pic' && String(needPx) === '1') jobs.push(new Promise(function(done){ var im = new Image(); im.onload = function(){ out.w = im.naturalWidth; out.h = im.naturalHeight; done(); }; im.onerror = function(){ MD_ERR.push('img error'); done(); }; im.src = u; }));
  return Promise.race([Promise.all(jobs).then(function(){ return out; }), new Promise(function(done){ setTimeout(function(){ done(out); }, 3500); })]).then(function(o){ o.e = MD_ERR.slice(-2).join(' | '); return o; });
} catch (e) { return {e: String(e)}; } };
var MD_ERR = [];
F.READER_CAN = function(){ try { if (/^http:\/\/127\.0\.0\.1/.test(location.href) && !/\/tour\.html$/.test(location.pathname)) return 0;   /* R272: the tour's practice page has reader view */
  return (typeof isProbablyReaderable === 'function' && isProbablyReaderable(document, {minContentLength: 500, minScore: 25})) ? 1 : 0; } catch (e) { return 0; } };
F.READER_GET = function(){ try {
  var a = new Readability(document.cloneNode(true), {charThreshold: 400}).parse(); if (!a || !a.content) return {ok: 0};
  var ic = ''; try { var l = document.querySelector('link[rel~="icon"]'); if (l) ic = l.href; } catch (e) {}
  return {ok: 1, title: a.title || document.title, by: a.byline || '', site: /\/tour\.html$/.test(location.pathname) ? 'Thimble' : (a.siteName || location.hostname.replace(/^www\./, '')),
    host: /\/tour\.html$/.test(location.pathname) ? 'Thimble' : location.hostname.replace(/^www\./, ''), html: a.content, words: (a.textContent || '').split(/\s+/).length, lang: a.lang || document.documentElement.lang || ''};
  } catch (e) { return {ok: 0, err: String(e)}; } };
// the reader page listens for these and writes its state into <html data-thr>
function thr(k){ try { document.dispatchEvent(new CustomEvent('thr', {detail: String(k)})); return JSON.parse(document.documentElement.getAttribute('data-thr') || '{}'); } catch (e) { return null; } }
F.READER_KEY = function(k){ return thr(k); };
F.READER_TEXT = function(){ try { thr('text'); var t = document.getElementById('thrText'); return t ? JSON.parse(t.textContent) : null; } catch (e) { return null; } };
F.READER_SAY = function(i){ return thr('say:' + i); };
function onMsg(msg){
  if (msg.dk && msg.dk.ck !== undefined) { var ck = !!msg.dk.ck; try { localStorage.setItem('__thCk', ck ? '1' : '0'); browser.storage.local.set({thCk: ck}); } catch (e) {} cmpHide(ck); }
  if (msg.dk) { var was = DK.active; DK.on = !!msg.dk.on; DK.own = !!msg.dk.own; DK.fix = msg.dk.fix || null; DK.told = true; clearTimeout(DK.wait);
    lsSet('__thDOn', DK.on ? '1' : '0'); DK.live = !!msg.dk.live;
    try { browser.storage.local.set({thDOn: DK.on}); } catch (e) {}
    if (was && DK.on && !dkLocked() && msg.dk.fix && !msg.dk.live) dkOn(); else dkDecide(); return; }
  if (msg.keepSet) { keepSet(msg.keepSet); return; }
  if (msg.lock !== undefined) { DK.own = !!msg.lock; }
  if (msg.lock !== undefined) { try { if (msg.lock) localStorage.setItem('__labDarkLock', '1'); else localStorage.removeItem('__labDarkLock'); } catch (e) {} return; }
  var r = null;
  try { r = F[msg.f].apply(null, msg.a || []); if (msg.f === 'FIND' && r) r.size = size(); } catch(e) { r = null; try { send({dkl: 'call ' + msg.f + ' threw ' + String(e).slice(0, 100)}); } catch (x) {} }
  // an answer that takes a moment (a promise) is sent when it is there
  if (r && typeof r.then === 'function') { if (msg.id) r.then(function(v){ var t2 = null; try { t2 = v === undefined ? null : JSON.stringify(v); } catch(e) {} send({id: msg.id, r: t2}); }, function(){ send({id: msg.id, r: null}); }); return; }
  if (msg.id) { var t = null; try { t = r === undefined ? null : JSON.stringify(r); } catch(e) {} send({id: msg.id, r: t}); }
}
connect();
if (/^https?:/.test(location.protocol)) (function(){ var now = {}, has = 0; KEEP.forEach(function(k){ var v = lsGet(k); if (v != null) { now[k] = v; has = 1; } }); send({keepAsk: {o: location.origin, has: has, now: now}}); })();
addEventListener('pagehide', function(){ try { port && port.disconnect(); } catch(e) {} port = null; });
addEventListener('pageshow', function(){ if (!port) connect(); tellSize(); });
document.addEventListener('visibilitychange', function(){ if (!document.hidden && !port) { connect(); tellSize(); } });
setInterval(function(){ if (!port && !document.hidden) { connect(); tellSize(); } }, 1000);
var last = 0, sent = 0;
function tellSize(){ var now = Date.now(); if (now - last < 250) { if (!sent) { sent = 1; setTimeout(function(){ sent = 0; tellSize(); }, 260); } return; }
  last = now; send({size: size()}); }
addEventListener('scroll', tellSize, {passive: true}); addEventListener('resize', tellSize); addEventListener('load', tellSize);
// R303: a page that grows (pictures arriving, more results added) says so at once, so the stick never stops at an old end
try { var sizeWatch = new ResizeObserver(function(){ tellSize(); }); var watchSize = function(){ if (document.documentElement) sizeWatch.observe(document.documentElement); if (document.body) sizeWatch.observe(document.body); };
  watchSize(); document.addEventListener('DOMContentLoaded', watchSize); } catch (e) {}
F.SIZE = function(){ last = 0; tellSize(); return 1; };
document.addEventListener('DOMContentLoaded', tellSize);
// R313 (Emre: on YouTube "it waited like 10-15 seconds, which I assume was the time for the ad"): uBlock Origin keeps most ads out,
// but an ad YouTube puts into the video itself still plays, hidden, before the video. Thimble fast-forwards through any ad that
// starts (muted, to its end), presses Skip when there is one, and writes down how long each video took to start (lab log).
(function(){
  if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;
  var wasAd = false, weMuted = false, t0 = 0, told = false, ads = 0;
  function log(s){ try { send({ytl: s}); } catch (x) {} }
  log('helper on ' + location.pathname);
  function player(){ return document.querySelector('#movie_player, .html5-video-player'); }
  function tick(){
    try {
      var p = player(), v = document.querySelector('#movie_player video, .html5-video-player video, video');
      var ad = !!(p && (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting')));
      var skip = document.querySelector('.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytm-skip-ad-button, button[class*="skip-ad"]');
      if (skip && skip.offsetParent !== null) { skip.click(); log('skip pressed'); }
      if (ad && v) {
        if (!wasAd) { wasAd = true; ads++; log('ad started (' + (isFinite(v.duration) ? Math.round(v.duration) : '?') + ' s), fast-forwarding'); }
        if (!v.muted) { v.muted = true; weMuted = true; }
        // jump to its end only when the ad is its own short clip; an ad sewn into the video itself only plays fast, never jumps past the video
        if (isFinite(v.duration) && v.duration > 0 && v.duration <= 90 && v.currentTime < v.duration - 0.2) v.currentTime = v.duration - 0.1;
        if (v.playbackRate < 16) v.playbackRate = 16;
      } else if (wasAd) {
        wasAd = false; log('ad over');
        if (v) { v.playbackRate = 1; if (weMuted) { v.muted = false; weMuted = false; } }
      }
    } catch (x) {}
  }
  setInterval(function(){ watch(document.querySelector('video')); tick(); }, 200);
  // R315 (lab log only): where the wait goes. Every request for the video itself (googlevideo) and for the player's
  // instructions (youtubei/v1/player), with when it was asked for and how long the answer took, since the page started
  try {
    var seen = 0;
    new PerformanceObserver(function(l){ l.getEntries().forEach(function(e){
      if (seen > 40) return;
      var n = e.name; var k = /googlevideo\.com\/videoplayback/.test(n) ? 'video' : /\/youtubei\/v1\/player/.test(n) ? 'player' : /\/youtubei\/v1\/(att|next)|\/api\/stats\/(atr|qoe)|generate_204|\/sw\.js|botguard|\/s\/player\//.test(n) ? n.replace(/^https?:\/\/[^/]+/, '').split('?')[0].slice(0, 40) : null;
      if (!k) return; seen++;
      log('net ' + k + ' asked at ' + Math.round(e.startTime) + ' ms, answered after ' + Math.round(e.responseStart - e.startTime) + ' ms, done after ' + Math.round(e.duration) + ' ms');
    }); }).observe({type: 'resource', buffered: true});
  } catch (x) { log('net watch failed: ' + x); }
  function watch(v){
    if (!v || v.__thYt) return; v.__thYt = 1;
    v.addEventListener('loadstart', function(){ t0 = performance.now(); told = false; });
    // what the player was doing while you waited (lab log only): its state 3 s after you pressed play, if still not playing
    v.addEventListener('play', function(){ var at = performance.now(); setTimeout(function(){ if (!told) { var p = player();
      log('still waiting 3 s after play: ready=' + v.readyState + ' ad=' + wasAd + ' player=' + (p ? (p.className.match(/\b(ad-[a-z-]+|unstarted-mode|buffering-mode|playing-mode|paused-mode)\b/g) || []).join(' ') : 'none')); } }, 3000); });
    v.addEventListener('playing', function(){ if (!told && !wasAd) { told = true; log('video playing at ' + Math.round(performance.now()) + ' ms, ' + Math.round(performance.now() - (t0 || 0)) + ' ms after it started loading (' + ads + ' ads so far)'); } });
    v.addEventListener('play', function(){ log('play pressed at ' + Math.round(performance.now()) + ' ms'); });
  }
})();
})();

