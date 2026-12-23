// Local privacy lock, not a replacement for Firebase authorization.
// The PIN verifier is scoped to one Google UID and never sent to Firebase.
const prefix = 'plutus-web-lock-v1:';
const hex = bytes => Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
const unhex = value => Uint8Array.from(value.match(/../g), x => parseInt(x, 16));
const validHex = (value, length) => typeof value === 'string' && value.length === length && /^[0-9a-f]+$/.test(value);
async function derive(pin, salt) {
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(pin), 'PBKDF2', false, ['deriveBits']);
  return hex(new Uint8Array(await crypto.subtle.deriveBits({
    name: 'PBKDF2', hash: 'SHA-256', salt: unhex(salt), iterations: 600000
  }, key, 256)));
}
export function readLock(storage, uid) {
  const raw = storage.getItem(prefix + uid);
  if (raw === null) return null;
  const record = JSON.parse(raw);
  if (record.version !== 1 || !validHex(record.salt, 32) || !validHex(record.digest, 64) ||
    !Number.isSafeInteger(record.failures) || record.failures < 0 ||
    !Number.isSafeInteger(record.retryAt) || record.retryAt < 0) throw Error('Invalid lock');
  return record;
}
export async function createLock(storage, uid, pin) {
  if (!/^\d{6}$/.test(pin)) throw Error('Choose a six-digit PIN');
  const salt = hex(crypto.getRandomValues(new Uint8Array(16)));
  const record = {version: 1, salt, digest: await derive(pin, salt), failures: 0, retryAt: 0};
  storage.setItem(prefix + uid, JSON.stringify(record));
}
export async function verifyLock(storage, uid, pin, now = Date.now()) {
  const record = readLock(storage, uid);
  if (!record) return {ok: false, retryAt: 0};
  if (record.retryAt > now) return {ok: false, retryAt: record.retryAt};
  const actual = await derive(pin, record.salt);
  const current = readLock(storage, uid);
  if (!current || current.digest !== record.digest || current.salt !== record.salt) return {ok: false, retryAt: 0};
  if (current.retryAt > now) return {ok: false, retryAt: current.retryAt};
  let mismatch = 0;
  for (let i = 0; i < actual.length; i++) mismatch |= actual.charCodeAt(i) ^ record.digest.charCodeAt(i);
  const failures = mismatch === 0 ? 0 : current.failures + 1;
  const retryAt = failures >= 5 ? now + Math.min(300000, 30000 * 2 ** Math.min(failures - 5, 4)) : 0;
  storage.setItem(prefix + uid, JSON.stringify({...current, failures, retryAt}));
  return {ok: mismatch === 0, retryAt};
}
