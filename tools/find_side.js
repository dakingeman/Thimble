(function(px,py,right){try{var W=window,vv=W.visualViewport,vw=vv?vv.width:innerWidth,vh=vv?vv.height:innerHeight,ox=vv?vv.offsetLeft:0,oy=vv?vv.offsetTop:0,best=null,bd=1e9,y=py+oy;
(function walk(root,depth){var all=root.querySelectorAll('*');for(var j=0;j<all.length;j++){var n=all[j];
if(n.clientWidth>120&&n.scrollWidth>n.clientWidth+8){var cs=getComputedStyle(n);
if((cs.overflowX==='auto'||cs.overflowX==='scroll')&&(right?n.scrollLeft<n.scrollWidth-n.clientWidth-1:n.scrollLeft>0.5)){var g=n.getBoundingClientRect();
if(g.bottom>oy+8&&g.top<oy+vh-8&&g.right>ox+8&&g.left<ox+vw-8){var d=y<g.top?g.top-y:(y>g.bottom?y-g.bottom:0);if(d<bd){bd=d;best=n;}}}}
if(depth<3&&n.shadowRoot)walk(n.shadowRoot,depth+1);}})(document,0);
if(best){W.__labLatch=best;return 1;}return 0;}catch(err){return 0;}})