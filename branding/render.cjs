const fs = require('node:fs');
const {Resvg} = require('@resvg/resvg-js');
process.chdir(__dirname);
const res = '../smarttubetv/src/ststable/res/mipmap-nodpi';
const svg = (w,h,content) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">${content}</svg>`;
const fold='<path d="M56 355V673Q56 835 200 875V355Z" fill="url(#side)"/><path d="M200 648L438 886H269Q232 886 200 875Z" fill="url(#shadow)"/>';
const mark='<defs><clipPath id="crop"><rect x="56" y="138" width="912" height="748" rx="213"/></clipPath><linearGradient id="shadow" x1="0" y1="1" x2=".74" y2=".26"><stop stop-color="#660009"/><stop offset="1" stop-color="#e90714"/></linearGradient><linearGradient id="side" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#ff0614"/><stop offset="1" stop-color="#d90009"/></linearGradient></defs><g clip-path="url(#crop)"><rect width="1024" height="1024" fill="#ff0614"/>'+fold+'<g transform="rotate(180 512 512)">'+fold+'</g></g>'+'<path d="M277 310H756L824 378V638Q824 714 746 714H266L200 648V386Q200 310 277 310Z" fill="#09090b"/><path d="M398 385Q398 343 435 365L648 492Q681 512 648 532L435 659Q398 681 398 639Z" fill="#fff"/>';
const u='<path d="M0 26H16V81Q16 94 27 83V26H43V100H30L29 93Q23 102 13 102Q0 102 0 85Z"/>';
const letters='<path d="M0 0H18L28 44L38 0H55L36 65V100H19V65Z"/><path d="M48 50Q48 24 70 24Q92 24 92 50V76Q92 102 70 102Q48 102 48 76ZM64 47V79Q64 90 70 90Q76 90 76 79V47Q76 36 70 36Q64 36 64 47Z"/><g transform="translate(99)">'+u+'</g><path d="M150 26H163L164 37Q169 23 181 25L180 42Q166 40 166 51V100H150Z"/><path d="M184 0H237V15H219V100H202V15H184Z"/><g transform="translate(231)">'+u+'</g><path d="M282 0H298V32Q303 24 312 24Q326 24 326 49V77Q326 102 311 102Q302 102 296 93L295 100H282ZM298 41V85Q310 97 310 78V48Q310 31 298 41Z"/><path d="M332 51Q332 24 354 24Q375 24 375 48V68H348V78Q348 90 354 90Q361 90 361 77L375 78Q375 102 354 102Q332 102 332 76ZM348 57H360V47Q360 36 354 36Q348 36 348 47Z"/>';
const icon = svg(1024,1024,'<rect width="1024" height="1024" rx="231" fill="#09090b"/>'+mark);
const plain = svg(1024,1024,mark);
const lockup = `<g transform="translate(96 60) scale(.39)">${mark}</g><g transform="translate(545 155) scale(2.09)" fill="white" fill-rule="evenodd">${letters}</g>`;
const header = svg(1440,520,'<rect width="1440" height="520" fill="#0c0c0f"/>'+lockup);
const banner = svg(1280,720,`<rect width="1280" height="720" fill="#0c0c0f"/><g transform="translate(0 129) scale(.88889)">${lockup}</g>`);
const wordmark = svg(1240,312,`<g transform="translate(-110 -104)">${lockup}</g>`);
const render = (source, width) => new Resvg(source,{fitTo:{mode:'width',value:width}}).render().asPng();
for (const [name,source,width] of [['icon',icon,1024],['mark',plain,1024],['banner',banner,1280],['header',header,1440]]) {
 fs.writeFileSync(name+'.svg',source);
 fs.writeFileSync(name+'.png',render(source,width));
}
fs.writeFileSync('../smarttubetv/src/main/res/mipmap-nodpi/yourtube_wordmark.png',render(wordmark,744));
for (const file of ['app_icon','app_icon_alt']) fs.writeFileSync(res+'/'+file+'.png',render(icon,512));
fs.writeFileSync(res+'-v30/app_icon.png',render(icon,512));
fs.writeFileSync(res+'/app_logo.png',render(plain,512));
fs.writeFileSync(res+'/app_banner.png',render(banner,640));
for(const mode of ['grey','red']) {
 const layer = mode === 'grey' ? mark.replaceAll('#ff0614','#c1c1c5').replaceAll('#d90009','#a5a5a9').replaceAll('#660009','#515155').replaceAll('#e90714','#b8b8bd') : mark;
 fs.writeFileSync(res+'/app_logo_semi_'+mode+'.png',render(svg(1024,1024,'<g opacity=".65">'+layer+'</g>'),180));
}
fs.writeFileSync('preview.png',render(svg(1560,552,`<rect width="1560" height="552" fill="#232328"/><g transform="translate(40 40) scale(.4609375)">${icon}</g><g transform="translate(585 13) scale(.73)">${banner.replaceAll('id="','id="b').replaceAll('url(#','url(#b')}</g>`),1170));
