// Live data is isolated from the synthetic preview; no financial persistence in the browser.
const decimalPattern = /^-?\d{1,24}(?:\.\d{1,12})?$/;
const types = new Set(['INCOME','EXPENSE','CREDIT','TRANSFER','INVESTMENT']);
export function parseLedger(data) {
  if (!data || data.format !== 1 || !data.rows || typeof data.rows !== 'object' || Array.isArray(data.rows)) throw Error('Unsupported ledger');
  const entries = Object.entries(data.rows);
  if (entries.length > 4000) throw Error('Oversized ledger');
  return entries.map(([id, value]) => {
    if (!/^r\d+$/.test(id) || typeof value !== 'string') throw Error('Invalid entry');
    const r = JSON.parse(value);
    if (!r || !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(r.date) ||
        typeof r.merchant !== 'string' || typeof r.category !== 'string' ||
        !/^[A-Z]{3}$/.test(r.currency) || !types.has(r.type) || !types.has(r.totalsType) ||
        typeof r.amount !== 'string' || !decimalPattern.test(r.amount) ||
        typeof r.counted !== 'string' || !decimalPattern.test(r.counted) ||
        typeof r.reimbursement !== 'string' || !Array.isArray(r.tags) || !r.tags.every(t => typeof t === 'string')) throw Error('Invalid entry');
    return {...r, id};
  }).sort((a,b)=>b.date.localeCompare(a.date)||a.id.localeCompare(b.id));
}
// Exact decimal totals, including currencies whose minor units differ.
const scale = 12n;
function units(value) {
  const negative = value.startsWith('-');
  const [whole, frac=''] = value.replace(/^-/, '').split('.');
  const amount = BigInt(whole) * 10n**scale + BigInt(frac.padEnd(Number(scale),'0'));
  return negative ? -amount : amount;
}
function displayUnits(value, currency) {
  const a = value < 0n ? -value : value;
  const whole = a / 10n**scale;
  const fraction = (a % 10n**scale).toString().padStart(Number(scale),'0').replace(/0+$/,'').padEnd(2,'0');
  return currency+' '+(value<0n?'-':'')+new Intl.NumberFormat('en-IN').format(whole)+'.'+fraction;
}
export const displayAmount = (value,currency) => displayUnits(units(value),currency);
export function monthTotals(rows, month) {
  const result = new Map();
  for (const r of rows) {
    if (!r.date.startsWith(month)) continue;
    const amount = units(r.counted);
    const entry = result.get(r.currency) ?? {income:0n,spending:0n,invested:0n};
    if (r.totalsType === 'INCOME') entry.income += amount;
    if (r.totalsType === 'EXPENSE' || r.totalsType === 'CREDIT') entry.spending += amount;
    if (r.totalsType === 'INVESTMENT') entry.invested += amount;
    result.set(r.currency, entry);
  }
  return [...result.entries()].map(([currency, v])=>({currency,...Object.fromEntries(Object.entries(v).map(([k,n])=>[k,displayUnits(n,currency)]))}));
}
const esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
export function renderLiveLedger({rows, status, savedAt, privacy, route, query, month}) {
  const stamp = savedAt ? new Date(savedAt).toLocaleString('en-IN') : 'Not synced yet';
  const statusPanel = '<section class="panel"><strong>'+esc(status)+'</strong><p class="muted">Last ledger change: '+esc(stamp)+' · Android is the source of truth.</p></section>';
  if (!rows) return '<div class="stack"><h1>Plutus Cloud</h1>'+statusPanel+'<p class="muted">Enable live web sync on your phone. No demo figures are shown in your signed-in account.</p><button class="control" id="exit-session">Sign out</button></div>';
  const shown = v => privacy?'••••••':esc(v);
  if (route === 'settings') return '<div class="stack"><h1>Settings</h1>'+statusPanel+'<section class="panel stack"><p>Read-only financial ledger. Raw SMS, account numbers, references, receipt files and notes are not included. Data is not end-to-end encrypted.</p><p class="muted">Manage consent and recovery backups on Android.</p><button id="lock-now" class="control">Lock now</button><button id="exit-session" class="control">Sign out</button></section></div>';
  const summary = monthTotals(rows, month).map(t=>'<section class="panel stack"><h2>'+esc(t.currency)+'</h2><div class="grid3">'+[['Income',t.income],['Spending',t.spending],['Invested',t.invested]].map(([label,v])=>'<div class="metric"><span class="label">'+label+'</span><strong class="number money-lg">'+shown(v)+'</strong></div>').join('')+'</div></section>').join('');
  const filtered = rows.filter(r=>privacy||!query||[r.merchant,r.category,r.type,...r.tags].join(' ').toLowerCase().includes(query.toLowerCase()));
  const list = (route==='overview'?filtered.slice(0,8):filtered).map(r=>'<tr><td>'+esc(r.date.slice(0,10))+'</td><td>'+shown(r.merchant)+'</td><td>'+esc(r.category)+'</td><td>'+esc(r.type)+'</td><td>'+shown(displayAmount(r.amount,r.currency))+'</td><td>'+esc(r.reimbursement||'—')+'</td><td>'+shown(r.tags.join(', '))+'</td></tr>').join('');
  return '<div class="stack"><div class="page-heading"><div><h1>'+(route==='overview'?'Overview':'Transactions')+'</h1><p>Live ledger · all profiles</p></div></div>'+statusPanel+
    (route==='overview'?'<label>Activity month <input type="month" id="live-month" value="'+esc(month)+'"></label>'+summary+'<p class="muted">Totals use the Android ledger’s counted amounts, grouped by currency. Account balances, budgets and category split charts are not yet connected.</p>':privacy?'':'<label>Search transactions <input id="live-search" value="'+esc(query)+'" placeholder="Merchant, category or tag"></label>')+
    '<section class="panel stack"><h2>'+(route==='overview'?'Recent transactions':'Transaction history')+'</h2><div class="live-table"><table><thead><tr><th>Date</th><th>Merchant</th><th>Category</th><th>Type</th><th>Amount</th><th>Reimbursement</th><th>Tags</th></tr></thead><tbody>'+list+'</tbody></table></div>'+(!list?'<p class="muted">No transactions found.</p>':'')+'</section></div>';
}
