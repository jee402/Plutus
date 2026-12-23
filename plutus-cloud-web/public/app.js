import {readLock, createLock, verifyLock} from './web-lock.js';
import {parseLedger, renderLiveLedger} from './live-ledger.js';
import {accounts,categories,transactions,budgets,goals,recurring,monthlyLimit,asOf,current,previous,allTags,daysRemaining,safeSpend,formatMoney,totals,balance,monthRows,spendByCategory,filterTransactions} from './data.js';

const $=id=>document.getElementById(id);
const esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const demoRoutes={overview:'Overview',transactions:'Transactions',accounts:'Accounts',budgets:'Budgets',analytics:'Analytics',goals:'Goals',recurring:'Recurring',portfolio:'Portfolio',settings:'Settings'};
let routes=demoRoutes;
const liveRoutes={overview:'Overview',transactions:'Transactions',settings:'Settings'};
let liveRows=null, liveStatus='Connecting…', liveSaved=null, liveStop=null, liveEpoch=0, liveQuery='', liveMonth=new Date().getFullYear()+'-'+String(new Date().getMonth()+1).padStart(2,'0');
const icons={
  eye:'<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
  hidden:'<path d="m3 3 18 18M10.5 10.5a2 2 0 0 0 3 3M2 12s3.5-7 10-7c6.5 0 10 7 10 7a17 17 0 0 1-2 3M6 17c1.7 1.3 3.6 2 6 2 2.2 0 4.2-.7 5.8-1.8"/>',
  food:'<path d="M5 3v8m4-8v8M5 7h4M7 11v10M17 3c-4 4-4 9 0 10v8"/>',
  bank:'<path d="m3 9 9-5 9 5M4 10h16M6 10v8m6-8v8m6-8v8M3 20h18"/>',
  car:'<path d="m5 10 2-5h10l2 5M4 10h16v7H4zM7 17v3m10-3v3M7 13h1m8 0h1"/>',
  bag:'<path d="M5 8h14l1 13H4zM9 8V6a3 3 0 0 1 6 0v2"/>',
  home:'<path d="m3 11 9-8 9 8M5 10v11h14V10M10 21v-7h4v7"/>',
  shield:'<path d="M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6zM8 12l3 3 5-6"/>',
  laptop:'<rect x="5" y="4" width="14" height="12" rx="2"/><path d="M2 19h20"/>',
  plane:'<path d="m3 11 18-7-7 17-3-7zM11 14l10-10"/>',
  play:'<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m10 8 6 4-6 4z"/>',
  music:'<path d="M9 18V5l11-2v13M9 18c0 2-6 4-6 0s6-4 6 0m11-2c0 2-6 4-6 0s6-4 6 0"/>',
  transfer:'<path d="M3 8h18l-5-5M21 16H3l5 5"/>',
  default:'<path d="M5 3h14v18l-3-2-4 2-4-2-3 2zM8 8h8M8 12h8"/>'
};
const icon=name=>'<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'+(icons[name]||icons.default)+'</svg>';
const categoryIcon=c=>({'Food & drinks':'food',Transport:'car',Shopping:'bag',Housing:'home',Income:'bank',Transfer:'transfer',Entertainment:'play',Health:'shield'}[c]||'default');
let lockEpoch=0, lockBusy=false, lockSetup=false, idleTimer=null;
let active=false, user=null, demoMode=false, authApi=null, route='overview', selected=transactions[0].id, accountId='kotak', analyticsPeriod='2026-12', menuOpen=false;
let privacy=false;try{privacy=localStorage.getItem('plutus-hide')==='true'}catch{}
const filters={query:'',type:'',account:'',category:'',subcategory:'',tags:[],from:'2026-12-01',to:asOf,sort:'newest'};
const money=(v,dec=0,signed=false)=>privacy?'<span class="money-mask" aria-label="Amount hidden"><span class="currency">₹</span>'+ '<i></i>'.repeat(6)+'</span>':esc((signed&&v>0?'+':'')+formatMoney(v,dec));
const signedAmount=r=>r.type==='expense'?-r.amount:r.amount;
const amountClass=r=>r.type==='income'?'positive':r.type==='transfer'||r.type==='adjustment'?'muted':'';
const accountName=id=>accounts.find(a=>a.id===id)?.name||'Unknown account';
const dateLabel=d=>new Date(d+'T12:00:00').toLocaleDateString('en-IN',{day:'numeric',month:'short',year:'numeric'});
const percent=(a,b)=>b?Math.round((a/b-1)*100):null;
const ratio=(v,t)=>t?Math.min(100,Math.max(0,v/t*100)):0;
const head=(title,sub='',action='')=>'<div class="page-heading"><div><h1>'+esc(title)+'</h1>'+(sub?'<p>'+esc(sub)+'</p>':'')+'</div>'+action+'</div>';
const panel=(title,body,action='',extra='')=>'<section class="panel '+extra+'"><div class="panel-head"><h2>'+esc(title)+'</h2>'+action+'</div>'+body+'</section>';
const progress=(v,t,color='var(--blue)')=>privacy?'<div class="progress" aria-label="Progress hidden"></div>':'<div class="progress" role="img" aria-label="'+Math.round(ratio(v,t))+' percent"><span style="width:'+ratio(v,t)+'%;background:'+color+'"></span></div>';
const chip=(c,cl='')=>'<span class="chip '+cl+'">'+esc(c)+'</span>';
const tags=t=>t.length?'<div class="tag-list">'+t.map(x=>chip('#'+x,'neutral')).join('')+'</div>':'<span class="muted small">No tags</span>';
const metric=(label,v,cls='',note='')=>'<section class="panel metric"><span class="label">'+esc(label)+'</span><span class="number money-lg '+cls+'">'+money(v)+'</span>'+(note?'<span class="small muted">'+note+'</span>':'')+'</section>';
const link=(r,label)=>'<a href="#'+r+'">'+esc(label)+' →</a>';
const pair=(name,value)=>'<div class="pair"><span class="muted">'+esc(name)+'</span><span>'+value+'</span></div>';
const empty=(msg,sub='')=>'<div class="empty"><strong>'+esc(msg)+'</strong>'+(sub?'<span>'+esc(sub)+'</span>':'')+'</div>';
const now=totals(current), before=totals(previous), allBalance=accounts.reduce((s,a)=>s+balance(a.id),0);
const comparison=(a,b)=>{const n=percent(a,b);return privacy?'Comparison hidden':n===null?'No previous baseline':(n>0?'+':'')+n+'% vs 1–19 Nov'};
function chart(rows,mode='daily'){
  if(privacy)return '<div class="chart-hidden">'+icon('hidden')+'<p>Chart concealed</p></div>';
  const entries=mode==='daily'?Array.from({length:31},(_,i)=>({label:String(i+1),v:rows.filter(r=>r.date.slice(-2)===String(i+1).padStart(2,'0')&&r.type==='expense').reduce((s,r)=>s+r.amount,0)})):
  Array.from({length:6},(_,i)=>{const m=String(i+7).padStart(2,'0'),v=totals(monthRows('2026-'+m));return {label:['Jul','Aug','Sep','Oct','Nov','Dec'][i],v:v.spending,income:v.income}});
  const max=Math.ceil(Math.max(1,...entries.flatMap(e=>[e.v,e.income||0]))/500000)*500000;
  const w=720,h=210,left=68,right=12,top=12,bottom=30,plot=h-top-bottom,step=(w-left-right)/entries.length;
  let lines='',bars='';
  for(let i=0;i<=4;i++){const y=top+plot*i/4;lines+='<line x1="'+left+'" y1="'+y+'" x2="'+(w-right)+'" y2="'+y+'" stroke="#343943" stroke-dasharray="3 4"/><text x="'+(left-8)+'" y="'+(y+4)+'" text-anchor="end">'+esc(formatMoney(max*(1-i/4)))+'</text>'}
  entries.forEach((e,i)=>{const x=left+i*step+step*.16; const series=mode==='daily'?[[e.v,'#ACC6FF','Spending']]:[[e.income,'#86C6A7','Income'],[e.v,'#ACC6FF','Spending']];
    series.forEach(([v,c,name],j)=>{const bw=step*(mode==='daily'?.62:.30);const height=plot*v/max; if(v>0)bars+='<rect tabindex="0" role="img" aria-label="'+esc(e.label+' '+name+' '+formatMoney(v,2))+'" x="'+(x+j*(bw+3))+'" y="'+(top+plot-height)+'" width="'+bw+'" height="'+height+'" rx="4" fill="'+c+'"><title>'+esc(e.label+' · '+name+' '+formatMoney(v,2))+'</title></rect>'});
    if(mode!=='daily'||i%5===0||i===30)bars+='<text x="'+(x+step*.3)+'" y="'+(h-8)+'" text-anchor="middle">'+e.label+'</text>';
  });
  return '<div class="chart"><svg viewBox="0 0 '+w+' '+h+'" role="img" aria-label="'+(mode==='daily'?'Daily spending in INR':'Monthly income and spending in INR')+'">'+lines+bars+'</svg></div>';
}
function listItem(r){return '<div class="item"><div class="avatar">'+icon(categoryIcon(r.category))+'</div><div class="item-content"><a href="#transactions" data-jump="'+esc(r.id)+'"><strong>'+esc(r.merchant)+'</strong></a><div class="muted">'+esc(r.subcategory||r.category)+' · '+esc(dateLabel(r.date).replace(' 2026',''))+'</div></div><span class="number '+amountClass(r)+'">'+money(signedAmount(r),2,r.type==='income')+'</span></div>'}
function budgetRows(){return budgets.map(b=>{const spent=current.filter(r=>r.type==='expense'&&r.category===b.category).reduce((s,r)=>s+r.amount,0);return '<div class="budget-row"><div class="row small"><strong>'+esc(b.category)+'</strong><span>'+money(spent)+' / '+money(b.limit)+'</span></div>'+progress(spent,b.limit,spent>b.limit?'var(--negative)':'var(--blue)')+'</div>'}).join('')}
function overview(){const unc=current.filter(r=>r.category==='Uncategorised').length;
  return head('Overview','December 2026 · through 19 Dec · Read-only','<span class="chip neutral">Synthetic preview</span>')+
  '<div class="bento"><div class="stack">'+
  '<section class="panel metric balance-panel"><span class="label">Total balance across accounts</span><span class="number money-xl">'+money(allBalance,2)+'</span><div class="row"><span class="muted small">3 accounts · INR</span>'+link('accounts','Accounts')+'</div></section>'+
  '<section class="panel hero metric"><span class="label">Safe to spend</span><span class="number">'+money(safeSpend)+'</span><span>'+money(Math.floor(safeSpend/daysRemaining))+' / day · '+daysRemaining+' days left</span>'+progress(monthlyLimit-safeSpend,monthlyLimit,'#263b66')+'<div class="row small"><span>December budget</span><strong>'+money(monthlyLimit)+'</strong></div></section>'+
  panel('Accounts',accounts.map(a=>'<div class="item"><div class="avatar">'+icon('bank')+'</div><div class="item-content"><strong>'+esc(a.name)+'</strong><span class="muted">'+a.kind+'</span></div><strong>'+money(balance(a.id))+'</strong></div>').join(''),link('accounts','View'))+
  panel('Needs attention','<div class="row"><span>'+unc+' uncategorised transactions</span><a href="#transactions" data-uncategorised>Review →</a></div><div class="item"><div class="avatar">'+icon('play')+'</div><div class="item-content"><strong>Netflix</strong><div class="muted">Next bill · 22 Dec</div></div><span>'+money(recurring[0].amount)+'</span></div>',link('recurring','Upcoming'))+
  '</div><div class="stack"><div class="grid3">'+metric('Income',now.income,'positive',comparison(now.income,before.income))+metric('Spending',now.spending,'',comparison(now.spending,before.spending))+metric('Net savings',now.net,now.net>=0?'positive':'negative')+'</div>'+
  panel('Spending activity',chart(current)+'<div class="row small"><span class="muted">Daily expenses · December</span><span>'+money(now.spending)+'</span></div>',link('analytics','Analytics'))+
  '<div class="grid2">'+panel('Budget progress',budgetRows(),link('budgets','View'))+panel('Recent transactions',current.slice(0,6).map(listItem).join(''),link('transactions','View all'))+'</div></div></div>';
}
function options(items,value,all){return '<option value="">'+esc(all)+'</option>'+items.map(i=>{let v=typeof i==='string'?i:i.id, n=typeof i==='string'?i:i.name;return '<option value="'+esc(v)+'" '+(value===v?'selected':'')+'>'+esc(n)+'</option>'}).join('')}
function rowsTable(rows,withTags=true){
  if(!rows.length)return empty('No matching transactions','Try a different search or reset your filters.');
  return '<div class="table-scroll"><table><thead><tr><th>Merchant / description</th><th>Date</th><th>Account</th><th>Category</th>'+(withTags?'<th>Tags</th>':'')+'<th>Amount</th></tr></thead><tbody>'+rows.map(r=>'<tr tabindex="0" data-id="'+esc(r.id)+'" class="'+(selected===r.id?'selected':'')+'" aria-label="'+esc(r.merchant)+' transaction"><td><strong>'+esc(r.merchant)+'</strong><div class="muted">'+(privacy?'Description concealed':esc(r.description||'No description'))+'</div></td><td>'+esc(dateLabel(r.date).replace(' 2026',''))+'</td><td>'+esc(accountName(r.account))+'</td><td>'+chip(r.category,r.category==='Uncategorised'?'warn':r.type==='income'?'good':r.type==='transfer'?'neutral':'')+(r.subcategory?'<div class="muted">'+esc(r.subcategory)+'</div>':'')+'</td>'+(withTags?'<td>'+tags(r.tags)+'</td>':'')+'<td class="number '+amountClass(r)+'">'+money(signedAmount(r),2,r.type==='income')+'</td></tr>').join('')+'</tbody></table></div>';
}
function inspector(r){if(!r)return panel('Transaction details',empty('Select a transaction','Details will appear here.'),'','inspector');
  return '<section class="panel inspector stack"><div class="row"><h2>Transaction details</h2>'+chip('Read-only','neutral')+'</div><div class="row"><div class="avatar">'+icon(categoryIcon(r.category))+'</div><div class="item-content"><h2>'+esc(r.merchant)+'</h2><span class="muted small">'+esc(dateLabel(r.date))+'</span></div></div><div class="number money-xl '+amountClass(r)+'">'+money(signedAmount(r),2,r.type==='income')+'</div><div>'+pair('Type',esc(r.type.charAt(0).toUpperCase()+r.type.slice(1)))+pair('Account',esc(accountName(r.account)))+(r.destination?pair('Destination',esc(accountName(r.destination))):'')+pair('Category',chip(r.category))+pair('Subcategory',esc(r.subcategory||'None'))+'</div><div><p class="label">Tags</p>'+tags(r.tags)+'</div><div><p class="label">Description</p><div class="description">'+(privacy?'<span class="muted">Description concealed</span>':esc(r.description||'No description'))+'</div></div><div><p class="label">Source</p><div class="description muted">Synthetic transaction. No original bank SMS has been uploaded.</div></div></section>';
}
function renderLedger(){const list=filterTransactions(transactions,filters),r=list.find(x=>x.id===selected)||list[0];selected=r?.id||'';if($('ledger-results'))$('ledger-results').innerHTML='<div class="panel-head"><h2>Transactions</h2><span class="muted small">'+list.length+' entries</span></div>'+rowsTable(list);if($('transaction-detail'))$('transaction-detail').innerHTML=inspector(r)}
function ledger(){return head('Transactions','Search, filter and inspect your transaction history')+
  '<section class="panel filters"><label class="wide">Search<input id="tx-query" placeholder="Search merchant, description, category or tag" value="'+esc(filters.query)+'"></label><label>Type<select id="tx-type">'+options(['income','expense','transfer','adjustment'],filters.type,'All types')+'</select></label><label>Account<select id="tx-account">'+options(accounts,filters.account,'All accounts')+'</select></label><details class="filter-more" '+(filters.tags.length||filters.category||filters.subcategory?'open':'')+'><summary>Advanced filters</summary><div class="grid4"><label>Category<select id="tx-category">'+options(categories.map(c=>c.name),filters.category,'All categories')+'</select></label><label>Subcategory<select id="tx-subcategory">'+options(filters.category?(categories.find(c=>c.name===filters.category)?.sub||[]):categories.flatMap(c=>c.sub),filters.subcategory,'All subcategories')+'</select></label><label>From<input id="tx-from" type="date" value="'+esc(filters.from)+'"></label><label>To<input id="tx-to" type="date" value="'+esc(filters.to)+'"></label></div><div class="filter-tags" aria-label="Tags; all selected tags must match">'+allTags.map(t=>'<button class="control '+(filters.tags.includes(t)?'active':'')+'" data-tag="'+esc(t)+'" aria-pressed="'+filters.tags.includes(t)+'"># '+esc(t)+'</button>').join('')+'</div></details><label>Sort<select id="tx-sort"><option value="newest">Newest first</option><option value="oldest" '+(filters.sort==='oldest'?'selected':'')+'>Oldest first</option><option value="amount" '+(filters.sort==='amount'?'selected':'')+'>Largest amount</option></select></label><div><button class="control" id="reset-filters">Reset filters</button></div></section>'+
  '<div class="split"><section id="ledger-results" class="panel ledger-panel"></section><div id="transaction-detail"></div></div>';
}
function accountsPage(){const a=accounts.find(x=>x.id===accountId);return head('Accounts','Account balances and transaction history')+'<div class="stack">'+metric('Combined account balance',allBalance)+'<div class="grid3">'+accounts.map(a=>'<button class="panel account-card metric '+(a.id===accountId?'active':'')+'" data-account="'+a.id+'" aria-pressed="'+(a.id===accountId)+'"><span class="row"><span class="avatar">'+icon('bank')+'</span><span class="label">'+esc(a.kind)+'</span></span><h2>'+esc(a.name)+'</h2><span class="number money-lg">'+money(balance(a.id),2)+'</span></button>').join('')+'</div>'+panel(a.name+' · Ledger',rowsTable(filterTransactions(transactions,{account:accountId}),false),link('transactions','All transactions'))+'</div>'}
function budgetsPage(){const reserved=recurring.filter(r=>r.date.startsWith('2026-12')).reduce((s,r)=>s+r.amount,0);return head('Budgets','December 2026 · budget allocation and remaining allowance')+'<div class="stack"><div class="grid2"><section class="panel hero metric"><span class="label">Safe to spend</span><span class="number">'+money(safeSpend)+'</span><span>'+money(Math.floor(safeSpend/daysRemaining))+' / day · '+daysRemaining+' days left</span></section>'+panel('Allowance breakdown',pair('Monthly budget',money(monthlyLimit))+pair('Spent so far',money(now.spending))+pair('Upcoming bills this month',money(reserved))+pair('Remaining allowance',money(safeSpend)))+'</div>'+panel('Category budgets',budgetRows())+panel('Historical income and spending',chart(current,'monthly')+'<div class="legend"><span><i style="background:var(--positive)"></i>Income</span><span><i style="background:var(--blue)"></i>Spending</span></div>')+'</div>'}
function heatmap(rows){if(privacy)return '<div class="chart-hidden">Spending calendar concealed</div>';const days=Array.from({length:31},(_,i)=>rows.filter(r=>r.date.slice(-2)===String(i+1).padStart(2,'0')&&r.type==='expense').reduce((s,r)=>s+r.amount,0));const max=Math.max(...days,1);const start=new Date(analyticsPeriod+'-01T12:00:00').getDay();const length=new Date(Number(analyticsPeriod.slice(0,4)),Number(analyticsPeriod.slice(-2)),0).getDate();return '<div class="heatmap">'+['S','M','T','W','T','F','S'].map(d=>'<span class="dayname">'+d+'</span>').join('')+'<span style="background:transparent"></span>'.repeat(start)+days.slice(0,length).map((v,i)=>'<button type="button" data-heatday="'+(i+1)+'" style="background:'+(v?'rgba(172,198,255,'+(0.15+v/max*.65).toFixed(2)+')':'var(--surface)')+'" title="'+esc(formatMoney(v,2))+'">'+(i+1)+'</button>').join('')+'</div>'}
function analytics(){const rows=monthRows(analyticsPeriod),s=totals(rows),cat=spendByCategory(rows);const merchants={};rows.filter(r=>r.type==='expense').forEach(r=>merchants[r.merchant]=(merchants[r.merchant]||0)+r.amount);return head('Analytics','Understand where your money goes','<label class="sr-only" for="period">Month</label><select id="period" style="width:auto">'+Array.from({length:7},(_,i)=>'2026-'+String(i+6).padStart(2,'0')).reverse().map(m=>'<option '+(m===analyticsPeriod?'selected':'')+' value="'+m+'">'+new Date(m+'-01T12:00:00').toLocaleDateString('en-IN',{month:'long',year:'numeric'})+'</option>').join('')+'</select>')+'<div class="stack"><div class="grid3">'+metric('Income',s.income,'positive')+metric('Spending',s.spending)+metric('Net savings',s.net,s.net>=0?'positive':'negative')+'</div><div class="split">'+panel('Income vs spending',chart(rows,'monthly')+'<div class="legend"><span><i style="background:var(--positive)"></i>Income</span><span><i style="background:var(--blue)"></i>Spending</span></div>')+panel('Spending calendar',heatmap(rows)+'<p id="heat-detail" class="small muted">Select a day to see spending.</p>')+'</div><div class="grid2">'+panel('Spending by category','<div class="bar-list">'+cat.map(c=>'<div><div class="row"><span><i class="dot" style="background:'+c.color+'"></i> '+esc(c.name)+'</span><strong>'+money(c.amount)+'</strong></div>'+progress(c.amount,s.spending,c.color)+'</div>').join('')+'</div>')+panel('Top merchants',Object.entries(merchants).sort((a,b)=>b[1]-a[1]).slice(0,8).map(([name,value])=>'<div class="pair"><span>'+esc(name)+'</span><strong>'+money(value)+'</strong></div>').join(''))+'</div>'+panel('Spending by tag',allTags.map(tag=>{const value=rows.filter(r=>r.type==='expense'&&r.tags.includes(tag)).reduce((a,r)=>a+r.amount,0);return pair('#'+tag,money(value))}).join('')+'<p class="small muted" style="margin-top:12px">Transactions can have multiple tags; tag totals may overlap.</p>')+'</div>'}
function goalsPage(){return head('Savings goals','Track your progress toward personal targets')+'<div class="grid3">'+goals.map(g=>'<section class="panel stack"><span class="avatar">'+icon(g.icon)+'</span><h2>'+esc(g.name)+'</h2><span class="number money-lg">'+money(g.saved)+'</span><span class="muted">of '+money(g.target)+' · '+esc(g.date)+'</span>'+progress(g.saved,g.target)+'<span>'+money(g.target-g.saved)+' remaining</span></section>').join('')+'</div>'}
function recurringPage(){return head('Recurring payments','Upcoming subscriptions and commitments')+'<div class="stack">'+metric('Upcoming scheduled total',recurring.reduce((s,r)=>s+r.amount,0))+panel('Payment schedule',recurring.map(r=>'<div class="item"><span class="avatar">'+icon(r.icon)+'</span><div class="item-content"><strong>'+esc(r.name)+'</strong><span class="muted">'+esc(dateLabel(r.date))+' · '+esc(r.frequency)+' · '+esc(r.category)+'</span></div><span class="number">'+money(r.amount,2)+'</span></div>').join(''))+'</div>'}
function portfolio(){return head('Investment portfolio','Planned for the investments milestone')+'<div class="panel stack"><div class="row"><span class="avatar">'+icon('bank')+'</span>'+chip('Planned','warn')+'</div><h2>Portfolio tracking is not available yet</h2><p class="muted">Groww holdings, invested capital, market value, returns and allocation will appear here when native investment tracking is implemented. No market data or trading functionality is connected.</p><div class="grid3">'+['Invested capital','Current value','Net returns'].map(x=>'<div class="panel metric"><span class="label">'+x+'</span><span class="number money-lg">—</span></div>').join('')+'</div></div>'}
function settings(){return head('Settings & privacy','Account, display and synchronisation')+'<div class="grid2">'+panel('Google account','<div class="setting-row"><div><strong>'+esc(user?user.email||'Google account':'Demo session')+'</strong><p>'+(user?'Google identity verified. Financial data is not connected.':'Browse synthetic data without authentication.')+'</p></div><button class="control" id="exit-session">'+(user?'Sign out':'Exit demo')+'</button></div><div class="setting-row"><div><strong>Cloud synchronisation</strong><p>Android remains authoritative. Live data sync is planned for Alpha 4.</p></div>'+chip('Not connected','neutral')+'</div>')+
  panel('Privacy & display','<div class="setting-row"><div><strong>Conceal financial amounts</strong><p>Hide figures, charts and transaction descriptions on every screen.</p></div><button class="control" id="settings-privacy" aria-pressed="'+privacy+'">'+(privacy?'On':'Off')+'</button></div><div class="setting-row"><div><strong>Currency</strong><p>Indian rupees · Indian number formatting</p></div>'+chip('INR','neutral')+'</div><div class="setting-row"><div><strong>Appearance</strong><p>Obsidian Blue · dark</p></div>'+chip('Dark','neutral')+'</div>')+
  panel('Data management','<p class="muted">This preview contains sample data only. Editing categories, tags, descriptions and financial records remains Android-managed. No SMS or financial records are sent to Firebase.</p>')+panel('Version','<div class="pair"><span>Web version</span><strong>0.4.0-alpha2</strong></div><div class="pair"><span>Financial data</span>'+chip('Synthetic','warn')+'</div><div class="pair"><span>Access</span>'+chip('Read-only','neutral')+'</div>')+'</div>'}
const pages={overview,transactions:ledger,accounts:accountsPage,budgets:budgetsPage,analytics,goals:goalsPage,recurring:recurringPage,portfolio,settings};
function render(){if(!active)return;route=Object.hasOwn(routes,location.hash.slice(1))?location.hash.slice(1):'overview';$('navigation').innerHTML=Object.entries(routes).map(([id,name])=>'<a href="#'+id+'" '+(route===id?'aria-current="page"':'')+'>'+name+'</a>').join('');$('privacy').innerHTML=icon(privacy?'hidden':'eye')+(privacy?'Show amounts':'Hide amounts');$('privacy').setAttribute('aria-pressed',String(privacy));if(demoMode){$('workspace').innerHTML=pages[route]();if(route==='transactions')renderLedger()}else{$('workspace').innerHTML=renderLiveLedger({rows:liveRows,status:liveStatus,savedAt:liveSaved,privacy,route,query:liveQuery,month:liveMonth})};document.title='Plutus · '+routes[route]}
function setPrivacy(){privacy=!privacy;try{localStorage.setItem('plutus-hide',String(privacy))}catch{}render()}
function enter(isDemo){$('lock-screen').hidden=true;active=true;demoMode=isDemo;routes=isDemo?demoRoutes:liveRoutes;updateConnection();$('welcome').hidden=true;$('workspace').hidden=false;$('navigation').hidden=false;$('header-actions').hidden=false;$('footer').hidden=false;if(!Object.hasOwn(routes,location.hash.slice(1)))history.replaceState(null,'','#overview');render()}
function leave(){lockEpoch++;clearTimeout(idleTimer);$('lock-screen').hidden=true;stopLive();active=false;demoMode=false;$('welcome').hidden=false;$('workspace').hidden=true;$('workspace').replaceChildren();$('navigation').hidden=true;$('header-actions').hidden=true;$('footer').hidden=true;history.replaceState(null,'',location.pathname+location.search);document.title='Plutus — Personal finance'}
function updateConnection(){const badge=document.querySelector?.('.demo-status');if(badge)badge.textContent=demoMode?'Demo data':(typeof navigator!=='undefined'&&navigator.onLine===false?'Offline · Last received':liveStatus);const footer=$('footer');if(footer)footer.textContent=demoMode?'Plutus · Demo · Read-only':'Plutus · Alpha 4.4 · Read-only live ledger'}
function stopLive(){liveEpoch++;if(liveStop)liveStop();liveStop=null;liveRows=null;liveSaved=null;liveStatus='Connecting…';liveQuery=''}

function closeMenu(){menuOpen=false;$('navigation').classList.remove('open');$('menu').setAttribute('aria-expanded','false')}
$('privacy').addEventListener('click',setPrivacy);
$('menu').addEventListener('click',()=>{menuOpen=!menuOpen;$('navigation').classList.toggle('open',menuOpen);$('menu').setAttribute('aria-expanded',String(menuOpen))});
$('demo').addEventListener('click',()=>enter(true));
window.addEventListener('online',updateConnection);window.addEventListener('offline',()=>{if(active&&!demoMode){liveRows=null;liveSaved=null;liveStatus='Offline — reconnect to view';render()}updateConnection()});
window.addEventListener('hashchange',()=>{if(active){closeMenu();render();window.scrollTo(0,0)}});
document.addEventListener('click',async e=>{
  const b=e.target.closest('button,a,tr[data-id]');if(!b||!active)return;
  if(!demoMode){if(b.id==='lock-now'){showLock(user);return}if(b.id==='exit-session'){try{await authApi?.signOut();user=null;leave()}catch{b.textContent='Retry sign out'}}return;}
  if(b.dataset.jump){selected=b.dataset.jump;Object.assign(filters,{query:'',category:'',subcategory:'',type:'',account:'',tags:[],from:'2026-12-01',to:asOf});if(route==='transactions')render()}
  if(b.hasAttribute('data-uncategorised')){filters.category='Uncategorised';filters.subcategory='';filters.tags=[]}
  if(b.dataset.id){selected=b.dataset.id;if(route==='accounts'){location.hash='transactions';Object.assign(filters,{account:accountId,from:'2026-06-01',to:asOf,query:'',type:'',category:'',subcategory:'',tags:[]})}else{renderLedger();if(innerWidth<1020)$('transaction-detail').scrollIntoView({block:'nearest'})}}
  if(b.dataset.account){accountId=b.dataset.account;render()}
  if(b.dataset.tag){const tag=b.dataset.tag;filters.tags=filters.tags.includes(tag)?filters.tags.filter(t=>t!==tag):[...filters.tags,tag];b.classList.toggle('active',filters.tags.includes(tag));b.setAttribute('aria-pressed',String(filters.tags.includes(tag)));renderLedger()}
  if(b.id==='reset-filters'){Object.assign(filters,{query:'',type:'',account:'',category:'',subcategory:'',tags:[],from:'',to:'',sort:'newest'});render()}
  if(b.dataset.heatday&&!privacy){const d=analyticsPeriod+'-'+String(b.dataset.heatday).padStart(2,'0');$('heat-detail').textContent=dateLabel(d)+' · '+formatMoney(totals(transactions.filter(r=>r.date===d)).spending,2)}
  if(b.id==='settings-privacy')setPrivacy();
  if(b.id==='exit-session'){try{if(user&&authApi)await authApi.signOut();user=null;leave()}catch{b.textContent='Retry sign out'}}
});
document.addEventListener('keydown',e=>{if((e.key==='Enter'||e.key===' ')&&e.target.matches('tr[data-id]')){e.preventDefault();e.target.click()}});
document.addEventListener('input',e=>{if(e.target.id==='live-search'){const pos=e.target.selectionStart;liveQuery=e.target.value;render();$('live-search')?.focus();$('live-search')?.setSelectionRange(pos,pos);return}if(e.target.id==='tx-query'){filters.query=e.target.value;renderLedger()}});
document.addEventListener('change',e=>{const id=e.target.id;if(id==='live-month'){liveMonth=e.target.value;render();return}if(id==='period'){analyticsPeriod=e.target.value;render();return}if(!id.startsWith('tx-'))return;const key=id.slice(3);if(!Object.hasOwn(filters,key))return;filters[key]=e.target.value;if(key==='category'){filters.subcategory='';$('tx-subcategory').innerHTML=options(filters.category?(categories.find(c=>c.name===filters.category)?.sub||[]):categories.flatMap(c=>c.sub),'','All subcategories')}renderLedger()});
// Locking invalidates every in-flight ledger callback and removes the financial DOM.
function showLock(u, allowSetup=false) {
  if (!u || user?.uid !== u.uid) return;
  lockEpoch++; clearTimeout(idleTimer); stopLive();
  lockBusy=false; active=false; demoMode=false; lockSetup=false;
  $('workspace').replaceChildren(); $('workspace').hidden=true;
  $('navigation').hidden=true; $('header-actions').hidden=true; $('footer').hidden=true;
  $('welcome').hidden=true; $('lock-screen').hidden=false;
  $('lock-account').textContent=u.email||'Google account';
  $('lock-pin').value=''; $('lock-confirm').value='';
  let record=null, valid=true;
  try {record=readLock(localStorage,u.uid)} catch {valid=false}
  lockSetup=allowSetup&&(!record||!valid);
  $('lock-title').textContent=lockSetup?'Set your Plutus PIN':'Unlock Plutus';
  $('lock-confirm-label').hidden=!lockSetup;
  $('lock-submit').textContent=lockSetup?'Set PIN and unlock':'Unlock';
  $('lock-form').hidden=(!record||!valid)&&!lockSetup;
  $('lock-status').textContent=(!record||!valid)&&!lockSetup
    ?'Confirm your Google account to set up your PIN.'
    :lockSetup?'Choose a six-digit PIN for this browser.':'Enter your six-digit PIN.';
  $('lock-submit').disabled=false;
  document.title='Plutus · Locked';
}
function resetIdle(){
  clearTimeout(idleTimer);
  if(active&&!demoMode&&user) idleTimer=setTimeout(()=>showLock(user),5*60*1000);
}
for(const event of ['pointerdown','keydown']) window.addEventListener(event,resetIdle);
document.addEventListener('visibilitychange',()=>{
  if(document.visibilityState==='hidden'&&user&&(active&&!demoMode||lockBusy))showLock(user);
});
window.addEventListener('pagehide',()=>{if(user&&(active&&!demoMode||lockBusy))showLock(user)});
window.addEventListener('pageshow',event=>{if(event.persisted&&user&&!demoMode)showLock(user)});
window.addEventListener('storage',event=>{
  if(user&&(event.key===null||event.key==='plutus-web-lock-v1:'+user.uid)&&active&&!demoMode)showLock(user);
});
$('lock-form').addEventListener('submit',async event=>{
  event.preventDefault();
  if(lockBusy||!user)return;
  const u=user, epoch=lockEpoch, pin=$('lock-pin').value;
  if(!/^\d{6}$/.test(pin)){ $('lock-status').textContent='Enter exactly six digits.';return; }
  if(lockSetup&&pin!==$('lock-confirm').value){$('lock-status').textContent='PINs do not match.';return}
  lockBusy=true;$('lock-submit').disabled=true;
  try{
    if(lockSetup){
      await createLock(localStorage,u.uid,pin);
    }else{
      const result=await verifyLock(localStorage,u.uid,pin);
      if(epoch!==lockEpoch)return;
      if(!result.ok){
        $('lock-status').textContent=result.retryAt>Date.now()
          ?'Too many attempts. Try again in '+Math.ceil((result.retryAt-Date.now())/1000)+' seconds.'
          :'Incorrect PIN.';
        $('lock-pin').value='';return;
      }
    }
    if(epoch!==lockEpoch||user?.uid!==u.uid||document.visibilityState==='hidden')return;
    $('lock-pin').value='';$('lock-confirm').value='';
    await authApi.openLedger(u);
  }catch{if(epoch===lockEpoch)$('lock-status').textContent='Could not unlock. Confirm your Google account or try again.'}
  finally{if(epoch===lockEpoch){lockBusy=false;$('lock-submit').disabled=false}}
});
$('lock-reset').addEventListener('click',async()=>{
  if(lockBusy||!user)return;
  const u=user;
  lockBusy=true;
  try{
    // Reauthenticate the SAME account before permitting replacement of a local PIN.
    await authApi.reauthenticate(u);
    if(user?.uid!==u.uid)return;
    showLock(u,true);
    lockSetup=true;$('lock-title').textContent='Set your Plutus PIN';
    $('lock-form').hidden=false;$('lock-confirm-label').hidden=false;
    $('lock-submit').textContent='Set PIN and unlock';
    $('lock-status').textContent='Choose and confirm your new six-digit PIN.';
  }catch{$('lock-status').textContent='Google verification did not complete.'}
  finally{lockBusy=false}
});
$('lock-signout').addEventListener('click',async()=>{
  try{await authApi?.signOut();user=null;leave()}catch{$('lock-status').textContent='Sign-out failed. Try again.'}
});
async function prepareAuth(){
  try{
    const {firebaseConfig}=await import('./firebase-config.js');
    const [{initializeApp},f]=await Promise.all([import('https://www.gstatic.com/firebasejs/12.16.0/firebase-app.js'),import('https://www.gstatic.com/firebasejs/12.16.0/firebase-auth.js')]);
    const firebaseApp=initializeApp(firebaseConfig);const auth=f.getAuth(firebaseApp);
    await f.setPersistence(auth,f.browserLocalPersistence);
    const provider=new f.GoogleAuthProvider();provider.setCustomParameters({prompt:'select_account'});
    async function openLedger(u){
      if(user?.uid!==u.uid)return;
      stopLive();enter(false);resetIdle();const epoch=liveEpoch;
      try{
        const fs=await import('https://www.gstatic.com/firebasejs/12.16.0/firebase-firestore.js');
        if(epoch!==liveEpoch||user?.uid!==u.uid)return;
        // Default memory-only Firestore cache; no financial disk persistence.
        const db=fs.getFirestore(firebaseApp);
        liveStop=fs.onSnapshot(fs.doc(db,'plutusCloud',u.uid,'live','ledger'),{includeMetadataChanges:true},snap=>{
          if(epoch!==liveEpoch)return;
          try{
            if(snap.metadata.fromCache){liveRows=null;liveSaved=null;liveStatus='Waiting for server'}
            else if(!snap.exists()){liveRows=null;liveSaved=null;liveStatus='No live ledger yet'}
            else{const data=snap.data();liveRows=parseLedger(data);liveSaved=data.savedAt?.toMillis();liveStatus='Connected'}
          }catch{liveRows=null;liveSaved=null;liveStatus='Ledger format not supported'}
          updateConnection();render()
        },()=>{if(epoch===liveEpoch){liveRows=null;liveSaved=null;liveStatus='Access unavailable';updateConnection();render()}});
      }catch{if(epoch===liveEpoch){liveStatus='Connection failed';updateConnection();render()}}
    }
    authApi={signOut:()=>f.signOut(auth),openLedger,reauthenticate:u=>f.reauthenticateWithPopup(u,provider)};
    f.onAuthStateChanged(auth,u=>{
      user=u;
      if(u)showLock(u);
      else if(!demoMode&&(active||!$('lock-screen').hidden))leave();
      $('sign-in').disabled=false;$('auth-status').textContent='Use your Plutus Android Google account.'
    },()=>{$('auth-status').textContent='Unable to verify account. Try reloading.'});
    $('sign-in').addEventListener('click',async()=>{
      $('sign-in').disabled=true;$('auth-status').textContent='Connecting to Google…';
      try{const result=await f.signInWithPopup(auth,provider);user=result.user;showLock(user,true)}
      catch{$('auth-status').textContent='Sign-in did not complete. Check the popup or try again.'}
      finally{$('sign-in').disabled=false}
    });
  }catch{$('auth-status').textContent='Google Sign-In is unavailable in this preview. You can explore the demo offline.'}
}
prepareAuth();
