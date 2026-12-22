import test from 'node:test';
import assert from 'node:assert/strict';
import { parseLedger, monthTotals, displayAmount, renderLiveLedger } from '../public/live-ledger.js';
const row={date:'2026-12-20T08:00:00',merchant:'<script>synthetic</script>',category:'Food',type:'EXPENSE',currency:'INR',amount:'100.20',counted:'60.10',totalsType:'EXPENSE',reimbursement:'REIMBURSED',tags:['Test']};
const data=rows=>({format:1,rows:Object.fromEntries(rows.map((r,i)=>['r'+(i+1),JSON.stringify(r)]))});
test('live amounts are counted exactly, currencies stay separate',()=>{
  const rows=parseLedger(data([row,{...row,counted:'0.20'},{...row,currency:'USD',type:'INCOME',totalsType:'INCOME',counted:'1.1'}]));
  assert.deepEqual(monthTotals(rows,'2026-12'),[
    {currency:'INR',income:'INR 0.00',spending:'INR 60.30',invested:'INR 0.00'},
    {currency:'USD',income:'USD 1.10',spending:'USD 0.00',invested:'USD 0.00'}
  ]);
  assert.equal(displayAmount('100000000000000000.01','INR'),'INR 1,00,00,00,00,00,00,00,000.01');
});
test('live display escapes data, hides amounts and never falls back to demo',()=>{
  const args={rows:parseLedger(data([row])),status:'Connected',savedAt:0,route:'transactions',query:'',month:'2026-12'};
  const html=renderLiveLedger({...args,privacy:false});
  assert.ok(html.includes('&lt;script&gt;'));assert.ok(!html.includes('<script>'));
  const hidden=renderLiveLedger({...args,privacy:true});
  assert.ok(!hidden.includes('100.20'));assert.ok(!hidden.includes('synthetic'));
  assert.ok(renderLiveLedger({...args,rows:null}).includes('No demo figures'));
  assert.throws(()=>parseLedger(data([{...row,currency:'x'}])));
});
