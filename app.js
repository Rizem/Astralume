'use strict';
const $=id=>document.getElementById(id), all=selector=>[...document.querySelectorAll(selector)];
const media=new Proxy({}, {get:(_,name)=>'./assets/'+name+'.webp'});
const icons={star:'M12 2l3 6.4 7 1-5.1 5 1.2 7L12 18l-6.1 3.4 1.2-7L2 9.4l7-1z',layers:'M2 7l10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5',shield:'M12 2q4 3 9 3v6q0 7-9 11-9-4-9-11V5q5 0 9-3M8 12l3 3 5-6',west:'M21 12H3m8-8-8 8 8 8',east:'M3 12h18m-8-8 8 8-8 8',usb:'M8 8V2h8v6M6 8h12v10a4 4 0 0 1-4 4h-4a4 4 0 0 1-4-4zM11 5v.3m2-.3v.3',pc:'M3 4h18v13H3zM8 21h8m-4-4v4',save:'M12 16V3m-5 5 5-5 5 5M5 11H3v10h18V11h-2',compare:'M12 2v20M9 5H3v14h6m6-14h6v14h-6',back:'M9 4l-6 6 6 6M4 10h10a5 5 0 0 1 0 10h-3',house:'M3 11l9-8 9 8v10h-6v-7H9v7H3z',remote:'M9 2h6q2 0 2 2v16q0 2-2 2H9q-2 0-2-2V4q0-2 2-2M10 8a2 2 0 1 0 4 0 2 2 0 1 0-4 0M11 14h2m-2 3h2',left:'M15 5l-7 7 7 7',right:'M9 5l7 7-7 7',get:'M12 3v12m-5-5 5 5 5-5M3 15v4q0 2 2 2h14q2 0 2-2v-4',full:'M9 4H4v5m0 6v5h5m6 0h5v-5m0-6V4h-5',exit:'M4 9h5V4m6 0v5h5m0 6h-5v5m-6 0v-5H4',play:'M6 3l14 9-14 9z',pause:'M8 4v16m8-16v16',close:'M5 5l14 14M5 19L19 5',arrow:'M6 18L18 6M7 6h11v11',sliders:'M3 6h6m4 0h8M3 18h10m4 0h4M9 6a2 2 0 1 0 4 0 2 2 0 1 0-4 0M13 18a2 2 0 1 0 4 0 2 2 0 1 0-4 0',photo:'M5 3h14q2 0 2 2v14q0 2-2 2H5q-2 0-2-2V5q0-2 2-2M3 16l5-5 4 4 3-3 6 6M14 8a1 1 0 1 0 2 0 1 1 0 1 0-2 0',reset:'M3 11a9 9 0 1 1 2 7M3 4v7h7'};
const icon=n=>'<i><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><path d="'+icons[n]+'"/></svg></i>';
all('[data-icon]').forEach(i=>i.outerHTML=icon(i.dataset.icon));
const root=document.documentElement, bg=n=>'url("'+media[n]+'")', set=(k,v)=>root.style.setProperty(k,v);
set('--space',bg('space'));document.querySelector('.logo').src=media.brand;
const themes=['Astra','Atmosphere','Monolith','Dawn','Night','Light'], scenes=['Горизонт','Горизонт OLED','Орбита','Затмение'], names=['YouTube','Кинопоиск','Okko','VLC','Звук','Приложения'];
const hues=['#ff253e','#ff781e','#9a55ff','#ff9a24','#00e9ad','#9dc7ff'], phases=['Авто','Утро','День','Вечер','Ночь','Без адаптации'], tints=['','#ffcf91','#3bbfd2','#ff835b','#303299','transparent'];
const defaults={mode:0,theme:0,scene:0,app:2,glass:true,quality:'Balanced',period:0,cinema:false,own:[null,null]};
let s={...defaults,own:[null,null]}, timer, quiet, touch, picture, suppress=false;
const tags=()=>s.mode?scenes:themes,current=()=>s.mode?s.scene:s.theme, key=i=>s.mode?'idle'+i:'wall'+((i+5)%6);
const pressed=(el,state)=>el.setAttribute('aria-pressed',String(state)),checked=(el,state)=>el.setAttribute('aria-checked',String(state));
function note(t,el=$('notice')){el.textContent=t;el.classList.add('show');clearTimeout(el.t);el.t=setTimeout(()=>el.classList.remove('show'),2600)}
function show(id){stop();if(document.body.classList.contains('expanded'))expand();all('#modal section').forEach(el=>el.hidden=el.id!==id);$('modal').showModal();$('modal').scrollTop=0}
$('modal').onclick=e=>{if(e.target===$('modal')){const r=e.target.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)e.target.close()}};
$('done').onclick=$('close').onclick=()=>$('modal').close();
all('.download').forEach(b=>b.onclick=()=>show('install'));$('about').onclick=()=>show('info');
$('adjust').onclick=$('designKey').onclick=()=>show('options');
function rebuild(){
 $('strip').replaceChildren(...tags().map((name,i)=>{
 const b=document.createElement('button'),th=document.createElement('span');th.className='thumb';th.style.backgroundImage=bg(key(i));b.append(th,name);b.onclick=()=>{stop();theme(i)};return b}));
}
function theme(i){if(s.own[s.mode])URL.revokeObjectURL(s.own[s.mode]);s.own[s.mode]=null;if(s.mode)s.scene=i;else s.theme=i;paint()}
function mode(i){stop();menu='';row=1;col=s.app;s.mode=i;rebuild();paint()}
$('home').onclick=()=>mode(0);$('idle').onclick=$('idleKey').onclick=()=>mode(1);
function updateClock(){
 const now=new Date(), d=now.toLocaleDateString('ru-RU',{weekday:'long',day:'numeric',month:'long'});
 document.querySelector('time').textContent=now.toLocaleTimeString('ru-RU',{hour:'2-digit',minute:'2-digit'});
 $('date').textContent=d[0].toUpperCase()+d.slice(1);
 $('nightTime').textContent=document.querySelector('time').textContent;
 $('nightDate').textContent=$('date').textContent;
 if(s.mode)$('clockface').style.transform='translate('+((now.getMinutes()%5-2)*.2)+'%, '+((now.getMinutes()%3-1)*.4)+'%)';else $('clockface').style.transform='';
}
const positions=names.map((name,i)=>{
 const button=document.createElement('button');button.className='tile';button.setAttribute('aria-label',name);
 button.append(new Image(),new Image());for(const im of button.children){im.alt='';im.draggable=false}
 button.onclick=()=>{if(suppress)return;stop();if(remote){row=1;col=i;redrawRemote()}if(i===s.app)note('Демо оформления · '+name,$('pop'));else focusTile(i)};
 $('dock').append(button);return button;
});
function focusTile(i,painting=false){
 s.app=i;const lite=s.quality==='Lite';set('--accent',hues[i]);let end=(257.33333*i+465.33333)/1752*100;
 $('line').style.width=end+'%';$('glow').style.left=(i===5?84:(192+i*257.33333)/19.2)+'%';
 $('glow').style.opacity=i===5?0:s.cinema?.15:lite?.25:s.quality==='Full'?.69:.52;
 positions.forEach((b,n)=>pressed(b,n===i));$('appTitle').textContent=names[i]+'　·　Демо';if(!painting){if(compare)compareView();if(remote){col=i;redrawRemote()}}
}
function paint(){
 const idle=!!s.mode,lite=s.quality==='Lite', glass=s.glass&&!lite,idx=current(),own=s.own[s.mode],astra=!idle&&idx===0&&!own;
 const hr=new Date().getHours(),time=s.period||(hr<6?4:hr<11?1:hr<17?2:hr<22?3:4);
 set('--speed',lite?'0ms':s.quality==='Full'?'315ms':'220ms');
 document.querySelector('.shell').classList.toggle('interior',idle);pressed($('idle'),idle);pressed($('home'),!idle);
 const title=idle?'Время для<br><em>тишины</em><span class="spark">.</span>':'Свет следует<br><em>за вами</em><span class="spark">.</span>';
 if($('title').innerHTML!==title)$('title').innerHTML=title;
 $('lead').textContent=idle?'Часы и погода на большом экране. Выберите одну из четырёх заставок или своё фото.':'Домашний экран для Android TV, Сбер ТВ и SaluteTV с подсветкой в цвет приложения.';
 $('guide').textContent=idle?'Выбрать заставку':'Выбрать приложение';$('styleTitle').textContent=idle?'Заставки':'Оформление';
 $('screen').className=[idle?'idling':'',astra?'astra':'',glass?'glassy':'',s.cinema?'movie':'',time===4&&!lite?'darken':''].join(' ');
 $('screen').setAttribute('aria-label',idle?'Заставка · '+(own?'Своё фото':scenes[idx]):'Демо Astralume · '+(own?'Своё фото':themes[idx]));
 const pic=own||key(idx);
 if(picture!==pic){
  picture=pic;$('back').style.backgroundImage=own?'url("'+own+'")':bg(pic);
  if(!lite&&!matchMedia('(prefers-reduced-motion:reduce)').matches)$('back').animate([{opacity:.4},{opacity:1}],{duration:400});
 }
 $('back').style.backgroundSize=astra?'100% 72.592%':own?'cover':'100% 100%';
 $('back').style.backgroundPosition=astra?'50% 40%':!idle&&!own&&idx===1?'center -5.73cqw':'center';
 $('back').style.filter=own?'brightness(.64)':'none';
 $('sun').style.background=lite||time===5?'none':'radial-gradient(ellipse 56% 85% at 65% 22%,'+tints[time]+',transparent)';
 $('sun').style.opacity=astra?.14:time===2?.16:.34;
 $('launch').style.backgroundImage=bg((s.cinema?'cinema':'ui')+Number(glass));$('clockface').style.backgroundImage=idle?bg('clock'):'none';
 $('labelTheme').textContent=s.own[0]?'Моё фото':themes[s.theme];$('labelScene').textContent=s.own[1]?'Моё фото':scenes[s.scene];
 $('glass').disabled=lite;checked($('glass'),glass);$('glass').title=lite?'В Lite стекло отключено':'Переключить стекло';
 $('profile').value=s.quality;checked($('film'),s.cinema);$('filmKey').setAttribute('aria-pressed',String(s.cinema));
 positions.forEach((button,i)=>[...button.children].forEach((img,n)=>{const k='t'+Number(glass)+i+n;if(img.dataset.src!==k){img.src=media[k];img.dataset.src=k}}));
 all('#strip button').forEach((b,i)=>pressed(b,idx===i&&!own));all('#periods button').forEach((b,i)=>pressed(b,i===s.period));
 $('photo').innerHTML=icon('photo')+(own?'Сменить фото':idle?'Своё фото':'Свои обои');
 focusTile(s.app,true);compareView();redrawRemote();if(idle)set('--accent',['#6ea0fd','#39568b','#716dee','#e9aa6e'][idx]);updateClock();
}
phases.forEach((text,i)=>{const b=document.createElement('button');b.textContent=text;b.onclick=()=>{s.period=i;paint();$('modal').close();note(text)};$('periods').append(b)});
function step(delta){stop();if(remote&&!s.mode&&(menu||row!==1)){remoteKey(delta<0?'left':'right');return}if(s.mode)theme((s.scene+delta+4)%4);else focusTile((s.app+delta+6)%6);activity()}
$('prev').onclick=()=>step(-1);$('next').onclick=()=>step(1);
$('profile').onchange=e=>{s.quality=e.target.value;paint();if(s.quality==='Lite')note('Lite · Стекло и анимация фона отключены')};
function flip(){if(s.quality==='Lite'){note('Для стекла выберите Full или Balanced');return}s.glass=!s.glass;paint()}
$('glass').onclick=flip;
$('filmKey').onclick=$('film').onclick=()=>{s.cinema=!s.cinema;paint();$('modal').close();note(s.cinema?'Кино включено':'Кино выключено',$('pop'))};
function stop(){clearInterval(timer);timer=null;pressed($('loop'),false);$('loop').innerHTML=icon('play')+'Автопоказ'}
$('loop').onclick=()=>{if(timer)return stop();pressed($('loop'),true);$('loop').innerHTML=icon('pause')+'Пауза';timer=setInterval(()=>theme((current()+1)%tags().length),3800)};
$('reset').onclick=()=>{if(remote)showRemote(false);compare=false;$('range').value='50';if(location.hash)history.replaceState(null,'',location.pathname);for(const url of s.own)if(url)URL.revokeObjectURL(url);s={...defaults,own:[null,null]};mode(0)};
$('choose').onclick=$('photo').onclick=()=>{stop();$('modal').close();$('file').click()};
$('file').onchange=async e=>{
 const file=e.target.files[0],m=s.mode;e.target.value='';if(!file)return;
 if(file.size>20*1024*1024||!['image/jpeg','image/png','image/webp'].includes(file.type))return note('Выберите JPG, PNG или WebP до 20 МБ');
 const url=URL.createObjectURL(file),im=new Image();im.src=url;
 try{await im.decode();if(s.own[m])URL.revokeObjectURL(s.own[m]);s.own[m]=url;paint();note('Фото открыто только в этом окне')}catch{URL.revokeObjectURL(url);note('Не удалось открыть фотографию')}
};
function activity(){document.body.classList.add('active');clearTimeout(quiet);quiet=setTimeout(()=>document.body.classList.remove('active'),2600)}
function expand(){if(remote)showRemote(false);
 const state=document.body.classList.toggle('expanded');$('full').title=state?'Выйти из полноэкранного режима':'На весь экран';$('full').setAttribute('aria-label',$('full').title);$('full').innerHTML=icon(state?'exit':'full');
 for(const el of all('header,.copy,#stylePanel,footer,#rest,#benefits,#setup'))el.inert=state;
 $('screen').setAttribute('aria-label',state?'Стрелки влево и вправо переключают плитки, вверх и вниз меняют фон, Esc для выхода':'Демо Astralume');
 if(state){activity();note('↑ ↓ Фон　 ·　 ← → Выбор　 ·　 Esc Выход',$('pop'));$('screen').focus({preventScroll:true})}else $('full').focus({preventScroll:true});
}
$('full').onclick=expand;$('stage').onpointermove=()=>{if(document.body.classList.contains('expanded'))activity()};
$('screen').onpointerdown=e=>{if(compare||menu)return;touch=[e.clientX,e.clientY];suppress=false;activity()};
$('screen').onpointerup=e=>{if(!touch)return;let dx=e.clientX-touch[0],dy=e.clientY-touch[1];touch=null;if(Math.abs(dx)>30&&Math.abs(dx)>Math.abs(dy)){suppress=true;step(dx<0?1:-1);setTimeout(()=>suppress=false,450)}};
document.addEventListener('keydown',e=>{
 if($('modal').open||e.ctrlKey||e.metaKey||e.altKey||['SELECT','INPUT'].includes(e.target.tagName)&&e.key!=='Escape')return;
 if(e.target.closest('.wide,footer'))return arrowNavigation(e);
 if(remote){
 const k={ArrowUp:'up',ArrowDown:'down',ArrowLeft:'left',ArrowRight:'right',Enter:'ok',Escape:'back',Backspace:'back'}[e.key];
 if(k&&!(k==='ok'&&e.target.tagName==='BUTTON'&&!e.target.closest('#remote')&&!e.target.closest('#dock')&&e.target.id!=='remoteToggle')){e.preventDefault();remoteKey(k);return}
 }
 if(e.key==='Escape'&&compare){compare=false;compareView();return}
 if(e.key==='ArrowLeft'||e.key==='ArrowRight'){e.preventDefault();step(e.key==='ArrowLeft'?-1:1);if(e.target.closest('#dock'))positions[s.app].focus({preventScroll:true})}
 if(e.key==='Escape'&&document.body.classList.contains('expanded'))expand();
 if(e.code==='KeyG'&&!s.mode&&!e.repeat)flip();
 if(e.code==='KeyF'&&!e.repeat)expand();
 if(e.code==='KeyI'&&!e.repeat)mode(1-s.mode);
 if((e.key==='ArrowUp'||e.key==='ArrowDown')&&document.body.classList.contains('expanded')){e.preventDefault();theme((current()+(e.key==='ArrowUp'?-1:1)+tags().length)%tags().length)}
});
function sky(){
 const canvas=$('stars'),g=canvas.getContext('2d');let seed=1297;const random=()=>((seed=seed*16807%2147483647)/2147483647);
 canvas.width=1720;canvas.height=930;
 for(let i=0;i<390;i++){const x=random()*1720,y=random()*675,r=random()**4*1.35+.23;g.fillStyle='rgba(165,206,255,'+(.18+random()*.71)+')';g.beginPath();g.arc(x,y,r,0,Math.PI*2);g.fill()}
 if(!matchMedia('(prefers-reduced-motion:reduce)').matches)canvas.animate([{opacity:.25},{opacity:1}],{duration:5600,iterations:Infinity,direction:'alternate'});
}

// Shared settings contain only validated indexes. Photos never leave the tab.
const qualities=['Full','Balanced','Lite'];
function styleCode(){
 return [s.mode,s.theme,s.scene,s.app,+s.glass,qualities.indexOf(s.quality),s.period,+s.cinema].join('');
}
function restore(){
 const code=location.hash.slice(1);
 if(!/^v1-[01][0-5][0-3][0-5][01][0-2][0-5][01]$/.test(code))return false;
 const [view,theme,scene,app,glass,q,period,cinema]=Array.from(code.slice(3),Number);
 s={...defaults,mode:view,theme,scene,app,glass:!!glass,quality:qualities[q],period,cinema:!!cinema,own:[null,null]};
 return true;
}
$('share').onclick=()=>{
 const list=[['Обои',s.own[0]?'Своё фото':themes[s.theme]],['Заставка',s.own[1]?'Своё фото':scenes[s.scene]],['Качество',s.quality],['LumeGlass',s.quality==='Lite'?'Отключён в Lite':s.glass?'Включён':'Выключен'],['Время суток',phases[s.period]],['Кино',s.cinema?'Включено':'Выключено']];
 const url=location.href.split(/[?#]/)[0]+'#v1-'+styleCode();
 $('permalink').value=url;
 $('summary').replaceChildren(...list.flatMap(pair=>pair.map((text,i)=>{const el=document.createElement(i?'dd':'dt');el.textContent=text;return el})));
 $('privacy').textContent=s.own.some(Boolean)?'Личные фото не входят в ссылку. На ТВ добавьте их через «Мои изображения» или Upload.cmd. По ссылке откроются встроенные фоны.':'По ссылке откроются эти же параметры в браузере.';
 $('copyLink').textContent='Скопировать';$('copyLink').onclick=async()=>{try{await navigator.clipboard.writeText(url);$('copyLink').textContent='Скопировано'}catch{$('permalink').select();$('copyLink').textContent='Ссылка выделена'}};
 $('fileSave').onclick=()=>{
 const memo=['Astralume TV 8.2','Откройте «Оформление» и выберите параметры с пульта.','',...list.map(x=>x.join(' — ')),'',$('privacy').textContent,url,'https://github.com/Rizem/Astralume/blob/main/docs/GUIDE.md'].join('\r\n');
 const a=document.createElement('a');a.href=URL.createObjectURL(new Blob(['\ufeff',memo],{type:'text/plain;charset=utf-8'}));a.download='Astralume-'+styleCode()+'.txt';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),2000);
 };show('save');
};
let compare=false,remote=false,row=1,col=2,menu='',cursor=0;
function split(){
 const value=$('range').value+'%';
 $('comparison').style.setProperty('--cut',value);$('screen').style.setProperty('--split',value);
}
$('range').oninput=split;
function compareView(){
 if(s.mode||s.quality==='Lite')compare=false;
 $('comparison').hidden=!compare;$('screen').classList.toggle('comparing',compare);
 pressed($('compare'),compare);
 $('compare').disabled=s.quality==='Lite';$('compare').title=$('compare').disabled?'Для сравнения выберите Full или Balanced':'Передвигайте границу на экране';
 $('launch').inert=compare;
 if(!compare){$('altPane').replaceChildren();return}
 const right=Number(!s.glass);
 $('capL').textContent=s.glass?'LumeGlass':'Без стекла';$('capR').textContent=s.glass?'Без стекла':'LumeGlass';
 const layer=$('launch').cloneNode(true);
 layer.removeAttribute('id');layer.className='copyLayer';layer.setAttribute('aria-hidden','true');layer.inert=true;
 layer.style.backgroundImage=bg((s.cinema?'cinema':'ui')+right);
 layer.querySelectorAll('[id]').forEach(el=>{el.classList.add('cmp-'+el.id);el.removeAttribute('id')});
 layer.querySelectorAll('.tile').forEach((btn,i)=>[...btn.children].forEach((img,n)=>{img.src=media['t'+right+i+n]}));
 $('altPane').classList.toggle('rightGlass',!!right);$('altPane').replaceChildren(layer);split();
}
$('compare').onclick=()=>{stop();if(remote)showRemote(false);compare=!compare;compareView();if(compare){$('range').focus({preventScroll:true});$('stage').scrollIntoView({block:'nearest',behavior:'instant'})}};
const tvLabels=[['Погода','VPN','Громкость','Wi-Fi','Настройки'],names,['VPN','Звук','Источник','Таймер сна'],['Управление','Кино','Интерьер','Оформление']];
const settings=()=>[['Обои',s.own[0]?'Моё фото':themes[s.theme]],['Время суток',phases[s.period]],['Качество',s.quality],['LumeGlass',s.quality==='Lite'?'Недоступно в Lite':s.glass?'Включён':'Выключен'],['Заставка',s.own[1]?'Моё фото':scenes[s.scene]],['Кино',s.cinema?'Включено':'Выключено'],['Интерьер','Часы и погода']];
function choices(){
 if(menu==='Оформление')return settings();
 const values={'Обои':themes,'Качество':qualities,'Время суток':phases,'Заставка':scenes}[menu]||[];
 return values.map(t=>[t,settings().some(([k,v])=>k===menu&&t===v)?'✓':'']);
}
function redrawRemote(){
 const focus=$('focusBox'),drawer=$('drawer');drawer.hidden=!remote||!menu;focus.hidden=!remote||!!menu||!!s.mode||row===1;
 if(!remote)return;
 $('guide').textContent=menu|| (s.mode?'Выбрать заставку':tvLabels[row][col]);
 if(!focus.hidden){
 const [x,y,w,h]=row===0?[[23,16,19,11],[65,3,9,7],[74.4,3,9,7],[83.8,3,5.1,7],[90.2,3,5.3,7]][col]:[4.1+23.1*col,row===2?60.5:79.55,22.4,11.2];
 Object.assign(focus.style,{left:x+'%',top:y+'%',width:w+'%',height:h+'%'});
 }
 if(!menu)return;
 const title=document.createElement('h3');title.textContent=menu;
 drawer.replaceChildren(title,...choices().map(([label,detail],i)=>{
 const b=document.createElement('button'),hint=document.createElement('small');hint.textContent=detail;b.append(label,hint);b.setAttribute('aria-current',String(cursor===i));b.onclick=()=>{cursor=i;remoteKey('ok')};return b;
 }));
}
function showRemote(on){
 stop();remote=on;menu='';row=1;col=s.app;
 if(on)compare=false;
 $('remote').hidden=!on;document.querySelector('.copy').hidden=on;
 document.querySelector('.shell').classList.toggle('using-remote',on);pressed($('remoteToggle'),on);
 paint();if(on&&innerWidth<=780)$('stage').scrollIntoView({block:'start',behavior:'instant'});
}
function setMenu(title,selected=0){menu=title;cursor=selected;redrawRemote()}
function remoteKey(k){
 stop();const d=k==='left'||k==='up'?-1:1;
 if(k==='home'){menu='';row=1;col=s.app;mode(0);return}
 if(k==='menu'){if(s.mode)mode(0);setMenu('Оформление');return}
 if(k==='back'){
 if(menu&&menu!=='Оформление'){setMenu('Оформление',Math.max(0,settings().findIndex(t=>t[0]===menu)));return}
 if(menu){setMenu('');return}
 if(s.mode||row!==1){remoteKey('home');return}
 showRemote(false);return;
 }
 if(menu){
 const list=choices();
 if(k==='left'){remoteKey('back');return}
 if(k==='up'||k==='down'){cursor=(cursor+d+list.length)%list.length;redrawRemote();return}
 const label=list[cursor][0];
 if(menu==='Оформление'){
 if(label==='LumeGlass'){flip();return}
 if(label==='Кино'){s.cinema=!s.cinema;paint();return}
 if(label==='Интерьер'){menu='';mode(1);return}
 setMenu(label,{'Обои':s.theme,'Качество':qualities.indexOf(s.quality),'Время суток':s.period,'Заставка':s.scene}[label]);return;
 }
 const selected=cursor,previous=menu;menu='';
 if(previous==='Заставка'){mode(1);theme(selected);return}
 if(previous==='Обои'){theme(selected);return}
 if(previous==='Качество')s.quality=qualities[selected];
 if(previous==='Время суток')s.period=selected;
 paint();return;
 }
 if(s.mode){if(k==='ok'||k==='up'||k==='down')remoteKey('home');else step(d);return}
 if(k==='up'||k==='down'){row=(row+d+4)%4;col=row===1?s.app:Math.min(col,tvLabels[row].length-1);redrawRemote();return}
 if(k==='left'||k==='right'){
 col=(col+d+tvLabels[row].length)%tvLabels[row].length;
 if(row===1)focusTile(col);redrawRemote();return;
 }
 if(k==='ok'){
 if(row===3){if(col===1){$('filmKey').click();return}if(col===2){mode(1);return}setMenu('Оформление');return}
 if(row===0&&col===4){setMenu('Оформление');return}
 note(tvLabels[row][col]+' · Демо без запуска',$('pop'));
 }
}
$('remoteToggle').onclick=()=>showRemote(!remote);$('hideRemote').onclick=()=>showRemote(false);
all('[data-key]').forEach(button=>button.onclick=()=>remoteKey(button.dataset.key));
window.addEventListener('hashchange',()=>{const prev=s.own;if(restore()){for(const url of prev)if(url)URL.revokeObjectURL(url);showRemote(false);mode(s.mode)}});

// Switch the guide and its download together.
const usbSteps=all('#steps li').map(li=>li.textContent);
const pcSteps=['Скачайте ZIP и распакуйте архив на Windows 10 или 11.','Подключите ПК и ТВ к одной сети. Включите на ТВ отладку по сети.','Запустите Install.cmd, введите IP телевизора и подтвердите запрос на ТВ. После установки отключите отладку.'];
function installation(pc){
 pressed($('pcInstall'),pc);pressed($('usbInstall'),!pc);
 $('steps').replaceChildren(...(pc?pcSteps:usbSteps).map(t=>{const li=document.createElement('li');li.textContent=t;return li}));
 $('direct').href=document.querySelectorAll('#install .pkg')[Number(pc)].href;
 $('direct').querySelector('span').textContent=pc?'Скачать ZIP · 2,01 МБ':'Скачать APK · 2,24 МБ';
}
$('usbInstall').onclick=()=>installation(false);$('pcInstall').onclick=()=>installation(true);
// These previews are independent of the visitor's simulator settings.
const chapters=all('.chapter'), chapterButtons=all('.chapters button'), skies=all('.nights button');
let chapter=0;
// Warm the other scenes when the gallery approaches the viewport.
if('IntersectionObserver' in window){
 const observer=new IntersectionObserver(entries=>{
  if(!entries.some(entry=>entry.isIntersecting))return;
  observer.disconnect();
  all('.art').forEach(img=>img.loading='eager');
 },{rootMargin:'300px'});
 observer.observe($('benefits'));
}
function selectChapter(index){
 chapter=(index+chapters.length)%chapters.length;
 $('benefits').dataset.scene=chapter;
 chapters.forEach((el,i)=>{el.hidden=i!==chapter;pressed(chapterButtons[i],i===chapter)});
 $('chapterStatus').textContent=chapterButtons[chapter].textContent;
}
chapterButtons.forEach((b,i)=>b.onclick=()=>selectChapter(i));
$('chapterPrev').onclick=()=>selectChapter(chapter-1);
$('chapterNext').onclick=()=>selectChapter(chapter+1);
function selectSky(i){
 skies.forEach((b,n)=>pressed(b,n===i));
 $('rest').style.setProperty('--night',bg('idle'+i));
}
skies.forEach((b,i)=>b.onclick=()=>selectSky(i));
function arrowNavigation(event){
 if(event.key!=='ArrowLeft'&&event.key!=='ArrowRight')return;
 event.preventDefault();
 const delta=event.key==='ArrowLeft'?-1:1;
 if(event.target.closest('#benefits')){
  selectChapter(chapter+delta);
  if(!event.target.closest('.arrows'))chapterButtons[chapter].focus({preventScroll:true});
 }else if(event.target.closest('.nights')){
  const idx=(skies.indexOf(event.target)+delta+skies.length)%skies.length;
  selectSky(idx);skies[idx].focus({preventScroll:true});
 }else if(event.target.closest('.platforms')){
  const btn=event.target.id==='usbInstall'?$('pcInstall'):$('usbInstall');
  btn.click();btn.focus({preventScroll:true});
 }
}
let swipeStart=null;
$('features').onpointerdown=e=>{if(e.isPrimary&&!e.target.closest('button'))swipeStart=[e.clientX,e.clientY]};
$('features').onpointercancel=()=>swipeStart=null;
$('features').onpointerup=e=>{
 if(!swipeStart||!e.isPrimary)return;
 const dx=e.clientX-swipeStart[0],dy=e.clientY-swipeStart[1];swipeStart=null;
 if(Math.abs(dx)>42&&Math.abs(dx)>Math.abs(dy)*1.4)selectChapter(chapter+(dx<0?1:-1));
};
function screenshot(name,title,caption){
 $('shotTitle').textContent=title;
 $('shot').src='./screens/'+name+'.jpg';$('shot').alt=title;
 $('shotCopy').replaceChildren(caption);
 show('galleryView');
}
all('.peek').forEach(b=>b.onclick=()=>screenshot(b.dataset.shot,b.textContent.trim(),b.nextElementSibling.content.cloneNode(true)));
$('oledInfo').onclick=()=>screenshot('oled','Горизонт OLED','Часы и фон немного смещаются каждую минуту. Заставка работает внутри Astralume. Оставьте включённой штатную защиту панели. На физическом OLED-телевизоре этот режим пока не проверяли.');
$('results').onclick=()=>show('info');

// A timed showcase, independent of the Android benchmark.
let tourState=null;
const tourMs=9810;
function endTour(){
 if(!tourState)return;
 const prior=tourState;tourState=null;
 prior.jobs.forEach(clearTimeout);
 s=prior.settings;compare=prior.compare;document.body.classList.remove('touring');
 $('tour').innerHTML=icon('play')+'Тур за 9,81 с';pressed($('tour'),false);mode(s.mode);
}
function startTour(){
 if(tourState){endTour();return}
 if(remote)showRemote(false);stop();
 const stages=[[0,0,2,true],[0,1,4,false],[0,2,1,true],[0,3,3,true],[0,4,0,false],[0,5,2,true],[1,0],[1,1],[1,2],[1,3]];
 tourState={settings:s,compare,jobs:[]};compare=false;
 s={...defaults,own:[null,null]};
 function frame([view,index,app,glass]){
  if(view)s.scene=index;else{s.theme=index;s.app=app;s.glass=glass}
  mode(view);$('guide').textContent=tags()[index];
 }
 pressed($('tour'),true);$('tour').innerHTML=icon('pause')+'Завершить тур';
 document.body.classList.add('touring');
 frame(stages[0]);$('stage').scrollIntoView({block:'center',behavior:'instant'});
 for(let i=1;i<stages.length;i++)tourState.jobs.push(setTimeout(()=>frame(stages[i]),tourMs*i/stages.length));
 tourState.jobs.push(setTimeout(endTour,tourMs));
}
$('tour').onclick=startTour;
document.addEventListener('pointerdown',e=>{if(tourState&&!e.target.closest('#tour'))endTour()},true);
document.addEventListener('keydown',e=>{if(tourState&&e.target!==$('tour'))endTour();else if(e.key==='Escape')endTour()},true);
document.addEventListener('visibilitychange',()=>{if(document.hidden)endTour()});
restore();sky();mode(s.mode);setInterval(updateClock,10000);
