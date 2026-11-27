// R163: runs inside pages embedded in a page (a YouTube player in an article). It never talks to Thimble itself: the page
// around it asks "where are your buttons?" and this answers with them, so Thimble can steer to them too. Only the first
// level of embedding, and only frames big enough to hold controls. FIND is a copy of the one in content.js (R163).
(function(){
if (window.top === window || window.parent !== window.top) return;
var FIND = (function(px,py){try{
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
else if(tg==='TEXTAREA'||e.isContentEditable)kd=1;else if(tg==='SELECT')kd=4;else if(tg==='VIDEO'||tg==='AUDIO')kd=5;else if(ro==='slider')kd=2;else if(ro==='checkbox'||ro==='switch')kd=3;else if(bx.pic)kd=6;
var ax=(bx.fx?0:pl)-ox,ay=(bx.fx?0:pt)-oy;
out.push([q(bx.l+ax),q(bx.t+ay),q(bx.r+ax),q(bx.b+ay),bx.fx,kd,bx.blk,0]);kept.push(e);
if(tg==='VIDEO'&&e.controls&&bx.r-bx.l>=200&&bx.b-bx.t>=120){var vl=bx.l,vr=bx.r,vb=bx.b,wide=vr-vl>=400,P=function(l,t,r,b,k,pt){off[out.length]=[l-bx.l,t-bx.b,r-bx.l,b-bx.b];out.push([q(l+ax),q(t+ay),q(r+ax),q(b+ay),bx.fx,k,bx.blk,pt]);kept.push(e);};
if(e.paused){var mx=(vl+vr)/2,my=(bx.t+vb)/2;P(mx-36,my-41,mx+36,my+31,0,1);}
P(vl+10,vb-46,vl+50,vb-6,0,1);P(vl+62,vb-40,wide?vr-262:vr-62,vb-12,2,2);
if(wide){P(vr-158,vb-42,vr-126,vb-10,0,3);P(vr-122,vb-38,vr-54,vb-14,2,4);}
P(vr-46,vb-44,vr-12,vb-8,0,5);}}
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
return {w:vw,h:vh,inn:inn,lay:lay,can:can,g:W.__labGen,t:out};}catch(err){return {w:0,h:0,inn:0,lay:0,can:0,g:0,t:[]};}});
var busy = 0;
// R163: the page around asks this frame to move the slider at a spot one step (a YouTube time bar: 5 s). Done here, with
// the slider's own keys, so no keyboard focus has to cross into the frame (that scrolled the page and lost the presses).
addEventListener('message', function(ev){ var d = ev.data; if (!d || !Array.isArray(d.thStep)) return;
  var ok = 'none';
  try { var x = d.thStep[0], y = d.thStep[1], dir = d.thStep[2] > 0 ? 1 : -1, e = document.elementFromPoint(x, y);
    while (e && e.shadowRoot) { var k = e.shadowRoot.elementFromPoint(x, y); if (!k || k === e) break; e = k; }
    var t = e && e.closest ? e.closest('input[type=range],[role=slider]') : null;
    if (t && t.tagName === 'INPUT') { if (dir > 0) t.stepUp(); else t.stepDown(); t.dispatchEvent(new Event('input', {bubbles: true})); t.dispatchEvent(new Event('change', {bubbles: true})); ok = 'range'; }
    else if (t) { try { t.focus({preventScroll: true}); } catch (x2) {}
      var key = dir > 0 ? 'ArrowRight' : 'ArrowLeft', code = dir > 0 ? 39 : 37;
      ['keydown', 'keyup'].forEach(function(type){ t.dispatchEvent(new KeyboardEvent(type, {key: key, code: key, keyCode: code, which: code, bubbles: true, cancelable: true})); });
      ok = 'keys ' + (t.getAttribute('aria-valuenow') || ''); } } catch (z) { ok = 'error'; }
  try { window.parent.postMessage({thStepped: ok}, '*'); } catch (z) {} });
addEventListener('message', function(ev){ var d = ev.data;
  if (!d || typeof d.thAsk !== 'string' || d.thAsk.charAt(0) !== 'f' || busy) return;
  if (innerWidth < 160 || innerHeight < 90) return;
  busy = 1; setTimeout(function(){ busy = 0; }, 200);
  var r = null; try { r = FIND(-1, -1); } catch (e) { return; }
  if (!r || !r.t) return;
  var vv = window.visualViewport, pl = vv ? vv.pageLeft : scrollX, pt = vv ? vv.pageTop : scrollY, ox = vv ? vv.offsetLeft : 0, oy = vv ? vv.offsetTop : 0;
  // back to the frame's own window corners; a video's own sub-parts (its kind 5) are left to the player's buttons
  var t = r.t.map(function(a){ var dx = (a[4] ? 0 : pl) - ox, dy = (a[4] ? 0 : pt) - oy; return [a[0] - dx, a[1] - dy, a[2] - dx, a[3] - dy, a[5] === 5 ? 0 : a[5]]; });
  try { window.parent.postMessage({thFrame: 1, id: d.thAsk, t: t}, '*'); } catch (e) {}
});
})();
