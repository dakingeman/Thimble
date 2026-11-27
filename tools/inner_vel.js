(function(vx,vy){var W=window;W.__labV=[vx,vy,performance.now()];if(W.__labRun)return;var n=W.__labLatch;if(!n||!n.isConnected||(!vx&&!vy))return;
W.__labRun=1;var last=performance.now(),ax=0,ay=0,d=W.devicePixelRatio||1;
var f=function(t){var v=W.__labV,m=W.__labLatch;if(!m||!m.isConnected||(!v[0]&&!v[1])||performance.now()-v[2]>250){W.__labRun=0;return;}
var dt=Math.max(0,Math.min((t-last)/1000,0.05));last=t;ax+=v[0]*dt;ay+=v[1]*dt;var ix=Math.round(ax*d)/d,iy=Math.round(ay*d)/d;
if(ix){m.scrollLeft+=ix;ax-=ix;}if(iy){m.scrollTop+=iy;ay-=iy;}requestAnimationFrame(f);};requestAnimationFrame(f);})