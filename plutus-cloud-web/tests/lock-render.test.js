import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {webcrypto} from 'node:crypto';

const dataUrl=source=>'data:text/javascript;base64,'+Buffer.from(source).toString('base64');
const waitFor=async predicate=>{
  for(let i=0;i<100;i++){if(predicate())return;await new Promise(r=>setTimeout(r,20))}
  throw Error('Timed out waiting for UI');
};

test('remembered account cannot read ledger until PIN unlock, reload and lock clear the DOM',async()=>{
  globalThis.crypto ??= webcrypto;
  const values=new Map();
  globalThis.localStorage={getItem:k=>values.get(k)??null,setItem:(k,v)=>values.set(k,v)};
  const owner={uid:'synthetic-owner',email:'synthetic@example.invalid'};
  globalThis.testAuth={owner,subscriptions:0,stops:0,callback:null};
  const config=dataUrl('export const firebaseConfig={}');
  const app=dataUrl('export const initializeApp=()=>({})');
  const auth=dataUrl(`
    export const getAuth=()=>({});
    export const browserLocalPersistence={};
    export const setPersistence=async()=>{};
    export class GoogleAuthProvider{setCustomParameters(){}}
    export const onAuthStateChanged=(auth,next)=>next(globalThis.testAuth.owner);
    export const reauthenticateWithPopup=async()=>{};
    export const signOut=async()=>{};
  `);
  const firestore=dataUrl(`
    export const getFirestore=()=>({});
    export const doc=()=>({});
    export const onSnapshot=(ref,opts,callback)=>{
      globalThis.testAuth.subscriptions++;
      globalThis.testAuth.callback=callback;
      callback({metadata:{fromCache:false},exists:()=>true,data:()=>({format:1,rows:{r1:JSON.stringify({
        date:'2026-12-01T12:00',merchant:'Synthetic merchant',category:'Test',currency:'INR',
        type:'EXPENSE',totalsType:'EXPENSE',amount:'50',counted:'50',reimbursement:'NONE',tags:[]
      })}})});
      return ()=>globalThis.testAuth.stops++;
    };
  `);
  const source=readFileSync(new URL('../public/app.js',import.meta.url),'utf8')
    .replace(/from '(\.\/[^']+)'/g,(_,path)=>'from '+JSON.stringify(new URL('../public/'+path.slice(2),import.meta.url).href))
    .replace("'./firebase-config.js'",JSON.stringify(config))
    .replace("'https://www.gstatic.com/firebasejs/12.16.0/firebase-app.js'",JSON.stringify(app))
    .replace("'https://www.gstatic.com/firebasejs/12.16.0/firebase-auth.js'",JSON.stringify(auth))
    .replace("'https://www.gstatic.com/firebasejs/12.16.0/firebase-firestore.js'",JSON.stringify(firestore));
  function dom(){
    const elements=new Map(), handlers={};
    const elem=id=>{
      if(!elements.has(id))elements.set(id,{id,innerHTML:'',hidden:true,textContent:'',value:'',classList:{remove(){},toggle(){}},setAttribute(){},addEventListener(k,v){this[k]=v},replaceChildren(){this.innerHTML=''}});
      return elements.get(id);
    };
    globalThis.document={getElementById:elem,title:'',visibilityState:'visible',addEventListener(k,v){handlers[k]=v}};
    globalThis.location={hash:'#transactions',pathname:'/',search:''};
    globalThis.history={replaceState(_,__,hash){location.hash=hash}};
    globalThis.window={addEventListener(k,v){handlers[k]=v},scrollTo(){}};
    return {elem,handlers};
  }
  const first=dom();
  await import(dataUrl(source+'\n// first session'));
  await waitFor(()=>!first.elem('lock-screen').hidden);
  assert.equal(globalThis.testAuth.subscriptions,0);
  await first.elem('lock-reset').click();
  first.elem('lock-pin').value='123456';first.elem('lock-confirm').value='123456';
  await first.elem('lock-form').submit({preventDefault(){}});
  assert.equal(globalThis.testAuth.subscriptions,1);
  assert.match(first.elem('workspace').innerHTML,/Synthetic merchant/);
  const stale=globalThis.testAuth.callback;
  first.handlers.pagehide();
  assert.equal(first.elem('workspace').innerHTML,'');
  assert.equal(globalThis.testAuth.stops,1);
  stale({metadata:{fromCache:true}});
  assert.equal(first.elem('workspace').innerHTML,'');
  const second=dom();
  await import(dataUrl(source+'\n// reload'));
  await waitFor(()=>!second.elem('lock-screen').hidden);
  assert.equal(globalThis.testAuth.subscriptions,1);
  second.elem('lock-pin').value='000000';
  await second.elem('lock-form').submit({preventDefault(){}});
  assert.equal(globalThis.testAuth.subscriptions,1);
  second.elem('lock-pin').value='123456';
  await second.elem('lock-form').submit({preventDefault(){}});
  assert.equal(globalThis.testAuth.subscriptions,2);
  assert.match(second.elem('workspace').innerHTML,/Synthetic merchant/);
  second.handlers.pagehide();
  assert.equal(second.elem('workspace').innerHTML,'');
});
