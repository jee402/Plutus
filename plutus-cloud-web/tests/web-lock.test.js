import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {createLock, readLock, verifyLock} from '../public/web-lock.js';
globalThis.crypto ??= webcrypto;
function storage(){
  const map=new Map();
  return {getItem:key=>map.get(key)??null,setItem:(key,value)=>map.set(key,value)};
}
test('PIN verifier is salted, account scoped and not plaintext',async()=>{
  const s=storage();
  await assert.rejects(createLock(s,'owner','1234'));
  await createLock(s,'owner','123456');
  const first=readLock(s,'owner');
  assert.equal(first.digest.length,64);
  assert.ok(!JSON.stringify(first).includes('"123456"'));
  assert.equal(readLock(s,'other'),null);
  assert.equal((await verifyLock(s,'owner','123456')).ok,true);
  await createLock(s,'other','123456');
  assert.notEqual(readLock(s,'other').digest,first.digest);
});
test('wrong PIN throttles repeated attempts, including reloads',async()=>{
  const s=storage(), now=1000000;
  await createLock(s,'owner','654321');
  for(let i=0;i<5;i++)assert.equal((await verifyLock(s,'owner','123456',now)).ok,false);
  const retry=readLock(s,'owner').retryAt;
  assert.ok(retry>now);
  assert.equal((await verifyLock(s,'owner','654321',now+1)).ok,false);
  assert.equal((await verifyLock(s,'owner','654321',retry+1)).ok,true);
  assert.equal(readLock(s,'owner').failures,0);
});
