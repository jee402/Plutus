// Deterministic, entirely fictional INR-only financial records.
// Integer paise is the source of truth. No SMS, personal identifiers or network calls.
export const asOf = '2026-12-19';
export const accounts = [
  { id:'kotak', name:'Kotak 811', kind:'Savings', opening: 21500000, color:'#ACC6FF' },
  { id:'hdfc', name:'HDFC Savings', kind:'Savings', opening: 10800000, color:'#86C6A7' },
  { id:'cash', name:'Cash', kind:'Cash', opening: 750000, color:'#E5C07B' }
];
export const categories = [
  {name:'Food & drinks', sub:['Groceries','Dining','Coffee & cafés'], color:'#ACC6FF'},
  {name:'Transport', sub:['Cab','Fuel','Public transit'], color:'#86C6A7'},
  {name:'Shopping', sub:['Clothing','Electronics','Books & stationery'], color:'#E5C07B'},
  {name:'Housing', sub:['Rent','Utilities'], color:'#B7A5EE'},
  {name:'Entertainment', sub:['Subscriptions','Movies'], color:'#E897AD'},
  {name:'Health', sub:['Pharmacy'], color:'#8AB7C8'},
  {name:'Income', sub:['Salary','Interest'], color:'#86C6A7'},
  {name:'Transfer', sub:[], color:'#969CA8'},
  {name:'Adjustment', sub:[], color:'#969CA8'},
  {name:'Uncategorised', sub:[], color:'#E5C07B'}
];
const t = (id,date,merchant,account,type,rupees,category,subcategory,tags,description,extra={}) =>
  ({id,date,merchant,account,type,amount:Math.round(rupees*100),category,subcategory,tags,description,currency:'INR',...extra});
export const transactions = [
  t('d19a','2026-12-19','Swiggy Instamart','kotak','expense',842,'Food & drinks','Groceries',['Home','Essentials'],'Weekly groceries'),
  t('d19b','2026-12-19','Uber India','kotak','expense',318,'Uncategorised','',['College'],'Ride after coaching'),
  t('d18a','2026-12-18','Blue Tokai Coffee','kotak','expense',460,'Food & drinks','Coffee & cafés',['Friends','Weekend'],'Coffee with friends'),
  t('d18b','2026-12-18','Self-transfer','hdfc','transfer',25000,'Transfer','',['Personal'],'Move funds to Kotak 811',{destination:'kotak'}),
  t('d17','2026-12-17','Savings interest','hdfc','income',3250,'Income','Interest',[],'Interest credit'),
  t('d16','2026-12-16','Local pharmacy','kotak','expense',520,'Health','Pharmacy',['Essentials'],'Medicines'),
  t('d15','2026-12-15','Balance correction','cash','adjustment',120,'Adjustment','',[],'Reconciled cash balance'),
  t('d14','2026-12-14','Amazon','kotak','expense',2799,'Shopping','Electronics',['College'],'USB-C accessories'),
  t('d13','2026-12-13','Delhi Metro','kotak','expense',300,'Transport','Public transit',['College','Commute'],'Metro recharge'),
  t('d12','2026-12-12','Zomato','kotak','expense',612,'Food & drinks','Dining',['Friends','Weekend'],'Dinner'),
  t('d10','2026-12-10','Electricity bill','hdfc','expense',2400,'Housing','Utilities',['Home','Essentials'],'Monthly electricity'),
  t('d09','2026-12-09','Local market','cash','expense',1250,'Food & drinks','Groceries',['Home'],'Vegetables and fruit'),
  t('d08','2026-12-08','Bookshop','kotak','expense',840,'Shopping','Books & stationery',['College'],'Study supplies'),
  t('d07','2026-12-07','UPI payment','kotak','expense',1200,'Uncategorised','',[],''),
  t('d06','2026-12-06','PVR Cinemas','kotak','expense',580,'Entertainment','Movies',['Friends','Weekend'],'Cinema'),
  t('d05','2026-12-05','Metro recharge','kotak','expense',500,'Transport','Public transit',['Commute'],'Travel'),
  t('d04','2026-12-04','Spotify','kotak','expense',119,'Entertainment','Subscriptions',['Personal'],'Monthly subscription'),
  t('d03','2026-12-03','Supermarket','hdfc','expense',3500,'Food & drinks','Groceries',['Home','Essentials'],'Monthly grocery shop'),
  t('d02','2026-12-02','Rent','hdfc','expense',22000,'Housing','Rent',['Home','Essentials'],'December rent'),
  t('d01','2026-12-01','Monthly salary','hdfc','income',125000,'Income','Salary',[],'December salary')
];
// Generate explicit historical records to support month comparisons.
for (let m=6;m<=11;m++) {
  const month = String(m).padStart(2,'0');
  transactions.push(
    t('h'+m+'a','2026-'+month+'-01','Monthly salary','hdfc','income',110000+(m-6)*2500,'Income','Salary',[],'Synthetic historical salary'),
    t('h'+m+'b','2026-'+month+'-02','Rent','hdfc','expense',22000,'Housing','Rent',['Home'],'Monthly rent'),
    t('h'+m+'c','2026-'+month+'-07','Supermarket','kotak','expense',4400+(m-6)*800,'Food & drinks','Groceries',['Home'],'Monthly grocery shop'),
    t('h'+m+'d','2026-'+month+'-12','Local transport','kotak','expense',2000+m*130,'Transport','Cab',['Commute'],'Travel'),
    t('h'+m+'e','2026-'+month+'-16','Shopping','kotak','expense',m*750,'Shopping','Clothing',['Personal'],'Clothing'),
    t('h'+m+'f','2026-'+month+'-19','Dining','kotak','expense',m*410,'Food & drinks','Dining',['Friends'],'Dining'),
    t('h'+m+'g','2026-'+month+'-22','Utilities','hdfc','expense',2300,'Housing','Utilities',['Home'],'Utilities')
  );
}
export const budgets = [
  {category:'Food & drinks', limit:1000000}, {category:'Transport', limit:500000},
  {category:'Shopping', limit:800000}, {category:'Housing',limit:2700000},
  {category:'Entertainment',limit:250000},{category:'Health',limit:200000}
];
export const monthlyLimit = 6000000;
export const goals = [
  {name:'Emergency fund', target:15000000, saved:7250000, date:'Jun 2027',icon:'shield'},
  {name:'Laptop upgrade',target:8500000,saved:3400000,date:'Sep 2027',icon:'laptop'},
  {name:'Travel fund',target:4000000,saved:1260000,date:'Dec 2027',icon:'plane'}
];
export const recurring = [
  {name:'Netflix',amount:64900,date:'2026-12-22',frequency:'Monthly',category:'Entertainment',icon:'play'},
  {name:'Rent',amount:2200000,date:'2027-01-02',frequency:'Monthly',category:'Housing',icon:'home'},
  {name:'Spotify',amount:11900,date:'2027-01-04',frequency:'Monthly',category:'Entertainment',icon:'music'}
];
export const monthRows = (month, through='31') => transactions.filter(x=>x.date.startsWith(month)&&x.date.slice(-2)<=through);
export function totals(rows) {
  if (rows.some(r=>r.currency!=='INR')) throw new Error('Mixed currency totals are not supported in this demo');
  const income=rows.filter(r=>r.type==='income').reduce((s,r)=>s+r.amount,0);
  const spending=rows.filter(r=>r.type==='expense').reduce((s,r)=>s+r.amount,0);
  return {income,spending,net:income-spending};
}
export function balance(accountId) {
  return transactions.reduce((v,r)=>{
    if(r.destination===accountId) v+=r.amount;
    if(r.account!==accountId) return v;
    return v+((r.type==='expense'||r.type==='transfer')?-r.amount:r.amount);
  },accounts.find(a=>a.id===accountId).opening);
}
export const formatMoney=(paise, decimals=0)=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',minimumFractionDigits:decimals,maximumFractionDigits:decimals}).format(paise/100);
export const current = monthRows('2026-12');
export const previous = monthRows('2026-11','19');
export const allTags = [...new Set(transactions.flatMap(r=>r.tags))].sort();
export const spendByCategory = (rows) => categories.map(c=>({...c,amount:rows.filter(r=>r.type==='expense'&&r.category===c.name).reduce((s,r)=>s+r.amount,0)})).filter(c=>c.amount>0).sort((a,b)=>b.amount-a.amount);
export const daysRemaining = 31-Number(asOf.slice(-2));
export const safeSpend = Math.max(0,monthlyLimit-totals(current).spending-recurring.filter(r=>r.date.startsWith('2026-12')).reduce((s,r)=>s+r.amount,0));
export function filterTransactions(rows, f={}) {
  const q=(f.query||'').trim().toLowerCase();
  const result=rows.filter(r=>
    (!q||[r.merchant,r.description,r.category,r.subcategory,...r.tags,accounts.find(a=>a.id===r.account)?.name].join(' ').toLowerCase().includes(q)) &&
    (!f.type||r.type===f.type)&&(!f.account||r.account===f.account||r.destination===f.account)&&
    (!f.category||r.category===f.category)&&(!f.subcategory||r.subcategory===f.subcategory)&&
    (!f.from||r.date>=f.from)&&(!f.to||r.date<=f.to)&&
    (!f.tags?.length||f.tags.every(tag=>r.tags.includes(tag))));
  return result.sort((a,b)=>f.sort==='amount'?b.amount-a.amount:f.sort==='oldest'?a.date.localeCompare(b.date):b.date.localeCompare(a.date));
}
