"""Exercise the actual standalone review page in a disposable, offline browser profile."""
import html
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest


PAGE = Path(__file__).resolve().parents[2] / "docs/PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html"
BROWSER_START = """
<script>
(() => {
 const result={width:innerWidth, failures:[], steps:0};
 const expect=(ok,label)=>{if(!ok)result.failures.push(label)};
 const get=id=>document.querySelector('[data-a="'+id+'"]');
 const fits=label=>{
   result.steps++;
   const work=document.querySelector('#work');
   expect(work.scrollWidth<=work.clientWidth+1,label+' inner overflow');
   if(!nav.hidden)expect(work.getBoundingClientRect().bottom<=nav.getBoundingClientRect().top+1,label+' navigation overlap');
   for(const set of document.querySelectorAll('.steps,nav,.times,.twins,.filters')){
     const rects=[...set.children].map(c=>c.getBoundingClientRect()).filter(r=>r.width&&r.height);
     rects.forEach((a,i)=>rects.slice(i+1).forEach(b=>expect(
       a.bottom<=b.top+1||b.bottom<=a.top+1||a.right<=b.left+1||b.right<=a.left+1,label+' overlap')))
   }
   expect(document.documentElement.scrollWidth<=innerWidth,label+' document');
   for(const node of document.querySelectorAll('button,summary,select,h1,h2,h3,dd,input,textarea,.notice,nav,.tag,main,small,p,.step,.times strong,.line,.lead')){
     const r=node.getBoundingClientRect();
     if(!r.width||!r.height)continue;
     expect(r.left>=-1&&r.right<=innerWidth+1,label+' bounds '+node.tagName);
     if(node.tagName==='BUTTON'||node.tagName==='SUMMARY'||node.tagName==='SELECT'||node.tagName==='INPUT')expect(r.width>=44&&r.height>=44,label+' touch target');
     if(node.clientWidth&&node.tagName!=='TEXTAREA')expect(node.scrollWidth<=node.clientWidth+1,label+' overflow '+node.tagName);
   }
 };
 const click=a=>{
   const b=a==='reset'?document.getElementById(a):get(a);
   for(let p=b?.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;
   if(!b||b.disabled||!b.getBoundingClientRect().width)throw Error('Missing button '+a+' at '+s.page);
   b.click();fits(a)
 };
 const path=(...items)=>items.forEach(click);
 const login=()=>{if(get('manual')&&!s.manual)click('manual');path('login','factor')};
 const restart=()=>{path('reset','clear');login()};
 try{
"""
PROBE = BROWSER_START + """
   fits('start');
   document.querySelector('summary').click();
   path('gate-off','wake','connect');login();
   expect(s.page==='home'&&s.gate==='in'&&open()===8,'1 login');
   path('check');expect(s.fail.auto&&s.checked!==s.automatic,'manual separate');
   path('list');
   for(let i=0;i<8;i++){
     click('case-'+i);
     for(const summary of document.querySelectorAll('main summary'))summary.click();
     fits('details '+i);
     if(i>=6){
       expect(!get('approve'),'7 blocked');
       update('approve');update('consent');
       expect(!s.pkg&&s.cases[i].status==='Offen','7 no bypass')
     }
     click('list')
   }
   path('filter-gesperrt');expect(document.querySelectorAll('.item').length===2,'filter');
   path('filter-alle','case-0');
   expect(main.textContent.includes('+15 Minuten')&&main.textContent.includes('30 / 30 Min.'),'2 shift');
   path('approve','change');expect(get('approve').disabled&&!s.pkg,'12 stale');
   path('recheck');expect(!get('approve').disabled&&entry().delta===30,'12 recheck');
   path('later','list','case-1','reject','list','case-2','edit');
   document.getElementById('pyear').value='2020';
   document.getElementById('pfact').value='<b>Test</b>';
   path('save');expect(main.textContent.includes('2020')&&main.textContent.includes('<b>Test</b>'),'3 edit');
   path('verified','sp-no');expect(s.spotify==='Abgelehnt','4 reject proposal');
   path('image','visual');expect(get('pic-ok').disabled,'5 no rights');
   path('pic-later','pic-no','replacement','visual','rights','pic-ok','detail');
   expect(s.image==='Genehmigt'&&s.history.some(x=>x.includes('Abgelehnt')),'5 image');
   path('approve','consent');expect(main.textContent.includes('Motiv B'),'approved image only');
   path('list','case-4');expect(get('approve').disabled,'6 identity needed');
   path('identity','approve','consent');expect(s.pkg.id===4,'6 replacement');
   path('sign','nas');expect(get('backup').disabled,'8 NAS');
   update('backup');update('publish');expect(!s.count&&s.pkg.stage===1,'8 no activation');
   path('nas','backup','safe','broken','missing');expect(!get('inspect'),'two lost');
   path('missing','inspect','repair','ref');expect(!get('verify'),'missing reference');
   path('box');expect(get('backup').disabled,'missing reference blocks');
   path('safe','ref','verify','box','backup','change');expect(!s.pkg&&!s.count,'changed before final');
   restart();
   path('case-0','cut','approve','consent');expect(s.pending===0&&nav.hidden,'9 cut');
   path('recover');expect(s.pending===null&&entry().status==='Freigegeben','10 receipt');
   path('packet','sign','backup','final','publish','duplicate');update('publish');
   expect(s.count===1&&s.published.length===1&&s.pkg.stage===4,'11/13 single publish');
   path('sys','gap');expect(s.gate==='expired','long outage');login();
   expect(s.fail.stale&&s.fail.auto&&s.count===1,'stale after gap');
   path('sys','stale','stale','source','check');expect(s.fail.stale,'incomplete stays stale');
   path('source','check');expect(!s.fail.stale&&s.fail.auto,'manual recovery');
   path('auto','github','signer','gate-expired');login();
   path('history','case-0');expect(!get('approve'),'no second release');
   path('sys','logout');expect(nav.hidden&&s.gate==='login','14 logout');
   document.querySelector('summary').click();path('gate-denied','again');login();
   path('sys','loss','revoke');expect(s.gate==='lost','revoked');
   path('reset','clear');expect(!s.count&&!s.pkg&&open()===8&&!s.history.length&&s.gate==='login','reset');
   // Keep the original walkthrough above. Exercise the same controls for the Pi lab.
   login();path('sys');
   expect(main.textContent.includes('Raspberry Pi')&&main.textContent.includes('SSD'),'Pi overview');
   click('phone');expect(s.gate==='expired'&&!s.down&&s.trip.ok===12,'A phone only');
   login();
   expect(s.trip.sent&&s.count===1&&s.pkg.auto&&s.pkg.stage===4&&!s.fail.auto&&age()===0,'A completed');
   expect(s.trip.events[1].includes('Glutwald')&&s.trip.events[3].includes('Waldzeichen'),'A two separate packets');
   expect(s.trip.events.length===12&&s.trip.events.every((e,i)=>e.startsWith(clockAt(785+15*(i+1)))),'A cadence');
   expect(s.cases.slice(1).every(x=>x.status==='Offen')&&s.cases.some(x=>x.followup),'A separate open report');
   document.querySelectorAll('main summary').forEach(el=>el.click());fits('recap');
   path('box','duplicate','sys','phone');login();
   expect(!s.trip.sent&&s.count===1&&s.published.length===1&&s.cases.length===9,'A replay');
   path('list','case-8');expect(!get('approve'),'no automatic consent');
   restart();path('sys','mixed');login();click('case-0');
   expect(!s.count&&!s.pkg&&get('approve').disabled,'A atomic package');
   update('approve');update('consent');expect(!s.pkg,'no partial release');
   restart();path('case-0','reject','sys','phone');login();
   expect(!s.count&&s.cases[0].status==='Abgelehnt','A explicit rejection');
   restart();path('sys','auto');
   const ageButton=get('age-29');ageButton.closest('.lab').open=true;ageButton.closest('details').open=true;fits('age controls');
   click('age-29');expect(age()===29&&!s.fail.stale&&!s.fail.auto,'29 current');
   get('age-30').closest('details').open=true;
   click('age-30');expect(age()===30&&s.fail.stale&&s.fail.auto,'30 overdue');
   get('age-31').closest('details').open=true;
   click('age-31');expect(age()===31&&s.fail.stale,'31 overdue');
   click('check');expect(!s.fail.stale&&s.fail.auto&&age()===0,'manual only');
   path('auto','gap');expect(s.down&&s.trip.ok===0&&s.fail.resume,'B stopped');
   login();path('case-0');expect(get('approve').disabled&&!s.down&&s.fail.stale,'B restart locked');
   click('recheck');expect(!get('approve').disabled&&s.fail.auto&&!s.fail.resume,'B manual only');
   restart();path('case-0','approve','consent','sign','sys','internet','check','box');
   expect(s.checked==='13:03'&&s.fail.stale&&s.pkg.stage===1&&get('backup').disabled,'C preserve');
   path('sys','internet','box');expect(get('backup').disabled,'C require full comparison');
   path('sys','check','box','backup');expect(s.pkg.stage===2&&s.fail.auto&&!s.count,'C resume');
   restart();path('case-0','cut','approve','consent','during','recover');
   expect(s.pending===null&&!s.pkg&&entry().rev===2&&get('approve').disabled,'D changed during outage');
   update('consent');expect(!s.pkg&&s.history.length===1,'D no replay');
   path('recheck','approve','consent','sign','backup','sys','github','box');
   expect(get('final').disabled&&!s.count,'E GitHub');
   update('publish');path('sys','github','box');expect(get('final').disabled,'E revalidate');
   path('sys','check','safe','nas','box');
   expect(s.pkg.stage===1&&get('backup').disabled&&!s.count,'E require new backup');
   path('nas','backup','final','publish','duplicate');expect(s.count===1,'E resume once');
   for(const failure of ['github','signer','source','nas','ref','internet']){
     restart();path('sys');
     if(failure==='nas'||failure==='ref')click('safe');
     path(failure,'sys','phone');login();
     expect(!s.count&&!s.pkg&&!s.trip.sent,'A blocked '+failure);
     expect(s.trip.ok===(['source','internet'].includes(failure)?0:12),'independent monitor '+failure)
   }
   for(const change of [{stage:'Other'},{day:'2027-07-08'},{band:'Other'},{event:'Other'},{to:1130}]){
     restart();Object.assign(s.cases[0].evidence.slots[1],change);
     path('sys','phone');login();expect(!s.count&&!s.pkg,'no auto '+Object.keys(change)[0])
   }
   restart();path('case-0','approve','consent','sign','backup','sys','gap');login();
   click('box');expect(s.pkg.stage===2&&get('final').disabled&&!s.count,'B retains signed state, blocks release');
   path('sys','check','box','final','publish');expect(s.count===1&&s.fail.auto,'B manual rescue');
   restart();expect(!s.trip&&!s.count&&!s.fail.internet&&age()===2,'clean reset');
   // Check rendered membership independently of the page's state helpers.
   const cards=()=>[...main.querySelectorAll(s.page==='home'?'[data-wait] .item':'.item')];
   const ids=()=>cards().map(e=>Number(e.dataset.a.slice(5)));
   const labels=(n,b,r)=>expect(main.textContent.includes(n+' offen · '+b+' gesperrt · '+r+' redaktionell bearbeitbar'),'totals '+s.page);
   const fields=(n,b,r)=>{
     const row=k=>[...main.querySelectorAll('dt')].find(t=>t.textContent===k)?.nextElementSibling.textContent;
     expect(row('Offen inkl. Sperren')===String(n)&&row('Davon gesperrt')===String(b)&&
       row('Redaktionell bearbeitbar')===String(r),'system totals')
   };
   const matches=(wanted,locks,label)=>{
     expect(ids().join()===wanted.join(),label+' membership');
     for(const card of cards()){
       const id=Number(card.dataset.a.slice(5));
       expect(card.querySelector('.tag').textContent.includes('Gesperrt')===locks.includes(id),label+' status '+id)
     }
   };
   const all=[0,1,2,3,4,5,6,7,8],lockedIds=[0,6,7,8];
   labels(8,2,8);path('sys');fields(8,2,8);
   path('list','filter-gesperrt');matches([6,7],[6,7],'initial');
   path('sys','phone');login();labels(8,3,8);
   path('list','filter-gesperrt');matches([6,7,8],[6,7,8],'separate A');
   click('filter-erledigt');matches([0],[],'shift released');
   expect(get('case-0').innerText.includes('Veröffentlicht'),'A visible release');
   restart();path('sys','mixed');login();
   labels(9,4,8);matches([0],[0],'urgent mixed');
   for(const id of lockedIds.slice(1))expect(get('case-'+id).closest('[data-todo]')&&get('case-'+id).innerText.includes('Gesperrt'),'clarify while blocked '+id);
   expect(main.textContent.includes('Mischpaket gesperrt'),'recap');
   path('sys');fields(9,4,8);path('list','case-0');
   expect(main.querySelector('.tag').innerText.includes('Gesperrt')&&get('approve').disabled,'detail blocked');
   main.querySelectorAll('summary').forEach(el=>el.click());fits('mixed details');
   expect(main.innerText.includes('BLOCKED')&&!main.innerText.includes('AUTO_ELIGIBLE'),'technical status');
   path('list','filter-alle');matches(all,lockedIds,'all mixed');
   click('filter-offen');matches(all,lockedIds,'blocked is open');
   click('filter-gesperrt');matches(lockedIds,lockedIds,'locked mixed');labels(9,4,8);
   click('filter-erledigt');matches([],[],'not completed');
   path('filter-alle','case-0','recheck');expect(get('approve').disabled,'manual check keeps block');
   path('sys','internet','internet','check','safe','nas','nas','verify','sys','logout');login();
   path('sys','mixed');login();labels(9,4,8);
   path('list','filter-gesperrt');matches(lockedIds,lockedIds,'repeat and reconnect');
   click('case-0');expect(get('approve').disabled,'still blocked after recovery');
   update('approve');update('consent');update('packet');update('publish');
   expect(!s.count&&!s.pkg,'no bypass after recovery');
   restart();path('case-0','approve','consent','sign','backup','sys','mixed');login();
   click('box');expect(!get('final')&&!get('publish')&&main.textContent.includes('Mischpaket'),'withdraw prepared package');
   update('publish');expect(!s.count&&!s.pkg,'no stale activation');
   restart();path('case-0','later','list','filter-offen');labels(8,2,8);
   expect(get('case-0').innerText.includes('Zurückgestellt'),'deferred is open');
   path('sys','source','list','filter-gesperrt');matches([6,7],[6,7],'service outage only');
   path('sys','source','list','filter-alle','case-0','reject','sys','mixed');login();
   path('list','filter-erledigt');matches([0],[],'rejection retained');
   expect(get('case-0').innerText.includes('Abgelehnt')&&!s.count,'no silent reversal');
   restart();path('case-0','cut','approve','consent','during','recover','list','filter-offen');
   labels(8,2,8);expect(get('case-0').innerText.includes('Offen')&&!s.pkg,'revision needs review');
   restart();labels(8,2,8);click('list');matches(all.slice(0,8),[6,7],'reset baseline');
   // Default mode drives the technical steps. Advance the same scheduled callbacks deterministically.
   path('reset','clear','login','factor');
   const visible=t=>main.innerText.includes(t);
   const choose=name=>{
     const select=document.querySelector('#example');
     select.value=name;select.dispatchEvent(new Event('change',{bubbles:true}));fits(name)
   };
   const tick=()=>{clearTimeout(timer);advancePackage(s.pkg);fits('automatic step')};
   const progressAt=n=>{
     const steps=[...document.querySelectorAll('.step')];
     expect(steps.length===3&&steps.every((e,i)=>e.classList.contains('done')===(i<n)&&e.classList.contains('live')===(i===n)),'progress '+n)
   };
   const primaryIs=a=>{
     const actions=[...main.querySelectorAll('button.strong:enabled')].filter(el=>el.getBoundingClientRect().width);
     expect(actions.length===1&&actions[0]===get(a),'single primary '+a)
   };
   const taskIds=()=>[...main.querySelectorAll('[data-todo] .item')].map(e=>e.dataset.a);
   expect(taskIds().length===8&&visible('Überwachung gestört')&&!visible('Alles erledigt'),'initial tasks');
   for(let i=0;i<8;i++){
     path('list','case-'+i);
     primaryIs(i>=6?'slot-own':i===2?'verified':i===4?'identity':'approve');
     expect(visible(i<6?'Du bist dran':'Gesperrt'),'actor '+i);
     progressAt(0)
   }
   for(const scheme of ['light','dark']){
     document.documentElement.style.colorScheme=scheme;
     document.documentElement.style.fontSize=scheme==='dark'?'24px':'16px';
     choose('start');
     const color=getComputedStyle(document.querySelector('.rk')).backgroundColor;
     expect(color===(scheme==='dark'?'rgb(27, 22, 23)':'rgb(255, 250, 243)'),scheme+' palette');
     expect(visible('Glutwald spielt später')&&visible('18:15–18:45'),'shift');
     for(const d of main.querySelectorAll('details'))d.open=true;
     fits('expanded '+scheme);
     expect(visible('Signatur geprüft')&&visible('Bandseite von Glutwald'),'sources and prerequisites');
     click('approve');progressAt(1);
     expect(!get('publish')&&s.pkg.busy&&visible('Du musst gerade nichts tun'),'preparation');
     update('consent');expect(s.history.length===1,'no repeat consent');
     click('home');expect(!taskIds().includes('case-0')&&visible('Update wird vorbereitet'),'system owns job');
     click('box');tick();expect(!get('publish')&&s.pkg.stage===1,'signature only');
     tick();progressAt(2);primaryIs('publish');
     path('hold','retry','publish');progressAt(3);
     expect(visible('Das Update ist verfügbar')&&s.count===1,'release');
     click('duplicate');expect(s.count===1,'unique');
     choose('mixed');progressAt(0);
     expect(visible('Wann spielt Waldzeichen?')&&visible('alle 15 Minuten')&&!get('publish'),'paired shift');
     path('sys','auto','list','case-0');
     expect(!visible('alle 15 Minuten')&&get('approve').disabled,'no false schedule');
     choose('storage');progressAt(1);primaryIs('retry');
     expect(s.pkg.a&&!s.pkg.b&&visible('Die zweite Sicherung fehlt'),'missing B');
     click('retry');expect(!get('publish')&&!s.pkg.b,'no false readback');
     path('nas','broken','retry');expect(!s.pkg.b&&!get('publish'),'corrupt B');
     path('broken','retry');tick();progressAt(2);
     click('ref');update('publish');expect(!s.count&&!get('publish'),'no missing reference bypass');
     choose('drop');primaryIs('recover');progressAt(0);
     click('recover');tick();tick();progressAt(2);
     expect(visible('Du hast bereits zugestimmt')&&s.history.length===1,'confirmed once');
     choose('miss');click('recover');expect(visible('Keine Freigabe eingegangen')&&!s.pkg,'not received');
     choose('drop');path('during','recover');primaryIs('recheck');
     expect(!s.pkg&&visible('Neue Fassung'),'new revision');
     choose('start');path('list','case-2','edit');
     document.querySelector('#psub').value='';document.querySelector('#pfact').value='';
     path('save','verified','approve');tick();tick();
     expect(visible('ohne Bild')&&visible('kein Spotify-Link'),'optional safely omitted');
     choose('empty');expect(visible('Alles erledigt'),'empty');
     path('sys','auto','home');expect(!visible('Alles erledigt')&&visible('gestört'),'empty impaired');
     path('reset','clear','login','factor');fits('tasks '+scheme);
     path('sys','safe');fits('diagnostics '+scheme)
   }
   // Delivery and revision are independent, including while the lookup is unavailable.
   for(const manual of [false,true])for(const received of [false,true])for(const revised of [false,true]){
     path('reset','clear');if(manual)click('manual');
     path('login','factor','case-0',received?'cut':'miss','approve');
     if(manual)click('consent');
     click('receipt-link');if(revised)click('during');
     click('recover');
     expect(nav.hidden&&visible('unbekannt')&&!get('approve')&&!get('publish')&&!visible('eingegangen'),'unresolved');
     path('receipt-link','recover');
     expect(s.pending===null&&s.history.length===Number(received),'history for original offer');
     if(received)expect(s.history[0].includes('Fassung 1'),'revision in history');
     if(revised){
       expect(visible(received?'alten Fassung eingegangen':'nicht eingegangen')&&
         visible('Neue Fassung')&&get('approve').disabled&&!s.pkg,'changed source');
       click('box');expect(visible('Kein Paket')&&!get('publish'),'no revised package');
       path('home','history');
       expect(main.textContent.includes('Freigegeben')===received,'history agrees');
       path('list','case-0','recheck');
       expect(!get('approve').disabled&&!s.pkg,'new review');
       click('approve');if(manual)click('consent');
       expect(s.pkg.rev===2&&s.history.length===1+Number(received),'own new decision');
     }else if(!received){
       expect(visible('Keine Freigabe eingegangen')&&!s.pkg&&!get('approve').disabled,'lost');
     }else expect(s.pkg.rev===1&&s.pkg.received,'accepted');
     const count=s.history.length;
     update('recover');update('consent');
     expect(s.history.length===count&&!s.count,'no implicit consent or release')
   }
   for(const scheme of ['light','dark']){
     document.documentElement.style.colorScheme=scheme;
     document.documentElement.style.fontSize=scheme==='dark'?'24px':'16px';
     path('reset','clear','login','factor','check');
     expect(visible('Automatische Prüfung gestört')&&!visible('Das System arbeitet')&&s.fail.auto,'manual not automatic');
     path('sys','auto','home');expect(visible('Überwachung aktiv')&&!visible('gestört'),'monitor back');
     path('case-4','identity','change','recheck');
     primaryIs('identity');expect(get('approve').disabled,'renew identity');
     update('approve');expect(!s.pkg,'identity required');
     path('identity','approve');expect(s.pkg.rev===2,'current replacement');
     choose('start');path('list','case-2','verified','image','replacement','visual','rights','pic-ok','detail','change','recheck');
     primaryIs('verified');
     expect(get('approve').disabled&&s.image==='Offen'&&!s.visual&&!s.rights,'invalidate profile and media');
     click('image');expect(get('pic-ok').disabled,'no transferred rights');
     path('detail','verified','approve');tick();tick();
     expect(visible('ohne Bild')&&s.history.some(t=>t.includes('Motiv B')&&t.includes('Fassung 1')),'history only');
     choose('start');path('list','case-5','approve','change','recheck');
     expect(!s.pkg&&!get('approve').disabled&&entry().status==='Offen','lineup needs consent');
     choose('empty');path('safe','nas','nas','sys');
     expect(visible('Rücklesen erforderlich'),'system readback');
     click('home');expect(visible('Synology ist wieder erreichbar')&&!visible('Alles erledigt'),'home readback');
     path('safe','verify','home');expect(visible('Alles erledigt')&&!s.readDue,'verified');
     for(const fault of ['broken','missing','ref']){
       path('safe',fault,'home');expect(!visible('Alles erledigt'),'fault '+fault);
       path('safe',fault,'home');expect(!visible('Alles erledigt')&&s.readDue,'unverified '+fault);
       path('safe','verify','home');expect(visible('Alles erledigt'),'recovered '+fault)
     }
     for(const key of ['signer','github']){
       choose('start');path('interrupt-'+key,'approve');
       expect(visible(key==='signer'?'Signierdienst offline':'GitHub offline')&&visible('noch nicht begonnen')&&
         !visible('Synology fehlt')&&!visible('Sicherung fehlt')&&!get('publish'),'actual service failure '+key);
       path('nas','sys',key,'box');expect(visible('NAS offline')&&!get('publish'),'remaining block');
       path('nas','retry');tick();tick();
       expect(get('publish')&&!s.readDue,'controlled recovery')
     }
   }
   expect(performance.getEntriesByType('resource').length===0,'remote resources');
"""
BROWSER_END = """
 }catch(e){result.failures.push(e.message)}
 parent.document.getElementById('evidence').textContent=JSON.stringify(result);
})();
</script>
"""
PROBE += BROWSER_END

TIME_PROBE = BROWSER_START + """
   const freshStart=(id=6,manual=false)=>{
     path('reset','clear');if(manual)click('manual');
     path('login','factor','case-'+id)
   };
   const value=(k,v,picker=false)=>{
     const input=main.querySelector('[data-'+(picker?'picker':'field')+'="'+k+'"]');
     if(!input)throw Error('Missing input '+k);
     input.value=v;input.dispatchEvent(new Event('input',{bubbles:true}));
     fits(k)
   };
   const saveable=()=>!get('slot-save').disabled;
   const text=t=>main.innerText.includes(t);
   const fill=(reason=1)=>{value('length','45');value('reason',grounds[reason])};
   const approve=()=>{click('approve');if(s.manual)click('consent')};
   const finish=()=>{for(let i=0;i<2;i++){clearTimeout(timer);advancePackage(s.pkg);fits('technical') }};
   const ash=()=>{freshStart();click('slot-src-1');fill();click('slot-save')};
   for(const scheme of ['light','dark']){
     document.documentElement.style.colorScheme=scheme;
     document.documentElement.style.fontSize=scheme==='dark'?'24px':'16px';
     freshStart();
     expect(text('19:00')&&text('19:30')&&!get('slot-keep')&&!s.draft&&!get('approve'),'no invented previous');
     path('later','home');expect(get('case-6').closest('[data-wait]'),'postponed');
     path('case-6','slot-wait','list','filter-klärbar');expect(text('Wartet auf Angaben'),'explicit wait');
     path('case-6','slot-src-0');expect(!saveable()&&!s.draft.reason&&!s.draft.end,'no assumptions');
     value('end','19:45',true);expect(!saveable()&&text('45 Minuten'),'explicit reason');
     value('reason',grounds[0]);expect(saveable()&&text('19:00–19:45'),'site');
     path('slot-cancel','slot-own');
     value('reason',grounds[2]);value('start','25:01');value('length','45');
     expect(!saveable()&&text('23:59'),'hour');
     value('start','19:60');expect(!saveable(),'minutes');
     value('start','19:30',true);
     for(const bad of ['0','481','1.5','-1','']){value('length',bad);expect(!saveable(),'length '+bad)}
     value('length','45');value('end','20:14');expect(!saveable()&&text('widersprechen'),'conflicting');
     value('end','20:15');expect(saveable()&&text('45 Minuten'),'consistent');
     value('length','');value('start','21:15');value('end','22:00');
     expect(!saveable()&&text('Nebelgrat'),'new overlap');
     update('slot-save');expect(!s.ledger.length&&!s.pkg,'forced save blocked');
     value('end','21:30');expect(saveable(),'adjacent');
     value('start','23:45');value('end','00:30');expect(saveable()&&text('Ende am 8. Juli')&&text('45 Minuten'),'midnight');
     value('start','05:59');value('end','06:15');expect(saveable()&&text('Beginn am 8. Juli'),'pre cutoff');
     value('start','06:00');expect(saveable()&&!text('Beginn am 8. Juli'),'cutoff');
     value('end','06:00');expect(!saveable(),'zero');
     path('slot-cancel','slot-src-1');fill();value('note','Privat <i>Testmarke</i>');
     expect(saveable()&&text('19:30–20:15'),'running order');
     click('slot-save');update('slot-save');
     expect(!s.pkg&&s.ledger.length===1&&text('45 Minuten')&&get('approve'),'decision separate');
     main.querySelectorAll('details').forEach(el=>el.open=true);fits('ledger');
     expect(text('<i>Testmarke</i>')&&!main.querySelector('i'),'note escaped');
     approve();update('approve');update('consent');finish();
     expect(!JSON.stringify(s.pkg).includes('Testmarke')&&!JSON.stringify(s.pkg).includes(grounds[1])&&s.count===0,'private');
     path('publish','duplicate','list','filter-alle','case-6');expect(s.count===1&&s.channel.ash.start==='19:30'&&!JSON.stringify(s.published).includes('Testmarke'),'single release');
     click('sweep-gap');path('login','factor');
     expect(s.trip.ok===12&&s.count===1&&s.ledger.length===1&&s.cases[6].status==='Veröffentlicht','12 unchanged');
     path('list','case-6','sweep-one');expect(text('Eine Quelle bestätigt'),'one agrees');
     click('sweep-all');expect(text('Alle Quellen bestätigen')&&s.count===1,'all agree');
     click('sweep-diff');expect(!get('approve')&&get('slot-keep')&&text('19:30–20:15')&&s.channel.ash.start==='19:30','abweichung');
     click('slot-keep');value('reason',grounds[4]);path('slot-save','sweep-same');
     expect(!s.pkg&&s.count===1&&entry().status==='Beibehalten','no package');
     click('sweep-both');expect(!get('approve')&&blocked(entry()),'both disagree');
     click('slot-own');value('start','19:40');fill(5);click('slot-save');
     expect(s.channel.ash.start==='19:30'&&s.ledger[0].replaces===s.ledger[1].rev,'old remains');
     approve();finish();path('slot-review','slot-edit','slot-own');value('start','19:50');fill();click('slot-save');update('publish');
     expect(s.count===1&&!s.pkg&&s.ledger.length===4,'edit drops stale evidence');
     path('list','case-6');approve();finish();click('publish');expect(s.channel.ash.start==='19:50'&&s.count===2,'second release');
     freshStart(7);click('slot-src-0');expect(!s.draft.length&&!saveable(),'no assumed duration');
     click('slot-length');value('reason',grounds[3]);expect(text('22:15–23:15')&&saveable(),'explicit duration');
     path('slot-save','sweep-gap-new','login','factor','list','filter-klärbar');
     expect(s.trip.ok===12&&main.querySelectorAll('[data-a="case-7"]').length===1&&s.ledger.length===1,'one new task');
   }
   document.documentElement.style.fontSize='16px';
   freshStart(0);path('slot-edit','slot-own');value('start','18:20');fill();path('slot-save','sys','phone','login','factor');
   expect(s.count===0&&!s.trip.sent,'no automatic replacement');
   path('case-8','slot-src-0');fill();click('slot-save');expect(!linked(entry())&&get('approve'),'standalone');
   example('mixed');expect(get('approve').disabled&&totals().locks===4,'mixed locked');
   path('list','case-5','approve');finish();click('publish');
   expect(s.count===1&&blocked(s.cases[0])&&s.channel['demo-set'].start==='18:00','independent package');
   path('list','case-0','slot-resolve','slot-src-1');fill();click('slot-save');
   expect(text('Glutwald')&&text('Waldzeichen')&&text('gemeinsam'),'joint proposal');
   approve();expect(s.pkg.base===1&&s.pkg.group===s.cases[0].rev,'new predecessor');
   finish();click('publish');expect(s.count===2&&s.channel.forest.start==='20:35'&&s.channel['demo-set'].start==='18:15','atomic');
   for(const manual of [true,false])for(const received of [true,false])for(const changed of [true,false]){
     freshStart(6,manual);click('slot-src-0');fill();
     path(received?'slot-cut':'slot-loss','slot-save','receipt-link');
     if(changed)click('during');
     path('recover','recover');expect(s.pending===6&&text('unbekannt'),'no false receipt');
     path('receipt-link','recover');expect(s.pending===null&&s.ledger.length===Number(received)&&!s.pkg,'receipt count');
     if(changed)expect(!get('approve')&&text('Neue Fassung'),'stale time');
     else if(!received)expect(saveable()&&text('Nicht eingegangen'),'not delivered');
     else expect(get('approve')&&!s.count,'decision received only');
     freshStart(6,manual);click('slot-src-0');fill();path('slot-save',received?'cut':'miss');approve();
     click('receipt-link');if(changed)click('during');
     path('recover','recover','receipt-link','recover');
     expect(s.pending===null&&!!s.pkg===(received&&!changed)&&!s.count&&s.ledger.length===1,'revision-bound approval');
     if(changed)expect(!get('approve')&&text('Neue Fassung'),'new revision after release attempt')
   }
   ash();path('cut','approve','other-pending','recover');
   expect(s.count===1&&get('approve')&&!s.pkg&&s.ledger.length===1,'separate change, new consent');
   approve();finish();expect(s.pkg.base===1,'fresh package');
   path('sys','logout','login','factor','list','case-6');
   expect(s.page==='box'&&get('publish')&&!get('approve'),'confirmed after login');
   for(const fault of ['signer','ref','nas','broken','missing']){
     ash();approve();click('sys');click(['ref','nas','broken','missing'].includes(fault)?'safe':fault);
     if(fault!=='signer')click(fault);
     click('box');update('publish');expect(!s.count&&!get('publish'),'block '+fault)
   }
   // A previous decision survives an unrelated offer, but its package evidence cannot survive a new predecessor.
   ash();approve();finish();
   const prior=s.pkg;
   path('list','case-1','approve');finish();click('publish');
   expect(!release(prior)&&s.count===1&&s.channel.move.stage==='Talbühne','old release blocked');
   path('list','filter-gesperrt','case-6');
   expect(text('Überschneidung')&&get('approve').disabled&&s.ledger.length===1,'new overlap from changed base');
   path('slot-edit','slot-own');value('start','19:00');fill();click('slot-save');approve();finish();
   expect(s.pkg.base===1&&s.pkg.plan.move.stage==='Talbühne'&&s.pkg.plan.ash.start==='19:00','reconstructed schedule');
   path('slot-review','sweep-both');update('publish');
   expect(s.count===1&&!s.channel.ash&&!s.pkg,'new reports revoke prepared package');
   freshStart(7);click('slot-keep');value('reason',grounds[2]);path('slot-save','sweep-same');
   expect(!s.count&&!s.pkg&&s.channel.dawn.start==='22:00'&&!get('approve'),'real original preserved');
   freshStart(6,true);click('slot-src-0');fill();path('slot-save','approve','consent','sign','backup','final','publish');
   expect(s.channel.ash.start==='19:00'&&s.count===1&&s.pkg.reference,'manual steps');
   example('mixed');path('slot-resolve','slot-src-0');fill();click('slot-save');approve();finish();
   const joint=s.pkg;
   path('change','recheck');update('publish');
   expect(!s.count&&!release(joint)&&s.channel['demo-set'].start==='18:00'&&!s.channel.forest,'joint recall');
   freshStart();click('slot-src-0');fill();entry().slot.event='unknown';update('slot-save');
   expect(!s.ledger.length&&!s.pkg,'identity');
   expect(!performance.getEntriesByType('resource').length,'offline');
""" + BROWSER_END


# Exercise the real scheduled callbacks, including interruption in each phase.
TIMED_PROBE = """
<script>
(async () => {
 const result={width:innerWidth, failures:[], steps:0};
 const wait=ms=>new Promise(resolve=>setTimeout(resolve,ms));
 const check=(ok,label)=>{result.steps++;if(!ok)result.failures.push(label)};
 const get=id=>document.querySelector('[data-a="'+id+'"]');
 const run=(...items)=>items.forEach(id=>{
   const el=get(id);
   for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;
   if(!el.getBoundingClientRect().width||el.disabled)throw Error(id);
   el.click()
 });
 try{
   run('login','factor');
   for(const service of ['signer','github','nas']){
     const select=document.querySelector('#example');
     select.value='start';select.dispatchEvent(new Event('change',{bubbles:true}));
     run('approve','home');
     check(main.innerText.includes('Das System arbeitet')&&s.pkg.busy,'system working');
     if(service==='nas')await wait(850);
     check(s.pkg.stage===(service==='nas'?1:0),'phase before interruption');
     run(service==='nas'?'safe':'sys',service,'box');
     await wait(1700);
     check(!s.pkg.busy&&!get('publish')&&!s.count,'interrupted '+service);
     const text=main.innerText;
     check(text.includes({signer:'Signierdienst offline',github:'GitHub offline',nas:'Synology nicht erreichbar'}[service])&&
       !text.includes('Kopie auf der Synology fehlt'),'precise cause');
     run(service==='nas'?'safe':'sys',service,'box');
     check(!get('publish'),'no implicit continuation');
     run('retry');await wait(1700);
     check(get('publish')&&s.pkg.a&&s.pkg.b&&s.pkg.reference,'resumed');
     run('publish','duplicate');check(s.count===1&&s.history.length===1,'exactly once')
   }
   check(!performance.getEntriesByType('resource').length,'offline')
 }catch(e){result.failures.push(e.message)}
 parent.document.getElementById('evidence').textContent=JSON.stringify(result);
})();
</script>
"""


CHECKLIST_PROBE = """
<script>
(() => {
 const result={width:innerWidth, failures:[], numbers:[]};
 const expect=(ok,label)=>{if(!ok)result.failures.push(label)};
 try{
   const items=[...document.querySelectorAll('main input[type=checkbox]')];
   const bar=document.querySelector('progress'),output=document.querySelector('output');
   const progress=n=>expect(bar.max===80&&bar.value===n&&output.innerText===n+' von 80 Punkten geprüft','progress '+n);
   const link=document.querySelector('a');
   result.link=link.getAttribute('href');
   expect(link.getBoundingClientRect().width>0,'preview link');
   document.querySelector('summary').click();
   expect(document.querySelector('details').open,'help');
   expect(items.length===80,'checkbox count');
   progress(0);
   items.forEach((box,i)=>{
     const label=box.closest('label'),number=label.querySelector('b');
     expect(number.getBoundingClientRect().width>0&&label.innerText.startsWith(number.innerText),'visible '+i);
     result.numbers.push(number.innerText.trim());
     box.click();
     expect(box.checked,'checked '+i);
     progress(i+1)
   });
   const reset=document.querySelector('button');
   window.confirm=()=>false;reset.click();progress(80);
   expect(items.every(box=>box.checked),'cancel');
   window.confirm=()=>true;reset.click();progress(0);
   expect(items.every(box=>!box.checked),'reset');
   expect(document.documentElement.scrollWidth<=innerWidth,'overflow');
   expect(performance.getEntriesByType('resource').length===0,'remote resources');
 }catch(e){result.failures.push(e.message)}
 parent.document.getElementById('evidence').textContent=JSON.stringify(result);
})();
</script>
"""


# Decisions are per appearance. Only the complete offer has publishing authority.
REVIEW_PROBE = BROWSER_START + """
   const text=t=>main.innerText.includes(t);
   const usable=a=>!!get(a)&&!get(a).disabled;
   const field=(k,v)=>{
     const input=main.querySelector('[data-field="'+k+'"]');
     if(!input)throw Error('Missing input '+k);
     input.value=v;input.dispatchEvent(new Event('input',{bubbles:true}));fits('field '+k)
   };
   const justify=()=>{field('reason','Bühnenansage');field('note','Privat <i>Prüfnotiz</i>')};
   const own=(start,length)=>{click('slot-own');field('start',start);field('length',length);justify()};
   const start=(id,manual=false)=>{
     path('reset','clear');if(manual)click('manual');
     path('login','factor','list','case-'+id)
   };
   const prepareOffer=()=>{
     click('approve');
     if(s.manual)path('consent','sign','backup','final');
     else for(let i=0;i<2;i++){clearTimeout(timer);advancePackage(s.pkg);fits('automatic')};
     expect(usable('publish')&&s.pkg.stage===2&&s.pkg.a&&s.pkg.b&&s.pkg.reference,'both copies and reference')
   };
   const makePair=(manual=false)=>{
     start(0,manual);click('slot-edit');own('18:20','30');
     path('slot-save','sweep-both','sys','mixed','login','factor','list','case-0');
     expect(text('18:25–18:55')&&text('Neue Abweichung')&&!text('Neue Zeit bestätigt')&&
       usable('slot-first')&&usable('slot-resolve')&&!usable('approve'),'both editable');
     expect(totals().all===9&&totals().locks===4&&totals().clarify===4&&totals().editable===9,'two unresolved');
     path('home');expect(['case-0','case-8'].every(key=>get(key).closest('[data-todo]')),'home two actions');
     path('sys');expect(main.querySelector('dl')&&
       [...main.querySelectorAll('dt')].some(el=>el.textContent==='Redaktionell bearbeitbar'&&el.nextElementSibling.textContent==='9'),'system');
     click('box');expect(text('Glutwald')&&text('Waldzeichen')&&!usable('publish'),'package status');
     path('list','filter-klärbar');expect(main.querySelectorAll('.item').length===4&&get('case-0')&&get('case-8'),'clarifiable');
     path('filter-gesperrt','case-0','recheck');
     expect(!usable('approve')&&text('Neue Abweichung'),'freshness cannot resolve')
   };
   const solveFirst=()=>{path('slot-first','slot-src-0');justify();click('slot-save')};
   const solveSecond=()=>{path('slot-resolve','slot-src-0');field('length','30');justify();click('slot-save')};
   const confirmPair=()=>{
     expect(usable('approve')&&text('gemeinsam')&&text('18:25–18:55')&&text('20:15–20:45'),'proposal visible');
     expect(!blocked(s.cases[0])&&!blocked(partner())&&totals().locks===2,'pair cleared for review');
     const n=s.ledger.length;update('slot-save');
     expect(n===s.ledger.length&&!s.count&&!s.pkg,'no duplicate decision');
     prepareOffer();
     const before=s.history.length;
     update('approve');update('consent');
     expect(!JSON.stringify(s.pkg).includes('Prüfnotiz')&&!JSON.stringify(s.pkg).includes('Bühnenansage')&&
       !text('Prüfnotiz')&&!text('Bühnenansage'),'private package');
     expect(s.history.length===before&&s.pkg.group===s.cases[0].rev&&s.pkg.rev===partner().rev,'one joint approval, both versions');
     click('publish');update('publish');
     expect(s.count===1&&s.published.length===1&&s.cases[0].released===1&&partner().released===1&&
       span(s.channel['demo-set'])==='18:25–18:55'&&span(s.channel.forest)==='20:15–20:45','both released once');
     expect(s.cases[0].status==='Veröffentlicht'&&partner().status==='Veröffentlicht'&&!usable('publish'),'complete');
     path('list','filter-erledigt');
     expect(!!get('case-0')&&!!get('case-8'),'both in history')
   };
   const prepared=()=>{
     start(6);click('slot-src-1');field('length','45');justify();click('slot-save');prepareOffer()
   };
   for(const dark of [false,true]){
     document.documentElement.style.colorScheme=dark?'dark':'light';
     document.documentElement.style.fontSize=dark?'24px':'16px';
     for(const reverse of [false,true]){
       makePair(dark);
       if(reverse)solveSecond();else solveFirst();
       const saved=(reverse?partner():s.cases[0]).ruling;
       expect(!usable('approve')&&!usable('publish')&&!s.pkg&&totals().locks===4,'one unresolved');
       update('approve');update('consent');expect(!s.pkg&&!s.count,'no individual offer');
       if(reverse)solveFirst();else solveSecond();
       expect(saved===(reverse?partner():s.cases[0]).ruling&&totals().locks===2,'first decision retained');
       confirmPair()
     }
     for(const keep of [false,true])for(const minutes of [29,30,31]){
       if(keep){
         start(7);click('slot-keep');justify();click('slot-save')
       }else{prepared();click('publish')}
       path('sys','age-'+minutes,'list',keep?'case-7':'case-6','slot-edit');
       const published=JSON.stringify(s.channel),r=entry().ruling,count=s.count;
       expect(usable('slot-own')===(minutes===29)&&usable('recheck'),'before refresh '+minutes);
       const badges=[...main.querySelectorAll('[data-time-state] .tag')].map(el=>el.getBoundingClientRect());
       expect(badges.length===2&&badges[0].bottom<=badges[1].top,'distinct states');
       click('recheck');
       expect(usable('slot-own')&&age()===0&&text('Keine neue Abweichung')&&text(s.checked)&&
         text('Freiwillige Bearbeitung')&&!text('Deine Entscheidung wird benötigt')&&
         text(keep?'22:00–23:00':'19:30–20:15'),'successful refresh '+minutes);
       if(minutes===31){
         path('slot-outage','recheck');
         expect(!usable('slot-own')&&text('abgebrochen')&&!text('Vollständig geprüft um')&&age()===1,'failed refresh');
         click('recheck');expect(text('Pflichtquelle')&&age()===2,'still unavailable');
         path('slot-outage','recheck');expect(usable('slot-own')&&age()===0,'recovery')
       }
       click('slot-close');
       expect(JSON.stringify(s.channel)===published&&entry().ruling===r&&s.count===count,'unchanged current decision')
     }
     for(const held of [false,true])for(const edited of [false,true]){
       prepared();if(held)click('hold');
       const pk=s.pkg,proof=JSON.stringify(pk),decision=entry().ruling;
       path('slot-review','slot-edit');
       if(edited){own('19:35','45');click('slot-cancel')}
       path('slot-close','box');
       expect(s.pkg===pk&&JSON.stringify(pk)===proof&&entry().ruling===decision&&s.count===0,'draft did not mutate approval');
       expect(usable('publish')===!held,'hold preserved');
       if(held){expect(usable('retry')&&text('Veröffentlichung zurückgestellt'),'resume required');click('retry')}
       click('publish');expect(s.count===1&&s.channel.ash.start==='19:30','only approved data')
     }
   }
   document.documentElement.style.fontSize='16px';
   prepared();path('slot-review','slot-edit');own('19:35','45');
   click('slot-change');expect(!usable('slot-save')&&text('geändert'),'draft invalidated');
   path('slot-cancel','slot-close','box');update('publish');
   expect(!s.count&&!s.pkg,'cancel cannot revive stale offer');
   prepared();path('slot-review','slot-edit');own('19:35','45');
   click('slot-other');expect(s.count===1&&!usable('slot-save'),'new base');
   path('slot-cancel','slot-close','box');update('publish');
   expect(!s.pkg&&!s.channel.ash&&s.count===1&&s.cases[6].ruling,'cannot resume old predecessor');
   prepared();path('slot-review','slot-edit');advance(30);path('slot-close','box');
   expect(!usable('publish'),'expired after close');
   prepared();path('slot-review','slot-edit');toggleFault('ref');path('slot-close','box');
   expect(!usable('publish'),'reference unavailable');
   prepared();path('publish','sys','internet','list','case-6','slot-edit','recheck');
   expect(text('Heimanschluss offline')&&!usable('slot-own')&&s.channel.ash.start==='19:30','home offline');
   for(const changeFirst of [true,false]){
     makePair();solveFirst();solveSecond();prepareOffer();
     const old=s.pkg,unchanged=(changeFirst?partner():s.cases[0]).ruling;
     path('slot-review',changeFirst?'slot-peer-change':'sweep-both');
     expect(!s.pkg&&!release(old)&&!s.count&&!usable('approve'),'withdraw joint offer');
     expect((changeFirst?partner():s.cases[0]).ruling===unchanged,'other decision remains');
     if(changeFirst)click('slot-first');
     click('slot-src-0');justify();click('slot-save');
     expect(usable('approve')&&unchanged===(changeFirst?partner():s.cases[0]).ruling,'only changed member reopened');
     prepareOffer();expect(!release(old),'old evidence still invalid');
     click('publish');expect(s.count===1&&s.channel.forest&&s.published.length===1,'corrected pair published')
   }
   makePair();path('slot-first','slot-src-0');justify();click('slot-change');
   expect(!usable('slot-save'),'new source while resolving');
   update('slot-save');expect(!s.pkg&&s.ledger.length===1,'stale selection rejected');
   path('slot-cancel','slot-src-0');justify();click('slot-peer-change');
   expect(usable('slot-save'),'unrelated ruling draft survives');click('slot-save');
   expect(!s.pkg&&partner().disputed&&!usable('approve'),'no partial packet');
   expect(performance.getEntriesByType('resource').length===0,'offline');
""" + BROWSER_END


VISITOR_PROBE = BROWSER_START + """
   const impact=()=>main.querySelector('.impact')?.innerText||'';
   const has=(...parts)=>parts.every(t=>impact().includes(t));
   const field=(k,v)=>{
     const input=main.querySelector('[data-field="'+k+'"]');
     input.value=v;input.dispatchEvent(new Event('input',{bubbles:true}));fits('field '+k)
   };
   const reach=a=>{
     const b=get(a);
     b.scrollIntoView({block:'center'});
     const r=b.getBoundingClientRect();
     expect(r.top>=0&&r.bottom<=nav.getBoundingClientRect().top+1&&
       b.contains(document.elementFromPoint(r.left+r.width/2,r.top+r.height/2)),a+' erreichbar')
   };
   for(const scheme of ['light','dark'])for(const size of [16,20,24]){
     document.documentElement.style.colorScheme=scheme;
     document.documentElement.style.fontSize=size+'px';
     restart();click('list');
     const expected=[
       ['Beginn und Ende jeweils 15 Minuten später','Dauer unverändert','Favorit','Erinnerungen'],
       ['Talbühne','Favorit','Bühne in aktiven Erinnerungen'],
       ['ohne bisherige Zuordnung','Favoriten'],
       ['Auftritt entfällt','Favoritenmarkierung','deaktiviert'],
       ['eigener Auftritt','Keine Übertragung','Nachtmoor','Eisenflut'],
       ['Profiltext','Erinnerungszeiten bleiben gleich'],
       ['widersprüchlich','Keine verlässliche'],
       ['unvollständig','Ende und Dauer prüfen']
     ];
     expected.forEach((parts,i)=>{
       click('case-'+i);
       expect(has('Auswirkungen für Besucher',...parts),'Fall '+i);
       expect(main.querySelectorAll('.impact').length===1,'ein Bereich');
       if(i<6){
         const proof=Array.from(main.querySelectorAll('summary')).find(e=>e.innerText.includes(i?'Quellenbeleg anzeigen':'Quellen vergleichen'));
         proof.click();fits('Quelle '+i);
         const evidence=proof.parentElement.innerText;
         expect(evidence.includes('Simulation')&&evidence.includes('13:03 Uhr (MESZ)'),'Quelle '+i);
         if(i===0)expect(evidence.includes('Festivalspielplan')&&evidence.includes('Bandseite')&&has('7. Juli 2027'),'Zeitquellen');
         if(i===1)expect(evidence.includes('Keine einzelne Quelle')&&has('Prüfzeitpunkt unbekannt'),'keine Belege erfinden');
         reach(i===4?'identity':'approve')
       }else{
         expect(!get('approve')&&get('slot-src-0'),'Klärung');
         if(i===6)expect(get('slot-src-1')&&main.innerText.includes('19:30')&&main.innerText.includes('19:00'),'Widerspruch');
         reach('slot-own')
       }
       click('list')
     });
     path('case-0','change');
     expect(has('Fassung 2','Neue Prüfung ausstehend')&&!has('13:03')&&get('approve').disabled,'veraltet');
     click('recheck');
     expect(has('13:06','30 Minuten später')&&!get('approve').disabled,'neue Zeit');
     path('slot-edit','slot-own');field('start','18:00');field('length','45');field('reason','Bühnenansage');
     expect(main.innerText.includes('Dauer von 30 auf 45 Minuten'),'Dauer im Entwurf');
     reach('slot-save');click('slot-save');
     expect(has('Dauer von 30 auf 45 Minuten','Deine Zeitentscheidung','noch nicht erneut geprüft'),'Dauer bestätigt');
     click('sweep-same');
     expect(has('13:06','Erneut geprüft','13:21'),'Prüfung und Entscheidung');
     click('sweep-diff');
     expect(has('Neue Angaben','13:36')&&!has('Deine Zeitentscheidung','13:06')&&!get('approve'),'neue Quellen');
     path('slot-outage','recheck');
     expect(has('13:36')&&!has('13:37'),'Ausfall');
     path('slot-outage','recheck');expect(has('13:38'),'Wiederanlauf');
     restart();path('sys','mixed','login','factor','list','case-0');
     expect(has('Glutwald','Waldzeichen','15 Minuten später','widersprüchlich')&&get('approve').disabled,'gemeinsame Folgen');
     reach('slot-resolve');
     restart();path('case-0','cut','approve','consent','during','recover');
     expect(has('Neue Prüfung ausstehend')&&!has('Freigegeben')&&!s.pkg,'alte Zustimmung');
     click('recheck');expect(has('30 Minuten später')&&!get('approve').disabled,'erneut verfügbar');
   }
""" + BROWSER_END


class OperatorPreviewTest(unittest.TestCase):
    def test_mobile_visitor_impact_and_evidence(self):
        self._check_page(PAGE, VISITOR_PROBE)

    def test_mobile_joint_decisions_and_drafts(self):
        self._check_page(PAGE, REVIEW_PROBE)

    def test_mobile_editorial_times(self):
        self._check_page(PAGE, TIME_PROBE)

    def test_mobile_operator_workflow(self):
        self._check_page(PAGE, PROBE)

    def test_mobile_operator_checklist(self):
        self._check_page(PAGE.with_name("PHASE_09G_PI_PRUEFLISTE.html"), CHECKLIST_PROBE)

    def test_mobile_operator_interrupted_preparation(self):
        self._check_page(PAGE, TIMED_PROBE)

    def _check_page(self, page, probe):
        edge = Path(os.environ.get("ProgramFiles(x86)", "")) / "Microsoft/Edge/Application/msedge.exe"
        browser = str(edge) if edge.is_file() else shutil.which("chromium") or shutil.which("google-chrome")
        if not browser:
            self.skipTest("Kein vorhandener Chromium-Browser für die lokale Entwurfsprüfung.")
        source = page.read_text(encoding="utf-8")
        self.assertIn("connect-src 'none'", source)
        self.assertIn("default-src 'none'", source)
        self.assertNotRegex(source, r'(?i)\b(?:fetch|XMLHttpRequest|WebSocket|localStorage|sessionStorage|sendBeacon)\b')
        self.assertNotRegex(source, r'(?i)\b(?:src|href)\s*=\s*["\']https?:')
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp)
            for width in (320, 360, 390, 412, 430, 768, 960, 1440):
                with self.subTest(width=width):
                    body = source.replace("</body>", probe + "</body>")
                    fixture = path / "review.html"
                    fixture.write_text('<meta charset="utf-8"><pre id="evidence"></pre><iframe style="width:'
                        + str(width) + 'px;height:1200px;border:0" srcdoc="' + html.escape(body, quote=True)
                        + '"></iframe>', encoding="utf-8")
                    proc = subprocess.run([browser, "--headless", "--disable-gpu", "--disable-extensions",
                        "--disable-background-networking", "--no-first-run", "--no-default-browser-check",
                        "--host-resolver-rules=MAP * ~NOTFOUND", "--window-size=1600,1400",
                        "--user-data-dir=" + str(path / ("profile-" + str(width))),
                        "--virtual-time-budget=20000" if probe == TIMED_PROBE else "--virtual-time-budget=1500", "--dump-dom", fixture.as_uri()],
                        capture_output=True, timeout=40)
                    self.assertEqual(proc.returncode, 0)
                    match = re.search(rb'<pre id="evidence">([^<]+)</pre>', proc.stdout)
                    self.assertIsNotNone(match, proc.stderr[-500:])
                    result = json.loads(match[1])
                    self.assertEqual(width, result.pop("width"))
                    self.assertEqual([], result["failures"], result)
                    if page != PAGE:
                        self.assertEqual([f"{i:02d}" for i in range(1, 81)], result["numbers"])
                        self.assertEqual(PAGE.name, result["link"])
                        self.assertTrue((page.parent / result["link"]).is_file())
                        continue
                    if probe == VISITOR_PROBE:
                        self.assertGreaterEqual(result["steps"], 300, result)
                    elif probe == TIMED_PROBE:
                        self.assertEqual(22, result["steps"], result)
                    elif probe == TIME_PROBE:
                        self.assertGreaterEqual(result["steps"], 677, result)
                    elif probe == REVIEW_PROBE:
                        self.assertGreaterEqual(result["steps"], 400, result)
                    else:
                        self.assertGreaterEqual(result["steps"], 935, result)
                    if os.environ.get("RHZ_OPERATOR_REPORT") == "1":
                        print(width, result["steps"], "OK")
