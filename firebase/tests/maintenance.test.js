// The maintenance rules (firebase/tools/maintenance_rules.py), installed during a release or a repair: everyone keeps
// reading what they may read, and nobody, not even an owner or a platform admin, changes anything through the app.

import { execFileSync } from "node:child_process";
import { after, before, describe, it } from "node:test";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { deleteDoc, doc, getDoc, serverTimestamp, setDoc, updateDoc } from "firebase/firestore";

const ORG = "org_bvism";
const owner = { uid: "u_owner", email: "owner@bvism.mv", email_verified: true };
const platform = { uid: "u_platform", email: "admin@mns.mv", email_verified: true };
let env;

before(async () => {
  const rules = execFileSync("python3", [new URL("../tools/maintenance_rules.py", import.meta.url).pathname,
    new URL("../firestore.rules", import.meta.url).pathname], { encoding: "utf8" });
  env = await initializeTestEnvironment({ projectId: "demo-ngo-maintenance", firestore: { rules } });
  await env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, `organizations/${ORG}`), { name: "BVISM", status: "active", features: ["people", "finance", "meetings", "policies"] });
    await setDoc(doc(db, `organizations/${ORG}/accounts/${owner.email}`), { email: owner.email, active: true, owner: true, permissions: [] });
    await setDoc(doc(db, `platformAdmins/${platform.email}`), { email: platform.email });
    await setDoc(doc(db, `organizations/${ORG}/finance/e1`), { type: "out", amount: 100, status: "waiting", recordedBy: "x" });
    await setDoc(doc(db, `organizations/${ORG}/policies/p1`), { title: "Rules", version: 1, text: "1. One" });
  });
});
after(async () => { await env.cleanup(); });
const as = (person) => { const { uid, ...token } = person; return env.authenticatedContext(uid, token).firestore(); };
const stamp = (person) => ({ updatedBy: person.uid, updatedAt: serverTimestamp() });

describe("maintenance rules", () => {
  it("reads as usual", async () => {
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}`)));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/finance/e1`)));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/policies/p1`)));
  });

  it("no change by anyone: money, access, organisation, meetings, policies, history, sign-in, platform", async () => {
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/finance/e1`), { status: "approved", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/finance/e1`)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/accounts/new@bvism.mv`), { email: "new@bvism.mv", active: true, owner: false, permissions: [], ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}`), { name: "Changed", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/g1/meetings/m1`), { date: "2026-12-18", present: [], decisions: [], status: "draft", ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/policies/p1`), { title: "Changed", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/auditLog/a1`), { by: owner.uid, action: "x", at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(platform), "signIn/k1"), { platform: true }));
    await assertFails(setDoc(doc(as(platform), "platform/signIn"), { refuseUnregistered: true }));
    await assertFails(updateDoc(doc(as(platform), `organizations/${ORG}`), { status: "suspended" }));
  });
});
