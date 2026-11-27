(function(i,g){var W=window;W.__labTrack=[i,g];if(W.__labTrk||i<0)return;W.__labTrk=1;var last=null;
var f=function(){var t=W.__labTrack,E=W.__labEls;if(!t||t[0]<0||!E||W.__labGen!==t[1]||!W.__labBox){W.__labTrk=0;return;}
if(last===null||last[0]!==t[0]){last=[t[0],(W.__labBase&&W.__labBase[t[0]])||''];}
var e=E[t[0]],b=(e&&e.isConnected)?W.__labBox(e):null,o=W.__labOff&&W.__labOff[t[0]];if(b&&o)b=[Math.round((b[0]+o[0])*10)/10,Math.round((b[3]+o[1])*10)/10,Math.round((b[0]+o[2])*10)/10,Math.round((b[3]+o[3])*10)/10];var k=b?b.join(','):'gone';
if(k!==last[1]){last[1]=k;try{if(b)LabBridge.moved(t[1],t[0],b[0],b[1],b[2],b[3]);else LabBridge.moved(t[1],t[0],0,0,0,0);}catch(x){}}
if(k==='gone'){W.__labTrk=0;return;}
requestAnimationFrame(f);};requestAnimationFrame(f);})