import test from 'node:test';
import assert from 'node:assert/strict';
import {accounts, transactions, categories, current, totals, balance, monthlyLimit, recurring, daysRemaining, safeSpend, formatMoney, filterTransactions, spendByCategory} from '../public/data.js';

test('all sample records have unique IDs, valid currency and classification',()=>{
  assert.equal(new Set(transactions.map(t=>t.id)).size,transactions.length);
  for(const t of transactions){
    assert.equal(t.currency,'INR');
    assert.ok(Number.isSafeInteger(t.amount));
    assert.ok(accounts.some(a=>a.id===t.account));
    const category=categories.find(c=>c.name===t.category);
    assert.ok(category);
    assert.ok(!t.subcategory||category.sub.includes(t.subcategory));
    assert.ok(Array.isArray(t.tags));
  }
});
test('transfers and adjustments are excluded from income and spending',()=>{
  const s=totals(current);
  assert.equal(s.income,12825000);
  assert.equal(s.spending,current.filter(t=>t.type==='expense').reduce((s,t)=>s+t.amount,0));
  assert.equal(s.net,s.income-s.spending);
  assert.equal(totals(current.filter(t=>['transfer','adjustment'].includes(t.type))).net,0);
  assert.throws(()=>totals([{currency:'USD',type:'expense',amount:100}]),/Mixed currency/);
});
test('account transfer is conserved and adjustment affects balance only',()=>{
  const opening=accounts.reduce((s,a)=>s+a.opening,0);
  const closing=accounts.reduce((s,a)=>s+balance(a.id),0);
  const adjustment=transactions.filter(t=>t.type==='adjustment').reduce((s,t)=>s+t.amount,0);
  assert.equal(closing,opening+totals(transactions).net+adjustment);
  assert.ok(filterTransactions(transactions,{account:'hdfc'}).some(t=>t.type==='transfer'));
  assert.ok(filterTransactions(transactions,{account:'kotak'}).some(t=>t.type==='transfer'));
});
test('multi-tag AND, description and subcategory filters',()=>{
  const f=filterTransactions(current,{tags:['Friends','Weekend']});
  assert.equal(f.length,3);
  assert.ok(f.every(t=>t.tags.includes('Friends')&&t.tags.includes('Weekend')));
  assert.deepEqual(filterTransactions(current,{query:'coffee with friends'}).map(t=>t.id),['d18a']);
  assert.deepEqual(filterTransactions(current,{category:'Food & drinks',subcategory:'Coffee & cafés'}).map(t=>t.id),['d18a']);
});
test('date bounds, sorting and empty search',()=>{
  assert.equal(filterTransactions(current,{from:'2026-12-19',to:'2026-12-19'}).length,2);
  assert.equal(filterTransactions(transactions,{sort:'amount'})[0].amount,12500000);
  assert.equal(filterTransactions(current,{query:'unmatched xyz'}).length,0);
});
test('safe allowance, category totals and currency formatting',()=>{
  assert.equal(daysRemaining,12);
  assert.equal(safeSpend,Math.max(0,monthlyLimit-totals(current).spending-recurring.filter(r=>r.date.startsWith('2026-12')).reduce((s,r)=>s+r.amount,0)));
  assert.equal(spendByCategory(current).reduce((s,c)=>s+c.amount,0),totals(current).spending);
  assert.equal(formatMoney(48632050,2),'₹4,86,320.50');
});
