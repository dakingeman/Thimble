package io.github.dakingeman.browserlab

/**
 * The scripts that run inside the page. Android's engine gets them as text; for Firefox's engine the same text is
 * copied into the built-in add-on by tools/make_ext.py, so both engines run exactly the same code.
 */
object Scripts {
    /**
     * Runs inside the page. Lists everything that can be pressed, where it is on the page and what kind it is
     * (0 link or button, 1 text box, 2 slider, 3 tick box, 4 list, 5 video or sound), and says whether the spot
     * under the pointer scrolls by itself. Positions are page positions, so they stay right while the page scrolls.
     */
    const val FIND = """(function(px,py){try{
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
return {w:vw,h:vh,inn:inn,lay:lay,can:can,g:W.__labGen,t:out};}catch(err){return {w:0,h:0,inn:0,lay:0,can:0,g:0,t:[]};}})"""

    /**
     * Runs inside the page: for a sideways push that nothing under the pointer can use, finds the row on screen that
     * scrolls sideways and lies nearest to the pointer's height, and gives it this push. Answers 1 when it found one.
     */
    const val FIND_SIDE = """(function(px,py,right){try{var W=window,vv=W.visualViewport,vw=vv?vv.width:innerWidth,vh=vv?vv.height:innerHeight,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,best=null,bd=1e9,y=py+oy;
(function walk(root,depth){var all=root.querySelectorAll('*');for(var j=0;j<all.length;j++){var n=all[j];
if(n.clientWidth>120&&n.scrollWidth>n.clientWidth+8){var cs=getComputedStyle(n);
if((cs.overflowX==='auto'||cs.overflowX==='scroll')&&(right?n.scrollLeft<n.scrollWidth-n.clientWidth-1:n.scrollLeft>0.5)){var g=n.getBoundingClientRect();
if(g.bottom>oy+8&&g.top<oy+vh-8&&g.right>ox+8&&g.left<ox+vw-8){var d=y<g.top?g.top-y:(y>g.bottom?y-g.bottom:0);if(d<bd){bd=d;best=n;}}}}
if(depth<3&&n.shadowRoot)walk(n.shadowRoot,depth+1);}})(document,0);
if(best){W.__labLatch=best;return 1;}return 0;}catch(err){return 0;}})"""

    /**
     * Runs inside the page: watches one of the things found by the last reading (the lit one) every screen refresh,
     * and tells the app the moment it moves or goes away. -1 stops the watching.
     */
    const val TRACK = """(function(i,g){var W=window;W.__labTrack=[i,g];if(W.__labTrk||i<0)return;W.__labTrk=1;var last=null;
var f=function(){var t=W.__labTrack,E=W.__labEls;if(!t||t[0]<0||!E||W.__labGen!==t[1]||!W.__labBox){W.__labTrk=0;return;}
if(last===null||last[0]!==t[0]){last=[t[0],(W.__labBase&&W.__labBase[t[0]])||''];}
var e=E[t[0]],b=(e&&e.isConnected)?W.__labBox(e):null,o=W.__labOff&&W.__labOff[t[0]];if(b&&o)b=[Math.round((b[0]+o[0])*10)/10,Math.round((b[3]+o[1])*10)/10,Math.round((b[0]+o[2])*10)/10,Math.round((b[3]+o[3])*10)/10];var k=b?b.join(','):'gone';
if(k!==last[1]){last[1]=k;try{if(b)LabBridge.moved(t[1],t[0],b[0],b[1],b[2],b[3]);else LabBridge.moved(t[1],t[0],0,0,0,0);}catch(x){}}
if(k==='gone'){W.__labTrk=0;return;}
requestAnimationFrame(f);};requestAnimationFrame(f);})"""

    /** Runs inside the page: scrolls the list or pop-up that was found under the pointer. */
    const val INNER_SCROLL = """(function(a,b){var n=window.__labScroller;if(n&&n.isConnected){n.scrollLeft+=a;n.scrollTop+=b;}})"""

    /** Runs inside the page: this push of the stick belongs to the list or pop-up found under the pointer, wherever the pointer goes next. */
    const val LATCH = """(function(){window.__labLatch=window.__labScroller||null;})"""

    /**
     * Runs inside the page: scrolls that list at a speed (page units per second), once per screen refresh, so it moves
     * as evenly as the page does. It stops by itself if no new speed arrives for a quarter of a second.
     */
    const val INNER_VEL = """(function(vx,vy){var W=window;W.__labV=[vx,vy,performance.now()];if(W.__labRun)return;var n=W.__labLatch;if(!n||!n.isConnected||(!vx&&!vy))return;
W.__labRun=1;var last=performance.now(),ax=0,ay=0,d=W.devicePixelRatio||1;
var f=function(t){var v=W.__labV,m=W.__labLatch;if(!m||!m.isConnected||(!v[0]&&!v[1])||performance.now()-v[2]>250){W.__labRun=0;return;}
var dt=Math.max(0,Math.min((t-last)/1000,0.05));last=t;ax+=v[0]*dt;ay+=v[1]*dt;var ix=Math.round(ax*d)/d,iy=Math.round(ay*d)/d;
if(ix){m.scrollLeft+=ix;ax-=ix;}if(iy){m.scrollTop+=iy;ay-=iy;}requestAnimationFrame(f);};requestAnimationFrame(f);})"""

    /** Runs inside the page: gives the slider at this spot the page's attention, so arrow keys go to it. */
    const val FOCUS_SLIDER = """(function(x,y){var vv=window.visualViewport,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0;var e=document.elementFromPoint(x+ox,y+oy);while(e&&e.shadowRoot){var d=e.shadowRoot.elementFromPoint(x+ox,y+oy);if(!d||d===e)break;e=d;}var t=e&&e.closest?e.closest('input[type=range],[role=slider]'):null;if(!t)return 0;t.focus({preventScroll:true});return 1;})"""

    /** Runs inside the page: lays it out [w] units wide (0 puts the site's own setting back). */
    const val PAGE_SIZE = """(function(w,f){var m=document.querySelector('meta[name=viewport]');if(!m){if(!w)return;m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}if(m.getAttribute('data-lab-orig')===null)m.setAttribute('data-lab-orig',m.getAttribute('content')||'');var o=m.getAttribute('data-lab-orig')||'';if(w&&f){var x=/(^|[,;\s])width\s*=\s*(\d+)/i.exec(o);w=Math.round((x?+x[2]:(screen.width||w))*100/f);}m.setAttribute('content',w?('width='+w):(o||'width=device-width, initial-scale=1'));})"""

    /**
     * Runs inside the page: works a part of a video's own controls. part 2 is the time bar (d: -1 back, +1 on, 0 play or pause),
     * part 4 the volume (d: -1 quieter, +1 louder, 0 sound on or off). Answers what it did.
     */
    const val VIDEO_DO = """(function(i,part,d){try{var e=window.__labEls&&window.__labEls[i];if(!e||e.tagName!=='VIDEO')return '';
if(part===2){if(!d){if(e.paused){e.play();return 'play';}e.pause();return 'pause';}var len=isFinite(e.duration)?e.duration:0;var st=len>600?10:5;e.currentTime=Math.max(0,Math.min(len||1e9,e.currentTime+d*st));var c=Math.round(e.currentTime);return 't'+Math.floor(c/60)+':'+('0'+(c%60)).slice(-2);}
if(part===4){if(!d){e.muted=!e.muted;return e.muted?'muted':'sound';}e.muted=false;e.volume=Math.round(Math.max(0,Math.min(1,e.volume+d*0.1))*10)/10;return 'v'+Math.round(e.volume*100);}
return '';}catch(x){return '';}})"""

    /**
     * Runs inside the page: the keyboard covers the bottom [cut] (page units) of the screen, and the window doesn't shrink
     * for it any more (R98). When the box being typed into would sit under the keyboard, the page scrolls just enough
     * to keep it in view, with a little room above the keyboard.
     */
    const val KEEP_FIELD = """(function(cut){try{var e=document.activeElement;if(!e||e===document.body)return 0;var vv=window.visualViewport,h=vv?vv.height:innerHeight,r=e.getBoundingClientRect(),lim=h-cut-16;if(r.bottom>lim){var by=Math.min(r.bottom-lim,Math.max(0,r.top-16));(document.scrollingElement||document.documentElement).scrollBy(0,by);return 1}return 0}catch(x){return 0}})"""

    /** R101: the keyboard was put away with B: the box lets go, so its own focus ring doesn't sit inside Thimble's frame. */
    const val LEAVE_FIELD = """(function(x){try{var e=document.activeElement;if(e&&e!==document.body&&e.blur)e.blur();return 1}catch(_){return 0}})"""
    /** R105: the page's best icon for the tab pill: the biggest declared PNG/ICO up to 256 px, touch icons first. */
    /** R120: what is at the top of the screen, to find the same spot again later: its words, its heading, and how far down it sat. */
    const val MARK_GET = """(function(){try{var vh=innerHeight,y0=vh*0.12,el=null,xs=[0.3,0.5,0.7,0.15],N=function(s){return(s||'').replace(/\s+/g,' ').trim()};var ys=[0.12,0.22,0.34,0.46];for(var yi=0;yi<ys.length&&!el;yi++)for(var i=0;i<xs.length&&!el;i++){var e=document.elementFromPoint(innerWidth*xs[i],vh*ys[yi]);while(e&&e!==document.body&&e!==document.documentElement){var d=getComputedStyle(e).display;if(e.textContent.length<20000&&N(e.textContent).length>=12&&d!=='inline'&&d!=='contents'){el=e;break}e=e.parentElement}}var t='',f='',off=0;if(el){var r=el.getBoundingClientRect();if(r.height<vh*1.5){t=N(el.textContent).slice(0,90);off=r.top;var w=document.createTreeWalker(el,NodeFilter.SHOW_TEXT),n;while(n=w.nextNode()){var dd=N(n.data);if(dd){f=dd.slice(0,60);var rg=document.createRange();rg.selectNodeContents(n);var q=rg.getClientRects();if(q.length)off=q[0].top;break}}}}var H=document.querySelectorAll('h1,h2,h3,h4,h5,h6'),h='',ho=0;for(var j=0;j<H.length;j++){var hr=H[j].getBoundingClientRect();if(hr.height>0&&hr.top<=y0+4){h=N(H[j].textContent).slice(0,90);ho=hr.top}}return{t:t,f:f,off:off,h:h,ho:ho}}catch(e){return null}})"""

    /** R120: finds a marked spot again by its words (then its heading). The page position to scroll to, in page units, or -1. */
    const val MARK_FIND = """(function(j){try{var o=JSON.parse(j),t=o.t||'',off=+o.off||0,f=o.f||'',h=o.h||'',ho=+o.ho||0,N=function(s){return(s||'').replace(/\s+/g,' ').trim()},k=t.slice(0,40);if(f&&k.length>=12){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT),n,c=0;while((n=w.nextNode())&&c<400){var d=n.data;if(d.length<f.length)continue;d=N(d);if(d.indexOf(f)!==0)continue;c++;var e=n.parentElement;while(e&&e!==document.body){var x=e.textContent;if(x.length>4000)break;if(N(x).indexOf(k)===0){var rg=document.createRange();rg.selectNodeContents(n);var q=rg.getClientRects();if(q.length)return[q[0].top+scrollY-off,scrollY];break}e=e.parentElement}}}if(h){var H=document.querySelectorAll('h1,h2,h3,h4,h5,h6');for(var j=0;j<H.length;j++){if(N(H[j].textContent).slice(0,90)===h){var hr=H[j].getBoundingClientRect();if(hr.height>0)return[hr.top+scrollY-ho,scrollY]}}}return -1}catch(e){return -1}})"""

    const val ICON = """(function(x){try{var best=null,bs=-1,L=document.querySelectorAll('link[rel~="icon"],link[rel="apple-touch-icon"],link[rel="apple-touch-icon-precomposed"]');for(var i=0;i<L.length;i++){var l=L[i],h=l.href;if(!h||/\.svg(\?|$)/i.test(h)||/^data:image\/svg/i.test(h))continue;var s=0,m=(l.getAttribute('sizes')||'').match(/(\d+)x/);if(m)s=+m[1];else if(/apple/i.test(l.rel))s=180;else s=16;if(s>bs&&s<=256){bs=s;best=h}}return best}catch(e){return null}})"""
    private val all = mapOf("MARK_GET" to MARK_GET, "MARK_FIND" to MARK_FIND, "ICON" to ICON, "LEAVE_FIELD" to LEAVE_FIELD, "KEEP_FIELD" to KEEP_FIELD, "FIND" to FIND, "FIND_SIDE" to FIND_SIDE, "TRACK" to TRACK, "INNER_SCROLL" to INNER_SCROLL,
        "LATCH" to LATCH, "INNER_VEL" to INNER_VEL, "FOCUS_SLIDER" to FOCUS_SLIDER, "PAGE_SIZE" to PAGE_SIZE, "VIDEO_DO" to VIDEO_DO)
    fun text(name: String) = all.getValue(name)
}
