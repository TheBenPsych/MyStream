/* Glowfin web: the sea friends, the same 8 animals and 8 colours as the TV and phone app. Calm redesign batch 3
   (Ben's pick "Sea friends, detailed", 2026-12-02): hand-drawn with detail (fin rays and scales, whale spout and
   grooves, octopus suckers, frilled jellyfish, turtle shell plates, crab eye stalks, puffer spikes, dotted
   starfish), bright colours, no cheeks and no bubbles. B.seaPic(animal, colour) gives the picture as an SVG;
   colour -1 is the Kids rainbow. Everything sits in one closure: the web scripts share one scope. */
(() => {

const COL=[['#a55be0','#1fa8e6'],['#1fa8e6','#3fe0e8'],['#3fe0e8','#2bb88f'],['#e05bb5','#a55be0'],['#f0a04b','#e0605b'],['#5fd08a','#1fa8e6'],['#6c6fe8','#a55be0'],['#7b86b8','#3a4270']];
const KIDS=8, RAIN=['#f0a04b','#e05bb5','#a55be0','#3fe0e8'];
function mix(h,t,k){var a=parseInt(h.slice(1),16),b=parseInt(t.slice(1),16);function c(x,y){return Math.round(x+(y-x)*k)}return '#'+((1<<24)+(c(a>>16,b>>16)<<16)+(c((a>>8)&255,(b>>8)&255)<<8)+c(a&255,b&255)).toString(16).slice(1)}
let gid=0;
/* an eye looking slightly forward, with two shines */
function eye(x,y,r,ink){return '<ellipse cx="'+x+'" cy="'+y+'" rx="'+r+'" ry="'+(r*1.12)+'" fill="'+(ink||'#1a1d33')+'"/><circle cx="'+(x+r*.32)+'" cy="'+(y-r*.38)+'" r="'+(r*.42)+'" fill="#fff"/><circle cx="'+(x-r*.35)+'" cy="'+(y+r*.38)+'" r="'+(r*.17)+'" fill="#fff" opacity=".8"/>'}
var D=[];
/* 0 Fish */
D.push(function(id,dk,lt,col){return ''+
 '<path d="M70 52 L88 36 Q92 35 91 40 L86 52 L91 64 Q92 69 88 68Z" fill="url(#'+id+'fn)"/>'+
 '<path d="M74 50 L88 40 M75 52 L89 52 M74 54 L88 64" stroke="'+dk+'" stroke-width="1" opacity=".35" stroke-linecap="round"/>'+
 '<path d="M38 34 Q48 18 64 30 L60 38Z" fill="url(#'+id+'fn)"/><path d="M45 31 L49 22 M52 32 L57 24" stroke="'+dk+'" stroke-width=".9" opacity=".3" stroke-linecap="round"/>'+
 '<path d="M46 68 Q52 80 62 70Z" fill="url(#'+id+'fn)"/>'+
 '<path d="M14 52 C14 38 30 30 46 30 C62 30 74 40 76 52 C74 64 62 72 46 72 C30 72 14 66 14 52Z" fill="url(#'+id+'bd)"/>'+
 '<path d="M18 58 C26 68 44 72 62 66 C48 66 30 64 18 58Z" fill="#fff" opacity=".7"/>'+
 '<path d="M36 36 Q30 52 36 66" fill="none" stroke="'+dk+'" stroke-width="1.6" opacity=".35" stroke-linecap="round"/>'+
 '<g fill="none" stroke="'+dk+'" stroke-width="1" opacity=".22"><path d="M44 40 q4 4 8 0 M52 40 q4 4 8 0 M48 47 q4 4 8 0 M56 47 q4 4 8 0 M44 54 q4 4 8 0 M52 54 q4 4 8 0 M60 54 q4 4 8 0 M48 61 q4 4 8 0"/></g>'+
 '<path d="M44 52 Q50 50 52 56 Q46 58 44 52Z" fill="url(#'+id+'fn)" opacity=".9"/>'+
 eye(26,46,4.4)+'<path d="M17 55 q3 2.4 6 0.4" fill="none" stroke="#1a1d33" stroke-width="1.5" stroke-linecap="round"/>'+
 '<path d="M24 36 C30 32 40 31 46 32" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" opacity=".9"/>'});
/* 1 Whale */
D.push(function(id,dk,lt,col){return ''+
 '<path d="M44 30 Q44 22 44 18 M44 20 Q38 12 31 14 M44 20 Q50 12 57 14" fill="none" stroke="#fff" stroke-width="2.6" stroke-linecap="round" opacity=".9"/><circle cx="30" cy="11" r="1.6" fill="#fff" opacity=".8"/><circle cx="58" cy="11" r="1.6" fill="#fff" opacity=".8"/><circle cx="44" cy="12" r="1.4" fill="#fff" opacity=".7"/>'+
 '<path d="M76 56 L88 42 Q94 40 92 47 L89 54 Q96 60 92 64 Q88 66 84 62 L76 62Z" fill="url(#'+id+'fn)"/>'+
 '<path d="M10 56 C10 40 26 32 44 32 C62 32 78 42 80 56 C80 70 64 78 44 78 C24 78 10 70 10 56Z" fill="url(#'+id+'bd)"/>'+
 '<path d="M12 62 C18 74 40 80 66 72 C72 70 76 66 78 62 C64 70 34 72 12 62Z" fill="'+lt+'" opacity=".55"/>'+
 '<g stroke="'+dk+'" stroke-width="1" opacity=".3" stroke-linecap="round"><path d="M20 68 Q36 74 54 72 M18 64 Q36 70 58 68 M24 72 Q38 76 50 75"/></g>'+
 '<path d="M44 62 Q54 74 64 60 Q56 64 44 62Z" fill="url(#'+id+'fn)"/>'+
 eye(26,52,4)+'<path d="M15 60 q5 3.4 10 0.6" fill="none" stroke="#1a1d33" stroke-width="1.5" stroke-linecap="round"/>'+
 '<path d="M24 38 C32 34 44 34 52 35" fill="none" stroke="#fff" stroke-width="2.4" stroke-linecap="round"/>'});
/* 2 Octopus */
D.push(function(id,dk,lt,col){var t='';
 [['M34 58 C26 66 18 70 18 78 C18 84 26 84 26 78',3],['M42 62 C38 72 34 78 38 84 C41 88 46 84 43 80',3],['M50 63 C50 74 48 80 52 86 C55 89 59 85 55 82',3],['M58 62 C62 72 66 78 62 84 C59 88 54 84 57 80',3],['M66 58 C74 66 82 70 82 78 C82 84 74 84 74 78',3]].forEach(function(p){t+='<path d="'+p[0]+'" fill="none" stroke="url(#'+id+'bd)" stroke-width="7.5" stroke-linecap="round"/>'});
 var cups='';[[22,77],[25,72],[41,78],[44,72],[53,80],[52,73],[59,78],[56,72],[78,77],[75,72]].forEach(function(c){cups+='<circle cx="'+c[0]+'" cy="'+c[1]+'" r="1.2" fill="'+dk+'" opacity=".35"/>'});
 return t+cups+
 '<path d="M24 46 C24 28 36 18 50 18 C64 18 76 28 76 46 C76 58 66 64 50 64 C34 64 24 58 24 46Z" fill="url(#'+id+'bd)"/>'+
 '<circle cx="62" cy="30" r="3" fill="'+lt+'" opacity=".45"/><circle cx="68" cy="38" r="2" fill="'+lt+'" opacity=".4"/><circle cx="57" cy="24" r="1.6" fill="'+lt+'" opacity=".4"/>'+
 '<path d="M32 28 C36 22 44 20 48 20" fill="none" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/>'+
 eye(40,44,4.4)+eye(60,44,4.4)+'<path d="M46 53 q4 3 8 0" fill="none" stroke="#1a1d33" stroke-width="1.6" stroke-linecap="round"/>'});
/* 3 Jellyfish */
D.push(function(id,dk,lt,col){var t='';
 [['M34 54 C30 64 38 70 33 80 C30 86 34 90 36 92',.7,2.2],['M42 56 C40 66 46 74 42 84',.55,1.6],['M50 56 C52 66 46 74 50 86 C52 92 50 96 50 98',.8,2.4],['M58 56 C60 66 54 74 58 84',.55,1.6],['M66 54 C70 64 62 70 67 80 C70 86 66 90 64 92',.7,2.2]].forEach(function(p){t+='<path d="'+p[0]+'" fill="none" stroke="#fff" stroke-width="'+p[2]+'" stroke-linecap="round" opacity="'+p[1]+'"/>'});
 return t+
 '<path d="M38 56 C36 64 42 68 40 74 M62 56 C64 64 58 68 60 74" fill="none" stroke="'+lt+'" stroke-width="4" stroke-linecap="round" opacity=".8"/>'+
 '<path d="M22 50 C22 30 34 18 50 18 C66 18 78 30 78 50 Q74 56 68 52 Q62 58 56 53 Q50 59 44 53 Q38 58 32 52 Q26 56 22 50Z" fill="url(#'+id+'bd)" opacity=".96"/>'+
 '<path d="M30 44 Q50 34 70 44" fill="none" stroke="'+lt+'" stroke-width="1.4" opacity=".6"/><path d="M36 30 Q50 24 64 30" fill="none" stroke="'+lt+'" stroke-width="1.2" opacity=".45"/>'+
 '<path d="M30 30 C34 24 42 21 48 21" fill="none" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/>'+
 eye(42,41,3.8)+eye(58,41,3.8)+'<path d="M47 48 q3 2.4 6 0" fill="none" stroke="#1a1d33" stroke-width="1.5" stroke-linecap="round"/>'});
/* 4 Turtle */
D.push(function(id,dk,lt,col){var sh=mix(col,'#ffffff',.5);return ''+
 '<path d="M26 64 C18 66 14 72 18 74 C24 76 30 70 32 66Z M64 66 C68 74 76 76 80 72 C82 68 74 64 68 62Z M30 52 C20 46 16 50 18 54 C22 58 28 56 32 56Z" fill="url(#'+id+'bd)"/>'+
 '<path d="M68 52 C74 44 82 42 88 46 C92 50 90 58 84 60 C78 62 72 58 68 56Z" fill="url(#'+id+'bd)"/>'+
 eye(82,50,3.4)+'<path d="M84 56 q2.6 1.2 4.6 -0.8" fill="none" stroke="#1a1d33" stroke-width="1.3" stroke-linecap="round"/>'+
 '<path d="M22 62 C22 42 36 30 50 30 C64 30 76 42 76 60 C70 66 30 68 22 62Z" fill="'+sh+'"/>'+
 '<path d="M22 62 C30 68 70 66 76 60 L76 63 C70 70 30 72 22 66Z" fill="url(#'+id+'bd)"/>'+
 '<g fill="none" stroke="'+dk+'" stroke-width="1.6" opacity=".55" stroke-linejoin="round"><path d="M42 36 L58 36 L62 46 L50 52 L38 46Z"/><path d="M38 46 L28 50 M62 46 L72 50 M50 52 L50 62 M42 36 L36 32 M58 36 L64 32 M38 46 L34 60 M62 46 L66 60"/></g>'+
 '<path d="M44 40 L56 40 L58 45 L50 48 L42 45Z" fill="#fff" opacity=".22"/>'+
 '<path d="M32 40 C38 33 46 31 52 31" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" opacity=".7"/>'+
 '<circle cx="84" cy="44" r="1" fill="'+dk+'" opacity=".3"/><circle cx="78" cy="58" r="1" fill="'+dk+'" opacity=".3"/>'});
/* 5 Crab */
D.push(function(id,dk,lt,col){return ''+
 '<g fill="none" stroke="url(#'+id+'fn)" stroke-width="3.6" stroke-linecap="round" stroke-linejoin="round"><path d="M30 62 L20 66 L16 74 M32 66 L24 72 L22 80 M70 62 L80 66 L84 74 M68 66 L76 72 L78 80"/><path d="M32 54 L22 46 L18 38 M68 54 L78 46 L82 38"/></g>'+
 '<path d="M10 30 C10 22 18 18 24 22 L20 30 L28 28 C28 36 20 40 14 38 C11 36 10 33 10 30Z" fill="url(#'+id+'bd)"/><path d="M90 30 C90 22 82 18 76 22 L80 30 L72 28 C72 36 80 40 86 38 C89 36 90 33 90 30Z" fill="url(#'+id+'bd)"/>'+
 '<path d="M40 44 L38 32 M60 44 L62 32" stroke="url(#'+id+'fn)" stroke-width="3" stroke-linecap="round"/>'+
 eye(38,30,4)+eye(62,30,4)+
 '<path d="M24 56 C24 44 36 40 50 40 C64 40 76 44 76 56 C76 66 64 70 50 70 C36 70 24 66 24 56Z" fill="url(#'+id+'bd)"/>'+
 '<path d="M28 60 C36 68 64 68 72 60 C64 64 36 64 28 60Z" fill="'+lt+'" opacity=".5"/>'+
 '<circle cx="40" cy="50" r="1.4" fill="'+dk+'" opacity=".3"/><circle cx="60" cy="50" r="1.4" fill="'+dk+'" opacity=".3"/><circle cx="50" cy="47" r="1.2" fill="'+dk+'" opacity=".25"/>'+
 '<path d="M45 58 q5 3.4 10 0" fill="none" stroke="#1a1d33" stroke-width="1.6" stroke-linecap="round"/>'+
 '<path d="M32 46 C38 42 46 41 50 41" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round"/>'});
/* 6 Puffer */
D.push(function(id,dk,lt,col){var sp='';for(var k=0;k<16;k++){var a=k/16*Math.PI*2,x1=50+Math.cos(a)*29,y1=52+Math.sin(a)*27,x2=50+Math.cos(a)*36,y2=52+Math.sin(a)*34;sp+='<path d="M'+(x1+Math.cos(a+1.57)*2.4).toFixed(1)+' '+(y1+Math.sin(a+1.57)*2.4).toFixed(1)+' L'+x2.toFixed(1)+' '+y2.toFixed(1)+' L'+(x1-Math.cos(a+1.57)*2.4).toFixed(1)+' '+(y1-Math.sin(a+1.57)*2.4).toFixed(1)+'Z" fill="url(#'+id+'fn)"/>'}
 return sp+'<path d="M78 52 L90 44 Q92 52 90 60Z" fill="url(#'+id+'fn)"/>'+
 '<circle cx="50" cy="52" r="30" fill="url(#'+id+'bd)"/>'+
 '<path d="M24 60 C30 76 64 82 76 64 C66 72 36 72 24 60Z" fill="'+lt+'" opacity=".45"/>'+
 '<g fill="'+dk+'" opacity=".22"><circle cx="58" cy="36" r="1.5"/><circle cx="66" cy="44" r="1.5"/><circle cx="62" cy="66" r="1.5"/><circle cx="70" cy="58" r="1.5"/><circle cx="36" cy="68" r="1.5"/></g>'+
 '<path d="M56 54 Q64 52 66 60 Q58 62 56 54Z" fill="url(#'+id+'fn)"/>'+
 eye(40,46,4.6)+eye(56,44,3.6)+'<ellipse cx="46" cy="60" rx="3.4" ry="2.6" fill="#1a1d33"/>'+
 '<path d="M30 38 C34 30 42 26 48 26" fill="none" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/>'});
/* 7 Starfish */
D.push(function(id,dk,lt,col){var pts=[];for(var k=0;k<10;k++){var r=k%2?15:36,a=-Math.PI/2+k*Math.PI/5;pts.push([50+Math.cos(a)*r,54+Math.sin(a)*r])}
 var d='M'+pts.map(function(p){return p[0].toFixed(1)+' '+p[1].toFixed(1)}).join(' L')+'Z';
 var d2='';for(var q=0;q<5;q++){var b=-Math.PI/2+q*Math.PI*2/5;for(var j=1;j<4;j++){d2+='<circle cx="'+(50+Math.cos(b)*(8+j*7)).toFixed(1)+'" cy="'+(54+Math.sin(b)*(8+j*7)).toFixed(1)+'" r="'+(1.8-j*.3).toFixed(1)+'" fill="'+dk+'" opacity=".3"/>'}}
 return '<path d="'+d+'" fill="url(#'+id+'bd)" stroke="url(#'+id+'bd)" stroke-width="7" stroke-linejoin="round"/>'+
  '<path d="'+d+'" fill="none" stroke="'+lt+'" stroke-width="1.2" stroke-linejoin="round" opacity=".5"/>'+d2+
  eye(43,52,3.8)+eye(57,52,3.8)+'<path d="M46 60 q4 3 8 0" fill="none" stroke="#1a1d33" stroke-width="1.6" stroke-linecap="round"/>'});
const KEYS=['fish','whale','octopus','jelly','turtle','crab','puffer','star'];
const LABEL={fish:'Fish',whale:'Whale',octopus:'Octopus',jelly:'Jellyfish',turtle:'Turtle',crab:'Crab',puffer:'Puffer',star:'Starfish'};

/* One picture: the animal in white fading into soft tints of the colour, on a bright gradient of that colour,
   a soft light from the top left and a faint shadow under it */
function pic(i,ci){
 const id='seaf'+(++gid), a=ci===KIDS?'#a55be0':COL[ci][0];
 const back=ci===KIDS?RAIN.map(c=>mix(c,'#000000',.28)):[mix(COL[ci][0],'#000000',.28),mix(COL[ci][1],'#000000',.06)];
 return '<defs><linearGradient id="'+id+'bg" x1="0" y1="1" x2="1" y2="0">'+back.map((c,j)=>'<stop offset="'+(j/(back.length-1))+'" stop-color="'+c+'"/>').join('')+'</linearGradient>'+
  '<radialGradient id="'+id+'lt" cx=".35" cy=".2" r=".75"><stop offset="0" stop-color="#fff" stop-opacity=".28"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>'+
  '<linearGradient id="'+id+'bd" x1=".2" y1="0" x2=".6" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset=".55" stop-color="'+mix(a,'#ffffff',.86)+'"/><stop offset="1" stop-color="'+mix(a,'#ffffff',.62)+'"/></linearGradient>'+
  '<linearGradient id="'+id+'fn" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="'+mix(a,'#ffffff',.7)+'"/><stop offset="1" stop-color="'+mix(a,'#ffffff',.42)+'"/></linearGradient>'+
  '<clipPath id="'+id+'c"><circle cx="50" cy="50" r="50"/></clipPath></defs>'+
  '<g clip-path="url(#'+id+'c)"><rect width="100" height="100" fill="url(#'+id+'bg)"/><rect width="100" height="100" fill="url(#'+id+'lt)"/>'+
  '<ellipse cx="50" cy="86" rx="30" ry="5" fill="#000" opacity=".16"/>'+
  D[i](id,mix(a,'#000000',.15),mix(a,'#ffffff',.35),a)+'</g>';
}

  B.SEA_KEYS = KEYS;
  B.SEA_LABEL = LABEL;
  B.SEA_COLOURS = COL;
  B.seaPic = (animal, colour) => {
    const i = ((animal % 8) + 8) % 8;
    const ci = colour === -1 ? KIDS : ((colour % 8) + 8) % 8;
    return `<svg class="sea" viewBox="0 0 100 100" aria-hidden="true">${pic(i, ci)}</svg>`;
  };
})();
