import { after, before, test } from 'node:test';
import { createHash, randomUUID } from 'node:crypto';
import { rejects } from 'node:assert/strict';
import { gzipSync, gunzipSync } from 'node:zlib';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { Bytes, collection, deleteDoc, doc, getDoc, getDocs, serverTimestamp, setDoc, updateDoc, deleteField, runTransaction } from 'firebase/firestore';

const projectId = 'demo-plutus-alpha4';
let env;
const google = uid => env.authenticatedContext(uid, {firebase: {sign_in_provider: 'google.com'}}).firestore();
const backup = db => doc(db, 'plutusCloud', 'owner', 'snapshots', 'latest');
const previous = db => doc(db, 'plutusCloud', 'owner', 'snapshots', 'previous');
const probe = db => doc(db, 'plutusCloud', 'owner', 'snapshots', 'probe');
const synthetic = () => ({
  format: 1, revision: '00000000-0000-4000-8000-000000000000',
  payload: Bytes.fromUint8Array(new Uint8Array([1, 2, 3])),
  sha256: '0'.repeat(64), savedAt: serverTimestamp()
});
before(async () => {
  env = await initializeTestEnvironment({
    projectId,
    firestore: {rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8')}
  });
  await env.withSecurityRulesDisabled(async ctx => {
    await setDoc(doc(ctx.firestore(), 'plutusCloudOwners', 'owner'), {enabled: true});
    await setDoc(doc(ctx.firestore(), 'plutusCloudOwners', 'second'), {enabled: true});
  });
});
after(async () => { if (env) await env.cleanup(); });

test('only approved Google identity can write and retrieve its synthetic backup', async () => {
  const owner = google('owner');
  await assertSucceeds(setDoc(backup(owner), synthetic()));
  await assertSucceeds(getDoc(backup(owner)));
  await assertSucceeds(setDoc(probe(owner), synthetic()));
  await assertSucceeds(getDoc(probe(owner)));
  await assertSucceeds(deleteDoc(probe(owner)));
});
test('anonymous, another account, non-Google and unapproved users cannot read or write', async () => {
  const unauthenticated = env.unauthenticatedContext().firestore();
  for (const client of [unauthenticated, google('other'), google('second'), env.authenticatedContext('owner', {firebase:{sign_in_provider:'password'}}).firestore()]) {
    await assertFails(getDoc(backup(client)));
    await assertFails(setDoc(backup(client), synthetic()));
    await assertFails(deleteDoc(backup(client)));
    await assertFails(setDoc(probe(client), synthetic()));
    await assertFails(getDoc(probe(client)));
  }
  const other = google('other');
  await assertFails(setDoc(doc(other, 'plutusCloud', 'other', 'snapshots', 'latest'), synthetic()));
  await assertFails(setDoc(doc(other, 'plutusCloudOwners', 'other'), {enabled: true}));
});
test('client cannot grant itself access, list snapshots, or store arbitrary payloads', async () => {
  const owner = google('owner');
  await assertFails(setDoc(doc(owner, 'plutusCloudOwners', 'owner'), {enabled: false}));
  await assertFails(getDocs(collection(owner, 'plutusCloud', 'owner', 'snapshots')));
  await assertFails(setDoc(backup(owner), {...synthetic(), rogue: true}));
  await assertFails(setDoc(backup(owner), {...synthetic(), sha256: 'bad'}));
  await assertFails(setDoc(backup(owner), {...synthetic(), savedAt: new Date(0)}));
  await assertFails(setDoc(backup(owner), {...synthetic(), payload: 'not bytes'}));
  await assertFails(setDoc(backup(owner), {...synthetic(), payload: Bytes.fromUint8Array(new Uint8Array(750001))}));
  await assertFails(setDoc(doc(owner, 'plutusCloud', 'owner', 'snapshots', 'other'), synthetic()));
  await assertFails(setDoc(probe(owner), {nonce: 'bad'}));
});

test('checksummed snapshot is recoverable and stale writers cannot replace it', async () => {
  const owner = google('owner');
  const ref = backup(owner);
  const raw = Buffer.from(JSON.stringify({database: {transactions: [{amount: "40", merchantName: "Synthetic"}]}}));
  const payload = gzipSync(raw);
  const sha256 = createHash('sha256').update(payload).digest('hex');
  const initial = await getDoc(ref);
  const expected = initial.data()?.revision ?? null;
  const revision = randomUUID();
  const replacement = {format: 1, revision, payload: Bytes.fromUint8Array(payload), sha256, savedAt: serverTimestamp()};
  async function replace(checkpoint, value) {
    return runTransaction(owner, async transaction => {
      const current = await transaction.get(ref);
      if ((current.data()?.revision ?? null) !== checkpoint) throw Error('Cloud backup changed');
      if (current.exists()) transaction.set(previous(owner), current.data());
      transaction.set(ref, value);
    });
  }
  await assertFails(setDoc(ref, replacement));
  await assertFails(setDoc(previous(owner), replacement));
  await assertSucceeds(replace(expected, replacement));
  const archived = (await getDoc(previous(owner))).data();
  if (archived.revision !== expected) throw Error('Previous revision not preserved');
  await assertFails(deleteDoc(previous(owner)));
  await assertFails(getDoc(previous(google('second'))));
  await rejects(replace(expected, {...replacement, revision: randomUUID()}), /Cloud backup changed/);
  const recovered = (await getDoc(ref)).data();
  if (recovered.revision !== revision) throw Error('Revision changed');
  const downloaded = Buffer.from(recovered.payload.toUint8Array());
  if (createHash('sha256').update(downloaded).digest('hex') !== recovered.sha256) throw Error('Checksum mismatch');
  if (!gunzipSync(downloaded).equals(raw)) throw Error('Recovered content differs');
});

test('live ledger is isolated, only the approved owner may read or publish, publisher takeover cannot modify rows', async () => {
  const owner = google('owner');
  const live = db => doc(db, 'plutusCloud', 'owner', 'live', 'ledger');
  const data = {format: 1, publisher: randomUUID(), savedAt: serverTimestamp(), rows: {r1: 'synthetic', r2: 'synthetic'}};
  await assertSucceeds(setDoc(live(owner), data));
  await assertSucceeds(updateDoc(live(owner), {'rows.r1': 'updated', 'rows.r2': deleteField(), savedAt: serverTimestamp()}));
  const projected = (await getDoc(live(owner))).data().rows;
  if (projected.r1 !== 'updated' || 'r2' in projected) throw Error('Delta was not applied');
  await assertFails(updateDoc(live(owner), {publisher: randomUUID(), 'rows.r1': 'changed at takeover', savedAt: serverTimestamp()}));
  const nextPublisher = randomUUID();
  await assertSucceeds(updateDoc(live(owner), {publisher: nextPublisher, savedAt: serverTimestamp()}));
  if ((await getDoc(live(owner))).data().rows.r1 !== 'updated') throw Error('Takeover changed rows');
  await assertFails(updateDoc(live(owner), {rogue: true, savedAt: serverTimestamp()}));
  await assertFails(deleteDoc(live(owner)));
  await assertFails(getDocs(collection(owner, 'plutusCloud', 'owner', 'live')));
  for (const client of [env.unauthenticatedContext().firestore(), google('other'), google('second')]) {
    await assertFails(getDoc(live(client)));
    await assertFails(setDoc(live(client), data));
  }
});

test('revocation removes access immediately', async () => {
  await env.withSecurityRulesDisabled(async ctx => {
    await setDoc(doc(ctx.firestore(), 'plutusCloudOwners', 'owner'), {enabled: false});
  });
  await assertFails(getDoc(backup(google('owner'))));
  await assertFails(setDoc(backup(google('owner')), synthetic()));
});
