import test from 'node:test';
import assert from 'node:assert/strict';

test('all ten routes render and privacy removes amount and description text',async()=>{
  // Minimal DOM harness exercises view generation and event routing without a
  // browser. Layout, accessibility and Google popup must still be tested live.
  const elements=new Map(), handlers={};
  function elem(id){
    if(!elements.has(id))elements.set(id,{id,innerHTML:'',hidden:false,textContent:'',classList:{remove(){},toggle(){}},attrs:{},setAttribute(k,v){this.attrs[k]=v},addEventListener(k,v){this[k]=v},replaceChildren(){this.innerHTML=''}});
    return elements.get(id);
  }
  globalThis.document={getElementById:elem,title:'',addEventListener(k,v){handlers[k]=v}};
  globalThis.location={hash:'#overview',pathname:'/',search:''};
  globalThis.history={replaceState(_,__,hash){location.hash=hash}};
  globalThis.window={addEventListener(k,v){handlers[k]=v},scrollTo(){}};
  globalThis.localStorage={getItem(){return null},setItem(){}};
  await import('../public/app.js');
  elem('demo').click();
  const expected={overview:'Safe to spend',transactions:'Transactions',accounts:'Combined account balance',budgets:'Allowance breakdown',analytics:'Spending by category',goals:'Emergency fund',recurring:'Payment schedule',portfolio:'Portfolio tracking is not available yet',settings:'Conceal financial amounts'};
  for(const [route,marker] of Object.entries(expected)){
    location.hash='#'+route;handlers.hashchange();
    assert.ok(elem('workspace').innerHTML.includes(marker),route);
  }
  location.hash='#transactions';handlers.hashchange();
  assert.ok(elem('ledger-results').innerHTML.includes('Weekly groceries'));
  elem('privacy').click();
  assert.equal(elem('privacy').attrs['aria-pressed'],'true');
  assert.ok(elem('ledger-results').innerHTML.includes('money-mask'));
  assert.ok(!elem('ledger-results').innerHTML.includes('842.00'));
  assert.ok(!elem('ledger-results').innerHTML.includes('Weekly groceries'));
  assert.ok(!elem('transaction-detail').innerHTML.includes('Weekly groceries'));
  location.hash='#analytics';handlers.hashchange();
  assert.ok(elem('workspace').innerHTML.includes('Chart concealed'));
  assert.ok(elem('workspace').innerHTML.includes('Spending calendar concealed'));
  assert.ok(!elem('workspace').innerHTML.includes('<rect tabindex='));
  elem('privacy').click();
  assert.equal(elem('privacy').attrs['aria-pressed'],'false');
  assert.ok(elem('workspace').innerHTML.includes('<rect tabindex='));
});
