import { initializeApp } from "https://www.gstatic.com/firebasejs/12.16.0/firebase-app.js";
import {
  GoogleAuthProvider, getAuth, inMemoryPersistence, onAuthStateChanged,
  setPersistence, signInWithPopup, signOut
} from "https://www.gstatic.com/firebasejs/12.16.0/firebase-auth.js";
import { firebaseConfig } from "./firebase-config.js";

const byId = id => document.getElementById(id);
const login = byId("sign-in");
const logout = byId("sign-out");
const account = byId("account");
const status = byId("status");

async function start() {
  const auth = getAuth(initializeApp(firebaseConfig));
  await setPersistence(auth, inMemoryPersistence);
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  onAuthStateChanged(auth, user => {
    login.hidden = Boolean(user);
    login.disabled = false;
    account.hidden = !user;
    byId("email").textContent = user?.email ?? "";
    status.textContent = user ? "Google account verified." : "Use the same account as Plutus Android.";
  }, () => { status.textContent = "Could not check your account. Reload and try again."; });
  login.addEventListener("click", async () => {
    login.disabled = true;
    status.textContent = "Connecting…";
    try {
      await signInWithPopup(auth, provider);
    } catch {
      status.textContent = "Sign-in did not complete. Allow the Google sign-in popup and try again.";
    } finally {
      login.disabled = false;
    }
  });
  logout.addEventListener("click", async () => {
    logout.disabled = true;
    try { await signOut(auth); }
    catch { status.textContent = "Could not sign out. Close this browser tab."; }
    finally { logout.disabled = false; }
  });
}
start().catch(() => { status.textContent = "Cloud configuration unavailable. Please reload."; });
