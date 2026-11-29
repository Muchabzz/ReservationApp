'use strict';
const $ = id => document.getElementById(id);
const storageKey = 'dwa-domki-v1';
const empty = () => ({version:2,names:['Domek 1','Domek 2'],bookings:[],tasks:[]});
let state = empty(), cabin = 0, editing, timer;
const dateKey = date => [date.getFullYear(), date.getMonth()+1, date.getDate()].map((v,i) => String(v).padStart(i ? 2 : 4,'0')).join('-');
const fromKey = key => new Date(key+'T12:00:00');
const calendarDate = (year,month,day) => {
  const date=new Date(2000,0,1,12);
  date.setFullYear(year,month,day);
  return date;
};
const today = () => dateKey(new Date());
const tomorrow = key => {const date=fromKey(key);date.setDate(date.getDate()+1);return dateKey(date)};
const validDate = value => typeof value==='string' && /^\d{4}-\d{2}-\d{2}$/.test(value) && dateKey(fromKey(value))===value;
const overlap = (a,b) => a.cabin===b.cabin && a.start<b.end && b.start<a.end;
const valid = data => {
  const str = (value,max) => typeof value==='string' && value.length<=max;
  const item = value => value && Number.isInteger(value.cabin) && value.cabin>=0 && value.cabin<data.names.length && str(value.id,100) && value.id;
  const unique = values => new Set(values.map(value=>value.id)).size===values.length;
  return data?.version===2 && Array.isArray(data.names) && data.names.length>=2 &&
    data.names.every(name=>str(name,50)&&name.trim()) && Array.isArray(data.bookings) &&
    data.bookings.every(b=>item(b)&&str(b.guest,100)&&b.guest.trim()&&str(b.note,500)&&validDate(b.start)&&validDate(b.end)&&b.start<b.end) &&
    unique(data.bookings) && !data.bookings.some((b,i)=>data.bookings.slice(0,i).some(other=>overlap(b,other))) &&
    Array.isArray(data.tasks) && data.tasks.every(t=>item(t)&&str(t.text,150)&&t.text.trim()&&typeof t.done==='boolean') && unique(data.tasks);
};
function readData(json) {
  const data=JSON.parse(json);
  if(data?.version===1 && data.names?.length===2) data.version=2;
  if(!valid(data)) throw Error();
  return data;
}
const notify = message => {
  clearTimeout(timer); $('status').textContent=message;
  timer=setTimeout(()=>$('status').textContent='',4500);
};
try {
  const saved=localStorage.getItem(storageKey);
  if(saved) state=readData(saved);
} catch { notify('Nie udało się odczytać zapisanych danych.'); }

let month=fromKey(today().slice(0,7)+'-01');
const pretty = key => new Intl.DateTimeFormat('pl',{day:'numeric',month:'short'}).format(fromKey(key));
const fullDate = new Intl.DateTimeFormat('pl',{dateStyle:'full'});
const el = (tag,text,cls) => {
  const node=document.createElement(tag);
  if(text!==undefined) node.textContent=text;
  if(cls) node.className=cls;
  return node;
};
function save(next) {
  try {localStorage.setItem(storageKey,JSON.stringify(next));}
  catch {notify('Nie udało się zapisać danych w przeglądarce.');return false;}
  state=next;render();return true;
}
function render() {
  $('cabins').replaceChildren(...state.names.map((name,index)=>{
    const button=el('button',name);
    button.setAttribute('aria-pressed',String(cabin===index));
    button.onclick=()=>{cabin=index;render();$('cabins').children[index].focus();};
    return button;
  }));
  const year=month.getFullYear(), index=month.getMonth();
  const nextMonth=calendarDate(year,index+1,1);
  const first=dateKey(month), limit=nextMonth.getFullYear()>9999?'9999-12-31':dateKey(nextMonth);
  $('month').textContent=new Intl.DateTimeFormat('pl',{month:'long',year:'numeric'}).format(month);
  const entries=state.bookings.filter(b=>b.cabin===cabin && b.start<limit && b.end>first).sort((a,b)=>a.start.localeCompare(b.start));
  const cells=Array.from({length:(month.getDay()+6)%7},()=>el('div',undefined,'blank'));
  const now=today();
  for(let day=1;day<=calendarDate(year,index+1,0).getDate();day++){
    const date=dateKey(calendarDate(year,index,day));
    const entry=entries.find(b=>b.start<=date && b.end>date);
    const button=el('button',undefined,'day');
    button.append(el('span',day,'number'));
    button.setAttribute('aria-label',fullDate.format(fromKey(date))+(entry?', rezerwacja: '+entry.guest:', wolny nocleg'));
    if(date===now){button.classList.add('today');button.setAttribute('aria-current','date');}
    if(entry){button.classList.add('booked');button.append(el('span',entry.guest,'guest'));}
    button.onclick=()=>openBooking(date,entry);
    cells.push(button);
  }
  while(cells.length%7) cells.push(el('div',undefined,'blank'));
  $('grid').replaceChildren(...cells);
  $('bookings').replaceChildren(...(entries.length?entries.map(entry=>{
    const button=el('button',entry.guest,'record');
    button.append(el('small',pretty(entry.start)+' – '+pretty(entry.end)));
    button.onclick=()=>openBooking(entry.start,entry);
    return button;
  }):[el('p','Brak rezerwacji w tym miesiącu.')]));
  const tasks=state.tasks.filter(task=>task.cabin===cabin);
  $('tasks').replaceChildren(...(tasks.length?tasks.map(task=>{
    const row=el('div',undefined,'task'),label=el('label'),check=el('input'),remove=el('button','×');
    check.type='checkbox';check.checked=task.done;
    check.onchange=()=>{if(save({...state,tasks:state.tasks.map(t=>t.id===task.id?{...t,done:check.checked}:t)})) $('tasks').children[tasks.indexOf(task)]?.querySelector('input').focus();else check.checked=task.done;};
    remove.setAttribute('aria-label','Usuń zadanie: '+task.text);
    remove.onclick=()=>{if(confirm('Usunąć to zadanie?')) save({...state,tasks:state.tasks.filter(t=>t.id!==task.id)});};
    label.append(check,el('span',task.text));row.append(label,remove);return row;
  }):[el('p','Brak zadań.')]));
}
const form=$('bookingForm');
function openBooking(date,entry) {
  editing=entry;
  $('bookingTitle').textContent=entry?'Edytuj rezerwację':'Nowa rezerwacja';
  form.elements.guest.value=entry?.guest??'';
  form.elements.start.value=entry?.start??date;
  form.elements.end.value=entry?.end??tomorrow(date);
  form.elements.note.value=entry?.note??'';
  $('remove').hidden=!entry;
  $('bookingError').textContent='';
  $('booking').showModal();
}
form.elements.start.onchange=()=>{
  const start=form.elements.start.value;
  if(validDate(start)&&form.elements.end.value<=start) form.elements.end.value=tomorrow(start);
};
form.onsubmit=event=>{
  event.preventDefault();
  const data=new FormData(form);
  const booking={id:editing?.id??crypto.randomUUID(),cabin,guest:data.get('guest').trim(),start:data.get('start'),end:data.get('end'),note:data.get('note').trim()};
  const others=state.bookings.filter(b=>b.id!==booking.id);
  if(!booking.guest) $('bookingError').textContent='Wpisz nazwę rezerwacji.';
  else if(!validDate(booking.start)||!validDate(booking.end)||booking.start>=booking.end) $('bookingError').textContent='Wyjazd musi przypadać po przyjeździe.';
  else if(others.some(b=>overlap(booking,b))) $('bookingError').textContent='Ten domek ma już rezerwację na co najmniej jedną z tych nocy.';
  else if(save({...state,bookings:[...others,booking]})) {$('booking').close();notify('Rezerwacja zapisana.');}
};
$('remove').onclick=()=>{
  if(editing && confirm('Usunąć tę rezerwację?') && save({...state,bookings:state.bookings.filter(b=>b.id!==editing.id)})){
    $('booking').close();notify('Rezerwacja usunięta.');
  }
};
$('taskForm').onsubmit=event=>{
  event.preventDefault();
  const input=event.currentTarget.elements.task, value=input.value.trim();
  if(value && save({...state,tasks:[...state.tasks,{id:crypto.randomUUID(),cabin,text:value,done:false}]})) input.value='';
};
function move(offset){
  const next=calendarDate(month.getFullYear(),month.getMonth()+offset,1);
  if(next.getFullYear()>=1 && next.getFullYear()<=9999){month=next;render();}
}
$('prev').onclick=()=>move(-1);
$('next').onclick=()=>move(1);
$('today').onclick=()=>{month=fromKey(today().slice(0,7)+'-01');render();};
$('add').onclick=()=>openBooking(today().slice(0,7)===dateKey(month).slice(0,7)?today():dateKey(month));
document.querySelectorAll('[data-close]').forEach(button=>button.onclick=()=>button.closest('dialog').close());
const settings=$('settingsForm');
$('settings').onclick=()=>{
  $('cabinNames').replaceChildren(...state.names.map((name,index)=>{
    const label=el('label','Nazwa obiektu '+(index+1)), input=el('input');
    input.name='cabinName';input.required=true;input.maxLength=50;input.value=name;
    label.append(input);return label;
  }));
  $('preferences').showModal();
};
settings.onsubmit=event=>{
  event.preventDefault();
  const names=new FormData(settings).getAll('cabinName').map(name=>name.trim());
  if(names.some(name=>!name)){alert('Wpisz obie nazwy domków.');return;}
  if(save({...state,names})) {$('preferences').close();notify('Nazwy zapisane.');}
};
$('export').onclick=()=>{
  if(window.AndroidBackup) {window.AndroidBackup.exportData(JSON.stringify(state,null,2));return;}
  const url=URL.createObjectURL(new Blob([JSON.stringify(state,null,2)],{type:'application/json'}));
  const link=el('a');link.href=url;link.download='dwa-domki-'+today()+'.json';link.click();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
};
$('import').onclick=()=>{
  if(window.AndroidBackup) window.AndroidBackup.importData();
  else $('backupFile').click();
};
function restoreBackup(json) {
  const data=readData(json);
  if(!confirm('Zastąpić obecne rezerwacje, zadania i nazwy danymi z kopii?')) return;
  const previous=cabin;
  cabin=Math.min(cabin,data.names.length-1);
  if(save(data)) {$('preferences').close();notify('Kopia danych wczytana.');}
  else cabin=previous;
}
window.restoreAndroidBackup=json=>{
  try {restoreBackup(json);} catch {alert('Plik nie jest poprawną kopią danych aplikacji.');}
};
$('backupFile').onchange=async event=>{
  const [file]=event.currentTarget.files;event.currentTarget.value='';
  if(!file) return;
  try {
    restoreBackup(await file.text());
  } catch {alert('Plik nie jest poprawną kopią danych aplikacji.');}
};
window.addEventListener('storage',event=>{
  if(event.key!==storageKey || !event.newValue) return;
  try {
    const data=readData(event.newValue);
    if($('booking').open) $('booking').close();
    if($('preferences').open) $('preferences').close();
    cabin=Math.min(cabin,data.names.length-1);state=data;render();
  } catch {}
});
const newCalendarForm=$('newCalendarForm');
$('newCabin').onclick=()=>{newCalendarForm.reset();$('newCalendar').showModal();};
newCalendarForm.onsubmit=event=>{
  event.preventDefault();
  const name=new FormData(newCalendarForm).get('name').trim();
  if(!name){alert('Wpisz nazwę obiektu.');return;}
  const previous=cabin;
  cabin=state.names.length;
  if(save({...state,names:[...state.names,name]})){
    $('newCalendar').close();notify('Kalendarz dodany.');
  } else cabin=previous;
};
render();
if(window.AndroidBackup) $('androidDownload').hidden=true;
if(!window.AndroidBackup && 'serviceWorker' in navigator) {
  const workers=navigator.serviceWorker;
  let reloading=false;
  workers.addEventListener('controllerchange',()=>{
    if(reloading) location.reload();
  });
  workers.register('./sw.js',{updateViaCache:'none'}).then(registration=>{
    const showUpdate=()=>{
      if(registration.waiting && workers.controller) $('updateBanner').hidden=false;
    };
    const check=()=>registration.update().catch(()=>{});
    registration.addEventListener('updatefound',()=>{
      registration.installing?.addEventListener('statechange',showUpdate);
    });
    $('applyUpdate').onclick=()=>{
      if(document.querySelector('dialog[open]')) return;
      if(registration.waiting) {
        reloading=true;
        registration.waiting.postMessage('activate-update');
      } else {
        location.reload();
      }
    };
    showUpdate();
    window.addEventListener('online',check);
    document.addEventListener('visibilitychange',()=>{
      if(document.visibilityState==='visible' && navigator.onLine) {showUpdate();check();}
    });
  }).catch(()=>{});
}
