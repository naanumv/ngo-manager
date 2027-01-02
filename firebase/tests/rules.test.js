// Automatic tests of firebase/firestore.rules against the Firebase emulator.
// Each test states one promise the app makes about who can see or change what.
// Run: npm test (from this folder). GitHub Actions runs them whenever the rules change.

import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import { after, before, beforeEach, describe, it } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, query, serverTimestamp, setDoc, updateDoc, where,
  writeBatch, Bytes, arrayUnion, Timestamp, increment,
} from "firebase/firestore";

let env;
let out;

const ORG = "org_bvism";
const OTHER = "org_other";

// People used in the tests (uid, email and whether the email is confirmed).
const owner = { uid: "u_owner", email: "owner@bvism.mv", email_verified: true };
const treasurer = { uid: "u_treasurer", email: "treasurer@bvism.mv", email_verified: true };
const member = { uid: "u_member", email: "member@bvism.mv", email_verified: true };
const formerMember = { uid: "u_former", email: "former@bvism.mv", email_verified: true };
const unconfirmed = { uid: "u_unconfirmed", email: "member@bvism.mv", email_verified: false };
const stranger = { uid: "u_stranger", email: "stranger@gmail.com", email_verified: true };
const platform = { uid: "u_platform", email: "admin@mns.mv", email_verified: true };

const as = (person) => {
  const { uid, ...token } = person;
  return env.authenticatedContext(uid, token).firestore();
};
const nobody = () => env.unauthenticatedContext().firestore();

const stamp = (person) => ({ updatedBy: person.uid, updatedAt: serverTimestamp() });

// Each money change is written with its history entry, as the app does (security review 2026-12-17, finding 5): a new
// auditLog entry in the same write, naming the record; the record carries its id (auditId).
const record = (path) => path.split("/").slice(2).join("/");
const history = (person, records, action = "test") => ({ by: person.uid, byEmail: person.email, as: "member", action, records, at: serverTimestamp() });
// The history entry says what was done, as the app writes it (round 2: the rules check it matches the change).
function actionOf(path, data, kind) {
  const req = path.includes("/requests/");
  if (path.endsWith("/settings/finance")) return "finance.setup";
  if (kind === "delete") return req ? "request.removed" : "finance.removed";
  if (kind === "set") return req ? "request.added" : data.imported ? "finance.imported" : data.replaces ? "finance.corrected" : "finance.added";
  if ("covered" in data) return "finance.added";
  if (data.status === "cancelled") return data.replacedBy ? "finance.corrected" : "finance.cancelled";
  if ("approvals" in data) return (req ? "request." : "finance.") + (data.status === "approved" ? "approved" : "approval");
  if (data.status === "not_approved") return req ? "request.not_approved" : "finance.not_approved";
  if (data.status === "rejected") return "finance.rejected";
  if (data.status === "closed") return "request.closed";
  if ("receipt" in data) return "finance.receipt_added";
  return req ? "request.changed" : "finance.changed";
}
function audited(person, path, write, id = null, extra = [], action = "test") {
  const db = as(person);
  const b = writeBatch(db);
  const auditId = id || doc(collection(db, `organizations/${ORG}/auditLog`)).id;
  write(b, db, auditId);
  b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(person, [record(path), ...extra], action));
  return b.commit();
}
const setA = (person, path, data, action = null) =>
  audited(person, path, (b, db, id) => b.set(doc(db, path), { ...data, auditId: id }), null, [], action || actionOf(path, data, "set"));
const updA = (person, path, data, action = null) =>
  audited(person, path, (b, db, id) => b.update(doc(db, path), { ...data, auditId: id }), null, [], action || actionOf(path, data, "update"));
const delA = (person, path) => audited(person, path, (b, db) => b.delete(doc(db, path)), path.split("/").pop() + "-removed", [], actionOf(path, {}, "delete"));

function account(email, extra = {}) {
  return { email, active: true, owner: false, permissions: [], updatedBy: "seed", updatedAt: new Date(), ...extra };
}

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-ngo-manager",
    firestore: { rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8") },
  });
});

after(async () => {
  await env.cleanup();
});

// Fresh data before each test, written with the rules switched off.
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, `organizations/${ORG}`), { name: "BVISM", status: "active", modules: ["people"] });
    await setDoc(doc(db, `organizations/${OTHER}`), { name: "Other NGO", status: "active", modules: ["people"] });
    await setDoc(doc(db, `organizations/${ORG}/accounts/${owner.email}`), account(owner.email, { owner: true }));
    await setDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`),
      account(treasurer.email, { permissions: ["people.view", "access.manage"] }));
    await setDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), account(member.email));
    await setDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`),
      account(formerMember.email, { active: false, permissions: ["people.view"] }));
    await setDoc(doc(db, `platformAdmins/${platform.email}`), { addedBy: "console" });
    await setDoc(doc(db, `directory/${ORG}`), { name: "BVISM" });
    await setDoc(doc(db, `organizations/${ORG}/people/p1`), { name: "Aminath", status: "active", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${OTHER}/people/p9`), { name: "Someone else", updatedBy: "seed", updatedAt: new Date() });
    // In real use (the promises below are about real use); the clearing tests take this away.
    await setDoc(doc(db, `organizations/${ORG}/settings/live`), { since: "2026-01-01", updatedBy: "seed", updatedAt: new Date() });
  });
});

describe("clearing test entries before real use", () => {
  const notLive = () => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await deleteDoc(doc(db, `organizations/${ORG}/settings/live`));
    await setDoc(doc(db, `organizations/${ORG}/letters/l1`), { number: "1", memberId: "p1", text: "Letter", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/annualReports/2026`), { year: "2026", sections: [], texts: {}, updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/budgets/b1`), { name: "Camp", lines: [], updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/settings/letterCounter`), { next: 1, updatedBy: "seed", updatedAt: new Date() });
  });

  it("while the organisation is trying the app, its owner clears records kept for good in real use", async () => {
    await notLive();
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/letters/l1`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/annualReports/2026`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/budgets/b1`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/settings/letterCounter`)));
  });

  it("while trying the app, the owner removes a group made for testing and lists its quiet posts to clear them", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "notices", "notes"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/test`), { name: "Test team", parent: null, ancestors: [], emails: [member.email],
        monitors: [], permissions: [], reach: [], people: [], positions: [], closed: false, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/groups/test/notes/n1`), { title: "T", text: "x", author: member.email, updatedBy: "seed", updatedAt: new Date() });
    });
    // In real use: neither.
    await assertFails(getDocs(collection(as(owner), `organizations/${ORG}/groups/test/notes`)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/groups/test`)));
    await notLive();
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/groups/test/notes`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/groups/test/notes/n1`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/groups/test`)));
    // Someone else, not the owner, never.
    await assertFails(getDocs(collection(as(treasurer), `organizations/${ORG}/groups/test/notes`)));
  });

  it("while trying the app, the owner reads every part of a group made for testing, as clearing it does (owner, 2026-12-22)", async () => {
    await notLive();
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "notices", "notes", "policies"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/tg`), { name: "Test team", parent: null, ancestors: [], emails: [member.email],
        monitors: [], permissions: [], reach: [], people: [], positions: [], closed: false, updatedBy: "seed", updatedAt: new Date() });
    });
    const g = `organizations/${ORG}/groups/tg`;
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      const seed = { updatedBy: "seed", updatedAt: new Date() };
      await setDoc(doc(db, `${g}/meetings/m1`), { date: "2026-12-01", held: true, status: "draft", ...seed });
      await setDoc(doc(db, `${g}/rules/r1`), { title: "Rule", ...seed });
      await setDoc(doc(db, `${g}/notes/n1`), { title: "T", text: "x", author: member.email, ...seed });
      await setDoc(doc(db, `${g}/notices/x1`), { title: "N", from: "tg", postedBy: member.email, ...seed });
      await setDoc(doc(db, `${g}/board/x1`), { title: "N", from: "tg", postedBy: member.email, ...seed });
    });
    // Each list TestEntries.wholeGroup reads, one by one, so a refusal names its place.
    for (const path of ["meetings", "meetings/m1/voters", "meetings/m1/ballots", "busy", "notices", "board", "board/x1/reads",
      "board/x1/responses", "board/x1/count", "rules", "rules/r1/draft", "rules/r1/versions", "rules/r1/acks", "removedRules",
      "policyComments", "notes", "notes/n1/changes", "notes/n1/reads"]) {
      try { await assertSucceeds(getDocs(collection(as(owner), `${g}/${path}`))); }
      catch (e) { throw new Error(`refused: ${path}`); }
    }
    // Only the owner, and only while trying the app.
    await assertFails(getDocs(collection(as(treasurer), `${g}/policyComments`)));
  });

  it("while trying the app, the owner counts every kind of test entry (Settings, Test entries)", async () => {
    await notLive();
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "activities", "meetings", "finance", "reports", "notices", "policies", "notes", "classes", "recitation"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/g1`), { name: "Committee", parent: null, ancestors: [], emails: [member.email],
        monitors: [], permissions: [], reach: [], people: [], positions: [], closed: false, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/settings/roles`), { roles: [{ id: "guests", name: "Guests" }], updatedBy: "seed", updatedAt: new Date() });
    });
    // Each place TestEntries.counts reads, one by one, so a refusal names its place.
    const paths = ["presence", "notices", "groups", "groups/g1/board", "groups/g1/notes", "policies", "groups/g1/rules", "calendar", "calendarDraft",
      "people", "roleMembers/guests/people", "roleMembers/payees/people", "changeRequests", "skills", "skillNames", "photos", "financeSummaries", "lookVersions", "cardDesigns", "certificates", "letters", "activities", "groups/g1/meetings",
      "groups/g1/notices", "finance", "requests", "budgets", "contacts", "annualReports", "classes"];
    const refused = [];
    for (const p of paths) {
      try { await getDocs(collection(as(owner), `organizations/${ORG}/${p}`)); } catch (e) { refused.push(p); }
    }
    for (const d of ["settings/finance", "settings/officeHolders", "settings/roles"]) {
      try { await getDoc(doc(as(owner), `organizations/${ORG}/${d}`)); } catch (e) { refused.push(d); }
    }
    // And what clearing a committee's policies lists under each.
    for (const p of ["groups/g1/rules/r1/draft", "groups/g1/rules/r1/versions", "groups/g1/rules/r1/acks"]) {
      try { await getDocs(collection(as(owner), `organizations/${ORG}/${p}`)); } catch (e) { refused.push(p); }
    }
    if (refused.length) throw new Error("The owner could not read: " + refused.join(", "));
    // In real use, not: the committee's own.
    await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), `organizations/${ORG}/settings/live`), { since: "2026-12-07", updatedBy: "seed", updatedAt: new Date() }));
    await assertFails(getDocs(collection(as(owner), `organizations/${ORG}/groups/g1/rules`)));
  });

  it("while trying the app, those who manage budgets remove one made by mistake; nobody else does", async () => {
    await notLive();
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/budgets/b1`)));
    await env.withSecurityRulesDisabled((c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.budget"] }));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/budgets/b1`)));
  });

  it("the owner clears a whole module in batches, as the app does (finance: entries, receipts, requests, budgets, contacts)", async () => {
    await notLive();
    const paths = [];
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      for (let i = 0; i < 260; i++) {
        const p = `organizations/${ORG}/finance/e${i}`;
        paths.push(p);
        await setDoc(doc(db, p), { type: "out", date: "2026-06-23", account: "main", amount: 100, lines: [{ amount: 100 }], status: "approved",
          imported: true, importId: "i1", recordedBy: "treasurer@bvism.mv", updatedBy: "seed", updatedAt: new Date() });
      }
      for (const [col, data] of [
        ["receipts", { data: Bytes.fromUint8Array(new Uint8Array([1, 2, 3])) }],
        ["requests", { kind: "request", by: "member@bvism.mv", status: "approved", amount: 100, lines: [], approvals: [] }],
        ["budgets", { name: "Camp", lines: [] }],
        ["contacts", { name: "Buruzu catering", importId: "i1" }],
      ]) {
        for (let i = 0; i < 40; i++) {
          const p = `organizations/${ORG}/${col}/x${i}`;
          paths.push(p);
          await setDoc(doc(db, p), { ...data, updatedBy: "seed", updatedAt: new Date() });
        }
      }
    });
    for (let start = 0; start < paths.length; start += 100) {
      const db = as(owner);
      const batch = writeBatch(db);
      paths.slice(start, start + 100).forEach((p) => batch.delete(doc(db, p)));
      await assertSucceeds(batch.commit());
    }
  });

  it("the owner removes a whole test committee with everything in it, in batches, as the app does (reviewer, 2026-12-27)", async () => {
    await notLive();
    const g = `organizations/${ORG}/groups/tg`;
    const paths = [];
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      const seed = { updatedBy: "seed", updatedAt: new Date() };
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "notices", "notes", "policies"] });
      for (const id of ["tg", "other"]) {
        await setDoc(doc(db, `organizations/${ORG}/groups/${id}`), { name: id, parent: null, ancestors: [], emails: [member.email],
          monitors: [], permissions: [], reach: [], people: [], positions: [], closed: false, ...seed });
      }
      const docs = [
        [`${g}/meetings/m1`, { date: "2026-12-01", held: true, status: "approved", jointWith: ["other"] }],
        [`organizations/${ORG}/groups/other/joint/m1`, { from: "tg", fromName: "tg", date: "2026-12-01", title: "", held: true }],
        [`${g}/joint/m9`, { from: "other", fromName: "other", date: "2026-12-02", title: "", held: true }],
        [`${g}/meetings/m1/voters/v1`, { email: member.email }], [`${g}/meetings/m1/ballots/b1`, { choice: "yes" }],
        [`${g}/meetings/m1/tally/d1`, { yes: 1 }], [`${g}/meetings/m1/ballotCount/d1`, { count: 1 }],
        [`${g}/busy/m1`, { date: "2026-12-01" }], [`${g}/notices/x1`, { title: "N", from: "tg", postedBy: member.email }],
        [`${g}/board/x1`, { title: "N", from: "tg", postedBy: member.email }], [`${g}/board/x1/reads/r1`, { at: new Date() }],
        [`${g}/board/x1/changes/c1`, { before: "a", after: "b" }], [`${g}/board/x1/count/total`, { n: 1 }],
        [`${g}/rules/r1`, { title: "Rule" }], [`${g}/rules/r1/draft/p1`, { text: "x" }], [`${g}/rules/r1/versions/1`, { text: "x" }],
        [`${g}/rules/r1/acks/a1`, { at: new Date() }], [`${g}/removedRules/r0`, { title: "Old" }], [`${g}/policyComments/r1`, { text: "x" }],
        [`${g}/notes/n1`, { title: "T", text: "x", author: member.email }], [`${g}/notes/n1/changes/c1`, { before: "a" }],
        [`${g}/notes/n1/reads/r1`, { at: new Date() }],
      ];
      for (const [p, data] of docs) { paths.push(p); await setDoc(doc(db, p), { ...data, ...seed }); }
      paths.push(g);
    });
    // Pointers and the parts under each first, the committee itself last, as TestEntries.wholeGroup lists them.
    for (let start = 0; start < paths.length; start += 10) {
      const db = as(owner);
      const batch = writeBatch(db);
      paths.slice(start, start + 10).forEach((p) => batch.delete(doc(db, p)));
      await assertSucceeds(batch.commit());
    }
    // Nobody else, and not in real use.
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/groups/other`)));
  });

  it("the owner reads and clears people in every group (the built-in ones too), their answers and joined records, and unlinks contacts", async () => {
    await notLive();
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      const stamp = { updatedBy: "seed", updatedAt: new Date() };
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/guests/people/g1`), { name: "Aiminath Sofaa", status: "current", member: false, since: "", until: "", values: {}, ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/c1`), { name: "Ali Ahmed", status: "current", member: false, since: "", until: "", values: {}, ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/personDetails/g1`), { name: "Aiminath Sofaa", values: {}, readers: ["people.role.guests.view"], editors: [], sensitiveReaders: [], ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/personDetails/g1/sensitive/answers`), { values: {}, ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/joinedPeople/g2`), { into: "g1", ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/contacts/k1`), { name: "Ali Ahmed", person: "c1", ...stamp });
    });
    const db = as(owner);
    for (const path of ["roleMembers/guests/people", "roleMembers/payees/people", "personDetails", "personDetails/g1/sensitive", "joinedPeople"]) {
      await assertSucceeds(getDocs(collection(db, `organizations/${ORG}/${path}`)));
    }
    await assertSucceeds(getDocs(query(collection(db, `organizations/${ORG}/contacts`), where("person", "!=", ""))));
    await assertSucceeds(updateDoc(doc(db, `organizations/${ORG}/contacts/k1`), { person: "", updatedBy: owner.uid, updatedAt: serverTimestamp() }));
    const batch = writeBatch(db);
    for (const p of ["roleMembers/guests/people/g1", "roleMembers/payees/people/c1", "personDetails/g1/sensitive/answers", "personDetails/g1", "joinedPeople/g2"]) {
      batch.delete(doc(db, `organizations/${ORG}/${p}`));
    }
    await assertSucceeds(batch.commit());
  });

  it("nobody but the owner clears them, and other settings are never removed", async () => {
    await notLive();
    await env.withSecurityRulesDisabled((c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["access.manage", "org.manage", "reports.edit"] }));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/letters/l1`)));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/annualReports/2026`)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/settings/memberForm`)));
  });

  it("once real use starts (said once by the owner, never changed or taken back), nothing can be cleared", async () => {
    await notLive();
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/settings/live`), { since: "2026-11-03", ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/settings/live`), { since: "2026-11-03", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/settings/live`), { since: "2027-01-01", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/settings/live`)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/letters/l1`)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/annualReports/2026`)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/budgets/b1`)));
  });

  it("after real use the owner deletes records only in half an hour they open, after saving a copy; the history stays", async () => {
    const wipe = (person, minutes, extra = {}) => ({ until: Timestamp.fromMillis(Date.now() + minutes * 60000), saved: true, ...stamp(person), ...extra });
    const path = `organizations/${ORG}/settings/wipe`;
    // Real use (the seed): closed until opened.
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/letters/l1`)));
    await assertFails(setDoc(doc(as(treasurer), path), wipe(treasurer, 20)));
    await assertFails(setDoc(doc(as(owner), path), wipe(owner, 20, { saved: false })));
    await assertFails(setDoc(doc(as(owner), path), wipe(owner, 90)));
    await assertSucceeds(setDoc(doc(as(owner), path), wipe(owner, 20)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/letters/l1`)));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/annualReports/2026`)));
    // Closed again by the owner: nothing more.
    await assertSucceeds(deleteDoc(doc(as(owner), path)));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/annualReports/2026`)));
    // Before real use there is nothing to open.
    await notLive();
    await assertFails(setDoc(doc(as(owner), path), wipe(owner, 20)));
  });
});

describe("connections (a website form)", () => {
  const helperUser = { uid: "ngo-connections-helper" };
  const connection = { name: "Website membership form", url: "https://www.example.org/api/public/forms/responses",
    query: { form: "membership-application" }, keyIn: "bearer", keyName: "", paths: {}, on: true, purpose: "members", mapping: {} };

  it("those who manage the organisation set it up; members' set-up matches its answers; the helper keeps its status", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["people.setup", "people.list"] });
    });
    const path = `organizations/${ORG}/connections/c1`;
    await assertFails(setDoc(doc(as(treasurer), path), { ...connection, ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), path), { ...connection, ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(treasurer), path)));
    await assertFails(getDoc(doc(as(member), path)));
    // Members' set-up: only which question each answer fills, never where it reads from.
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { mapping: { full_name: "@name" }, ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), path), { url: "https://elsewhere.example", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), path), { startAt: "2026-12-01", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(owner), path), { startAt: "2026-12-01", ...stamp(owner) }));
    // The helper: its status and where it read up to, nothing else.
    await assertSucceeds(updateDoc(doc(as(helperUser), path), { status: { state: "ok", added: 2 }, cursor: "2026-09-15", cursorFor: "ab12", ...stamp(helperUser) }));
    await assertFails(updateDoc(doc(as(helperUser), path), { startAt: "2020-01-01", ...stamp(helperUser) }));
    await assertFails(updateDoc(doc(as(helperUser), path), { url: "https://elsewhere.example", ...stamp(helperUser) }));
  });

  it("a locked key is written only by the helper and read by nobody, the owner included", async () => {
    const path = `organizations/${ORG}/connectionKeys/c1`;
    await assertFails(setDoc(doc(as(owner), path), { locked: "x", ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(helperUser), path), { locked: "gAAAA...", by: owner.email, ...stamp(helperUser) }));
    await assertFails(getDoc(doc(as(owner), path)));
    await assertFails(getDoc(doc(as(helperUser), path)));
    await assertSucceeds(deleteDoc(doc(as(owner), path)));
  });

  it("the helper adds what the website sent, as sent, waiting; nobody else adds one as from the website", async () => {
    const sent = { name: "Ahmed Ali", received: { full_name: "Ahmed Ali", island: "Malé" }, values: {}, email: "p@example.com",
      joinedOn: "", receivedOn: "2026-09-12", source: "website", connection: "c1", connectionName: "Website", requestedBy: "",
      status: "waiting", reason: "" };
    await assertSucceeds(setDoc(doc(as(helperUser), `organizations/${ORG}/applications/w1`), { ...sent, ...stamp(helperUser) }));
    await assertFails(setDoc(doc(as(helperUser), `organizations/${ORG}/applications/w2`), { ...sent, status: "approved", ...stamp(helperUser) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/applications/w3`), { ...sent, ...stamp(member) }));
    // The helper cannot touch members or anything else.
    await assertFails(setDoc(doc(as(helperUser), `organizations/${ORG}/people/x1`), { name: "X", status: "active", values: {}, ...stamp(helperUser) }));
    await assertFails(getDoc(doc(as(helperUser), `organizations/${ORG}/people/p1`)));
  });
});

describe("strangers and unconfirmed emails", () => {
  it("someone not signed in sees nothing", async () => {
    await assertFails(getDoc(doc(nobody(), `organizations/${ORG}`)));
    await assertFails(getDoc(doc(nobody(), `organizations/${ORG}/people/p1`)));
  });

  it("a signed-in stranger sees nothing of an organisation", async () => {
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/people/p1`)));
  });

  it("an unconfirmed email gets nothing, even if it matches a member", async () => {
    await assertFails(getDoc(doc(as(unconfirmed), `organizations/${ORG}`)));
    await assertFails(getDoc(doc(as(unconfirmed), `organizations/${ORG}/accounts/${member.email}`)));
  });
});

describe("members and permissions", () => {
  it("a member with access can open the organisation", async () => {
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}`)));
  });

  it("a member without the permission cannot read member records", async () => {
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/people/p1`)));
  });

  it("while new members need approval, others send them as applications and only approvers add them", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/settings/memberForm`), { fields: [], approval: true, updatedBy: "seed", updatedAt: new Date() });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["people.list", "people.edit"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["people.list", "people.approve"] });
    });
    const newMember = (by) => ({ name: "Hawwa", status: "active", values: {}, ...stamp(by) });
    // Changing members is not enough to add one now; changing those already in the register still works.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/people/n1`), newMember(treasurer)));
    await assertSucceeds(updateDoc(doc(as(treasurer), `organizations/${ORG}/people/p1`), { name: "Aminath Ali", ...stamp(treasurer) }));
    // Sent for approval, as oneself, waiting; not decided by oneself.
    const application = { name: "Hawwa", values: { island: "Hithadhoo" }, joinedOn: "2026-12-02", source: "app",
      requestedBy: treasurer.email, status: "waiting", reason: "", ...stamp(treasurer) };
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/applications/a0`), { ...application, requestedBy: owner.email }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/applications/a1`), application));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/applications/a1`), { status: "approved", ...stamp(treasurer) }));
    // The approver reads it, adds the member with its id, and marks it approved (once; the answers as sent).
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/applications/a1`)));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/people/a1`), newMember(member)));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/people/a1/private/details`), { values: { island: "Hithadhoo" }, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/applications/a1`), { status: "approved", values: {}, ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), `organizations/${ORG}/applications/a1`), { status: "approved", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/applications/a1`), { status: "rejected", ...stamp(member) }));
    // Approving gives no right to change members already in the register.
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/people/p1`), { name: "X", ...stamp(member) }));
    // Turned off: those who change members add them again.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/settings/memberForm`), { approval: false }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/people/n2`), newMember(treasurer)));
  });

  it("a member with people.view can read member records, but not change them", async () => {
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/people/p1`)));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/people/p1`), { name: "X", ...stamp(treasurer) }));
  });

  it("the owner can change member records, but only with an honest stamp", async () => {
    const db = as(owner);
    await assertSucceeds(updateDoc(doc(db, `organizations/${ORG}/people/p1`), { name: "Aminath Ali", ...stamp(owner) }));
    await assertSucceeds(updateDoc(doc(db, `organizations/${ORG}/people/p1`), { status: "archived", ...stamp(owner) }));
    await assertFails(updateDoc(doc(db, `organizations/${ORG}/people/p1`),
      { name: "Fake", updatedBy: member.uid, updatedAt: serverTimestamp() }));
  });

  it("a member record needs a name and a known status", async () => {
    const db = as(owner);
    await assertFails(setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "", status: "active", ...stamp(owner) }));
    await assertFails(setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "Ali", status: "deleted", ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "Ali", status: "active", ...stamp(owner) }));
  });

  it("whoever may change member records may also see them; others see nothing", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["people.edit"] })));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/people`)));
    await assertFails(getDocs(collection(as(stranger), `organizations/${ORG}/people`)));
  });

  it("the activity history can be read only with its permission", async () => {
    await assertFails(getDocs(collection(as(treasurer), `organizations/${ORG}/auditLog`)));
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/auditLog`)));
  });

  it("the list part is readable with people.list; the private part is not", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), account(member.email, { permissions: ["people.list"] }));
      await setDoc(doc(db, `organizations/${ORG}/people/p1/private/details`), { values: { phone: "7771234" }, updatedBy: "seed", updatedAt: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/people/p1`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/people/p1/private/details`)));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/people/p1/private/details`)));
  });

  it("only editors write the private part, with an honest stamp", async () => {
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/people/p1/private/details`), { values: {}, ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/people/p1/private/details`), { values: { phone: "1" }, ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/people/p1/private/details`), { values: {}, updatedBy: owner.uid, updatedAt: new Date(0) }));
  });

  it("a unique answer can be claimed once; nobody can take over another member's claim", async () => {
    const claim = (person, memberId) => ({ field: "idcard", member: memberId, ...stamp(person) });
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/unique/idcard_abc`), claim(owner, "p1")));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/unique/idcard_abc`), claim(owner, "p2")));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/unique/idcard_xyz`), claim(treasurer, "p2")));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/unique/idcard_abc`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `organizations/${ORG}/unique/idcard_abc`)));
  });

  it("settings are readable by everyone in the organisation; the member form needs people.setup, others org.manage", async () => {
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/settings/memberForm`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/settings/memberForm`)));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/settings/memberForm`), { fields: [], ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/settings/memberForm`), { fields: [], ...stamp(owner) }));
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["people.setup"] })));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/memberForm`), { fields: [], ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/positions`), { positions: [], ...stamp(member) }));
  });

  it("activities are recorded with activities.edit and seen with activities.view", async () => {
    const activity = (person) => ({ date: "2026-10-24", kind: "@meeting", involvement: "held", members: [], ...stamp(person) });
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/activities/a1`), activity(owner)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/activities/a2`), { ...activity(owner), date: "24/10/2026" }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/activities/a2`), { ...activity(owner), involvement: "watched" }));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/activities/a1`)));
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["activities.view"] })));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/activities/a1`)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/activities/a3`), activity(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/activities`), { kinds: [], ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/settings/activities`), { kinds: ["Sports day"], ...stamp(owner) }));
    // Recording remembers names, but setting up the kinds needs activities.setup.
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["activities.edit"] })));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/activityNames`), { partners: ["Council"], ...stamp(member) }));
    // The office holders list is kept by access managers only, and read by everyone in the organisation.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/officeHolders`), { holders: [], ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/settings/officeHolders`), { holders: [], ...stamp(treasurer) }));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/settings/officeHolders`)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/activities`), { kinds: ["Mine"], ...stamp(member) }));
  });

  it("an activity prepared from a meeting is one record with the meeting's own id, and keeps its link (reviewer, 2026-12-27)", async () => {
    const activity = (person, extra) => ({ date: "2026-12-20", kind: "@meeting", involvement: "held", members: [], ...extra, ...stamp(person) });
    // From a meeting that does not exist: refused.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`), activity(owner, { fromMeeting: "edu/m1" })));
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-12-20", present: [], decisions: [] });
    });
    // Under any other id: refused, so a second one can never be added beside it.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/activities/a9`), activity(owner, { fromMeeting: "edu/m1" })));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`), activity(owner, { fromMeeting: "edu/m1" })));
    // Its link cannot be moved to another meeting or taken off.
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`), { fromMeeting: "edu/m2", ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`), { fromMeeting: "", ...stamp(owner) }));
    await assertSucceeds(updateDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`), { title: "Executive meeting", ...stamp(owner) }));
    // An ordinary activity needs no link.
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/activities/a10`), activity(owner, {})));
  });

  it("chat names: everyone with access by name, kept by the owner, read by members only (owner, 2026-12-28)", async () => {
    const path = `organizations/${ORG}/chatNames/${treasurer.email}`;
    await assertFails(setDoc(doc(as(member), path), { name: "Treasurer", ...stamp(member) }));
    await assertFails(setDoc(doc(as(owner), path), { name: "Treasurer", permissions: ["x"], ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), path), { name: "", ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), path), { name: "Treasurer", person: "p7", member: "m3", ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDoc(doc(as(stranger), path)));
    await assertFails(deleteDoc(doc(as(member), path)));
    await assertSucceeds(deleteDoc(doc(as(owner), path)));
  });

  it("messages: started only by one who may write to the other; answered always; read by the two only; committee chats for its people (owner, 2026-12-28)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "messages"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), { name: "Education committee", emails: [member.email, treasurer.email], monitors: [],
        permissions: [], reach: [], messaging: "off", messagerEmails: [], messagerPositions: [], chatOn: false });
    });
    const [a, b] = [member.email, treasurer.email].sort();
    const id = `${a}__${b}`;
    const start = (person, via) => {
      const db = as(person); const batch = writeBatch(db);
      batch.set(doc(db, `organizations/${ORG}/conversations/${id}`), { people: [a, b], names: {}, via, last: "Salaam", lastAt: serverTimestamp(),
        lastBy: person.email, reads: {}, ...stamp(person) });
      batch.set(doc(db, `organizations/${ORG}/conversations/${id}/messages/m1`), { by: person.email, byName: "M", text: "Salaam", ...stamp(person) });
      return batch.commit();
    };
    // Not allowed by anything yet, even through the committee.
    await assertFails(start(member, ""));
    await assertFails(start(member, "edu"));
    // The committee lets everyone in it write: the member starts it through the committee.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { messaging: "everyone" }));
    // The one written to chose only position holders: the member holds none. Then people in their committees: allowed.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/privacy/${treasurer.email}`), { from: "any", ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/privacy/${treasurer.email}`), { from: "positions", ...stamp(treasurer) }));
    await assertFails(start(member, "edu"));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/privacy/${treasurer.email}`), { from: "committees", ...stamp(treasurer) }));
    await assertSucceeds(start(member, "edu"));
    // The other answers; someone else reads nothing.
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/conversations/${id}/messages/m2`), { by: treasurer.email, byName: "T", text: "Wa alaikum", ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/conversations/${id}`), { last: "Wa alaikum", lastBy: treasurer.email,
      lastAt: serverTimestamp(), reads: { [treasurer.email]: serverTimestamp() }, ...stamp(treasurer) }, { merge: true }));
    // Nor may one mark the other as having read it.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/conversations/${id}`), { reads: { [member.email]: serverTimestamp() }, ...stamp(treasurer) }, { merge: true }));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/conversations/${id}`)));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/conversations/${id}/messages/m1`)));
    // Not in someone else's name; a message never changed.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/conversations/${id}/messages/m3`), { by: treasurer.email, byName: "T", text: "x", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/conversations/${id}/messages/m1`), { text: "changed", ...stamp(member) }));
    // The committee's chat: only while on, only its people.
    const chat = `organizations/${ORG}/groups/edu/chat/c1`;
    await assertFails(setDoc(doc(as(member), chat), { by: member.email, byName: "M", text: "Hello all", ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { chatOn: true }));
    await assertSucceeds(setDoc(doc(as(member), chat), { by: member.email, byName: "M", text: "Hello all", ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(treasurer), chat)));
    await assertFails(getDoc(doc(as(owner), chat)));
    // Replies keep who and what they answer (owner, 2026-12-28); nothing else rides along.
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/chat/c2`), { by: treasurer.email, byName: "T", text: "Yes",
      replyTo: "c1", replyName: "M", replyText: "Hello all", ...stamp(treasurer) }));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/chat/c3`), { by: treasurer.email, byName: "T", text: "Yes", seen: 9, ...stamp(treasurer) }));
    // Each one's own read time of the committee chat, read by its people.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/chatReads/${member.email}`), { name: "M", at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/chatReads/${treasurer.email}`), { name: "T", at: serverTimestamp() }));
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/groups/edu/chatReads`)));
    await assertFails(getDocs(collection(as(owner), `organizations/${ORG}/groups/edu/chatReads`)));
    // Delivered to one's own phone, said by oneself only.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/conversations/${id}`), { delivered: { [member.email]: serverTimestamp() }, ...stamp(member) }, { merge: true }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/conversations/${id}`), { delivered: { [treasurer.email]: serverTimestamp() }, ...stamp(member) }, { merge: true }));
    // Last seen of someone one has a chat with; not of anyone else.
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/presence/${treasurer.email}`), { online: false, at: new Date() });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/presence/${owner.email}`), { online: false, at: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/presence/${treasurer.email}`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/presence/${owner.email}`)));
    // Also of someone one may start a chat with (owner, 2027-01-01: seen in the new chat list), as their own choice allows.
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/settings/messages`), { anyone: true }));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/presence/${owner.email}`)));
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/privacy/${owner.email}`), { from: "positions" }));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/presence/${owner.email}`)));
  });

  it("quizzes: run by those given the right; each question answered once while open; right answers hidden until out (owner, 2026-12-28)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "quizzes"] });
    });
    const q = `organizations/${ORG}/quizzes/q1`;
    const hour = 3600 * 1000, now = Date.now();
    const at = (ms) => Timestamp.fromMillis(ms);
    const questions = ["a", "b", "c", "d"].map((id) => ({ id, text: "Q " + id, kind: "one", options: ["4", "6"], points: 1 }));
    const base = { title: "Braille week", about: "", everyone: false, groups: ["edu"], emails: [], questions, qids: ["a", "b", "c", "d"],
      schedule: "daily", firstDay: "2026-12-28", endsAt: null, resultsAt: null, revealEach: true, winnersBy: "points", winners: 3,
      weekly: false, ask: [], windows: { c: { from: at(now + 24 * hour), to: at(now + 48 * hour) }, d: { from: at(now - 48 * hour), to: at(now - 24 * hour) } } };
    await assertFails(setDoc(doc(as(member), q), { ...base, status: "draft", ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(owner), q), { ...base, status: "draft", ...stamp(owner) }));
    for (const id of ["a", "b", "c", "d"]) await assertSucceeds(setDoc(doc(as(owner), `${q}/private/${id}`), { picks: [1], texts: [], ...stamp(owner) }));
    // Each question's words on its own record: written by those who run it, nothing else on it.
    for (const id of ["a", "b", "c", "d"]) await assertSucceeds(setDoc(doc(as(owner), `${q}/asks/${id}`), { text: "Q " + id, options: ["4", "6"], ...stamp(owner) }));
    await assertFails(setDoc(doc(as(member), `${q}/asks/a`), { text: "Q a", options: [], ...stamp(member) }));
    await assertFails(setDoc(doc(as(owner), `${q}/asks/a`), { text: "Q a", options: [], right: [1], ...stamp(owner) }));
    const give = (person, id) => setDoc(doc(as(person), `${q}/answers/${person.email}`),
      { name: "M", last: id, given: { [id]: { picks: [1], text: "", at: serverTimestamp() } }, ...stamp(person) }, { merge: true });
    // A draft is neither read nor answered by those it will ask.
    await assertFails(getDoc(doc(as(member), q)));
    await assertFails(getDoc(doc(as(member), `${q}/asks/a`)));
    await assertFails(give(member, "a"));
    await assertSucceeds(updateDoc(doc(as(owner), q), { status: "open", emails: [member.email], ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), q)));
    await assertFails(getDoc(doc(as(treasurer), q)));
    // A question's words only from the start of its day (owner, 2026-12-28): not tomorrow's, whatever app asks.
    await assertSucceeds(getDoc(doc(as(member), `${q}/asks/a`)));
    await assertSucceeds(getDoc(doc(as(member), `${q}/asks/d`)));
    await assertFails(getDoc(doc(as(member), `${q}/asks/c`)));
    await assertSucceeds(getDoc(doc(as(owner), `${q}/asks/c`)));
    await assertFails(getDoc(doc(as(treasurer), `${q}/asks/a`)));
    await assertFails(getDoc(doc(as(member), `${q}/private/a`)));
    // Once each, while open; not a question whose day has not come or has passed; not by someone it does not ask.
    await assertSucceeds(give(member, "a"));
    await assertFails(give(member, "a"));
    await assertSucceeds(give(member, "b"));
    await assertFails(give(member, "c"));
    await assertFails(give(member, "d"));
    await assertFails(give(treasurer, "a"));
    // A day that has ended shows its right answer; the others stay hidden; nobody else's answers yet.
    await assertSucceeds(getDoc(doc(as(member), `${q}/private/d`)));
    await assertFails(getDoc(doc(as(member), `${q}/private/a`)));
    await assertFails(getDoc(doc(as(member), `${q}/private/marks`)));
    // Results at a set time, now passed: every right answer and everyone's answers; no more answering.
    await assertSucceeds(updateDoc(doc(as(owner), q), { resultsAt: at(now - hour), ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), `${q}/private/a`)));
    await assertSucceeds(getDocs(collection(as(member), `${q}/answers`)));
    await assertFails(give(member, "c"));
    // Details asked of those answering (reviewer, 2026-12-30): their own and those who run it read them; removed only
    // by those who run it, and only once the quiz is closed.
    const details = `${q}/answers/${member.email}/private/details`;
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), details), { values: { island: "Hithadhoo" }, updatedBy: "seed", updatedAt: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(member), details)));
    await assertSucceeds(getDoc(doc(as(owner), details)));
    await assertFails(getDoc(doc(as(treasurer), details)));
    await assertFails(deleteDoc(doc(as(owner), details)));
    await assertSucceeds(updateDoc(doc(as(owner), q), { status: "closed", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(member), details)));
    await assertSucceeds(deleteDoc(doc(as(owner), details)));
    // Shuffling (owner, 2026-12-30): two switches, nothing else.
    await assertSucceeds(updateDoc(doc(as(owner), q), { shuffleQuestions: true, shuffleChoices: true, ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), q), { shuffleQuestions: "yes", ...stamp(owner) }));
  });

  it("inventory: keepers record everything; a member holding some gives out, passes on or loses only what they hold (owner, 2026-12-28)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "activities", "inventory"] });
      await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
    });
    const thing = `organizations/${ORG}/inventory/t1`;
    const base = { name: "T-shirts", single: false, unit: "pieces", serial: "", note: "" };
    // Not added by someone without the right; added by a keeper, with no counts.
    await assertFails(setDoc(doc(as(member), thing), { ...base, counts: {}, names: {}, holderKeys: [], total: 0, lastMove: "", ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(owner), thing), { ...base, counts: {}, names: {}, holderKeys: [], total: 0, lastMove: "", ...stamp(owner) }));
    // move: the thing and its movement together, as the app saves them.
    const move = async (person, id, m, after) => {
      const db = as(person); const b = writeBatch(db);
      b.update(doc(db, thing), { ...after, lastMove: id, ...stamp(person) });
      b.set(doc(db, `organizations/${ORG}/inventoryMoves/${id}`), { item: "t1", itemName: "T-shirts", date: "2026-12-28", from: "", fromName: "",
        to: "", toName: "", recipient: "", recipientName: "", source: "", entry: "", activity: "", activityName: "", note: "", byName: "x", ...m, ...stamp(person) });
      return b.commit();
    };
    // A keeper receives 50, 20 kept by the member (p1) and 30 by the store.
    await assertSucceeds(move(owner, "m1", { kind: "received", count: 50, to: "p1", toName: "Ali" },
      { counts: { p1: 20, "x:store": 30 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 50 }));
    // The member reads what they hold; someone holding none does not.
    await assertSucceeds(getDoc(doc(as(member), thing)));
    await assertFails(getDoc(doc(as(treasurer), thing)));
    // The member gives out 5 of their own.
    await assertSucceeds(move(member, "m2", { kind: "given", count: 5, from: "p1", recipientName: "New member" },
      { counts: { p1: 15, "x:store": 30 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 45 }));
    // Not more than said, not out of the store's, not the total kept the same when giving out, not as a keeper's "received".
    await assertFails(move(member, "m3", { kind: "given", count: 2, from: "p1" },
      { counts: { p1: 10, "x:store": 30 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 40 }));
    await assertFails(move(member, "m4", { kind: "given", count: 5, from: "x:store" },
      { counts: { p1: 15, "x:store": 25 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 40 }));
    await assertFails(move(member, "m5", { kind: "given", count: 5, from: "p1" },
      { counts: { p1: 10, "x:store": 30 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 45 }));
    await assertFails(move(member, "m6", { kind: "received", count: 5, to: "p1" },
      { counts: { p1: 20, "x:store": 30 }, names: { p1: "Ali", "x:store": "Store" }, holderKeys: ["p1", "x:store"], total: 50 }));
    // Passing 3 on to another member: theirs goes up by as many, the total stays.
    await assertSucceeds(move(member, "m7", { kind: "passed", count: 3, from: "p1", to: "p2", toName: "Aisha" },
      { counts: { p1: 12, p2: 3, "x:store": 30 }, names: { p1: "Ali", p2: "Aisha", "x:store": "Store" }, holderKeys: ["p1", "p2", "x:store"], total: 45 }));
    // Never below none (reviewer, 2026-12-28): giving out more than one holds is refused, even with the sums right.
    await assertFails(move(member, "m8", { kind: "given", count: 13, from: "p1" },
      { counts: { p1: -1, p2: 3, "x:store": 30 }, names: { p1: "Ali", p2: "Aisha", "x:store": "Store" }, holderKeys: ["p1", "p2", "x:store"], total: 32 }));
    // A movement happens once: sending the same one again (a double tap, a retry) is refused.
    await assertFails(move(member, "m7", { kind: "passed", count: 3, from: "p1", to: "p2", toName: "Aisha" },
      { counts: { p1: 9, p2: 6, "x:store": 30 }, names: { p1: "Ali", p2: "Aisha", "x:store": "Store" }, holderKeys: ["p1", "p2", "x:store"], total: 45 }));
    // The member reads their own movements, not the others'; a movement is never changed.
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/inventoryMoves/m2`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/inventoryMoves/m1`)));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/inventoryMoves/m1`), { count: 60, ...stamp(owner) }));
    // A thing kept one by one is never more than one.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/inventory/t2`), { ...base, name: "Laptop", single: true, counts: {}, names: {}, holderKeys: [], total: 2, lastMove: "", ...stamp(owner) }));
  });

  it("inventory with sizes: one record split by size; a holder moves only the size named, by as many (owner, 2026-12-28)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "activities", "inventory"] });
      await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
    });
    const thing = `organizations/${ORG}/inventory/s1`;
    const base = { name: "T-shirts 2025", single: false, unit: "", serial: "", note: "", sizes: ["Small", "Large"] };
    await assertSucceeds(setDoc(doc(as(owner), thing), { ...base, counts: {}, names: {}, bySize: {}, holderKeys: [], total: 0, lastMove: "", ...stamp(owner) }));
    const move = async (person, id, m, after) => {
      const db = as(person); const b = writeBatch(db);
      b.update(doc(db, thing), { ...after, lastMove: id, ...stamp(person) });
      b.set(doc(db, `organizations/${ORG}/inventoryMoves/${id}`), { item: "s1", itemName: "T-shirts 2025", date: "2026-12-28", from: "", fromName: "",
        to: "", toName: "", recipient: "", recipientName: "", source: "", entry: "", activity: "", activityName: "", note: "", byName: "x", size: "", ...m, ...stamp(person) });
      return b.commit();
    };
    const names = { p1: "Ali" };
    // A keeper receives 14 Small and 24 Large into the member's keeping.
    await assertSucceeds(move(owner, "s-m1", { kind: "received", count: 14, to: "p1", size: "Small" },
      { counts: { p1: 14 }, names, bySize: { p1: { Small: 14 } }, holderKeys: ["p1"], total: 14 }));
    await assertSucceeds(move(owner, "s-m2", { kind: "received", count: 24, to: "p1", size: "Large" },
      { counts: { p1: 38 }, names, bySize: { p1: { Small: 14, Large: 24 } }, holderKeys: ["p1"], total: 38 }));
    // The member sells 2 Large: only Large goes down, by 2.
    await assertSucceeds(move(member, "s-m3", { kind: "given", count: 2, from: "p1", size: "Large" },
      { counts: { p1: 36 }, names, bySize: { p1: { Small: 14, Large: 22 } }, holderKeys: ["p1"], total: 36 }));
    // Not a size it does not have, not taken from another size, not without a size.
    await assertFails(move(member, "s-m4", { kind: "given", count: 1, from: "p1", size: "Medium" },
      { counts: { p1: 35 }, names, bySize: { p1: { Small: 14, Large: 21 } }, holderKeys: ["p1"], total: 35 }));
    await assertFails(move(member, "s-m5", { kind: "given", count: 1, from: "p1", size: "Large" },
      { counts: { p1: 35 }, names, bySize: { p1: { Small: 13, Large: 22 } }, holderKeys: ["p1"], total: 35 }));
    await assertFails(move(member, "s-m6", { kind: "given", count: 1, from: "p1" },
      { counts: { p1: 35 }, names, bySize: { p1: { Small: 14, Large: 21 } }, holderKeys: ["p1"], total: 35 }));
    // Passing 4 Small on: the receiver gets 4 Small, the total stays.
    await assertSucceeds(move(member, "s-m7", { kind: "passed", count: 4, from: "p1", to: "p2", toName: "Aisha", size: "Small" },
      { counts: { p1: 32, p2: 4 }, names: { p1: "Ali", p2: "Aisha" }, bySize: { p1: { Small: 10, Large: 22 }, p2: { Small: 4 } }, holderKeys: ["p1", "p2"], total: 36 }));
    // Passed on, but the receiver credited with another size: refused.
    await assertFails(move(member, "s-m8", { kind: "passed", count: 1, from: "p1", to: "p2", toName: "Aisha", size: "Small" },
      { counts: { p1: 31, p2: 5 }, names: { p1: "Ali", p2: "Aisha" }, bySize: { p1: { Small: 9, Large: 22 }, p2: { Small: 4, Large: 1 } }, holderKeys: ["p1", "p2"], total: 36 }));
  });

  it("a committee's person who cannot record activities sends a held meeting to Activities, once; those who record them add it or let it go (owner, 2026-12-27)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), { name: "Education committee", emails: [member.email], monitors: [], permissions: [], reach: [] });
      await setDoc(doc(db, `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-12-20", held: true, present: [], decisions: [] });
      await setDoc(doc(db, `organizations/${ORG}/groups/edu/meetings/m2`), { date: "2026-12-30", held: false, present: [], decisions: [] });
    });
    const sent = (person, from, extra) => ({ date: "2026-12-20", kind: "@meeting", involvement: "held", title: "Education committee meeting",
      partners: [], place: "", members: [{ id: "p1", name: "Ali" }], guests: [], notes: "Decisions\n1. Hold the camp",
      fromMeeting: from, groupName: "Education committee", requestedBy: "Member", requestedByEmail: person.email, ...extra, ...stamp(person) });
    const path = `organizations/${ORG}/activityRequests/meeting_edu_m1`;
    // Not by someone outside the committee, not for a meeting not held, not under another id, not in someone else's name.
    await assertFails(setDoc(doc(as(treasurer), path), sent(treasurer, "edu/m1")));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/activityRequests/meeting_edu_m2`), sent(member, "edu/m2")));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/activityRequests/x1`), sent(member, "edu/m1")));
    await assertFails(setDoc(doc(as(member), path), sent(member, "edu/m1", { requestedByEmail: owner.email })));
    await assertSucceeds(setDoc(doc(as(member), path), sent(member, "edu/m1")));
    // The sender sees their own and cannot change it; only those who record activities list them all.
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(updateDoc(doc(as(member), path), { title: "Other", ...stamp(member) }));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/activityRequests`)));
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/activityRequests`)));
    // Added: the request goes, and the meeting cannot be sent again once it is in Activities.
    await assertSucceeds(deleteDoc(doc(as(owner), path)));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/activities/meeting_edu_m1`),
      { date: "2026-12-20", kind: "@meeting", involvement: "held", members: [], fromMeeting: "edu/m1", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(member), path), sent(member, "edu/m1")));
  });

  it("a member sees only their own record and suggests changes only to it; editors decide", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "Other", status: "active", updatedBy: "seed", updatedAt: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/people/p1`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/people/p2`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/selfLinks/${treasurer.email}`)));
    // People who may see member details see which record an email belongs to.
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/selfLinks/${member.email}`)));
    const suggestion = (memberId, email) => ({ member: memberId, memberName: "Aminath", email, changes: { phone: "7779999" }, status: "waiting", ...stamp(member) });
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r1`), suggestion("p1", member.email)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r2`), suggestion("p2", member.email)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r3`), { ...suggestion("p1", member.email), status: "approved" }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/changeRequests/r1`), { status: "approved", ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(owner), `organizations/${ORG}/changeRequests/r1`), { status: "approved", ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/changeRequests/r1`), { status: "rejected", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/changeRequests/r1`)));
  });

  it("access.view sees who has access but cannot change it", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["access.view"] })));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/accounts`)));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/accounts/${formerMember.email}`), { active: true, ...stamp(member) }));
  });

  it("member records are deleted only with people.delete, even by editors", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["people.edit"] })));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/people/p1`)));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/people/p1/private/details`)));
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      account(member.email, { permissions: ["people.delete"] })));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/people/p1/private/details`)));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/people/p1`)));
  });

  it("someone whose access was turned off loses everything at once", async () => {
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}`)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/people/p1`)));
  });

  it("members of one organisation never see another organisation", async () => {
    await assertFails(getDoc(doc(as(owner), `organizations/${OTHER}`)));
    await assertFails(getDoc(doc(as(owner), `organizations/${OTHER}/people/p9`)));
  });

  it("a suspended organisation is closed to its members", async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { status: "suspended" }));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/people/p1`)));
  });
});

describe("access management", () => {
  it("everyone can see their own access", async () => {
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/accounts/${member.email}`)));
  });

  it("a member cannot see other people's access, or give themselves more", async () => {
    const db = as(member);
    await assertFails(getDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`)));
    await assertFails(updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["people.view"], ...stamp(member) }));
  });

  it("an access manager can give access to a new person", async () => {
    await assertSucceeds(setA(treasurer, `organizations/${ORG}/accounts/new@bvism.mv`,
      { email: "new@bvism.mv", active: true, owner: false, permissions: ["people.view"], ...stamp(treasurer) }, "access.added"));
  });

  it("an access manager who is not an owner cannot create or change owners", async () => {
    const db = as(treasurer);
    await assertFails(setDoc(doc(db, `organizations/${ORG}/accounts/boss@bvism.mv`),
      { email: "boss@bvism.mv", active: true, owner: true, permissions: [], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(db, `organizations/${ORG}/accounts/${owner.email}`), { active: false, ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { owner: true, ...stamp(treasurer) }));
  });

  it("nobody can change their own permissions or access, not even an access manager", async () => {
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/accounts/${treasurer.email}`),
      { permissions: ["people.view", "access.manage", "people.edit"], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/accounts/${treasurer.email}`),
      { active: false, ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/accounts/${owner.email}`),
      { permissions: ["people.view"], ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/accounts/${treasurer.email}`),
      { position: "pos_president", ...stamp(treasurer) }));
  });

  it("each says only their own online or last seen; those who see access read everyone's", async () => {
    const mine = `organizations/${ORG}/presence/${member.email}`;
    await assertSucceeds(setDoc(doc(as(member), mine), { online: true, at: serverTimestamp() }));
    await assertSucceeds(setDoc(doc(as(member), mine), { online: false, at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/presence/${treasurer.email}`), { online: true, at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(member), mine), { online: true, at: serverTimestamp(), extra: 1 }));
    await assertFails(setDoc(doc(as(stranger), `organizations/${ORG}/presence/${stranger.email}`), { online: true, at: serverTimestamp() }));
    // The access manager (treasurer) reads everyone's; a member reads only their own.
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/presence`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/presence`)));
    await assertSucceeds(getDoc(doc(as(member), mine)));
  });

  it("an access manager can give someone a position", async () => {
    await assertSucceeds(updA(treasurer, `organizations/${ORG}/accounts/${member.email}`,
      { position: "pos_secretary", permissions: ["people.list"], ...stamp(treasurer) }, "access.changed"));
  });

  it("an access manager can change someone else's permissions", async () => {
    await assertSucceeds(updA(treasurer, `organizations/${ORG}/accounts/${member.email}`,
      { permissions: ["people.view"], ...stamp(treasurer) }, "access.changed"));
  });

  it("access managers can list everyone's access; others cannot", async () => {
    const all = await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/accounts`)));
    if (all.size !== 4) throw new Error(`expected 4 accounts, got ${all.size}`);
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/accounts`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/accounts`)));
  });

  it("an owner cannot remove their own owner role", async () => {
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/accounts/${owner.email}`), { owner: false, ...stamp(owner) }));
  });

  it("account emails must be lower case, so one person cannot have two entries", async () => {
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/accounts/New@BVISM.mv`),
      { email: "New@BVISM.mv", active: true, owner: false, permissions: [], ...stamp(owner) }));
  });

  it("only an entry added by mistake is removed: by an access manager, never an owner's nor their own", async () => {
    // A member without Manage access cannot.
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/accounts/${formerMember.email}`)));
    // Not an owner's entry, nor one's own.
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/accounts/${owner.email}`)));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/accounts/${treasurer.email}`)));
    const path = `organizations/${ORG}/accounts/${member.email}`;
    const at = (await env.withSecurityRulesDisabled(async (c) => { out = (await getDoc(doc(c.firestore(), path))).data().updatedAt.toMillis(); }), out);
    await assertSucceeds(audited(treasurer, path, (b, db) => b.delete(doc(db, path)), `${member.email}-removed-${at}`, [], "access.removed"));
  });

  it("anyone signed in can read an organisation's public name; only the platform admin sets it", async () => {
    await assertSucceeds(getDoc(doc(as(formerMember), `directory/${ORG}`)));
    await assertFails(getDoc(doc(nobody(), `directory/${ORG}`)));
    await assertFails(setDoc(doc(as(owner), `directory/${ORG}`), { name: "Renamed" }));
    await assertSucceeds(setDoc(doc(as(platform), "directory/org_new"), { name: "New NGO" }));
  });

  it("a person can find all organisations they belong to, and only their own entries", async () => {
    const mine = await assertSucceeds(getDocs(query(collectionGroup(as(member), "accounts"), where("email", "==", member.email))));
    if (mine.size !== 1) throw new Error(`expected 1 organisation, got ${mine.size}`);
    await assertFails(getDocs(query(collectionGroup(as(member), "accounts"), where("email", "==", owner.email))));
  });
});

describe("asking to register a new organisation", () => {
  const asks = (extra = {}) => ({ email: stranger.email, name: "Deaf Society", registration: "T/2012/01/01",
    ownerName: "Aishath Ali", phone: "7771234", notes: "", status: "waiting", sentAt: serverTimestamp(), ...extra });

  it("the platform's own questions: set by platform admins, read by anyone about to ask; answers sent with the request", async () => {
    const F = "platform/requestForm";
    const fields = [{ id: "q1", label: "How many members do you have?", type: "number" }];
    await assertSucceeds(setDoc(doc(as(platform), F), { fields, ...stamp(platform) }));
    await assertFails(setDoc(doc(as(owner), F), { fields, ...stamp(owner) }));
    await assertFails(setDoc(doc(as(platform), F), { fields, extra: 1, ...stamp(platform) }));
    await assertSucceeds(getDoc(doc(as(stranger), F)));
    await assertSucceeds(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ answers: { q1: 120 } })));
    const many = Object.fromEntries(Array.from({ length: 41 }, (_, i) => [`q${i}`, "x"]));
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ answers: many })));
  });

  it("someone signed in with a confirmed email sends one request under their own account, and reads only their own", async () => {
    await assertSucceeds(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks()));
    await assertSucceeds(getDoc(doc(as(stranger), `orgRequests/${stranger.uid}`)));
    await assertFails(getDoc(doc(as(member), `orgRequests/${stranger.uid}`)));
    await assertFails(getDocs(collection(as(stranger), "orgRequests")));
    // Not for someone else, not with another email, not unconfirmed, not signed out, not approved by themselves.
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${member.uid}`), asks()));
    await assertFails(setDoc(doc(as(member), `orgRequests/${member.uid}`), asks()));
    await assertFails(setDoc(doc(as({ ...stranger, uid: "u_x", email_verified: false }), "orgRequests/u_x"), asks()));
    await assertFails(setDoc(doc(nobody(), "orgRequests/u_y"), asks()));
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ status: "approved" })));
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ name: "" })));
    await assertFails(deleteDoc(doc(as(stranger), `orgRequests/${stranger.uid}`)));
  });

  it("the platform admin approves it together with registering the organisation, its owner being the request's email", async () => {
    await assertSucceeds(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks()));
    await assertSucceeds(getDocs(collection(as(platform), "orgRequests")));
    const db = as(platform);
    const wrong = writeBatch(db);
    wrong.set(doc(db, "organizations/org_deaf"), { name: "Deaf Society", status: "active", modules: [], firstOwner: "someone@else.mv", ...stamp(platform) });
    wrong.update(doc(db, `orgRequests/${stranger.uid}`), { status: "approved", orgId: "org_deaf", decidedBy: platform.uid, decidedAt: serverTimestamp() });
    await assertFails(wrong.commit());
    const right = writeBatch(db);
    right.set(doc(db, "organizations/org_deaf"), { name: "Deaf Society", status: "active", modules: [], firstOwner: stranger.email, ...stamp(platform) });
    right.update(doc(db, `orgRequests/${stranger.uid}`), { status: "approved", orgId: "org_deaf", decidedBy: platform.uid, decidedAt: serverTimestamp() });
    await assertSucceeds(right.commit());
    // Answered once: not changed again, and the requester cannot send it again over an approval.
    await assertFails(updateDoc(doc(db, `orgRequests/${stranger.uid}`), { status: "declined", reason: "x", decidedBy: platform.uid, decidedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks()));
  });

  it("a decline says why; the requester may then send it again, and only the platform admin answers", async () => {
    await assertSucceeds(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks()));
    await assertFails(updateDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), { status: "declined", reason: "x", decidedBy: stranger.uid, decidedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(platform), `orgRequests/${stranger.uid}`), { status: "declined", reason: "", decidedBy: platform.uid, decidedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(as(platform), `orgRequests/${stranger.uid}`),
      { status: "declined", reason: "Please give the registration number.", decidedBy: platform.uid, decidedAt: serverTimestamp() }));
    // While waiting it cannot be changed by the requester; after a decline it can be sent again.
    await assertSucceeds(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ registration: "T/2012/01/09" })));
    await assertFails(setDoc(doc(as(stranger), `orgRequests/${stranger.uid}`), asks({ registration: "T/2012/01/10" })));
  });
});

describe("platform admin", () => {
  it("can register an organisation and invite its first owner", async () => {
    const db = as(platform);
    await assertSucceeds(setDoc(doc(db, "organizations/org_new"), { name: "New NGO", status: "active", modules: [] }));
    await assertSucceeds(setDoc(doc(db, "organizations/org_new/accounts/head@new.mv"),
      { email: "head@new.mv", active: true, owner: true, permissions: [], ...stamp(platform) }));
  });

  it("registers an organisation, its public name, first owner and history entry in one step", async () => {
    const db = as(platform);
    const batch = writeBatch(db);
    batch.set(doc(db, "organizations/org_new"),
      { name: "New NGO", status: "active", modules: [], firstOwner: "head@new.mv", ...stamp(platform) });
    batch.set(doc(db, "directory/org_new"), { name: "New NGO" });
    batch.set(doc(db, "organizations/org_new/accounts/head@new.mv"),
      { email: "head@new.mv", active: true, owner: true, permissions: [], ...stamp(platform) });
    batch.set(doc(db, "organizations/org_new/auditLog/e1"),
      { by: platform.uid, byEmail: platform.email, as: "platform", action: "organisation.registered", at: serverTimestamp() });
    await assertSucceeds(batch.commit());
    // The platform's actions show in the organisation's history, but the platform cannot read it.
    await assertFails(getDocs(collection(db, "organizations/org_new/auditLog")));
  });

  it("can list all organisations; members cannot", async () => {
    const all = await assertSucceeds(getDocs(collection(as(platform), "organizations")));
    if (all.size !== 2) throw new Error(`expected 2 organisations, got ${all.size}`);
    await assertFails(getDocs(collection(as(owner), "organizations")));
  });

  it("records pausing in the organisation's history, about itself only", async () => {
    await assertSucceeds(setDoc(doc(as(platform), `organizations/${ORG}/auditLog/p1`),
      { by: platform.uid, as: "platform", action: "organisation.paused", at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(platform), `organizations/${ORG}/auditLog/p2`),
      { by: owner.uid, as: "platform", action: "organisation.paused", at: serverTimestamp() }));
  });

  it("cannot read an organisation's member records", async () => {
    await assertFails(getDoc(doc(as(platform), `organizations/${ORG}/people/p1`)));
  });

  it("cannot add ordinary accounts or a second owner to an existing organisation", async () => {
    const db = as(platform);
    await assertFails(setDoc(doc(db, `organizations/${ORG}/accounts/spy@mns.mv`),
      { email: "spy@mns.mv", active: true, owner: false, permissions: ["people.view"], ...stamp(platform) }));
    await assertFails(setDoc(doc(db, `organizations/${ORG}/accounts/${owner.email}`),
      { email: owner.email, active: true, owner: true, permissions: [], ...stamp(platform) }));
  });

  it("can suspend an organisation, but not change its profile", async () => {
    const db = as(platform);
    await assertSucceeds(updateDoc(doc(db, `organizations/${ORG}`), { status: "suspended", ...stamp(platform) }));
    await assertFails(updateDoc(doc(db, `organizations/${ORG}`), { name: "Renamed" }));
  });

  it("an organisation cannot unsuspend itself or give itself modules", async () => {
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}`), { modules: ["people", "finance"] }));
  });

  it("only a platform admin adds platform admins, keyed by lower-case email and stamped", async () => {
    const entry = (email, by) => ({ email, addedByEmail: by.email, ...stamp(by) });
    // Someone who is not a platform admin cannot add anyone, themselves included.
    await assertFails(setDoc(doc(as(owner), `platformAdmins/${owner.email}`), entry(owner.email, owner)));
    // Not stamped, not lower case, a different email inside, or extra fields: refused.
    await assertFails(setDoc(doc(as(platform), `platformAdmins/${stranger.email}`), { email: stranger.email }));
    await assertFails(setDoc(doc(as(platform), "platformAdmins/Helper@MNS.mv"), entry("Helper@MNS.mv", platform)));
    await assertFails(setDoc(doc(as(platform), "platformAdmins/helper@mns.mv"), entry("other@mns.mv", platform)));
    await assertFails(setDoc(doc(as(platform), "platformAdmins/helper@mns.mv"), { ...entry("helper@mns.mv", platform), owner: true }));
    await assertSucceeds(setDoc(doc(as(platform), "platformAdmins/helper@mns.mv"), entry("helper@mns.mv", platform)));
    // The new admin has platform powers once signed in with that email, confirmed.
    const helper = { uid: "u_helper", email: "helper@mns.mv", email_verified: true };
    await assertSucceeds(getDocs(collection(as(helper), "platformAdmins")));
    await assertFails(getDocs(collection(as(owner), "platformAdmins")));
    // Nobody changes an entry; a platform admin removes others, never themselves.
    await assertFails(updateDoc(doc(as(platform), "platformAdmins/helper@mns.mv"), stamp(platform)));
    await assertFails(deleteDoc(doc(as(helper), "platformAdmins/helper@mns.mv")));
    await assertFails(deleteDoc(doc(as(owner), "platformAdmins/helper@mns.mv")));
    await assertSucceeds(deleteDoc(doc(as(platform), "platformAdmins/helper@mns.mv")));
    await assertFails(getDocs(collection(as(helper), "platformAdmins")));
  });

  it("the platform history is read and added to by platform admins only, never changed", async () => {
    const entry = (person) => ({ by: person.uid, byEmail: person.email, as: "platform", action: "admin.added", about: "x@mns.mv", at: serverTimestamp() });
    await assertSucceeds(setDoc(doc(as(platform), "platformLog/l1"), entry(platform)));
    await assertFails(setDoc(doc(as(platform), "platformLog/l2"), entry(owner)));
    await assertFails(setDoc(doc(as(owner), "platformLog/l3"), entry(owner)));
    await assertSucceeds(getDocs(collection(as(platform), "platformLog")));
    await assertFails(getDocs(collection(as(owner), "platformLog")));
    await assertFails(updateDoc(doc(as(platform), "platformLog/l1"), { about: "y@mns.mv" }));
    await assertFails(deleteDoc(doc(as(platform), "platformLog/l1")));
  });

  it("an unconfirmed email matching a platform admin gets no platform powers", async () => {
    const fake = { uid: "u_fake", email: platform.email, email_verified: false };
    await assertFails(setDoc(doc(as(fake), "organizations/org_fake2"), { name: "Fake", status: "active", modules: [] }));
  });

  it("only the platform admin can register organisations", async () => {
    await assertFails(setDoc(doc(as(owner), "organizations/org_fake"), { name: "Fake", status: "active", modules: [] }));
  });
});

describe("groups", () => {
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  // The executive committee (with the treasurer in it) can reach seeing members and making reports.
  const seedExecutive = () => env.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), `organizations/${ORG}/groups/exec`),
      group("Executive committee", { emails: [treasurer.email], reach: ["people.list", "activities.view", "activities.report"] }));
    await updateDoc(doc(context.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`),
      { permissions: ["people.view", "access.manage", "groups.manage"] });
  });

  it("everyone in the organisation sees the groups; strangers do not", async () => {
    await seedExecutive();
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/exec`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/groups/exec`)));
  });

  it("only those who manage the organisation make a group at the top", async () => {
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/groups/g1`), { ...group("Executive committee"), ...stamp(owner) }));
    await seedExecutive();
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/g2`), { ...group("Top"), ...stamp(treasurer) }));
  });

  it("people in a group with groups.manage set up groups under it, never reaching more than it", async () => {
    await seedExecutive();
    const sub = group("Report committee", { parent: "exec", ancestors: ["exec"], permissions: ["activities.report"], reach: ["activities.report"] });
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/report`), { ...sub, ...stamp(treasurer) }));
    // More than the group above can reach: refused.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/finance`),
      { ...group("Finance", { parent: "exec", ancestors: ["exec"], permissions: ["access.manage"], reach: ["access.manage"] }), ...stamp(treasurer) }));
    // Someone not in the group above cannot, even with groups.manage.
    await env.withSecurityRulesDisabled(async (context) => updateDoc(doc(context.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["groups.manage"] }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/x`), { ...sub, name: "X", ...stamp(member) }));
  });

  it("those who manage the organisation give a group under another anything; a group's own manager keeps it, adding nothing more", async () => {
    await seedExecutive();
    // The executive oversees; the education committee under it runs the classes, which the executive cannot do.
    const edu = group("Education committee", { parent: "exec", ancestors: ["exec"], emails: [treasurer.email],
      permissions: ["classes.manage"], reach: ["classes.manage"] });
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/groups/edu`), { ...edu, ...stamp(owner) }));
    // Someone managing groups inside the executive still changes it (adds a person) without losing what it was given...
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu`),
      { ...edu, emails: [treasurer.email, member.email], ...stamp(treasurer) }));
    // ...but gives it nothing the executive cannot do and it could not already.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu`),
      { ...edu, permissions: ["classes.manage", "access.manage"], reach: ["classes.manage", "access.manage"], ...stamp(treasurer) }));
    // Nor makes a new group under the executive with it.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu2`),
      { ...edu, name: "Another", ...stamp(treasurer) }));
  });

  it("a group's meetings are seen by its people, its monitors, those who run the organisation and, when shared, the group above; not by others", async () => {
    await seedExecutive();
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee",
        { parent: "exec", ancestors: ["exec"], emails: [member.email], monitors: [] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-10-26", present: [], decisions: [] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/m1`)));
    // Those who run the organisation see every group's work (owner, 2026-12-02); others outside it do not.
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { shareWithParent: true }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`),
      { shareWithParent: false, monitors: [owner.email] }));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/groups/edu/meetings/m1`)));
    // A position as monitor (owner, 2026-11-12): whoever holds it sees the work; nobody else does by it.
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { monitors: [], monitorPositions: ["president"] });
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { position: "president" });
    });
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { position: "treasurer" }));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    // A team two levels down (owner, 2026-12-06): shared with the group just above, the executive does not see it; shared
    // with every group above, it does.
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/team`), group("Awareness team",
        { parent: "edu", ancestors: ["edu", "exec"], emails: [], monitors: [], shareWithParent: true }));
      await setDoc(doc(db, `organizations/${ORG}/groups/team/meetings/m2`), { date: "2026-12-06", present: [], decisions: [] });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/team/meetings/m2`)));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/team/meetings/m2`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/team`), { shareWithAbove: true }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/team/meetings/m2`)));
    // Someone given "manage the organisation" sees it too, without being a monitor.
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["org.manage"] }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { monitors: [owner.email] }));
    // Recording: people in the group who may record meetings.
    // Sent for approval at once (no longer a draft, so not removed); its status always said (auditor, round 4).
    const meeting = { date: "2026-10-27", present: [], decisions: ["Hold a camp"], status: "approval", approvers: [member.email],
      approvalsNeeded: 1, approvals: [] };
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/m2`), { ...meeting, ...stamp(member) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/edu/meetings/m3`), { ...meeting, ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/m2`)));
  });

  it("a planned meeting's time is read by everyone in the organisation, and kept only by those who plan or record it", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
    });
    const busy = { date: "2026-12-01", from: "20:00", until: "21:00", people: ["m:p1"], everyone: false };
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/busy/m1`), { ...busy, ...stamp(member) }));
    // Everyone in the organisation sees it, to plan around it; strangers do not.
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/groups/edu/busy`)));
    await assertFails(getDocs(collection(as(stranger), `organizations/${ORG}/groups/edu/busy`)));
    // Only a date, two times and keys: nothing else rides along; not written by those outside the group's work.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/busy/m2`), { ...busy, agenda: ["x"], ...stamp(member) }));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/busy/m3`), { ...busy, ...stamp(treasurer) }));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/busy/m1`)));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/groups/edu/busy/m1`)));
  });

  it("in a group of all members, everyone in the organisation sees its meetings; strangers do not", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/assembly`), group("General Assembly", { allMembers: true }));
      await setDoc(doc(db, `organizations/${ORG}/groups/assembly/meetings/agm`), { date: "2026-12-01", held: false, present: [], decisions: [] });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/assembly/meetings/agm`)));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/assembly/meetings/agm`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/groups/assembly/meetings/agm`)));
  });

  it("what a group shares of a meeting is read by everyone in the organisation, and written only by the group with the meeting", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["people.view", "meetings.record"] });
    });
    const summary = (person) => ({ groupId: "edu", groupName: "Education committee", audience: "@all", date: "2026-10-27",
      present: ["Aminath"], total: 5, decisions: ["Hold a camp"], ...stamp(person) });
    // Shared in the same step as the meeting.
    const db = as(member);
    const batch = writeBatch(db);
    batch.set(doc(db, `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-10-27", present: [], decisions: ["Hold a camp"], status: "draft", ...stamp(member) });
    batch.set(doc(db, `organizations/${ORG}/sharedMeetings/m1`), summary(member));
    await assertSucceeds(batch.commit());
    // Not for a meeting that does not exist, and not by someone outside the group.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/sharedMeetings/m9`), summary(member)));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/sharedMeetings/m1`), summary(treasurer)));
    // Everyone in the organisation reads it (but not the meeting itself); strangers do not.
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/sharedMeetings/m1`)));
    await assertSucceeds(getDocs(query(collection(as(owner), `organizations/${ORG}/sharedMeetings`), where("groupId", "==", "edu"))));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m1`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/sharedMeetings/m1`)));
    // Taken back only by the group.
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/sharedMeetings/m1`)));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/sharedMeetings/m1`)));
  });

  it("those holding a place that chairs or takes the minutes record the group's meetings without the permission", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email], recorders: [member.email],
        orgPositions: ["pos_secretary"], recorderPositions: ["pos_secretary"] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`), { active: true, position: "pos_secretary" });
    });
    const meeting = (person) => ({ date: "2026-10-27", present: [], decisions: [], status: "draft", ...stamp(person) });
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`), meeting(member)));
    await assertSucceeds(setDoc(doc(as(formerMember), `organizations/${ORG}/groups/board/meetings/m2`), meeting(formerMember)));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/meetings/m3`), meeting(treasurer)));
  });

  it("a holder of a position the committee uses but has left out is not in it (owner, 2026-12-22)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email], recorders: [member.email],
        orgPositions: ["pos_secretary"], recorderPositions: ["pos_secretary"] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`), { active: true, position: "pos_secretary" });
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-12-20", present: [], decisions: [], status: "draft" });
    });
    await assertSucceeds(getDoc(doc(as(formerMember), `organizations/${ORG}/groups/board/meetings/m1`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/board`),
      { positionsLeftOut: [`pos_secretary|${formerMember.email}`] }));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/groups/board/meetings/m1`)));
    await assertFails(setDoc(doc(as(formerMember), `organizations/${ORG}/groups/board/meetings/m2`),
      { date: "2026-12-21", present: [], decisions: [], status: "draft", ...stamp(formerMember) }));
  });

  it("a joint meeting is one record: committees taking part read it and list it, written only with the meeting (owner, 2026-12-26)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email], recorders: [member.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [treasurer.email] }));
    });
    const main = `organizations/${ORG}/groups/board/meetings/j1`;
    const listed = `organizations/${ORG}/groups/edu/joint/j1`;
    const meeting = (extra = {}) => ({ date: "2026-12-20", present: [], decisions: [], status: "draft", jointWith: ["edu"],
      outsideOrgs: ["Ministry of Education"], ...extra, ...stamp(member) });
    const pointer = { from: "board", fromName: "Board", date: "2026-12-20", title: "", held: true, ...stamp(member) };
    // Listed alone, without saving the meeting, it is refused.
    await assertFails(setDoc(doc(as(member), listed), pointer));
    const m = as(member);
    const b = writeBatch(m);
    b.set(doc(m, main), meeting());
    b.set(doc(m, listed), pointer);
    await assertSucceeds(b.commit());
    // The committee taking part reads the record and its list.
    await assertSucceeds(getDoc(doc(as(treasurer), main)));
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/groups/edu/joint`)));
    // It never names the committee keeping it, nor more than three others.
    await assertFails(setDoc(doc(m, `organizations/${ORG}/groups/board/meetings/j2`), meeting({ jointWith: ["board"] })));
    await assertFails(setDoc(doc(m, `organizations/${ORG}/groups/board/meetings/j3`), meeting({ jointWith: ["a", "b", "c", "d"] })));
    // The committee taking part reads but never writes it.
    await assertFails(updateDoc(doc(as(treasurer), main), { title: "Changed", ...stamp(treasurer) }));
    // No longer taking part: taken off its list in the same step.
    const c2 = writeBatch(m);
    c2.set(doc(m, main), meeting({ jointWith: [] }));
    c2.delete(doc(m, listed));
    await assertSucceeds(c2.commit());
    await assertFails(getDoc(doc(as(treasurer), main)));
  });

  it("a meeting invites groups only as its planner may, and those invited read its invitation, never its record (owner, 2026-12-30)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email], recorders: [member.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/quiz`), group("Quiz team", { parent: "board", ancestors: ["board"],
        emails: [member.email], recorders: [member.email] }));
    });
    const top = `organizations/${ORG}/groups/board/meetings/i1`;
    const under = `organizations/${ORG}/groups/quiz/meetings/i2`;
    const invite = (g, id, extra = {}) => ({ group: g, groupName: g, meeting: id, date: "2026-12-31", time: "10:00", endTime: "",
      title: "Prize day", place: "Hall", link: "", agenda: ["Prizes"], held: false, notHeld: false, emails: [treasurer.email], ...extra, ...stamp(member) });
    const withSources = (data) => data.invited && data.invited.length ? data.invited : null;
    const meeting = (extra = {}) => ({ date: "2026-12-31", title: "Prize day", held: false, present: [], decisions: [], status: "draft", ...extra, ...stamp(member) });
    const m = as(member);
    // The meeting keeps who is invited by email too, as its invitation says ([emails] to say otherwise).
    const save = async (path, g, id, data, inv = invite(g, id), emails = null) => {
      const b = writeBatch(m);
      const invited = data.invited && data.invited.length > 0;
      b.set(doc(m, path), { ...data, ...(invited ? { invitedEmails: emails || (inv ? inv.emails : [treasurer.email]) } : {}) });
      if (inv) b.set(doc(m, `organizations/${ORG}/meetingInvites/${g}_${id}`), { sources: withSources(data), ...inv });
      return b.commit();
    };
    // A committee at the top invites any group in People, the students and nothing unknown.
    await assertSucceeds(save(top, "board", "i1", meeting({ invited: ["role:volunteers", "students"], invitedPeople: { "p:1": "Ali" } })));
    await assertFails(save(top, "board", "i1", meeting({ invited: ["everyone"], invitedPeople: {} })));
    await assertFails(save(top, "board", "i1", meeting({ invited: ["a", "b", "c", "d", "e", "f"].map((x) => "role:" + x), invitedPeople: {} })));
    // The one invited reads the invitation, not the committee's record; others read neither.
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/meetingInvites/board_i1`)));
    await assertFails(getDoc(doc(as(treasurer), top)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/meetingInvites/board_i1`)));
    // Home finds it by the person's own email.
    await assertSucceeds(getDocs(query(collection(as(treasurer), `organizations/${ORG}/meetingInvites`),
      where("emails", "array-contains", treasurer.email))));
    // Groups invited without their invitation, or an invitation naming other groups than the meeting, are refused.
    await assertFails(save(top, "board", "i1", meeting({ invited: ["role:volunteers"], invitedPeople: {} }), null));
    await assertFails(save(top, "board", "i1", meeting({ invited: ["role:volunteers"], invitedPeople: {} }), invite("board", "i1", { sources: ["students"] })));
    // An invitation naming other people than the meeting keeps is refused.
    await assertFails(save(top, "board", "i1", meeting({ invited: ["students"], invitedPeople: {} }), invite("board", "i1"), [formerMember.email]));
    // Written alone, or saying another day than the meeting, it is refused.
    await assertFails(setDoc(doc(m, `organizations/${ORG}/meetingInvites/board_i1`), invite("board", "i1")));
    await assertFails(save(top, "board", "i1", meeting({ invited: ["students"], invitedPeople: {} }), invite("board", "i1", { date: "2027-01-05" })));
    // A committee under another invites only the groups its planner may see in People, or runs.
    await assertFails(save(under, "quiz", "i2", meeting({ invited: ["role:volunteers"], invitedPeople: {} })));
    await assertFails(save(under, "quiz", "i2", meeting({ invited: ["quiz:q1"], invitedPeople: {} })));
    await assertFails(save(under, "quiz", "i2", meeting({ invited: ["students"], invitedPeople: {} })));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["people.role.volunteers.view", "quizzes.manage", "classes.manage"] }));
    await assertSucceeds(save(under, "quiz", "i2", meeting({ invited: ["role:volunteers", "quiz:q1", "students"], invitedPeople: { "e:a@b.mv": "Aisha" } })));
    await assertFails(save(under, "quiz", "i2", meeting({ invited: ["role:donors"], invitedPeople: {} })));
    // Someone who may not invite keeps what another invited, changing the rest of the meeting.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: [] }));
    await assertSucceeds(save(under, "quiz", "i2", meeting({ place: "Hall 2", invited: ["role:volunteers", "quiz:q1", "students"],
      invitedPeople: { "e:a@b.mv": "Aisha" } })));
    await assertFails(save(under, "quiz", "i2", meeting({ invited: ["role:volunteers", "quiz:q1", "students"], invitedPeople: { "e:x@b.mv": "Someone" } })));
    // A full record sent for approval, five groups invited and 300 people: within the database's limit of work.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["people.role.a.view", "people.role.b.edit", "people.role.c.sensitive", "quizzes.manage", "classes.manage"] }));
    const many = Object.fromEntries([...Array(300).keys()].map((n) => ["p:" + n, "Person " + n]));
    const decisions = [...Array(10).keys()].map((n) => ({ id: "d" + n, text: "Decision " + n, shared: false }));
    await assertSucceeds(save(under, "quiz", "i2", meeting({ held: true, present: ["m:1", "p:3"], decisions, status: "approval",
      approvers: [member.email], approvalsNeeded: 1, approvals: [], invited: ["role:a", "role:b", "role:c", "quiz:q1", "students"],
      invitedPeople: many }), invite("quiz", "i2", { held: true, emails: [...Array(300).keys()].map((n) => `p${n}@x.mv`) })));
    // No longer inviting anyone: the invitation is taken off in the same step, never left behind or kept alone.
    const b = writeBatch(m);
    b.set(doc(m, top), meeting({ invited: [], invitedPeople: {} }));
    b.delete(doc(m, `organizations/${ORG}/meetingInvites/board_i1`));
    await assertSucceeds(b.commit());
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/meetingInvites/board_i1`)));
  });

  it("a meeting's guests become people in Guests, written with the meeting naming them (owner, 2026-12-30)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email], recorders: [member.email] }));
    });
    const path = `organizations/${ORG}/groups/board/meetings/g1`;
    const guest = (name, extra = {}) => ({ name, status: "current", member: false, since: "2026-12-30", until: "", values: {},
      fromGroup: "board", fromMeeting: "g1", ...extra, ...stamp(member) });
    const m = as(member);
    // As many as the app writes with one save (MeetingGuests.AT_ONCE).
    const ids = [...Array(10).keys()].map((n) => "n" + (n + 1));
    const guestIds = Object.fromEntries(ids.map((id) => [id, "Guest " + id]));
    const b = writeBatch(m);
    b.set(doc(m, path), { date: "2026-12-30", held: true, present: ["m:1"], decisions: [{ id: "d1", text: "x", shared: false }], status: "draft",
      guests: Object.values(guestIds), guestIds, ...stamp(member) });
    ids.forEach((id) => b.set(doc(m, `organizations/${ORG}/roleMembers/guests/people/${id}`), guest("Guest " + id)));
    await assertSucceeds(b.commit());
    // Never alone, never one the meeting does not name, never as a member, never in another group.
    await assertFails(setDoc(doc(m, `organizations/${ORG}/roleMembers/guests/people/n9`), guest("Alone")));
    const b2 = writeBatch(m);
    b2.set(doc(m, path), { date: "2026-12-30", held: true, present: ["m:1"], decisions: [], status: "draft", guests: ["A"], guestIds: { n7: "A" }, ...stamp(member) });
    b2.set(doc(m, `organizations/${ORG}/roleMembers/guests/people/n8`), guest("B"));
    await assertFails(b2.commit());
    const b3 = writeBatch(m);
    b3.set(doc(m, path), { date: "2026-12-30", held: true, present: ["m:1"], decisions: [], status: "draft", guests: ["A"], guestIds: { n7: "A" }, ...stamp(member) });
    b3.set(doc(m, `organizations/${ORG}/roleMembers/volunteers/people/n7`), guest("A"));
    await assertFails(b3.commit());
    const b4 = writeBatch(m);
    b4.set(doc(m, path), { date: "2026-12-30", held: true, present: ["m:1"], decisions: [], status: "draft", guests: ["A"], guestIds: { n7: "A" }, ...stamp(member) });
    b4.set(doc(m, `organizations/${ORG}/roleMembers/guests/people/n7`), guest("A", { member: true }));
    await assertFails(b4.commit());
    // Reading Guests stays with those given it.
    await assertFails(getDoc(doc(m, `organizations/${ORG}/roleMembers/guests/people/n1`)));
  });

  it("each person's installed app version: written by them alone, read by them and those who see People with access (owner, 2026-12-30)", async () => {
    const mine = `organizations/${ORG}/appVersions/${member.email}`;
    const v = (extra = {}) => ({ version: "0.1.303", build: 303, seenOn: "2026-12-30", updatedAt: serverTimestamp(), ...extra });
    await assertSucceeds(setDoc(doc(as(member), mine), v()));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/appVersions/${treasurer.email}`), v()));
    await assertFails(setDoc(doc(as(member), mine), v({ who: "x" })));
    await assertFails(setDoc(doc(as(member), mine), v({ build: "303" })));
    await assertFails(setDoc(doc(as(stranger), `organizations/${ORG}/appVersions/${stranger.email}`), v()));
    await assertSucceeds(getDoc(doc(as(member), mine)));
    await assertSucceeds(getDoc(doc(as(treasurer), mine)));
    await assertFails(getDoc(doc(as(formerMember), mine)));
    // Seeing People with access is enough to see versions (owner, 2026-12-30), without managing access.
    await setDoc(doc(as(treasurer), `organizations/${ORG}/appVersions/${treasurer.email}`), v());
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/appVersions/${treasurer.email}`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["access.view"] }));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/appVersions/${treasurer.email}`)));
    // The whole list, for each row of People with access (owner, 2026-12-31); never for those who do not see it.
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/appVersions`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: [] }));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/appVersions`)));
  });

  it("a joint meeting's minutes are approved by the committee that kept it, as its own rule says; the others are not asked (owner, 2026-12-27)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/hingaa`), group("Hingaa committee", { emails: [member.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/hingaa/meetings/j1`), { date: "2026-12-21", held: true, present: [], decisions: [],
        jointWith: ["edu"], status: "approval", approvers: [member.email], approvalsNeeded: 1, approvals: [] });
    });
    const path = `organizations/${ORG}/groups/hingaa/meetings/j1`;
    // Someone of the committee taking part cannot approve it.
    await assertFails(updateDoc(doc(as(treasurer), path), { approvals: [treasurer.email], status: "approved", ...stamp(treasurer) }));
    // The keeping committee's approver does.
    await assertSucceeds(updateDoc(doc(as(member), path), { approvals: [member.email], status: "approved", ...stamp(member) }));
  });

  it("a meeting is approved only by those asked, once enough have; recording cannot approve it", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email, treasurer.email] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-10-27", present: [], decisions: [],
        status: "approval", approvers: [member.email, treasurer.email], approvalsNeeded: 2, approvals: [] });
    });
    const path = `organizations/${ORG}/groups/edu/meetings/m1`;
    // The one who records it cannot mark it approved.
    await assertFails(updateDoc(doc(as(member), path), { status: "approved", ...stamp(member) }));
    // One approval of two: not yet approved.
    await assertFails(updateDoc(doc(as(treasurer), path), { approvals: [treasurer.email], status: "approved", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { approvals: [treasurer.email], ...stamp(treasurer) }));
    // Nobody approves twice, nor for someone else.
    await assertFails(updateDoc(doc(as(treasurer), path), { approvals: [treasurer.email, treasurer.email], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(owner), path), { approvals: [treasurer.email, owner.email], ...stamp(owner) }));
    // The second makes it approved, and shares it with everyone in the same step.
    const db = as(member);
    const batch = writeBatch(db);
    batch.update(doc(db, path), { approvals: [treasurer.email, member.email], status: "approved", ...stamp(member) });
    batch.set(doc(db, `organizations/${ORG}/sharedMeetings/m1`), { groupId: "edu", groupName: "Education committee", audience: "@all",
      date: "2026-10-27", present: [], total: 2, decisions: [], approved: true, minutes: [], ...stamp(member) });
    await assertSucceeds(batch.commit());
  });

  it("past meetings come in approved only from those who record the group's meetings and manage the organisation", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email, treasurer.email] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["meetings.record", "org.manage"] });
    });
    const past = (person) => ({ date: "2025-01-27", present: ["Hussain Shareef"], decisions: [{ id: "d1", text: "Budget 40,000" }],
      status: "approved", imported: true, importId: "i1", importedOn: "2026-11-08", recordedAs: ["Date: 27/01/2025"], ...stamp(person) });
    // Recording alone does not bring in approved minutes.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/p1`), past(member)));
    // Recording and managing the organisation does, with what it shares, in the same step.
    const db = as(treasurer);
    const batch = writeBatch(db);
    batch.set(doc(db, `organizations/${ORG}/groups/edu/meetings/p1`), past(treasurer));
    batch.set(doc(db, `organizations/${ORG}/sharedMeetings/p1`), { groupId: "edu", groupName: "Education committee", audience: "@all",
      date: "2025-01-27", present: ["Hussain Shareef"], total: 1, decisions: ["Budget 40,000"], approved: true, minutes: [], ...stamp(treasurer) });
    await assertSucceeds(batch.commit());
    // Approved minutes are never deleted, except an import being undone by those who may import.
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/p1`)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/p1`)));
    // The owner brings them in too without being in the group, and can undo it (owner and reviewer, 2026-12-27),
    // but cannot record or change the committee's own meetings that way.
    const odb = as(owner);
    const ob = writeBatch(odb);
    ob.set(doc(odb, `organizations/${ORG}/groups/edu/meetings/p2`), past(owner));
    ob.set(doc(odb, `organizations/${ORG}/sharedMeetings/p2`), { groupId: "edu", groupName: "Education committee", audience: "@all",
      date: "2025-01-27", present: ["Hussain Shareef"], total: 1, decisions: ["Budget 40,000"], approved: true, minutes: [], ...stamp(owner) });
    await assertSucceeds(ob.commit());
    const ub = writeBatch(odb);
    ub.delete(doc(odb, `organizations/${ORG}/groups/edu/meetings/p2`));
    ub.delete(doc(odb, `organizations/${ORG}/sharedMeetings/p2`));
    await assertSucceeds(ub.commit());
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/edu/meetings/o1`), { ...past(owner), imported: false, status: "draft" }));
    // A meeting recorded in the app cannot be marked imported later to skip its approval.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/m5`),
      { date: "2026-10-27", present: [], decisions: [], status: "draft", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/meetings/m5`), { status: "approved", imported: true, ...stamp(treasurer) }));
  });

  it("the group's people ask for corrections in their own name, until the meeting is approved", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email, treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu/meetings/m1`), { date: "2026-10-27", present: [], decisions: [],
        status: "approval", approvers: [member.email], approvalsNeeded: 1, approvals: [], corrections: [] });
    });
    const path = `organizations/${ORG}/groups/edu/meetings/m1`;
    const correction = (email) => ({ id: "c1", by: "Treasurer", byEmail: email, text: "I came late", done: false });
    await assertFails(updateDoc(doc(as(treasurer), path), { corrections: [correction(member.email)], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(owner), path), { corrections: [correction(owner.email)], ...stamp(owner) }));
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { corrections: [correction(treasurer.email)], ...stamp(treasurer) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { status: "approved" }));
    await assertFails(updateDoc(doc(as(treasurer), path), { corrections: [correction(treasurer.email), { ...correction(treasurer.email), id: "c2" }],
      ...stamp(treasurer) }));
  });

  it("a group's planners announce meetings not yet held; notices not yet out are seen only by planners and chairs", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email],
        planners: ["gp_sec"], plannerEmails: [member.email], chairEmails: [treasurer.email], chairPositions: [] }));
    });
    const notice = (person, held) => ({ date: "2026-11-02", time: "20:30", held, present: [], decisions: [], status: "draft", ...stamp(person) });
    // A planner announces a notice, without any permission; but cannot record a held meeting.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`), notice(member, false)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m2`), notice(member, true)));
    // Waiting for a chair: the planner writes it, the chair reads it; others in the organisation do not.
    const waiting = { state: "waiting", date: "2026-11-02", meeting: { date: "2026-11-02", held: false } };
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/notices/n1`), { ...waiting, ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/notices/n1`)));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/groups/board/notices/n1`)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/groups/board/notices/n1`)));
    // A chair asks the planners for a meeting.
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/notices/n2`),
      { state: "asked", date: "", meeting: { date: "", held: false }, ...stamp(treasurer) }));
  });

  it("where notices need a chair's approval, a planner's new notice or change waits for a chair; calling it off does not (owner, 2026-12-30)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email],
        planners: ["gp_sec"], plannerEmails: [member.email], chairEmails: [treasurer.email], chairPositions: [], noticeApproval: true,
        recorders: [treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m0`), { date: "2027-01-03", time: "20:30", held: false,
        present: [], decisions: [], status: "draft", updatedBy: "seed", updatedAt: new Date() });
    });
    const notice = (person, extra = {}) => ({ date: "2027-01-03", time: "20:30", held: false, present: [], decisions: [], status: "draft", ...extra, ...stamp(person) });
    // The planner neither sends a new notice out nor changes one already out.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`), notice(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m0`), notice(member, { time: "21:00" })));
    // The change waits for a chair, who sends it out.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/notices/m0`),
      { state: "waiting", date: "2027-01-03", meeting: { date: "2027-01-03", time: "21:00", held: false }, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/meetings/m0`), notice(treasurer, { time: "21:00" })));
    // Calling it off stays with its planners.
    await assertSucceeds(updateDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m0`),
      { notHeld: true, notHeldReason: "No quorum expected", ...stamp(member) }));
    // Where no approval is needed, the planner sends it out as before.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/board`), { noticeApproval: false }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`), notice(member)));
  });

  it("where notices need a chair's approval, a minute taker who is no chair changes a meeting already out only through a chair; live, held and called off stay theirs (reviewer, build 304)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email],
        chairEmails: [treasurer.email], chairPositions: [], noticeApproval: true, recorders: [member.email, treasurer.email] }));
      for (const id of ["m0", "m1", "m2"]) await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/${id}`), { date: "2027-01-03", time: "20:30",
        held: false, present: [], decisions: [], status: "draft", updatedBy: "seed", updatedAt: new Date() });
    });
    const meeting = (person, extra = {}) => ({ date: "2027-01-03", time: "20:30", held: false, present: [], decisions: [], status: "draft", ...extra, ...stamp(person) });
    const path = (id) => `organizations/${ORG}/groups/board/meetings/${id}`;
    // The minute taker's change to the time waits for a chair; the chair makes it.
    await assertFails(setDoc(doc(as(member), path("m0")), meeting(member, { time: "21:00" })));
    await assertSucceeds(setDoc(doc(as(treasurer), path("m0")), meeting(treasurer, { time: "21:00" })));
    // Calling it off, starting it live and recording it held stay the minute taker's.
    await assertSucceeds(updateDoc(doc(as(member), path("m1")), { notHeld: true, notHeldReason: "No quorum", ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), path("m2")), meeting(member, { live: true })));
    await assertSucceeds(setDoc(doc(as(member), path("m0")), meeting(member, { time: "21:00", held: true })));
    // Where no approval is needed, the minute taker changes it as before.
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/board`), { noticeApproval: false });
      await setDoc(doc(c.firestore(), path("m1")), { date: "2027-01-03", time: "20:30", held: false, present: [], decisions: [], status: "draft", updatedBy: "seed", updatedAt: new Date() });
    });
    await assertSucceeds(setDoc(doc(as(member), path("m1")), meeting(member, { place: "Hall" })));
  });

  it("a group that needs no approval has its meetings approved as recorded", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/team`), group("Team", { emails: [member.email], approval: "@none" }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
    });
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/team/meetings/m1`),
      { date: "2026-10-27", present: [], decisions: [], status: "approved", ...stamp(member) }));
  });

  it("in a live vote only those marked present vote, once each, while it is open; a secret vote keeps only its count", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email, owner.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-10-27", held: false, present: [], decisions: [],
        live: true, openVote: "v1", openVoteSecret: true, openVoteEnds: 0, presentEmails: [member.email, treasurer.email] });
    });
    const base = `organizations/${ORG}/groups/board/meetings/m1`;
    // A secret vote adds one to the vote's count, with the voter's name among those who voted (auditor, round 4).
    const cast = (person, vote, choice) => {
      const db = as(person);
      const batch = writeBatch(db);
      batch.set(doc(db, `${base}/voters/${vote}_${person.email}`), { vote });
      batch.set(doc(db, `${base}/tally/${vote}`), { [choice]: increment(1), n: increment(1) }, { merge: true });
      return batch.commit();
    };
    // Not marked present: no vote.
    await assertFails(cast(owner, "v1", "for"));
    await assertSucceeds(cast(member, "v1", "for"));
    // Once each.
    await assertFails(cast(member, "v1", "against"));
    // A ballot of its own (which someone watching could match to the voter) is refused in a secret vote.
    await assertFails(setDoc(doc(as(member), `${base}/ballots/b3`), { vote: "v1", choice: "against" }));
    // Only the vote open now, and only a real choice.
    await assertFails(cast(treasurer, "v2", "for"));
    await assertFails(cast(treasurer, "v1", "maybe"));
    // Everyone in the group sees who has voted; nobody reads the count while the vote is open.
    await assertSucceeds(getDocs(collection(as(owner), `${base}/voters`)));
    await assertFails(getDoc(doc(as(owner), `${base}/tally/v1`)));
    // Once its time is up, nobody votes.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), base), { openVoteEnds: Date.now() - 1000 }));
    await assertFails(cast(treasurer, "v1", "for"));
  });

  it("at a live meeting each person of the group checks only themselves in, on their own record, while it is live", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-10-27", held: false, present: [], decisions: [], live: true });
    });
    const base = `organizations/${ORG}/groups/board/meetings/m1/checkins`;
    await assertSucceeds(setDoc(doc(as(member), `${base}/${member.email}`), { at: serverTimestamp() }));
    // Never for someone else, never with a time of one's own or anything more, never from outside the group.
    await assertFails(setDoc(doc(as(member), `${base}/${treasurer.email}`), { at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), { at: new Date() }));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), { at: serverTimestamp(), present: true }));
    await assertFails(setDoc(doc(as(owner), `${base}/${owner.email}`), { at: serverTimestamp() }));
    await assertSucceeds(getDoc(doc(as(member), `${base}/${member.email}`)));
    // Once it has ended, nobody checks in.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/board/meetings/m1`), { live: false }));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), { at: serverTimestamp() }));
  });

  it("apologies for a meeting: one's own with a reason before it is held; a planner answers, adding only the answer", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email], plannerEmails: [owner.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2027-01-20", held: false, present: [], decisions: [] });
    });
    const base = `organizations/${ORG}/groups/board/meetings/m1/apologies`;
    const mine = { reason: "Travelling", name: "Member", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(member), `${base}/${member.email}`), mine));
    // Never for someone else, never already answered, never from outside the group, never a time of one's own.
    await assertFails(setDoc(doc(as(member), `${base}/${treasurer.email}`), mine));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), { ...mine, answer: "accepted" }));
    await assertFails(setDoc(doc(as(owner), `${base}/${owner.email}`), mine));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), { ...mine, at: new Date() }));
    // Another member of the group does not answer; the planner does, only the answer, in their own name.
    const answer = (who, a = "accepted") => updateDoc(doc(as(who), `${base}/${member.email}`), { answer: a, answeredBy: who.email, answeredAt: serverTimestamp() });
    await assertFails(answer(treasurer));
    await assertFails(updateDoc(doc(as(owner), `${base}/${member.email}`), { answer: "accepted", answeredBy: owner.email, answeredAt: serverTimestamp(), reason: "x" }));
    await assertFails(answer(owner, "maybe"));
    await assertSucceeds(answer(owner));
    await assertSucceeds(getDocs(collection(as(owner), base)));
    // Once held, nobody sends or withdraws one.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/board/meetings/m1`), { held: true }));
    await assertFails(setDoc(doc(as(treasurer), `${base}/${treasurer.email}`), mine));
    await assertFails(deleteDoc(doc(as(member), `${base}/${member.email}`)));
  });

  it("a vote takes only the choices it offers: its options, and Abstain only when offered", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-10-27", held: false, present: [], decisions: [],
        live: true, openVote: "v1", openVoteSecret: true, openVoteEnds: 0, openVoteChoices: ["o0", "o1"],
        presentEmails: [member.email, treasurer.email] });
    });
    const base = `organizations/${ORG}/groups/board/meetings/m1`;
    const cast = (person, choice) => {
      const db = as(person);
      const batch = writeBatch(db);
      batch.set(doc(db, `${base}/voters/v1_${person.email}`), { vote: "v1" });
      batch.set(doc(db, `${base}/tally/v1`), { [choice]: increment(1), n: increment(1) }, { merge: true });
      return batch.commit();
    };
    await assertFails(cast(member, "for"));
    await assertFails(cast(member, "abstain"));
    await assertFails(cast(member, "o2"));
    await assertSucceeds(cast(member, "o1"));
    await assertSucceeds(cast(treasurer, "o0"));
  });

  it("one holder of a position chosen as chair counts, only while holding it; others in that position do not", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { orgPositions: ["pos_extra"],
        chairHolders: [`pos_extra|${member.email}`], recorderHolders: [`pos_extra|${member.email}`] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { position: "pos_extra" });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { position: "pos_extra" });
    });
    const meeting = (person) => ({ date: "2026-10-27", present: [], decisions: [], status: "draft", ...stamp(person) });
    // The chosen holder records and sees notices; another holder of the same position does not.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`), meeting(member)));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/board/notices/n1`)));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/meetings/m2`), meeting(treasurer)));
    // Moved to another position: no longer.
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { position: "pos_other" }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m3`), meeting(member)));
  });

  it("only a meeting created by mistake is removed: a notice not yet held, or a record still a draft", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email],
        recorders: [member.email], plannerEmails: [treasurer.email] }));
      const m = (held, status) => ({ date: "2026-10-27", held, present: [], decisions: [], status });
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/notice`), m(false, "draft"));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/draft`), m(true, "draft"));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/approved`), m(true, "approved"));
    });
    const path = (id) => `organizations/${ORG}/groups/board/meetings/${id}`;
    // A planner removes a notice, never a record.
    await assertFails(deleteDoc(doc(as(treasurer), path("draft"))));
    await assertSucceeds(deleteDoc(doc(as(treasurer), path("notice"))));
    // Those who record remove a draft, never approved minutes; others in the organisation nothing.
    await assertFails(deleteDoc(doc(as(owner), path("draft"))));
    await assertFails(deleteDoc(doc(as(member), path("approved"))));
    await assertSucceeds(deleteDoc(doc(as(member), path("draft"))));
  });

  it("holding a group's organisation position puts someone in it", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { orgPositions: ["pos_secretary"] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-10-26", present: [], decisions: [] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { position: "pos_secretary" });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/board/meetings/m1`)));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/groups/board/meetings/m1`)));
  });

  it("a group cannot change its own group or the one above, and groups are never deleted in real use", async () => {
    await seedExecutive();
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/groups/exec`), { purpose: "Ours now", ...stamp(treasurer) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/groups/exec`)));
    await assertSucceeds(updateDoc(doc(as(owner), `organizations/${ORG}/groups/exec`), { closed: true, ...stamp(owner) }));
  });
});

describe("finance", () => {
  // Its one part is the whole amount, as the app writes it (the rules check that the parts add up).
  const entry = (person, extra = {}) => ({ type: "out", date: "2026-10-27", account: "main", lines: [{ amount: extra.amount ?? 15000, kind: "@travel", purpose: "" }],
    amount: 15000, status: "approved", approvals: [], approvedBy: [], recordedBy: person.email, ...stamp(person), ...extra });
  const setUp = (approve) => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record"] });
    await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.approve"] });
    if (approve) await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { accounts: [], approve, notOwn: true });
  });

  it("a contact is removed by those who record money, or approvers undoing an import", async () => {
    await setUp(null);
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/contacts/k1`), { name: "Mohamed", ...stamp(member) });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/contacts/k2`), { name: "Shop", importId: "i1", ...stamp(member) });
    });
    await assertFails(deleteDoc(doc(as(stranger), `organizations/${ORG}/contacts/k1`)));
    // An approver removes only a contact an import added.
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/contacts/k1`)));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/contacts/k1`)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), `organizations/${ORG}/contacts/k2`)));
  });

  it("a contact's spelling is corrected on their approved entries, only the name and only to the contact's", async () => {
    await setUp({ out: { on: true, from: 0, needed: 1 } });
    const path = `organizations/${ORG}/finance/e1`;
    const contact = `organizations/${ORG}/contacts/k1`;
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), contact), { name: "Sibghathulla Ahmed", ...stamp(member) });
      await setDoc(doc(c.firestore(), path), entry(member, { contact: "k1", contactName: "Sibghathulla Ahmed", approvals: [treasurer.email], approvedBy: ["Treasurer"] }));
    });
    const correct = async (person, name, entryChange, logged = true) => {
      const db = as(person);
      const b = writeBatch(db);
      const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
      b.set(doc(db, contact), { name, ...stamp(person) });
      b.update(doc(db, path), { ...entryChange, ...(logged ? { auditId } : {}), ...stamp(person) });
      if (logged) b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(person, ["finance/e1"], "finance.contact_renamed"));
      return b.commit();
    };
    // Not another name than the contact's, nothing else with it, and not by someone who does not record money.
    await assertFails(correct(member, "Sibqathulla Ahmed", { contactName: "Someone else" }));
    await assertFails(correct(member, "Sibqathulla Ahmed", { contactName: "Sibqathulla Ahmed", amount: 1 }));
    await assertFails(correct(treasurer, "Sibqathulla Ahmed", { contactName: "Sibqathulla Ahmed" }));
    await assertFails(correct(member, "Sibqathulla Ahmed", { contactName: "Sibqathulla Ahmed" }, false));
    await assertSucceeds(correct(member, "Sibqathulla Ahmed", { contactName: "Sibqathulla Ahmed" }));
    // Still approved, approvals kept.
    await env.withSecurityRulesDisabled(async (c) => {
      const d = (await getDoc(doc(c.firestore(), path))).data();
      if (d.status !== "approved" || d.approvals.length !== 1 || d.contactName !== "Sibqathulla Ahmed") throw new Error("changed more than the name");
    });
  });

  it("only those who may see finance read it, and only those who record add entries, in their own name", async () => {
    await setUp(null);
    await assertSucceeds(setA(member, `organizations/${ORG}/finance/e1`, entry(member)));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/finance/e1`)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/finance/e1`)));
    await assertFails(setA(treasurer, `organizations/${ORG}/finance/e2`, entry(treasurer)));
    await assertFails(setA(member, `organizations/${ORG}/finance/e3`, entry(member, { recordedBy: treasurer.email })));
    await assertFails(setA(member, `organizations/${ORG}/finance/e4`, entry(member, { amount: 0 })));
  });

  it("an entry that needs approval can only be saved waiting, and is approved by others, by as many as the rule says", async () => {
    await setUp({ out: { on: true, from: 10000, needed: 2 } });
    const path = `organizations/${ORG}/finance/e1`;
    // Under the amount it counts at once; from it, it must wait.
    await assertSucceeds(setA(member, `organizations/${ORG}/finance/small`, entry(member, { amount: 9999 })));
    await assertFails(setA(member, path, entry(member)));
    await assertSucceeds(setA(member, path, entry(member, { status: "waiting" })));
    // Someone who records cannot approve; one approval of two keeps it waiting.
    await assertFails(updA(member, path, { approvals: [member.email], status: "approved", ...stamp(member) }));
    await assertFails(updA(treasurer, path, { approvals: [treasurer.email], status: "approved", ...stamp(treasurer) }));
    await assertSucceeds(updA(treasurer, path, { approvals: [treasurer.email], approvedBy: ["Treasurer"], ...stamp(treasurer) }));
    // Nobody approves twice.
    await assertFails(updA(treasurer, path, { approvals: [treasurer.email, treasurer.email], status: "approved", ...stamp(treasurer) }));
  });

  it("nobody approves what they recorded, and an approved entry is removed only by someone who approves", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record", "finance.approve"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.record"] });
      await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { approve: { out: { on: true, needed: 1 } }, notOwn: true });
    });
    const path = `organizations/${ORG}/finance/e1`;
    await assertSucceeds(setA(member, path, entry(member, { status: "waiting" })));
    await assertFails(updA(member, path, { approvals: [member.email], approvedBy: ["Member"], status: "approved", ...stamp(member) }));
    // Not approved, with why: by an approver who did not record it.
    await assertFails(updA(member, path, { status: "not_approved", notApprovedReason: "x", ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { status: "approved" }));
    await assertFails(delA(treasurer, path));
    // In real use an approved entry is cancelled, not removed; only while trying the app is it removed.
    await assertFails(delA(member, path));
    await env.withSecurityRulesDisabled(async (c) => deleteDoc(doc(c.firestore(), `organizations/${ORG}/settings/live`)));
    await assertSucceeds(delA(member, path));
  });

  it("in real use an approver cancels an approved entry with a reason; it is kept and never changed again", async () => {
    await setUp({ out: { on: true, needed: 1 } });
    const path = `organizations/${ORG}/finance/c1`;
    const imported = `organizations/${ORG}/finance/c2`;
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), path), entry(member, { status: "approved" }));
      await setDoc(doc(c.firestore(), imported), entry(treasurer, { status: "approved", imported: true, importId: "i9" }));
    });
    // Not removed (except an import being undone), and not cancelled without why or by those who only record.
    await assertFails(delA(treasurer, path));
    await assertSucceeds(delA(treasurer, imported));
    await assertFails(updA(treasurer, path, { status: "cancelled", notApprovedReason: "", ...stamp(treasurer) }));
    await assertFails(updA(member, path, { status: "cancelled", notApprovedReason: "Paid twice", ...stamp(member) }));
    await assertFails(updA(treasurer, path, { status: "cancelled", notApprovedReason: "Paid twice", amount: 1, ...stamp(treasurer) }));
    await assertSucceeds(updA(treasurer, path, { status: "cancelled", notApprovedReason: "Paid twice", ...stamp(treasurer) }));
    // Cancelled stays cancelled: the one who recorded it cannot change it back.
    await assertFails(updA(member, path, { status: "waiting", note: "again", ...stamp(member) }));
    await assertFails(updA(treasurer, path, { status: "cancelled", notApprovedReason: "Other", ...stamp(treasurer) }));
  });

  it("those who only see finance read the approved books, not entries waiting, sent back or rejected", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.record"] });
      await setDoc(doc(db, `organizations/${ORG}/finance/ok`), entry(treasurer, { status: "approved" }));
      await setDoc(doc(db, `organizations/${ORG}/finance/wait`), entry(treasurer, { status: "waiting" }));
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/finance/ok`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/finance/wait`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/finance`)));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/finance`), where("status", "==", "approved"))));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/finance/wait`)));
  });

  it("a receipt is attached to an approved entry by those who record, changing nothing else", async () => {
    await setUp({ out: { on: true, needed: 1 } });
    const path = `organizations/${ORG}/finance/e3`;
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), entry(member, { status: "approved", receipt: false })));
    await assertSucceeds(updA(member, path, { receipt: true, ...stamp(member) }));
    await assertFails(updA(member, path, { receipt: true, amount: 1, ...stamp(member) }));
    await assertFails(updA(treasurer, path, { receipt: true, ...stamp(treasurer) }));
    // Never without its history entry (security review round 2).
    await assertFails(updateDoc(doc(as(member), path), { receipt: true, ...stamp(member) }));
  });

  it("an approver rejects an entry, and a rejected entry is never changed again", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.approve"] });
      await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { approve: { out: { on: true, needed: 1 } }, notOwn: true });
    });
    const path = `organizations/${ORG}/finance/e2`;
    await assertSucceeds(setA(member, path, entry(member, { status: "waiting" })));
    await assertFails(updA(member, path, { status: "rejected", notApprovedReason: "x", ...stamp(member) }));
    await assertSucceeds(updA(treasurer, path, { status: "rejected", notApprovedReason: "Not ours", ...stamp(treasurer) }));
    // The recorder cannot turn it back into a waiting entry, nor remove it: a rejected entry stays on record (round 3).
    await assertFails(setA(member, path, entry(member, { status: "waiting" })));
    await assertFails(delA(member, path));
  });

  it("budgets are seen by those who see finance and kept by those who manage budgets", async () => {
    await setUp(null);
    const budget = (person) => ({ name: "Awareness Camp 1", kind: "event", lines: [], moves: [], ...stamp(person) });
    await assertFails(setA(member, `organizations/${ORG}/budgets/b1`, budget(member), "budget.added"));
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.budget"] }));
    await assertSucceeds(setA(member, `organizations/${ORG}/budgets/b1`, budget(member), "budget.added"));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/budgets/b1`)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/budgets/b1`)));
  });

  it("those who may ask for money see only their own requests; approvers approve others' requests; a payment for an approved one counts at once", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.request"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.approve", "finance.record"] });
      await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { approve: { out: { on: true } }, notOwn: true, requestsOn: true });
    });
    const ask = (person, extra = {}) => ({ kind: "request", date: "2026-10-27", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }],
      amount: 50000, by: person.email, byName: "Member", status: "waiting", approvals: [], approvedBy: [], ...stamp(person), ...extra });
    const path = `organizations/${ORG}/requests/r1`;
    // Asked in one's own name, waiting; never already approved.
    await assertFails(setA(member, path, ask(member, { status: "approved" })));
    await assertFails(setA(member, path, ask(member, { by: treasurer.email })));
    // Recording money does not include asking for it.
    await assertFails(setA(treasurer, `organizations/${ORG}/requests/r2`, ask(treasurer)));
    await assertSucceeds(setA(member, path, ask(member)));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/finance`)));
    await assertSucceeds(updA(treasurer, path, { approvals: [treasurer.email], approvedBy: ["Treasurer"], status: "approved", ...stamp(treasurer) }));
    // Paying it: counts at once within the approved amount; more than that must wait.
    const pay = (amount, status) => ({ type: "out", date: "2026-10-27", account: "main", lines: [{ amount, kind: "@supplies" }], amount, status,
      approvals: [], approvedBy: [], recordedBy: treasurer.email, request: "r1", ...stamp(treasurer) });
    // Each payment counted at once adds its amount to what the request covers, in the same step (owner, 2026-12-06:
    // one approved request is never paid twice).
    // As the app writes it: the payment and its request (adding the payment to its list) with one history entry.
    const counted = async (id, amount, covered) => {
      const db = as(treasurer);
      const b = writeBatch(db);
      const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
      b.set(doc(db, `organizations/${ORG}/finance/${id}`), { ...pay(amount, "approved"), auditId });
      if (covered !== null) b.update(doc(db, path), { covered, payments: arrayUnion(id), auditId, ...stamp(treasurer) });
      b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(treasurer, [`finance/${id}`, "requests/r1"], "finance.added"));
      return b.commit();
    };
    await assertFails(counted("p0", 20000, null));
    await assertSucceeds(counted("p1", 20000, 20000));
    await assertFails(setA(treasurer, `organizations/${ORG}/finance/p2`, pay(60000, "approved")));
    // The rest of it counts at once; paying it again does not, it waits for approval.
    await assertFails(counted("p2", 30000, 40000));
    await assertSucceeds(counted("p2", 30000, 50000));
    await assertFails(counted("p3", 20000, 70000));
    await assertSucceeds(setA(treasurer, `organizations/${ORG}/finance/p3`, pay(20000, "waiting")));
    // Nobody lowers what it covers to pay it again.
    await assertFails(updA(treasurer, path, { covered: 0, ...stamp(treasurer) }));
    await assertSucceeds(updA(treasurer, path, { status: "closed", ...stamp(treasurer) }));
  });

  it("receipt photos are kept by those who record, small enough for the free plan, and seen by those who see finance", async () => {
    await setUp(null);
    const photo = (size) => ({ data: Bytes.fromUint8Array(new Uint8Array(size)), type: "image/jpeg", ...stamp(member) });
    // With its entry, recorded in the same write with its history entry (round 3), as the app writes it.
    const withEntry = (person, id, data) => audited(person, `organizations/${ORG}/finance/${id}`, (b, db, auditId) => {
      b.set(doc(db, `organizations/${ORG}/receipts/${id}`), data);
      b.set(doc(db, `organizations/${ORG}/finance/${id}`), { type: "out", date: "2026-12-18", account: "main", lines: [{ amount: 100, kind: "@travel" }],
        amount: 100, status: "approved", approvals: [], approvedBy: [], recordedBy: person.email, receipt: true, auditId, ...stamp(person) });
    }, null, [], "finance.added");
    await assertSucceeds(withEntry(member, "e1", photo(1000)));
    await assertFails(withEntry(member, "e2", photo(950000)));
    await assertFails(withEntry(treasurer, "e3", { ...photo(10), ...stamp(treasurer) }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/receipts/e1`)));
    await assertFails(getDoc(doc(as(formerMember), `organizations/${ORG}/receipts/e1`)));
  });

  it("past records imported from a file count as approved only for those who set up finance; those who record bring them in waiting", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.record", "finance.setup"] });
      await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { approve: { out: { on: true } } });
    });
    await assertFails(setA(member, `organizations/${ORG}/finance/i1`, entry(member, { imported: true })));
    await assertSucceeds(setA(treasurer, `organizations/${ORG}/finance/i2`, entry(treasurer, { imported: true })));
    // Once the set-up allows importing, those who record money import too, but each entry waits for approval.
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/settings/finance`), { importOn: true }));
    await assertFails(setA(member, `organizations/${ORG}/finance/i3`, entry(member, { imported: true })));
    await assertSucceeds(setA(member, `organizations/${ORG}/finance/i4`, entry(member, { imported: true, status: "waiting" })));
  });

  it("those who manage budgets link approved payments to a budget, changing nothing else", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.budget"] });
      await setDoc(doc(db, `organizations/${ORG}/settings/finance`), { approve: { out: { on: true } }, notOwn: true });
      await setDoc(doc(db, `organizations/${ORG}/finance/old`), entry(member, { approvals: ["p@x.mv"], approvedBy: ["President"] }));
    });
    const path = `organizations/${ORG}/finance/old`;
    const linked = (extra = {}) => ({ lines: [{ amount: 15000, kind: "@travel", purpose: "Camp", budget: "b1", budgetLine: "l1", ...extra }], ...stamp(treasurer) });
    await assertSucceeds(updA(treasurer, path, linked(), "finance.linked"));
    // Never the amount, the kind, or anything else.
    await assertFails(updA(treasurer, path, linked({ amount: 1 }), "finance.linked"));
    await assertFails(updA(treasurer, path, linked({ kind: "@meals" }), "finance.linked"));
    await assertFails(updA(treasurer, path, { ...linked(), note: "x" }, "finance.linked"));
    // Never without its history entry (security review round 2).
    await assertFails(updateDoc(doc(as(treasurer), path), linked()));
    // Seeing finance alone is not enough.
    await assertFails(updA(formerMember, path, linked(), "finance.linked"));
  });

  it("approving a payment adds its moves between budget lines, and nothing else, by those who approve", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.approve"] });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/budgets/b1`), { name: "Camp", lines: [], moves: [{ from: "a", to: "b", amount: 1 }] });
    });
    const path = `organizations/${ORG}/budgets/b1`;
    const moves = [{ from: "a", to: "b", amount: 1 }, { from: "t", to: "f", amount: 15000 }];
    // Made by an approval, with its history entry (round 3).
    await assertFails(updateDoc(doc(as(treasurer), path), { moves, ...stamp(treasurer) }));
    await assertSucceeds(updA(treasurer, path, { moves, ...stamp(treasurer) }, "finance.approved"));
    await assertFails(updA(treasurer, path, { moves: [{ from: "t", to: "f", amount: 15000 }, { from: "x", to: "y", amount: 5 }], ...stamp(treasurer) }, "finance.approved"));
    await assertFails(updA(treasurer, path, { moves: [...moves, { from: "x", to: "y", amount: 5 }], name: "Other", ...stamp(treasurer) }, "finance.approved"));
    await assertFails(updA(member, path, { moves: [...moves, { from: "x", to: "y", amount: 5 }], ...stamp(member) }, "finance.approved"));
  });

  it("the finance set-up needs finance.setup", async () => {
    await setUp(null);
    await assertFails(setA(member, `organizations/${ORG}/settings/finance`, { accounts: [], ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.setup"] }));
    await assertSucceeds(setA(member, `organizations/${ORG}/settings/finance`, { accounts: [], ...stamp(member) }));
  });

  it("those who set up finance remove an account with its entries only while trying the app", async () => {
    await setUp(null);
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.setup"] });
      await setDoc(doc(db, `organizations/${ORG}/finance/r1`), entry(treasurer, { account: "old" }));
      await setDoc(doc(db, `organizations/${ORG}/receipts/r1`), { data: Bytes.fromUint8Array(new Uint8Array([1])), ...stamp(treasurer) });
    });
    // In real use (settings/live), an approved entry stays: the account is closed instead.
    await assertFails(delA(member, `organizations/${ORG}/finance/r1`));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/receipts/r1`)));
    await env.withSecurityRulesDisabled(async (c) => deleteDoc(doc(c.firestore(), `organizations/${ORG}/settings/live`)));
    await assertSucceeds(delA(member, `organizations/${ORG}/finance/r1`));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/receipts/r1`)));
  });
});

describe("security review 2026-12-17: money records", () => {
  const entry = (person, extra = {}) => ({ type: "out", date: "2026-12-17", account: "main", lines: [{ amount: extra.amount ?? 15000, kind: "@travel", purpose: "" }],
    amount: 15000, status: "approved", approvals: [], approvedBy: [], recordedBy: person.email, ...stamp(person), ...extra });
  const perms = (who, permissions) => env.withSecurityRulesDisabled(async (c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${who.email}`), { permissions }));
  const finance = (settings) => env.withSecurityRulesDisabled(async (c) =>
    setDoc(doc(c.firestore(), `organizations/${ORG}/settings/finance`), { accounts: [], ...settings }));
  const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), data));
  const E = (id) => `organizations/${ORG}/finance/${id}`;
  // A correction as the app writes it: the corrected entry, and (when it counts at once, [cancel]) the old one
  // cancelled naming it, with one history entry.
  const correct = (person, old, id, amount, status, { cancel = status === "approved", replacedBy = id, action = "finance.corrected" } = {}) => {
    const db = as(person);
    const b = writeBatch(db);
    const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
    b.set(doc(db, E(id)), { ...entry(person, { replaces: old, replaceReason: "Typed wrong", status }), amount, lines: [{ amount, kind: "@travel", purpose: "" }], auditId });
    if (cancel) b.update(doc(db, E(old)), { status: "cancelled", notApprovedReason: "Typed wrong", replacedBy, auditId, ...stamp(person) });
    b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(person, [`finance/${id}`, `finance/${old}`], action));
    return b.commit();
  };

  it("finding 1: an approved entry is never changed, even where approval is off; it is cancelled and recorded again", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await finance({});
    await assertSucceeds(setA(member, E("e1"), entry(member)));
    // Not its amount, nor anything else, nor by turning it back to waiting.
    await assertFails(updA(member, E("e1"), { amount: 50000, lines: [{ amount: 50000, kind: "@travel", purpose: "" }], editors: [member.email], ...stamp(member) }));
    await assertFails(updA(member, E("e1"), { note: "x", editors: [member.email], ...stamp(member) }));
    await assertFails(updA(member, E("e1"), { status: "waiting", note: "x", editors: [member.email], ...stamp(member) }));
    // Where it needed no approval, the one who records corrects it: cancelled with why, and recorded again, in one write.
    await assertFails(updA(member, E("e1"), { status: "cancelled", notApprovedReason: "", ...stamp(member) }));
    await assertSucceeds(correct(member, "e1", "e2", 1500, "approved"));
    // Cancelled stays cancelled.
    await assertFails(updA(member, E("e1"), { status: "approved", ...stamp(member) }));
  });

  it("finding 1: where approval is needed, an approved entry is corrected only by an approver cancelling it", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await seed(E("e1"), entry(member, { approvals: [treasurer.email], approvedBy: ["Treasurer"] }));
    await assertFails(updA(member, E("e1"), { status: "waiting", amount: 1, lines: [{ amount: 1, kind: "@travel", purpose: "" }], approvals: [], editors: [member.email], ...stamp(member) }));
    await assertFails(updA(member, E("e1"), { status: "cancelled", notApprovedReason: "Wrong", ...stamp(member) }));
    await assertSucceeds(updA(treasurer, E("e1"), { status: "cancelled", notApprovedReason: "Wrong", ...stamp(treasurer) }));
  });

  it("finding 1: an imported entry is not kept approved through a change by those who set up finance", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.setup"]);
    await finance({ approve: { out: { on: true, needed: 1 } } });
    await seed(E("i1"), entry(treasurer, { imported: true, importId: "imp1" }));
    await assertFails(updA(treasurer, E("i1"), { amount: 1, lines: [{ amount: 1, kind: "@travel", purpose: "" }], editors: [treasurer.email], ...stamp(treasurer) }));
  });

  it("finding 1: whoever changed an entry last cannot approve it", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await assertSucceeds(setA(member, E("e1"), entry(member, { status: "waiting" })));
    // The treasurer (who also records) changes it, keeping "recorded by" the member, then tries to approve it.
    await assertSucceeds(updA(treasurer, E("e1"), { amount: 90000, lines: [{ amount: 90000, kind: "@travel", purpose: "" }], editors: [treasurer.email], ...stamp(treasurer) }));
    await assertFails(updA(treasurer, E("e1"), { approvals: [treasurer.email], approvedBy: ["Treasurer"], status: "approved", ...stamp(treasurer) }));
    await assertFails(updA(treasurer, E("e1"), { status: "rejected", notApprovedReason: "x", ...stamp(treasurer) }));
    // A change must say who made it.
    await assertFails(updA(treasurer, E("e1"), { note: "x", editors: [member.email], ...stamp(treasurer) }));
    // Someone else approves it.
    await assertSucceeds(updA(owner, E("e1"), { approvals: [owner.email], approvedBy: ["Owner"], status: "approved", ...stamp(owner) }));
  });

  it("finding 2: a request is never paid twice: one payment counts once, two in one write never, and covered never grows alone", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    const R = `organizations/${ORG}/requests/r1`;
    await seed(R, { kind: "request", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000, by: member.email,
      status: "approved", approvals: [owner.email], approvedBy: ["Owner"], covered: 0, payments: [], updatedBy: "seed", updatedAt: new Date() });
    const pay = (amount) => ({ ...entry(treasurer, { request: "r1" }), amount, lines: [{ amount, kind: "@supplies" }] });
    const write = (payments, covered, listed) => {
      const db = as(treasurer);
      const b = writeBatch(db);
      const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
      payments.forEach(([id, amount]) => b.set(doc(db, E(id)), { ...pay(amount), auditId }));
      b.update(doc(db, R), { covered, ...(listed ? { payments: arrayUnion(...payments.map(([id]) => id)) } : {}), auditId, ...stamp(treasurer) });
      b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(treasurer, [...payments.map(([id]) => `finance/${id}`), "requests/r1"], "finance.added"));
      return b.commit();
    };
    // Two payments of 30,000 in one write, counted as one 30,000 (the hole), and as listed: both refused.
    await assertFails(write([["p1", 30000], ["p2", 30000]], 30000, false));
    await assertFails(write([["p1", 30000], ["p2", 30000]], 30000, true));
    await assertFails(write([["p1", 30000], ["p2", 20000]], 50000, true));
    // "covered" never grows without a payment.
    await assertFails(updA(treasurer, R, { covered: 10000, ...stamp(treasurer) }));
    // One payment at a time counts, up to what was approved.
    await assertSucceeds(write([["p1", 30000]], 30000, true));
    await assertFails(write([["p1", 30000]], 60000, true));
    await assertFails(write([["p3", 30000]], 60000, true));
    await assertSucceeds(write([["p3", 20000]], 50000, true));
    // A counted payment, once approved, is not changed (so it can never count again).
    await assertFails(updA(treasurer, E("p1"), { amount: 1, lines: [{ amount: 1, kind: "@supplies" }], editors: [treasurer.email], ...stamp(treasurer) }));
  });

  it("finding 6: managing the organisation does not reach the finance set-up or the report's format", async () => {
    await perms(member, ["org.manage"]);
    await assertFails(setA(member, `organizations/${ORG}/settings/finance`, { accounts: [], approve: {}, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/reportFormat`), { sections: [], ...stamp(member) }));
    // Their own settings still do.
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/general`), { name: "x", ...stamp(member) }));
    await perms(member, ["finance.setup"]);
    await assertSucceeds(setA(member, `organizations/${ORG}/settings/finance`, { accounts: [], ...stamp(member) }));
  });

  it("finding 7: amounts are whole and positive, below the most, at most 8 lines, and the lines add up", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await finance({});
    const parts = (amounts) => ({ lines: amounts.map((amount) => ({ amount, kind: "@travel" })), amount: amounts.reduce((a, b) => a + b, 0) });
    await assertSucceeds(setA(member, E("ok8"), entry(member, parts(Array(8).fill(100)))));
    await assertFails(setA(member, E("n9"), entry(member, parts(Array(9).fill(100)))));
    await assertFails(setA(member, E("sum"), entry(member, { ...parts([100, 200]), amount: 301 })));
    await assertFails(setA(member, E("zero"), entry(member, parts([0]))));
    await assertFails(setA(member, E("neg"), { ...entry(member), lines: [{ amount: -100, kind: "@travel" }], amount: -100 }));
    await assertFails(setA(member, E("half"), { ...entry(member), lines: [{ amount: 1.5, kind: "@travel" }], amount: 1.5 }));
    await assertFails(setA(member, E("big"), entry(member, parts([10000000001]))));
    await assertFails(setA(member, E("none"), { ...entry(member), lines: [], amount: 100 }));
  });

  it("finding 5: a money record is written only with its own history entry, by the same person, at the same time", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.record"]);
    await finance({});
    // Without a history entry.
    await assertFails(setDoc(doc(as(member), E("e1")), entry(member)));
    // With one that names another record.
    const other = (b, db, id) => b.set(doc(db, `organizations/${ORG}/auditLog/${id}`), history(member, ["finance/someOther"]));
    {
      const db = as(member); const b = writeBatch(db); const id = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
      b.set(doc(db, E("e1")), { ...entry(member), auditId: id }); other(b, db, id);
      await assertFails(b.commit());
    }
    // An old history entry, or one someone else wrote, cannot be used again.
    await assertSucceeds(setA(member, E("e1"), entry(member)));
    let used = "";
    await env.withSecurityRulesDisabled(async (c) => { used = (await getDoc(doc(c.firestore(), E("e1")))).data().auditId; });
    await assertFails(setDoc(doc(as(member), E("e2")), { ...entry(member), auditId: used }));
    await assertFails(setDoc(doc(as(treasurer), E("e3")), { ...entry(treasurer), auditId: used }));
    // A history entry is never changed or removed.
    await perms(member, ["finance.view", "finance.record", "audit.view"]);
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/auditLog/${used}`), { action: "nothing" }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/auditLog/${used}`)));
    // In real use, removing an entry made by mistake comes with its own history entry.
    await assertSucceeds(setA(member, E("w1"), entry(member, { status: "waiting" })));
    await assertFails(deleteDoc(doc(as(member), E("w1"))));
    await assertSucceeds(delA(member, E("w1")));
  });

  it("finding 5: an import of many entries goes in steps of 400, each step with one history entry naming them; an undo with its own", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.setup", "finance.approve"]);
    await finance({});
    const db = as(treasurer);
    const b = writeBatch(db);
    const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
    const ids = Array.from({ length: 400 }, (_, i) => `imp${i}`);
    ids.forEach((id) => b.set(doc(db, E(id)), { ...entry(treasurer, { imported: true, importId: "batch1" }), auditId }));
    b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(treasurer, ids.map((id) => `finance/${id}`), "finance.imported"));
    await assertSucceeds(b.commit());
    // Undone: the undo's history entry first, then the entries in steps.
    const undo = writeBatch(db);
    undo.set(doc(db, `organizations/${ORG}/auditLog/undo-batch1`), history(treasurer, ["import/batch1"], "finance.import_undone"));
    ids.slice(0, 200).forEach((id) => undo.delete(doc(db, E(id))));
    await assertSucceeds(undo.commit());
    const rest = writeBatch(db);
    ids.slice(200).forEach((id) => rest.delete(doc(db, E(id))));
    await assertSucceeds(rest.commit());
    // Not an entry recorded by hand, and not someone else's undo.
    await assertSucceeds(setA(treasurer, E("hand"), entry(treasurer)));
    await assertFails(deleteDoc(doc(as(treasurer), E("hand"))));
  });

  it("finding 5: requests are asked and changed only with their history entry, and their parts add up", async () => {
    await perms(member, ["finance.request"]);
    await finance({ requestsOn: true });
    const R = `organizations/${ORG}/requests/r1`;
    const ask = (extra = {}) => ({ kind: "request", date: "2026-12-17", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000,
      by: member.email, byName: "Member", status: "waiting", approvals: [], approvedBy: [], ...stamp(member), ...extra });
    await assertFails(setDoc(doc(as(member), R), ask()));
    await assertFails(setA(member, R, ask({ amount: 40000 })));
    await assertSucceeds(setA(member, R, ask()));
    await assertFails(deleteDoc(doc(as(member), R)));
    await assertSucceeds(delA(member, R));
  });
});

describe("security review 2026-12-17, round 2: money records", () => {
  const entry = (person, extra = {}) => ({ type: "out", date: "2026-12-17", account: "main", lines: [{ amount: extra.amount ?? 15000, kind: "@travel", purpose: "" }],
    amount: 15000, status: "approved", approvals: [], approvedBy: [], recordedBy: person.email, ...stamp(person), ...extra });
  const perms = (who, permissions) => env.withSecurityRulesDisabled(async (c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${who.email}`), { permissions }));
  const finance = (settings) => env.withSecurityRulesDisabled(async (c) =>
    setDoc(doc(c.firestore(), `organizations/${ORG}/settings/finance`), { accounts: [], ...settings }));
  const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), data));
  const read = async (path) => { let d = null; await env.withSecurityRulesDisabled(async (c) => { d = (await getDoc(doc(c.firestore(), path))).data(); }); return d; };
  const E = (id) => `organizations/${ORG}/finance/${id}`;
  const R = `organizations/${ORG}/requests/r1`;
  // One write with one history entry: [steps] are (batch, db, auditId) => void.
  const write = (person, records, action, ...steps) => {
    const db = as(person);
    const b = writeBatch(db);
    const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
    steps.forEach((step) => step(b, db, auditId));
    b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(person, records, action));
    return b.commit();
  };
  const line = (amount) => ({ lines: [{ amount, kind: "@travel" }], amount });

  it("each line on its own: whole, above nothing and below the most, even when the total adds up", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await finance({});
    const two = (a, b) => ({ ...entry(member), lines: [{ amount: a, kind: "@travel" }, { amount: b, kind: "@travel" }], amount: a + b });
    await assertSucceeds(setA(member, E("ok"), two(400, 100)));
    await assertFails(setA(member, E("neg"), two(500, -100)));
    await assertFails(setA(member, E("zero"), two(500, 0)));
    await assertFails(setA(member, E("half"), two(499.5, 0.5)));
    await assertFails(setA(member, E("big"), { ...entry(member), lines: [{ amount: 10000000001, kind: "@travel" }, { amount: -9999999001, kind: "@travel" }], amount: 1000 }));
  });

  it("a correction and what it corrects are linked in one write, both ways, and an entry is corrected once", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await finance({});
    await seed(E("old"), entry(member));
    const corrected = (id, extra = {}) => (b, db, auditId) => b.set(doc(db, E(id)),
      { ...entry(member, { replaces: "old", replaceReason: "Typed wrong" }), ...line(1500), auditId, ...extra });
    const cancelOld = (by) => (b, db, auditId) => b.update(doc(db, E("old")), { status: "cancelled", notApprovedReason: "Typed wrong", replacedBy: by, auditId, ...stamp(member) });
    // Counted at once without cancelling the old one: two entries would count.
    await assertFails(write(member, ["finance/c1"], "finance.corrected", corrected("c1")));
    // The old one naming another entry, or one that does not name it back.
    await assertFails(write(member, ["finance/c1", "finance/old"], "finance.corrected", corrected("c1"), cancelOld("other")));
    await assertFails(write(member, ["finance/c1", "finance/old"], "finance.corrected", corrected("c1", { replaces: "elsewhere" }), cancelOld("c1")));
    // Without why.
    await assertFails(write(member, ["finance/c1", "finance/old"], "finance.corrected", corrected("c1", { replaceReason: "" }), cancelOld("c1")));
    await assertSucceeds(write(member, ["finance/c1", "finance/old"], "finance.corrected", corrected("c1"), cancelOld("c1")));
    // Corrected once: a second correction of it is refused.
    await assertFails(write(member, ["finance/c2", "finance/old"], "finance.corrected", corrected("c2"), cancelOld("c2")));
    await assertFails(setA(member, E("c3"), { ...entry(member, { replaces: "old", replaceReason: "Again", status: "waiting" }), ...line(1500) }));
    // A cancelled entry is never cancelled again as part of something else.
    await assertFails(write(member, ["finance/old"], "finance.cancelled",
      (b, db, auditId) => b.update(doc(db, E("old")), { status: "cancelled", notApprovedReason: "x", auditId, ...stamp(member) })));
  });

  it("where approval is needed, a correction waits; its approval cancels the old one, and only one correction can be approved", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await seed(E("old"), entry(member, { approvals: [owner.email] }));
    const waiting = (id) => ({ ...entry(member, { replaces: "old", replaceReason: "Typed wrong", status: "waiting" }), ...line(1500) });
    await assertSucceeds(setA(member, E("c1"), waiting("c1")));
    await assertSucceeds(setA(member, E("c2"), waiting("c2")));
    // The correction's own change never moves what it corrects.
    await assertFails(updA(member, E("c1"), { replaces: "other", editors: [member.email], ...stamp(member) }));
    const approve = (id, cancel = true) => write(treasurer, [`finance/${id}`, "finance/old"], "finance.approved",
      (b, db, auditId) => b.update(doc(db, E(id)), { approvals: [treasurer.email], approvedBy: ["Treasurer"], status: "approved", auditId, ...stamp(treasurer) }),
      ...(cancel ? [(b, db, auditId) => b.update(doc(db, E("old")), { status: "cancelled", notApprovedReason: "Typed wrong", replacedBy: id, auditId, ...stamp(treasurer) })] : []));
    // Approved without cancelling the old one: refused.
    await assertFails(approve("c1", false));
    await assertSucceeds(approve("c1"));
    const old = await read(E("old"));
    if (old.status !== "cancelled" || old.replacedBy !== "c1") throw new Error("old not linked");
    // The second correction can never be approved now.
    await assertFails(approve("c2"));
    await assertFails(approve("c2", false));
  });

  it("each history entry says what was done: one that says something else is refused", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await assertFails(setA(member, E("w"), entry(member, { status: "waiting" }), "finance.removed"));
    await assertSucceeds(setA(member, E("w"), entry(member, { status: "waiting" })));
    await assertFails(updA(treasurer, E("w"), { approvals: [treasurer.email], approvedBy: ["T"], status: "approved", ...stamp(treasurer) }, "finance.cancelled"));
    await assertFails(updA(treasurer, E("w"), { status: "rejected", notApprovedReason: "x", ...stamp(treasurer) }, "finance.not_approved"));
    await assertSucceeds(updA(treasurer, E("w"), { status: "rejected", notApprovedReason: "x", ...stamp(treasurer) }));
  });

  it("everyone who worked on an entry, not only the last, may not approve it", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await assertSucceeds(setA(member, E("e"), entry(member, { status: "waiting" })));
    await assertSucceeds(updA(treasurer, E("e"), { ...line(20000), editors: [treasurer.email], ...stamp(treasurer) }));
    await assertSucceeds(updA(member, E("e"), { ...line(21000), editors: [treasurer.email, member.email], ...stamp(member) }));
    // The treasurer changed it earlier; the member changed it last: the treasurer still may not approve it.
    await assertFails(updA(treasurer, E("e"), { approvals: [treasurer.email], approvedBy: ["T"], status: "approved", ...stamp(treasurer) }));
    // Nobody takes a name off the list.
    await assertFails(updA(member, E("e"), { ...line(22000), editors: [member.email], ...stamp(member) }));
    await assertSucceeds(updA(owner, E("e"), { approvals: [owner.email], approvedBy: ["O"], status: "approved", ...stamp(owner) }));
  });

  it("a payment its request counted is given back when cancelled or corrected, exactly, in the same write", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await seed(R, { kind: "request", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000, by: member.email,
      status: "approved", approvals: [owner.email], approvedBy: ["Owner"], covered: 0, payments: [], updatedBy: "seed", updatedAt: new Date() });
    const pay = (id, amount, extra = {}) => (b, db, auditId) => b.set(doc(db, E(id)), { ...entry(treasurer, { request: "r1" }), ...line(amount), auditId, ...extra });
    const req = (data) => (b, db, auditId) => b.update(doc(db, R), { ...data, auditId, ...stamp(treasurer) });
    const cancel = (id, extra = {}) => (b, db, auditId) => b.update(doc(db, E(id)), { status: "cancelled", notApprovedReason: "Paid twice", auditId, ...stamp(treasurer), ...extra });
    // Two partial payments.
    await assertSucceeds(write(treasurer, ["finance/p1", "requests/r1"], "finance.added", pay("p1", 20000), req({ covered: 20000, payments: ["p1"] })));
    await assertSucceeds(write(treasurer, ["finance/p2", "requests/r1"], "finance.added", pay("p2", 10000), req({ covered: 30000, payments: ["p1", "p2"] })));
    // Cancelling a counted payment without giving it back, or giving back the wrong amount, or another's: refused.
    await assertFails(write(treasurer, ["finance/p1"], "finance.cancelled", cancel("p1")));
    await assertFails(write(treasurer, ["finance/p1", "requests/r1"], "finance.cancelled", cancel("p1"), req({ covered: 20000, payments: ["p2"], released: "p1" })));
    await assertFails(write(treasurer, ["finance/p1", "requests/r1"], "finance.cancelled", cancel("p1"), req({ covered: 20000, payments: ["p1"], released: "p2" })));
    // Given back without the payment being cancelled: refused.
    await assertFails(write(treasurer, ["requests/r1"], "finance.cancelled", req({ covered: 10000, payments: ["p2"], released: "p1" })));
    await assertSucceeds(write(treasurer, ["finance/p1", "requests/r1"], "finance.cancelled", cancel("p1"), req({ covered: 10000, payments: ["p2"], released: "p1" })));
    // A counted payment corrected at once: the old one given back, the new one counted, in one write.
    await assertSucceeds(write(treasurer, ["finance/p3", "finance/p2", "requests/r1"], "finance.corrected",
      pay("p3", 12000, { replaces: "p2", replaceReason: "Wrong amount" }), cancel("p2", { replacedBy: "p3", notApprovedReason: "Wrong amount" }),
      req({ covered: 12000, payments: ["p3"], released: "p2" })));
    const r = await read(R);
    if (r.covered !== 12000 || r.payments.join() !== "p3") throw new Error("request totals not consistent: " + JSON.stringify(r));
    // Never more than approved, never below nothing.
    await assertFails(write(treasurer, ["finance/p4", "requests/r1"], "finance.added", pay("p4", 40000), req({ covered: 52000, payments: ["p3", "p4"] })));
  });

  it("history is required for receipts, budget links and name corrections too", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await finance({});
    await seed(E("e"), entry(member, { receipt: false }));
    await assertFails(updateDoc(doc(as(member), E("e")), { receipt: true, ...stamp(member) }));
    await assertFails(updA(member, E("e"), { receipt: true, ...stamp(member) }, "finance.changed"));
    await assertSucceeds(updA(member, E("e"), { receipt: true, ...stamp(member) }));
  });
});

describe("security review 2026-12-18, round 3: existing records, other paths, papers", () => {
  const entry = (person, extra = {}) => ({ type: "out", date: "2026-12-18", account: "main", lines: [{ amount: extra.amount ?? 15000, kind: "@travel", purpose: "" }],
    amount: 15000, status: "approved", approvals: [], approvedBy: [], recordedBy: person.email, ...stamp(person), ...extra });
  const perms = (who, permissions) => env.withSecurityRulesDisabled(async (c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${who.email}`), { permissions }));
  const finance = (settings) => env.withSecurityRulesDisabled(async (c) =>
    setDoc(doc(c.firestore(), `organizations/${ORG}/settings/finance`), { accounts: [], ...settings }));
  const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), data));
  const read = async (path) => { let d = null; await env.withSecurityRulesDisabled(async (c) => { d = (await getDoc(doc(c.firestore(), path))).data(); }); return d; };
  const E = (id) => `organizations/${ORG}/finance/${id}`;
  const R = `organizations/${ORG}/requests/r1`;
  const write = (person, records, action, ...steps) => {
    const db = as(person);
    const b = writeBatch(db);
    const auditId = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
    steps.forEach((step) => step(b, db, auditId));
    b.set(doc(db, `organizations/${ORG}/auditLog/${auditId}`), history(person, records, action));
    return b.commit();
  };
  const lines = (n, each) => ({ lines: Array.from({ length: n }, () => ({ amount: each, kind: "@travel" })), amount: n * each });
  // Records as the published app (0.1.246) wrote them: no history id, no editors, no list of payments.
  const old = (person, extra = {}) => { const e = entry(person, extra); delete e.updatedAt; return { ...e, updatedBy: "old-app", updatedAt: new Date() }; };

  it("records already in the database keep working: approving, cancelling, paying an old request, correcting", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    // An old request that counted 30,000 the old way: no list of payments.
    await seed(R, { kind: "request", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000, by: member.email,
      status: "approved", approvals: [owner.email], approvedBy: ["Owner"], covered: 30000, updatedBy: "old-app", updatedAt: new Date() });
    await seed(E("oldPaid"), old(member, { request: "r1", ...lines(1, 30000) }));
    await seed(E("oldWaiting"), old(member, { status: "waiting", ...lines(12, 1000) }));
    await seed(E("oldApproved"), old(member));
    // An old waiting entry with 12 lines is approved as it is.
    await assertSucceeds(updA(treasurer, E("oldWaiting"), { approvals: [treasurer.email], approvedBy: ["T"], status: "approved", ...stamp(treasurer) }));
    // An old approved entry (no editors, no history id) is corrected.
    await assertSucceeds(write(treasurer, ["finance/fix", "finance/oldApproved"], "finance.corrected",
      (b, db, id) => b.set(doc(db, E("fix")), { ...entry(treasurer, { replaces: "oldApproved", replaceReason: "Wrong", status: "waiting" }), auditId: id })));
    // The old request's payment, counted the old way, is cancelled: nothing to give back by list, so "covered" stays
    // (it never lets more be paid than approved).
    await assertSucceeds(updA(treasurer, E("oldPaid"), { status: "cancelled", notApprovedReason: "Paid twice", ...stamp(treasurer) }));
    // A new payment on the old request counts within what is left, and starts its list.
    await assertSucceeds(write(treasurer, ["finance/new", "requests/r1"], "finance.added",
      (b, db, id) => b.set(doc(db, E("new")), { ...entry(treasurer, { request: "r1" }), ...lines(1, 20000), auditId: id }),
      (b, db, id) => b.update(doc(db, R), { covered: 50000, payments: ["new"], auditId: id, ...stamp(treasurer) })));
    const r = await read(R);
    if (r.covered !== 50000 || r.payments.join() !== "new") throw new Error("old request not counted right");
  });

  it("corrections: never approved by a change after approval is switched off, and not after a plain cancellation", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await seed(E("o1"), entry(member, { approvals: [owner.email] }));
    await assertSucceeds(setA(member, E("c1"), { ...entry(member, { replaces: "o1", replaceReason: "Wrong", status: "waiting" }), ...lines(1, 1500) }));
    // Approval switched off: the correction's own change cannot make it count (the old one would count too).
    await finance({ notOwn: true });
    await assertFails(updA(member, E("c1"), { ...lines(1, 1600), status: "approved", editors: [member.email], ...stamp(member) }));
    // Still changed while it waits.
    await assertSucceeds(updA(member, E("c1"), { ...lines(1, 1600), editors: [member.email], ...stamp(member) }));
    // The old one cancelled plainly: no correction of it can count any more (it would need its link).
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await assertSucceeds(updA(treasurer, E("o1"), { status: "cancelled", notApprovedReason: "Not ours", ...stamp(treasurer) }));
    await assertFails(updA(treasurer, E("c1"), { approvals: [treasurer.email], approvedBy: ["T"], status: "approved", ...stamp(treasurer) }));
  });

  it("requests: their counted payments are never set freely; only payments count, never money in or refunds", async () => {
    await perms(member, ["finance.request"]);
    await perms(treasurer, ["finance.view", "finance.record"]);
    await finance({ requestsOn: true, approve: { out: { on: true, needed: 1 }, in: { on: true, needed: 1 }, refund: { on: true, needed: 1 } } });
    const ask = (extra = {}) => ({ kind: "request", date: "2026-12-18", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000,
      by: member.email, byName: "Member", status: "waiting", approvals: [], approvedBy: [], ...stamp(member), ...extra });
    await assertFails(setA(member, R, ask({ covered: 50000 })));
    await assertFails(setA(member, R, ask({ payments: ["x"] })));
    await assertFails(setA(member, R, ask({ released: "x" })));
    await assertSucceeds(setA(member, R, ask()));
    await assertFails(updA(member, R, { covered: 10000, ...stamp(member) }, "request.changed"));
    // Approved, then a refund or money in claims to count against it.
    await seed(R, { ...ask(), status: "approved", covered: 0, payments: [], updatedAt: new Date() });
    for (const type of ["refund", "in"]) {
      await assertFails(write(treasurer, [`finance/${type}`, "requests/r1"], "finance.added",
        (b, db, id) => b.set(doc(db, E(type)), { ...entry(treasurer, { request: "r1", type }), ...lines(1, 1000), auditId: id }),
        (b, db, id) => b.update(doc(db, R), { covered: 1000, payments: [type], auditId: id, ...stamp(treasurer) })));
    }
  });

  it("cancelled, rejected and approved entries stay on record; an imported payment its request counted is never removed", async () => {
    await perms(member, ["finance.view", "finance.record"]);
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({});
    for (const status of ["cancelled", "rejected", "approved"]) {
      await seed(E(status), entry(member, { status }));
      await assertFails(delA(member, E(status)));
      await assertFails(delA(treasurer, E(status)));
    }
    await seed(E("waiting"), entry(member, { status: "waiting" }));
    await assertSucceeds(delA(member, E("waiting")));
    // An imported payment counted on a request.
    await seed(R, { kind: "request", about: "x", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000, by: member.email,
      status: "approved", approvals: [], approvedBy: [], covered: 15000, payments: ["imp"], updatedBy: "seed", updatedAt: new Date() });
    await seed(E("imp"), entry(treasurer, { imported: true, importId: "b1", request: "r1" }));
    const tdb = as(treasurer);
    const undo = writeBatch(tdb);
    undo.set(doc(tdb, `organizations/${ORG}/auditLog/undo-b1`), history(treasurer, ["import/b1"], "finance.import_undone"));
    undo.delete(doc(tdb, E("imp")));
    await assertFails(undo.commit());
  });

  it("receipt photos, papers and budgets change only with their history; money history must match a real change", async () => {
    await perms(member, ["finance.view", "finance.record", "finance.budget"]);
    await finance({});
    await seed(E("e"), entry(member, { receipt: false }));
    const photo = { data: Bytes.fromUint8Array(new Uint8Array([1, 2, 3])), type: "image/jpeg", ...stamp(member) };
    // A photo alone, without its entry's history: refused (it could be swapped silently).
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/receipts/e`), photo));
    await assertSucceeds(write(member, ["finance/e"], "finance.receipt_added",
      (b, db, id) => b.set(doc(db, `organizations/${ORG}/receipts/e`), photo),
      (b, db, id) => b.update(doc(db, E("e")), { receipt: true, auditId: id, ...stamp(member) })));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/receipts/e`)));
    // A paper: with its history entry only.
    const paper = { kind: "bill", type: "image/jpeg", name: "bill.jpg", size: 3, pieces: 1, entry: "e", request: "", requestBy: "",
      addedByName: "Member", addedOn: "2026-12-18", ...stamp(member) };
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/documents/d1`), paper));
    await assertSucceeds(write(member, ["documents/d1"], "finance.document_added",
      (b, db, id) => b.set(doc(db, `organizations/${ORG}/documents/d1`), { ...paper, auditId: id })));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/documents/d1`)));
    await assertSucceeds(audited(member, `organizations/${ORG}/documents/d1`, (b, db) => b.delete(doc(db, `organizations/${ORG}/documents/d1`)),
      "d1-removed", [], "finance.document_removed"));
    // A budget: with its history entry only.
    const budget = { name: "Camp", lines: [], moves: [], ...stamp(member) };
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/budgets/b1`), budget));
    await assertSucceeds(setA(member, `organizations/${ORG}/budgets/b1`, budget, "budget.added"));
    // History that says money changed, when it did not: refused. Other history is still written as before.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/auditLog/fake`), history(member, ["finance/e"], "finance.approved")));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/auditLog/fake2`), history(member, [], "finance.cancelled")));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/auditLog/plain`), history(member, [], "member.viewed")));
  });

  it("the largest entries still pass: an 8-line payment counted on its request, corrected at the same amount", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await finance({ approve: { out: { on: true, needed: 1 } }, notOwn: true });
    await seed(R, { kind: "request", about: "Camp", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000, by: member.email,
      status: "approved", approvals: [owner.email], approvedBy: ["Owner"], covered: 0, payments: [], updatedBy: "seed", updatedAt: new Date() });
    await assertSucceeds(write(treasurer, ["finance/p1", "requests/r1"], "finance.added",
      (b, db, id) => b.set(doc(db, E("p1")), { ...entry(treasurer, { request: "r1" }), ...lines(8, 5000), auditId: id }),
      (b, db, id) => b.update(doc(db, R), { covered: 40000, payments: ["p1"], auditId: id, ...stamp(treasurer) })));
    // Corrected at once with the same amount (another account, say): "covered" stays, the list changes.
    await assertSucceeds(write(treasurer, ["finance/p2", "finance/p1", "requests/r1"], "finance.corrected",
      (b, db, id) => b.set(doc(db, E("p2")), { ...entry(treasurer, { request: "r1", replaces: "p1", replaceReason: "Wrong account", account: "bank" }), ...lines(8, 5000), auditId: id }),
      (b, db, id) => b.update(doc(db, E("p1")), { status: "cancelled", notApprovedReason: "Wrong account", replacedBy: "p2", auditId: id, ...stamp(treasurer) }),
      (b, db, id) => b.update(doc(db, R), { payments: ["p2"], released: "p1", auditId: id, ...stamp(treasurer) })));
    const r = await read(R);
    if (r.covered !== 40000 || r.payments.join() !== "p2") throw new Error("same-amount correction not counted right");
  });
});

describe("who may sign in", () => {
  // The fingerprint of an email, as the app makes it: SHA-256 of it in lower case, as hex.
  const keyOf = (email) => createHash("sha256").update(email.trim().toLowerCase()).digest("hex");
  const key = keyOf(member.email);
  // Saying an email may sign in: the public entry, and which organisation said it kept apart in the same write.
  const say = (person, k, entry, by) => {
    const db = as(person);
    const b = writeBatch(db);
    b.set(doc(db, `signIn/${k}`), entry);
    if (by) b.set(doc(db, `signInBy/${k}`), { by, at: serverTimestamp() });
    return b.commit();
  };

  it("only the person signed in with an email, confirmed, asks about it; nobody lists them, nobody reads who added it", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `signIn/${key}`), { added: true });
      await setDoc(doc(c.firestore(), `signInBy/${key}`), { by: ORG, at: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(member), `signIn/${key}`)));
    await assertFails(getDoc(doc(nobody(), `signIn/${key}`)));
    await assertFails(getDoc(doc(as(stranger), `signIn/${key}`)));
    await assertFails(getDoc(doc(as(unconfirmed), `signIn/${key}`)));
    await assertFails(getDoc(doc(as(owner), `signInBy/${key}`)));
    await assertFails(getDocs(collection(nobody(), "signIn")));
    await assertFails(getDocs(collection(as(owner), "signIn")));
    // An email nobody added: its owner learns only that.
    await assertSucceeds(getDoc(doc(as(stranger), `signIn/${keyOf(stranger.email)}`)));
    await assertSucceeds(getDoc(doc(nobody(), "platform/signIn")));
  });

  it("an access manager says an email may sign in, only for their own organisation, never takes it back, never makes a platform admin", async () => {
    await assertSucceeds(say(treasurer, key, { added: true }, ORG));
    await assertFails(say(treasurer, "k2", { added: true }, OTHER));
    await assertFails(say(treasurer, "k2b", { added: true }));
    await assertFails(say(treasurer, "k2c", { added: true, by: ORG }, ORG));
    await assertFails(say(treasurer, "k3", { added: true, platform: true }, ORG));
    await assertFails(say(member, "k4", { added: true }, ORG));
    await assertFails(say(treasurer, key, { added: false }, ORG));
    await assertFails(deleteDoc(doc(as(owner), `signIn/${key}`)));
  });

  it("only platform admins mark platform admins and turn refusing on", async () => {
    await assertSucceeds(setDoc(doc(as(platform), "signIn/k6"), { platform: true }));
    await assertFails(setDoc(doc(as(owner), "platform/signIn"), { refuseUnregistered: true }));
    await assertSucceeds(setDoc(doc(as(platform), "platform/signIn"), { refuseUnregistered: true }));
    await assertFails(setDoc(doc(as(platform), "platform/other"), { refuseUnregistered: true }));
  });

  it("an access manager marks their organisation's list ready, and nothing else that way", async () => {
    await assertSucceeds(updateDoc(doc(as(treasurer), `organizations/${ORG}`), { signInListReady: true }));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}`), { signInListReady: true, name: "Mine" }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}`), { signInListReady: true }));
  });
});

describe("service records and reference letters", () => {
  const giveLetters = () => env.withSecurityRulesDisabled(async (c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["people.list", "people.view", "letters.write"] }));

  it("earlier service is kept with the member's private details: read with details, changed by editors", async () => {
    const path = `organizations/${ORG}/people/p1/private/service`;
    await assertSucceeds(setDoc(doc(as(owner), path), { memberSince: "2019", entries: [], ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(treasurer), path)));
    await assertFails(setDoc(doc(as(treasurer), path), { memberSince: "2018", entries: [], ...stamp(treasurer) }));
    await assertFails(getDoc(doc(as(member), path)));
  });

  it("letters are numbered one after another, kept as issued, never changed", async () => {
    await giveLetters();
    const letter = { number: "2026/1", memberId: "p1", memberName: "Aminath", about: "", text: "…", issuedOn: "2026-10-26", ...stamp(member) };
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/letterCounter`), { next: 2, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/letterCounter`), { next: 2, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/letterCounter`), { next: 1, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/letterCounter`), { next: 3, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/letters/l1`), letter));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/letters/l1`), { text: "changed", ...stamp(member) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/letters/l1`)));
    // Without the permission, no letters.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/letters/l2`), { ...letter, ...stamp(treasurer) }));
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/letters/l1`)));
  });
});

describe("history and personal settings", () => {
  it("members add history entries about themselves only, and nobody can edit them", async () => {
    const db = as(member);
    await assertSucceeds(setDoc(doc(db, `organizations/${ORG}/auditLog/e1`), { by: member.uid, at: serverTimestamp(), what: "signed in" }));
    await assertFails(setDoc(doc(db, `organizations/${ORG}/auditLog/e2`), { by: owner.uid, at: serverTimestamp(), what: "fake" }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/auditLog/e1`), { what: "changed" }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/auditLog/e1`)));
  });

  it("personal settings are private to their owner", async () => {
    await assertSucceeds(setDoc(doc(as(member), `users/${member.uid}`), { theme: "dark" }));
    await assertFails(getDoc(doc(as(owner), `users/${member.uid}`)));
  });

  it("anything not described in the rules is denied", async () => {
    await assertFails(setDoc(doc(as(owner), "secrets/x"), { a: 1 }));
  });

  it("a feature the platform has not given cannot be used, even by an owner; no list means the first features only", async () => {
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/activities/a1`)));
    // Features added later wait to be given, even with no list (owner, 2026-11-14).
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/notices/n1`)));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/policies/p1`)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/myNotes/n1`), { title: "x", text: "", author: member.email, authorName: "",
      meetingGroup: "", meetingId: "", meetingName: "", writtenOn: "", changedOn: "", ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people"] }));
    await assertFails(getDoc(doc(as(owner), `organizations/${ORG}/activities/a1`)));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/people/p1`)));
    // The organisation asks for a feature; only the platform admin gives it.
    await assertSucceeds(updateDoc(doc(as(owner), `organizations/${ORG}`), { askedFor: ["activities"] }));
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}`), { features: ["people", "activities"] }));
  });
});

describe("phones for notifications", () => {
  const phone = { tokens: { abc: { token: "fcm-token-1", updatedAt: serverTimestamp() } } };

  it("each person keeps only their own phones", async () => {
    await assertSucceeds(setDoc(doc(as(member), `pushDevices/${member.email}`), phone, { merge: true }));
    await assertSucceeds(getDoc(doc(as(member), `pushDevices/${member.email}`)));
    await assertSucceeds(deleteDoc(doc(as(member), `pushDevices/${member.email}`)));
  });

  it("nobody reads or changes someone else's phones, not even an owner", async () => {
    await env.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), `pushDevices/${member.email}`), { tokens: {} });
    });
    await assertFails(getDoc(doc(as(owner), `pushDevices/${member.email}`)));
    await assertFails(setDoc(doc(as(owner), `pushDevices/${member.email}`), phone, { merge: true }));
    await assertFails(setDoc(doc(as(unconfirmed), `pushDevices/${member.email}`), phone, { merge: true }));
  });

  it("only phone addresses are kept there", async () => {
    await assertFails(setDoc(doc(as(member), `pushDevices/${member.email}`), { ...phone, note: "x" }));
    await assertFails(setDoc(doc(as(member), `pushDevices/${member.email}`), { tokens: "not a list of phones" }));
  });
});

describe("annual report: who is working where", () => {
  it("each says only for themselves that they are writing or sorting a section; those who see reports see it", async () => {
    await env.withSecurityRulesDisabled(async (c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["reports.view", "reports.edit"] }));
    const here = (extra = {}) => ({ name: "Treasurer", section: "s1", doing: "writing", at: serverTimestamp(), ...extra });
    const path = `organizations/${ORG}/annualReports/2026/presence`;
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/${treasurer.email}`), here()));
    await assertSucceeds(getDoc(doc(as(owner), `${path}/${treasurer.email}`)));
    // Not in another's name, not anything else, and not by someone who does not make reports.
    await assertFails(setDoc(doc(as(treasurer), `${path}/${owner.email}`), here()));
    await assertFails(setDoc(doc(as(treasurer), `${path}/${treasurer.email}`), here({ doing: "reading" })));
    await assertFails(setDoc(doc(as(treasurer), `${path}/${treasurer.email}`), here({ text: "x" })));
    await assertFails(setDoc(doc(as(member), `${path}/${member.email}`), here()));
    await assertSucceeds(deleteDoc(doc(as(treasurer), `${path}/${treasurer.email}`)));
  });
});

describe("annual reports published to members", () => {
  it("those who make reports publish; those given the published reports read them, never the report being written", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["reports.view", "reports.edit", "reports.published"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["reports.published"] });
      await setDoc(doc(db, `organizations/${ORG}/annualReports/2026`), { year: "2026", sections: [], texts: {}, updatedBy: "seed", updatedAt: new Date() });
    });
    const copy = (person, extra = {}) => ({ year: "2026", stage: "draft", title: "BVISM annual report 2026", marker: "Draft",
      parts: [{ heading: "1. About", words: "Words" }], publishedOn: "2027-01-20", publishedBy: "Treasurer", ...stamp(person), ...extra });
    const at = `organizations/${ORG}/publishedReports/2026`;
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer)));
    await assertSucceeds(getDoc(doc(as(member), at)));
    // The member reads the published copy only, never the report being written, and never publishes.
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/annualReports/2026`)));
    await assertFails(setDoc(doc(as(member), at), copy(member)));
    await assertFails(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "final" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/publishedReports/2025`), copy(treasurer)));
    await assertFails(getDoc(doc(as(stranger), at)));
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "approved", marker: "" })));
    // Versions count up (reviewer, 2026-12-30); a copy from before versions is version 1 by default.
    await assertFails(setDoc(doc(as(treasurer), at), copy(treasurer, { version: 0 })));
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer, { version: 2 })));
    // New words need a new version; the same words may keep it (finishing, opening again).
    await assertFails(setDoc(doc(as(treasurer), at), copy(treasurer, { version: 2, parts: [{ heading: "1. About", words: "New words" }] })));
    await assertFails(setDoc(doc(as(treasurer), at), copy(treasurer, { version: "3" })));
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "approved", marker: "", version: 3 })));
    // Finished by the authority (owner, 2026-12-30): the same words and version; then the report is changed by no one
    // until it is opened again.
    const report = `organizations/${ORG}/annualReports/2026`;
    const words = { year: "2026", sections: [], texts: {}, ...stamp(treasurer) };
    await assertFails(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "finished", marker: "", version: 3, parts: [{ heading: "1. Other", words: "Changed" }] })));
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "finished", marker: "", version: 3, finishedOn: "2027-03-01" })));
    await assertFails(setDoc(doc(as(treasurer), report), words));
    await assertSucceeds(setDoc(doc(as(treasurer), at), copy(treasurer, { stage: "approved", marker: "", version: 3, finishedOn: "" })));
    await assertSucceeds(setDoc(doc(as(treasurer), report), words));
    await assertFails(deleteDoc(doc(as(member), at)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), at)));
  });
});

describe("finance papers", () => {
  const paper = (person, extra = {}) => ({ kind: "bill", type: "application/pdf", name: "bill.pdf", size: 1000, pieces: 1, entry: "e1",
    request: "", requestBy: "", addedByName: "Someone", addedOn: "2026-11-14", ...stamp(person), ...extra });
  const piece = (person) => ({ data: Bytes.fromUint8Array(new Uint8Array([37, 80, 68, 70])), ...stamp(person) });
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.request"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["finance.view", "finance.record"] });
      await setDoc(doc(db, `organizations/${ORG}/requests/r1`), { kind: "request", about: "Banner", by: member.email, status: "waiting" });
    });
  });

  it("those who record add a payment's paper with its file in one step; those who see finance read it; nobody changes it", async () => {
    // With its history entry (round 3), as the app writes it.
    await assertSucceeds(audited(treasurer, `organizations/${ORG}/documents/d1`, (b, db, auditId) => {
      b.set(doc(db, `organizations/${ORG}/documents/d1`), { ...paper(treasurer), auditId });
      b.set(doc(db, `organizations/${ORG}/documents/d1/pieces/0`), piece(treasurer));
    }, null, [], "finance.document_added"));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/documents/d1/pieces/0`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/documents/d1`)));
    await assertFails(updateDoc(doc(as(treasurer), `organizations/${ORG}/documents/d1`), { kind: "slip", ...stamp(treasurer) }));
    // Not a known kind or type, or for both a payment and a request: refused.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/documents/d2`), paper(treasurer, { kind: "photo" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/documents/d2`), paper(treasurer, { type: "text/html" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/documents/d2`), paper(treasurer, { request: "r1" })));
    // Asking for money is not recording it.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/documents/d3`), paper(member)));
  });

  it("whoever asked adds and sees the papers of their own request, and takes them off only while it waits", async () => {
    const mine = paper(member, { kind: "quotation", entry: "", request: "r1", requestBy: member.email });
    const db = as(member);
    await assertSucceeds(audited(member, `organizations/${ORG}/documents/q1`, (b, d, auditId) => {
      b.set(doc(d, `organizations/${ORG}/documents/q1`), { ...mine, auditId });
      b.set(doc(d, `organizations/${ORG}/documents/q1/pieces/0`), piece(member));
    }, null, [], "finance.document_added"));
    await assertSucceeds(getDocs(query(collection(db, `organizations/${ORG}/documents`), where("requestBy", "==", member.email), where("request", "==", "r1"))));
    await assertSucceeds(getDoc(doc(db, `organizations/${ORG}/documents/q1/pieces/0`)));
    // In another's name: refused.
    await assertFails(setDoc(doc(db, `organizations/${ORG}/documents/q2`), paper(member, { entry: "", request: "r1", requestBy: owner.email })));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/requests/r1`), { status: "approved" }));
    await assertFails(audited(member, `organizations/${ORG}/documents/q1`, (b, d) => b.delete(doc(d, `organizations/${ORG}/documents/q1`)),
      "q1-removed", [], "finance.document_removed"));
    // Those who record still may, with its history entry: a piece alone never (auditor, round 4), the paper with its pieces.
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/documents/q1/pieces/0`)));
    await assertSucceeds(audited(treasurer, `organizations/${ORG}/documents/q1`, (b, d) => {
      b.delete(doc(d, `organizations/${ORG}/documents/q1/pieces/0`));
      b.delete(doc(d, `organizations/${ORG}/documents/q1`));
    }, "q1-removed", [], "finance.document_removed"));
  });
});

describe("notice board", () => {
  // The platform gave this organisation the feature (a feature added later is off until given).
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`),
      { features: ["people", "activities", "meetings", "finance", "reports", "notices"] }));
  });
  const notice = { title: "AGM on 20 Dec", text: "Venue: Alunthila\nCall 7553755", pinned: false, until: "", postedOn: "2026-11-12",
    postedBy: owner.email, postedByName: "Owner", changedOn: "" };
  const path = `organizations/${ORG}/notices/n1`;

  it("those who may post notices post them; everyone in the organisation reads them; strangers do not", async () => {
    await assertSucceeds(setDoc(doc(as(owner), path), { ...notice, ...stamp(owner) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/notices/n2`), { ...notice, ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["notices.post"] }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/notices/n2`), { ...notice, ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(treasurer), path)));
    await assertFails(getDoc(doc(as(stranger), path)));
    // A notice needs its title and text.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/notices/n3`), { ...notice, title: "", ...stamp(owner) }));
  });

  it("each change of a board notice is kept only with the change itself, and read by the organisation (owner, 2026-12-24)", async () => {
    await assertSucceeds(setDoc(doc(as(owner), path), { ...notice, ...stamp(owner) }));
    const change = { byEmail: owner.email, byName: "O", on: "2026-12-24", before: "a", after: "b", at: serverTimestamp() };
    await assertFails(setDoc(doc(as(owner), `${path}/changes/c0`), change));
    const o = as(owner);
    const b = writeBatch(o);
    b.update(doc(o, path), { text: "Changed", ...stamp(owner) });
    b.set(doc(o, `${path}/changes/c1`), change);
    await assertSucceeds(b.commit());
    await assertSucceeds(getDocs(collection(as(treasurer), `${path}/changes`)));
    await assertFails(getDocs(collection(as(stranger), `${path}/changes`)));
  });

  it("each reader marks their own read once; only those who post see who read", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), notice));
    const read = { name: "Treasurer", on: "2026-11-12", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/reads/${treasurer.email}`), read));
    await assertFails(setDoc(doc(as(treasurer), `${path}/reads/${member.email}`), read));
    await assertFails(setDoc(doc(as(treasurer), `${path}/reads/${treasurer.email}`), { ...read, name: "Changed" }));
    await assertSucceeds(getDoc(doc(as(treasurer), `${path}/reads/${treasurer.email}`)));
    await assertFails(getDocs(collection(as(member), `${path}/reads`)));
    await assertSucceeds(getDocs(collection(as(owner), `${path}/reads`)));
  });

  it("each person sends their own response, counted, and a notice taking a few never takes more", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path),
      { ...notice, responding: { fromRecord: [], questions: [], closesOn: "", most: 1 } }));
    const response = { name: "Someone", record: [], values: { q1: "Yes" }, on: "2026-11-12", changedOn: "", at: serverTimestamp() };
    const respond = (person, count) => {
      const db = as(person);
      const b = writeBatch(db);
      b.set(doc(db, `${path}/responses/${person.email}`), response);
      if (count) b.set(doc(db, `${path}/count/total`), { n: count });
      return b;
    };
    // Not counted: refused.
    await assertFails(respond(member, 0).commit());
    await assertSucceeds(respond(member, 1).commit());
    // The one place is taken.
    await assertFails(respond(treasurer, 2).commit());
    // Counting without responding, or for someone else, is refused.
    await assertFails(setDoc(doc(as(treasurer), `${path}/count/total`), { n: 2 }));
    await assertFails(setDoc(doc(as(treasurer), `${path}/responses/${member.email}`), response));
    // One's own response is changed, and read only by its writer and those who post.
    await assertSucceeds(updateDoc(doc(as(member), `${path}/responses/${member.email}`), { values: { q1: "No" }, changedOn: "2026-11-13", at: serverTimestamp() }));
    await assertFails(getDoc(doc(as(treasurer), `${path}/responses/${member.email}`)));
    await assertSucceeds(getDocs(collection(as(owner), `${path}/responses`)));
    await assertSucceeds(getDoc(doc(as(treasurer), `${path}/count/total`)));
  });

  it("a response that may not change stays as sent, and files go only where they are asked for", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path),
      { ...notice, responding: { fromRecord: [], questions: [], closesOn: "", most: 0, canChange: false, files: 1, filesAsk: "Your CV", fileRequired: true } }));
    const file = (db, id) => {
      const b = writeBatch(db);
      const f = doc(db, `${path}/responses/${member.email}/files/${id}`);
      b.set(f, { name: "CV.pdf", type: "application/pdf", size: 4, pieces: 1, on: "2026-11-17", at: serverTimestamp() });
      b.set(doc(db, `${path}/responses/${member.email}/files/${id}/pieces/0`), { data: Bytes.fromUint8Array(new Uint8Array([37, 80, 68, 70])) });
      b.set(doc(db, `${path}/responses/${member.email}/tally/files`), { ids: arrayUnion(id) }, { merge: true });
      return b;
    };
    // A file before sending, with its piece; someone else's response takes none of mine.
    await assertSucceeds(file(as(member), "f1").commit());
    // One file asked for: a second is refused, even before sending (independent review, 2026-11-17).
    await assertFails(file(as(member), "f2").commit());
    // A file not counted is refused.
    await assertFails(setDoc(doc(as(member), `${path}/responses/${member.email}/files/f4`),
      { name: "CV.pdf", type: "application/pdf", size: 4, pieces: 1, on: "2026-11-17", at: serverTimestamp() }));
    await assertFails(setDoc(doc(as(treasurer), `${path}/responses/${member.email}/files/f9`),
      { name: "x.pdf", type: "application/pdf", size: 4, pieces: 1, on: "2026-11-17", at: serverTimestamp() }));
    // Only a PDF or a photo.
    await assertFails(setDoc(doc(as(member), `${path}/responses/${member.email}/files/f2`),
      { name: "x.exe", type: "application/octet-stream", size: 4, pieces: 1, on: "2026-11-17", at: serverTimestamp() }));
    // A piece cannot be taken off alone, so a file is never left broken.
    await assertFails(deleteDoc(doc(as(member), `${path}/responses/${member.email}/files/f1/pieces/0`)));
    const mdb = as(member);
    const b = writeBatch(mdb);
    b.set(doc(mdb, `${path}/responses/${member.email}`), { name: "M", record: [], values: {}, on: "2026-11-17", changedOn: "", at: serverTimestamp() });
    b.set(doc(mdb, `${path}/count/total`), { n: 1 });
    await assertSucceeds(b.commit());
    // Sent: no change, no new file, no file taken off.
    await assertFails(updateDoc(doc(as(member), `${path}/responses/${member.email}`), { values: { q1: "No" }, changedOn: "2026-11-18", at: serverTimestamp() }));
    await assertFails(file(as(member), "f3").commit());
    await assertFails(deleteDoc(doc(as(member), `${path}/responses/${member.email}/files/f1`)));
    // Whoever posts opens it; another member does not.
    await assertSucceeds(getDoc(doc(as(owner), `${path}/responses/${member.email}/files/f1/pieces/0`)));
    await assertFails(getDoc(doc(as(treasurer), `${path}/responses/${member.email}/files/f1`)));
  });

  it("responses are also seen by those given See notice responses, the committees they are shared with, and class managers when it opens classes", async () => {
    const reply = { name: "M", record: [], values: {}, on: "2026-11-12", changedOn: "", at: new Date() };
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "notices", "classes"] });
      await setDoc(doc(db, path), { ...notice, responding: { fromRecord: [], questions: [], closesOn: "", most: 0, sharedWith: ["classcom"] } });
      await setDoc(doc(db, `${path}/responses/${member.email}`), reply);
      await setDoc(doc(db, `organizations/${ORG}/groups/classcom`), { name: "Class committee", parent: null, ancestors: [], emails: [treasurer.email],
        monitors: [], permissions: [], reach: [], updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`), account(formerMember.email, { permissions: ["notices.responses"] }));
    });
    // In the committee it is shared with: sees everyone's.
    await assertSucceeds(getDocs(collection(as(treasurer), `${path}/responses`)));
    // Given See notice responses: sees them, without posting.
    await assertSucceeds(getDocs(collection(as(formerMember), `${path}/responses`)));
    await assertFails(setDoc(doc(as(formerMember), `organizations/${ORG}/notices/n2`), { ...notice, ...stamp(formerMember) }));
    // Nobody else, until the notice opens classes and they manage classes.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`),
      { permissions: ["classes.manage", "classes.view"] }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path),
      { responding: { fromRecord: [], questions: [], closesOn: "", most: 0, sharedWith: [] } }));
    await assertFails(getDocs(collection(as(treasurer), `${path}/responses`)));
    await assertFails(getDoc(doc(as(member), `${path}/responses/${treasurer.email}`)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path),
      { responding: { fromRecord: [], questions: [], closesOn: "", most: 0, joinsClasses: [{ id: "c1", name: "Hifz" }] } }));
    await assertSucceeds(getDocs(collection(as(member), `${path}/responses`)));
  });

  it("responses close at the end of their last day, whatever the phone's date", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path),
      { ...notice, responding: { fromRecord: [], questions: [], closesOn: "2020-01-31", most: 0 } }));
    const db = as(member);
    const b = writeBatch(db);
    b.set(doc(db, `${path}/responses/${member.email}`), { name: "M", record: [], values: {}, on: "2020-01-30", changedOn: "", at: serverTimestamp() });
    b.set(doc(db, `${path}/count/total`), { n: 1 });
    await assertFails(b.commit());
  });

  it("a notice that asks for no files takes none", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path),
      { ...notice, responding: { fromRecord: [], questions: [], closesOn: "", most: 0 } }));
    await assertFails(setDoc(doc(as(member), `${path}/responses/${member.email}/files/f1`),
      { name: "CV.pdf", type: "application/pdf", size: 4, pieces: 1, on: "2026-11-17", at: serverTimestamp() }));
  });

  it("a notice that does not ask for responses takes none", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), notice));
    const db = as(member);
    const b = writeBatch(db);
    b.set(doc(db, `${path}/responses/${member.email}`), { name: "M", record: [], values: {}, on: "2026-11-12", changedOn: "", at: serverTimestamp() });
    b.set(doc(db, `${path}/count/total`), { n: 1 });
    await assertFails(b.commit());
  });

  it("without the notice board, nobody reads notices", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), path), notice);
      await updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people"] });
    });
    await assertFails(getDoc(doc(as(treasurer), path)));
  });
});

describe("group notices", () => {
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "notices"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/exec`), group("Executive committee", { emails: [owner.email], chairEmails: [owner.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee",
        { parent: "exec", ancestors: ["exec"], emails: [treasurer.email, member.email], chairEmails: [treasurer.email] }));
    });
  });
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  const notice = (person, extra = {}) => ({ title: "Class rules", text: "Assessment: tests 30%", pinned: false, until: "",
    postedOn: "2026-11-17", postedBy: person.email, postedByName: "Someone", changedOn: "", groupName: "Education committee",
    from: "edu", audience: "group", targets: ["edu"], ...stamp(person), ...extra });
  const main = `organizations/${ORG}/groups/edu/board/n1`;
  const copy = `organizations/${ORG}/groups/exec/board/n1`;

  it("the group's chairs post its notices unless the group lets everyone in it post", async () => {
    await assertFails(setDoc(doc(as(member), main), notice(member)));
    await assertSucceeds(setDoc(doc(as(treasurer), main), notice(treasurer)));
    // Someone outside the group, even an owner, does not post for it.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/edu/board/n2`), notice(owner)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { postersAll: true }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/board/n3`), notice(member)));
    // Its poster changes it; the chair changes any; another member changes none of theirs.
    await assertSucceeds(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/board/n3`), { text: "Changed", ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/board/n3`), { text: "Again", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(member), main), { text: "Mine now", ...stamp(member) }));
  });

  it("those who post on the board send a notice to chosen groups only, and follow it; others cannot (owner, 2026-12-18)", async () => {
    const sent = (extra = {}) => notice(owner, { groupName: "", audience: "chosen", targets: ["edu"], ...extra });
    // The owner is not in the education committee, yet posts on the board: to it alone.
    await assertSucceeds(setDoc(doc(as(owner), main), sent()));
    await assertSucceeds(getDocs(query(collection(as(owner), `organizations/${ORG}/groups/edu/board`), where("postedBy", "==", owner.email))));
    await assertSucceeds(updateDoc(doc(as(owner), main), { text: "Changed", ...stamp(owner) }));
    // Not as the group's own notice, and not by someone without board posting.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/edu/board/n2`), sent({ audience: "group" })));
    await assertSucceeds(getDoc(doc(as(member), main)));
    await assertFails(getDoc(doc(as(formerMember), main)));
  });

  it("a committee posts only the kinds of notice it is set to (owner, 2026-12-18)", async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { noticeKinds: ["classes"] }));
    const asking = (extra) => ({ fromRecord: [], questions: [], closesOn: "", most: 0, ...extra });
    await assertFails(setDoc(doc(as(treasurer), main), notice(treasurer)));
    await assertFails(setDoc(doc(as(treasurer), main), notice(treasurer, { responding: asking({}) })));
    await assertSucceeds(setDoc(doc(as(treasurer), main), notice(treasurer, { responding: asking({ joinsClasses: [{ id: "c1", name: "Arabic" }] }) })));
    // Nor changed into another kind.
    await assertFails(updateDoc(doc(as(treasurer), main), { responding: null, ...stamp(treasurer) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { noticeKinds: [] }));
    await assertSucceeds(updateDoc(doc(as(treasurer), main), { responding: null, ...stamp(treasurer) }));
  });

  it("when the group lets everyone change its notices, anyone in it changes one, but takes none down (owner, 2026-12-13)", async () => {
    await assertSucceeds(setDoc(doc(as(treasurer), main), notice(treasurer)));
    await assertFails(updateDoc(doc(as(member), main), { text: "Better wording", ...stamp(member) }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { noticesChangedByAll: true }));
    await assertSucceeds(updateDoc(doc(as(member), main), { text: "Better wording", changedByName: "M", ...stamp(member) }));
    // Never as if they had posted it, nor taken down; nor by someone outside the group.
    await assertFails(updateDoc(doc(as(member), main), { postedBy: member.email, ...stamp(member) }));
    await assertFails(deleteDoc(doc(as(member), main)));
    await assertFails(updateDoc(doc(as(owner), main), { text: "Outside", ...stamp(owner) }));
  });

  it("each change of a group's notice is kept with who and when, only in the same step as the change itself (owner, 2026-12-24)", async () => {
    await assertSucceeds(setDoc(doc(as(treasurer), main), notice(treasurer)));
    const change = (person) => ({ byEmail: person.email, byName: "T", on: "2026-12-24", before: "Class rules\nA", after: "Class rules\nB", at: serverTimestamp() });
    // Alone, without changing the notice, it is refused: nobody writes a change that did not happen.
    await assertFails(setDoc(doc(as(treasurer), `${main}/changes/c0`), change(treasurer)));
    const t = as(treasurer);
    const b = writeBatch(t);
    b.update(doc(t, main), { text: "B", changedByName: "T", ...stamp(treasurer) });
    b.set(doc(t, `${main}/changes/c1`), change(treasurer));
    await assertSucceeds(b.commit());
    // Not as someone else, and never changed afterwards.
    const c = writeBatch(t);
    c.update(doc(t, main), { text: "C", changedByName: "T", ...stamp(treasurer) });
    c.set(doc(t, `${main}/changes/c2`), change(member));
    await assertFails(c.commit());
    await assertFails(updateDoc(doc(as(treasurer), `${main}/changes/c1`), { after: "X" }));
    // The group reads them; someone outside it does not.
    await assertSucceeds(getDocs(collection(as(member), `${main}/changes`)));
    await assertFails(getDocs(collection(as(stranger), `${main}/changes`)));
  });

  it("a notice for the groups above is copied to them in the same step, and read there", async () => {
    const tdb = as(treasurer);
    const b = writeBatch(tdb);
    b.set(doc(tdb, main), notice(treasurer, { audience: "up", targets: ["edu", "exec"] }));
    b.set(doc(tdb, copy), notice(treasurer, { audience: "up", targets: ["edu", "exec"] }));
    await assertSucceeds(b.commit());
    await assertSucceeds(getDoc(doc(as(owner), copy)));
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/groups/exec/board`)));
    // The group's own copy: the owner (in the executive) reads it as one who runs the organisation (owner, 2026-12-02);
    // someone in the executive who does not run the organisation does not.
    await assertSucceeds(getDoc(doc(as(owner), main)));
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/exec`), { emails: [owner.email, formerMember.email] });
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${formerMember.email}`), { active: true, permissions: [] });
    });
    await assertSucceeds(getDoc(doc(as(formerMember), copy)));
    await assertFails(getDoc(doc(as(formerMember), main)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/groups/edu/board`)));
    // A copy cannot be made on its own, nor for a group the notice does not reach.
    await assertFails(setDoc(doc(tdb, `organizations/${ORG}/groups/exec/board/n9`), notice(treasurer, { targets: ["edu", "exec"] })));
    // Taken down: the notice and its copy go together.
    const r = writeBatch(tdb);
    r.delete(doc(tdb, copy));
    r.delete(doc(tdb, main));
    await assertSucceeds(r.commit());
  });

  it("each person reads and answers through a group of theirs the notice reaches", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), main),
      notice(treasurer, { responding: { fromRecord: [], questions: [], closesOn: "", most: 0 } })));
    const read = { name: "Member", on: "2026-11-17", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(member), `${main}/reads/${member.email}`), { ...read, via: "edu" }));
    await assertFails(setDoc(doc(as(owner), `${main}/reads/${owner.email}`), { ...read, via: "exec" }));
    await assertFails(setDoc(doc(as(owner), `${main}/reads/${owner.email}`), { ...read, via: "edu" }));
    const mdb = as(member);
    const b = writeBatch(mdb);
    b.set(doc(mdb, `${main}/responses/${member.email}`),
      { name: "Member", record: [], values: {}, on: "2026-11-17", changedOn: "", at: serverTimestamp(), via: "edu" });
    b.set(doc(mdb, `${main}/count/total`), { n: 1 });
    await assertSucceeds(b.commit());
    // Whoever posted it reads the responses; another member does not.
    await assertSucceeds(getDocs(collection(as(treasurer), `${main}/responses`)));
    await assertFails(getDocs(collection(as(member), `${main}/responses`)));
    // Who has seen it: everyone in the group that posted it (shared work, owner 2026-12-06); not those outside it.
    await assertSucceeds(getDocs(collection(as(treasurer), `${main}/reads`)));
    await assertSucceeds(getDocs(collection(as(member), `${main}/reads`)));
    await assertFails(getDocs(collection(as(owner), `${main}/reads`)));
    await assertFails(getDocs(collection(as(stranger), `${main}/reads`)));
  });
});

describe("group rules and procedures", () => {
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "meetings", "policies"] });
      await setDoc(doc(db, `organizations/${ORG}/groups/exec`), group("Executive committee", { emails: [owner.email], chairEmails: [owner.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee",
        { parent: "exec", ancestors: ["exec"], emails: [treasurer.email, member.email], chairEmails: [treasurer.email] }));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${owner.email}`), { owner: false, permissions: ["policies.manage"] });
    });
  });
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  const rule = (person, extra = {}) => ({ title: "Assessment", about: "", ackRequired: true, version: 0, text: "1. Tests 30%",
    effectiveOn: "", approvedBy: "", reviewOn: "", publishedOn: "", publishedByName: "", from: "edu", audience: "group",
    targets: ["edu"], everyone: false, groupName: "Education committee", ...stamp(person), ...extra });
  const main = `organizations/${ORG}/groups/edu/rules/r1`;

  it("those who keep the group's rules write them; a draft is theirs alone", async () => {
    await assertFails(setDoc(doc(as(member), main), rule(member)));
    await assertSucceeds(setDoc(doc(as(treasurer), main), rule(treasurer)));
    await assertFails(getDoc(doc(as(member), main)));
    await assertSucceeds(setDoc(doc(as(treasurer), `${main}/draft/current`), { text: "1. Tests 30%", ...stamp(treasurer) }));
    await assertFails(getDoc(doc(as(member), `${main}/draft/current`)));
  });

  it("published for the groups above and everyone, it is copied to them in the same step and only so", async () => {
    const tdb = as(treasurer);
    await assertSucceeds(setDoc(doc(tdb, main), rule(treasurer)));
    const published = rule(treasurer, { version: 1, audience: "up", targets: ["edu", "exec"], everyone: true });
    const b = writeBatch(tdb);
    b.set(doc(tdb, main), published);
    b.set(doc(tdb, `${main}/versions/1`), { version: 1, text: published.text, ...stamp(treasurer) });
    b.set(doc(tdb, `organizations/${ORG}/groups/exec/rules/r1`), published);
    b.set(doc(tdb, `organizations/${ORG}/policies/r1`), published);
    await assertSucceeds(b.commit());
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/groups/exec/rules/r1`)));
    await assertSucceeds(getDoc(doc(as(member), main)));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/policies`), where("version", ">", 0))));
    // Those who manage the organisation's policies do not change a group's rule.
    await assertFails(updateDoc(doc(as(owner), `organizations/${ORG}/policies/r1`), { text: "Changed", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(owner), `organizations/${ORG}/policies/r1`)));
    // A copy is never made alone.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/policies/r2`), rule(treasurer, { version: 1, everyone: true })));
    // Each confirms through a group of theirs it reaches.
    const ack = { email: member.email, name: "Member", version: 1, on: "2026-11-17", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(member), `${main}/acks/${member.email}`), { ...ack, via: "edu" }));
    await assertFails(setDoc(doc(as(member), `${main}/acks/${member.email}`), { ...ack, via: "exec" }));
  });

  it("a rule for classes is copied among the organisation's policies, read there by any member, and taken off with it (owner, 2026-12-13)", async () => {
    const tdb = as(treasurer);
    await assertSucceeds(setDoc(doc(tdb, main), rule(treasurer)));
    // As the app writes it: a rule for classes says so in its area (2027-01-01).
    const forClasses = rule(treasurer, { version: 1, classes: ["c1"], area: "classes" });
    const b = writeBatch(tdb);
    b.set(doc(tdb, main), forClasses);
    b.set(doc(tdb, `${main}/versions/1`), { version: 1, text: forClasses.text, ...stamp(treasurer) });
    b.set(doc(tdb, `organizations/${ORG}/policies/r1`), forClasses);
    await assertSucceeds(b.commit());
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/policies/r1`)));
    // No longer for classes or everyone: the copy goes in the same step.
    const b2 = writeBatch(tdb);
    b2.set(doc(tdb, main), rule(treasurer, { version: 1, classes: [] }));
    b2.delete(doc(tdb, `organizations/${ORG}/policies/r1`));
    await assertSucceeds(b2.commit());
    // A copy of a rule for no classes and not everyone is refused.
    const b3 = writeBatch(tdb);
    b3.set(doc(tdb, main), rule(treasurer, { version: 2, classes: [] }));
    b3.set(doc(tdb, `${main}/versions/2`), { version: 2, text: "1. Tests 30%", ...stamp(treasurer) });
    b3.set(doc(tdb, `organizations/${ORG}/policies/r1`), rule(treasurer, { version: 2, classes: [] }));
    await assertFails(b3.commit());
  });
});

describe("certificates (2026-12-18)", () => {
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const cert = (person, number, extra = {}) => ({ number, kind: "tookPart", opening: "This is to certify that", personKey: "p1",
    personName: "Aishath Ali", email: "", title: "Certificate of Participation", words: "has taken part in the Braille workshop.",
    issuedOn: "2026-12-18", fromKind: "", fromId: "", fromName: "", signers: [{ position: "President", name: "Ahmed" }],
    design: { layout: "classic", hidden: [] }, lookVersion: "", cancelled: false, cancelReason: "", ...stamp(person), ...extra });
  const C = (id) => `organizations/${ORG}/certificates/${id}`;
  const counter = `organizations/${ORG}/settings/certificateCounter`;

  it("each kind is given by those with its own permission, numbered, never changed, cancelled only with a reason", async () => {
    await give(member.email, ["certificates.tookPart"]);
    // Its public part is written only with it, saying exactly what it says.
    const check = (extra = {}) => ({ number: "2026/6", kind: "tookPart", opening: "This is to certify that", personName: "Aishath Ali",
      title: "Certificate of Participation", words: "has taken part in the Braille workshop.", issuedOn: "2026-12-18", cancelled: false,
      cancelReason: "", ...stamp(member), ...extra });
    const P = `organizations/${ORG}/certificateChecks/2026-6`;
    const together = (c) => { const db = as(member); const b = writeBatch(db); b.set(doc(db, C("2026-6")), cert(member, "2026/6")); b.set(doc(db, P), c); return b.commit(); };
    await assertFails(together(check({ personName: "Someone else" })));
    await assertFails(setDoc(doc(as(member), P), check()));
    await assertSucceeds(together(check()));
    await assertSucceeds(setDoc(doc(as(member), counter), { next: 2, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), counter), { next: 1, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), C("2026-1")), cert(member, "2026/1")));
    // Another kind needs its own permission.
    await assertFails(setDoc(doc(as(member), C("2026-2")), cert(member, "2026/2", { kind: "place" })));
    // Its id is its number; a number is never given twice.
    await assertFails(setDoc(doc(as(member), C("2026-9")), cert(member, "2026/1")));
    await assertFails(setDoc(doc(as(member), C("2026-1")), cert(member, "2026/1", { personName: "Someone else" })));
    await assertFails(setDoc(doc(as(member), C("2026-3")), cert(member, "2026/3", { cancelled: true })));
    await assertFails(setDoc(doc(as(member), C("2026-4")), cert(member, "2026/4", { extra: 1 })));
    await assertFails(setDoc(doc(as(treasurer), C("2026-5")), cert(treasurer, "2026/5")));
    await assertFails(updateDoc(doc(as(member), C("2026-1")), { words: "changed", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), C("2026-1")), { cancelled: true, cancelReason: "", ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), C("2026-1")), { cancelled: true, cancelReason: "Given to the wrong person", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), C("2026-1")), { cancelled: false, cancelReason: "", ...stamp(member) }));
    await assertFails(deleteDoc(doc(as(member), C("2026-1"))));
  });

  it("any member checks one by its number (what it says, never whose email); lists for those who see people, give that kind, or whose it is", async () => {
    await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), C("2026-7")), cert({ uid: "seed" }, "2026/7", { email: treasurer.email, fromId: "a1", fromKind: "activity" })));
    await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), `organizations/${ORG}/certificateChecks/2026-7`), { number: "2026/7" }));
    await assertSucceeds(getDoc(doc(as(treasurer), C("2026-7"))));
    // The certificate itself (with its email) only for those allowed; its public part for any member.
    await assertFails(getDoc(doc(as(member), C("2026-7"))));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/certificateChecks/2026-7`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/certificateChecks`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/certificateChecks/2026-7`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/certificates`)));
    await assertSucceeds(getDocs(query(collection(as(treasurer), `organizations/${ORG}/certificates`), where("email", "==", treasurer.email))));
    // One who gives that kind lists those of an activity, asking for that kind.
    await give(member.email, ["certificates.tookPart"]);
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/certificates`), where("fromKind", "==", "activity"),
      where("fromId", "==", "a1"), where("kind", "==", "tookPart"))));
    await assertFails(getDocs(query(collection(as(member), `organizations/${ORG}/certificates`), where("fromKind", "==", "activity"),
      where("fromId", "==", "a1"), where("kind", "==", "place"))));
  });

  it("their standard words, design and signers: by those who set up certificates, live", async () => {
    const S = `organizations/${ORG}/settings/certificates`;
    await give(member.email, ["certificates.tookPart"]);
    await assertFails(setDoc(doc(as(member), S), { design: { layout: "modern", hidden: [] }, ...stamp(member) }, { merge: true }));
    await give(member.email, ["certificates.setup"]);
    await assertSucceeds(setDoc(doc(as(member), S), { design: { layout: "modern", hidden: [] }, ...stamp(member) }, { merge: true }));
    await assertSucceeds(setDoc(doc(as(member), S), { templates: { tookPart: "for joining {about}." }, ...stamp(member) }, { merge: true }));
    await assertSucceeds(setDoc(doc(as(member), S), { signers: ["pos_p"], ...stamp(member) }, { merge: true }));
    await assertFails(setDoc(doc(as(member), S), { colour: 1, ...stamp(member) }, { merge: true }));
    // Each kind its own design, in its own colours (owner, 2026-12-20); at most one for each of the six kinds.
    await assertSucceeds(setDoc(doc(as(member), S), { designs: { place: { layout: "modern", hidden: [], main: 4287268370 } }, ...stamp(member) }, { merge: true }));
    const seven = Object.fromEntries(["a", "b", "c", "d", "e", "f", "g"].map((k) => [k, { layout: "classic" }]));
    await assertFails(setDoc(doc(as(member), S), { designs: seven, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), S), { designs: "modern", ...stamp(member) }, { merge: true }));
  });

  it("the look a certificate is given with is kept by one who gives that kind, only as the look is now", async () => {
    const look = (person, extra = {}) => ({ main: 1, accent: 2, font: "sans", letterhead: "", footer: "", ...stamp(person), ...extra });
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/settings/look`), look({ uid: "seed" }, { updatedAt: new Date() })));
    await give(member.email, ["certificates.place"]);
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v1`), look(member, { kind: "place" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v2`), look(member, { kind: "course" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v3`), look(member, { kind: "place", footer: "made up" })));
  });
});

describe("classes", () => {
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "classes"] });
      await setDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`), account(formerMember.email, { permissions: ["classes.view"] }));
      await setDoc(doc(db, `organizations/${ORG}/classes/c1`), { ...cls, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1/roster/current`), { students: [{ key: "m:1", name: "Member", email: member.email }],
        studentEmails: [member.email], updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1/mine/${member.email}`), { email: member.email, org: ORG, key: "m:1", name: "Member",
        updatedBy: "seed", updatedAt: new Date() });
    });
  });
  const cls = { name: "Arabic class", teacherEmails: [treasurer.email], studentCount: 1, plan: { parts: [] }, finished: false,
    reportsNeedApproval: true, reportsReleased: false, viewersSeeAll: false };
  const path = `organizations/${ORG}/classes/c1`;
  const test = (person, extra = {}) => ({ name: "Test 1", part: "p1", date: "2026-11-17", outOf: 20, marks: { "m:1": 18 }, allowed: {},
    released: false, releasedOn: "", ...stamp(person), ...extra });
  const session = (person, extra = {}) => ({ date: "2026-11-17", topic: "", present: [], participation: {}, notes: {}, teachersPresent: [],
    ...stamp(person), ...extra });

  it("one who learns in a class never keeps its records, even managing classes; its settings stay theirs", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `${path}/mine/${owner.email}`),
      { email: owner.email, org: ORG, key: "m:9", name: "Owner", leftOn: "", updatedBy: "seed", updatedAt: new Date() }));
    await assertFails(setDoc(doc(as(owner), `${path}/sessions/s9`), session(owner)));
    await assertFails(setDoc(doc(as(owner), `${path}/tests/t9`), test(owner)));
    await assertFails(setDoc(doc(as(owner), `${path}/mine/${member.email}`), { email: member.email, org: ORG, marks: { t1: { mark: 20 } }, ...stamp(owner) }, { merge: true }));
    await assertFails(updateDoc(doc(as(owner), path), { reportsReleased: true, ...stamp(owner) }));
    // The class's settings: still theirs (its name, who is in it).
    await assertSucceeds(updateDoc(doc(as(owner), path), { name: "Arabic class 1", ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), `${path}/mine/${member.email}`), { email: member.email, org: ORG, name: "Member A", ...stamp(owner) }, { merge: true }));
    // The teacher, who does not learn in it, marks as before; once the owner has left the class, they may too.
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/sessions/s8`), session(treasurer)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `${path}/mine/${owner.email}`), { leftOn: "2026-11-30" }));
    await assertSucceeds(setDoc(doc(as(owner), `${path}/sessions/s9`), session(owner)));
  });

  it("a class's report card design: changed live by those who look after it, read by all in classes; its released cards keep the look", async () => {
    const D = `organizations/${ORG}/cardDesigns/c1`;
    await assertSucceeds(setDoc(doc(as(owner), D), { hidden: arrayUnion("place"), ...stamp(owner) }, { merge: true }));
    await assertSucceeds(setDoc(doc(as(owner), D), { layout: "modern", ...stamp(owner) }, { merge: true }));
    await assertFails(setDoc(doc(as(owner), D), { layout: "fancy", ...stamp(owner) }, { merge: true }));
    await assertFails(setDoc(doc(as(owner), D), { colour: 1, ...stamp(owner) }, { merge: true }));
    // Its own colours (owner, 2026-12-20), kept as numbers.
    await assertSucceeds(setDoc(doc(as(owner), D), { main: 4287268370, accent: 4278681472, ...stamp(owner) }, { merge: true }));
    await assertFails(setDoc(doc(as(owner), D), { main: "gold", ...stamp(owner) }, { merge: true }));
    // Not for a class that does not exist; not by its teacher, its student or anyone outside.
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/cardDesigns/nope`), { layout: "modern", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(treasurer), D), { layout: "simple", ...stamp(treasurer) }, { merge: true }));
    await assertFails(setDoc(doc(as(member), D), { layout: "simple", ...stamp(member) }, { merge: true }));
    await assertFails(getDoc(doc(as(stranger), D)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/cardDesigns`)));
    // One chosen to look after the class (no permission) designs its cards too.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { keeperEmails: [formerMember.email] }));
    await assertSucceeds(setDoc(doc(as(formerMember), D), { layout: "simple", ...stamp(formerMember) }, { merge: true }));
    // Releasing its cards, its teacher keeps the organisation's look as it is now, for this class; one who doesn't
    // teach or look after it does not.
    const look = (person, extra = {}) => ({ main: 1, accent: 2, font: "sans", letterhead: "", footer: "", ...stamp(person), ...extra });
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/settings/look`), look({ uid: "seed" }, { updatedAt: new Date() })));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/lookVersions/v1`), look(treasurer, { cls: "c1" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/lookVersions/v2`), look(treasurer, { cls: "c1", footer: "made up" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v3`), look(member, { cls: "c1" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/lookVersions/v4`), look(treasurer)));
  });

  it("those who look after a class give its students certificates of completion; its teacher alone does not", async () => {
    const cert = (person, number) => ({ number, kind: "course", opening: "This is to certify that", personKey: "m:1", personName: "Member", email: member.email,
      title: "Certificate of Completion", words: "for completing Arabic class", issuedOn: "2026-12-18", fromKind: "class", fromId: "c1",
      fromName: "Arabic class", signers: [], design: { layout: "classic", hidden: [] }, lookVersion: "", cancelled: false, cancelReason: "", ...stamp(person) });
    const C = (id) => `organizations/${ORG}/certificates/${id}`;
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/settings/certificateCounter`), { next: 2, ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), C("2026-1")), cert(owner, "2026/1")));
    await assertFails(setDoc(doc(as(treasurer), C("2026-2")), cert(treasurer, "2026/2")));
    // Not for another class's students by naming a class one does not look after.
    await assertFails(setDoc(doc(as(treasurer), C("2026-3")), { ...cert(treasurer, "2026/3"), fromId: "nope" }));
    // One chosen to look after it (no permission of their own) gives them too, and sees those given from it.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { keeperEmails: [formerMember.email] }));
    await assertSucceeds(setDoc(doc(as(formerMember), C("2026-4")), cert(formerMember, "2026/4")));
    await assertFails(setDoc(doc(as(formerMember), C("2026-5")), { ...cert(formerMember, "2026/5"), kind: "place" }));
    await assertSucceeds(getDocs(query(collection(as(formerMember), `organizations/${ORG}/certificates`), where("fromKind", "==", "class"),
      where("fromId", "==", "c1"), where("kind", "==", "course"))));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/certificates`), where("email", "==", member.email))));
  });

  it("teachers write lesson notes; students read those shared, not those being prepared", async () => {
    const lesson = (person, extra = {}) => ({ title: "Lesson 1: Greetings", date: "2026-12-06", text: "Assalaamu alaikum.\nSee www.bvism.mv",
      shared: true, byName: "Teacher", byEmail: person.email, ...stamp(person), ...extra });
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/lessons/l1`), lesson(treasurer)));
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/lessons/l2`), lesson(treasurer, { shared: false })));
    await assertFails(setDoc(doc(as(member), `${path}/lessons/l3`), lesson(member)));
    await assertFails(setDoc(doc(as(treasurer), `${path}/lessons/l4`), lesson(treasurer, { text: "" })));
    await assertFails(setDoc(doc(as(treasurer), `${path}/lessons/l5`), lesson(treasurer, { extra: 1 })));
    // The student reads the shared ones (asking for just those), not one being prepared, nor all of them.
    await assertSucceeds(getDocs(query(collection(as(member), `${path}/lessons`), where("shared", "==", true))));
    await assertSucceeds(getDoc(doc(as(member), `${path}/lessons/l1`)));
    await assertFails(getDoc(doc(as(member), `${path}/lessons/l2`)));
    await assertFails(getDocs(collection(as(member), `${path}/lessons`)));
    await assertFails(getDoc(doc(as(stranger), `${path}/lessons/l1`)));
    // Those who manage classes look after it: they write and remove too; a student does not remove.
    await assertSucceeds(updateDoc(doc(as(owner), `${path}/lessons/l2`), { shared: true, ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(member), `${path}/lessons/l1`)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), `${path}/lessons/l1`)));
  });

  it("those who manage classes set them up; teachers find theirs; a student finds theirs through their own view", async () => {
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/classes/c2`), { ...cls, ...stamp(owner) }));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/classes/c3`), { ...cls, ...stamp(treasurer) }));
    await assertSucceeds(getDocs(query(collection(as(treasurer), `organizations/${ORG}/classes`), where("teacherEmails", "array-contains", treasurer.email))));
    await assertSucceeds(getDocs(query(collectionGroup(as(member), "mine"), where("email", "==", member.email))));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/classes`)));
    await assertFails(getDoc(doc(as(stranger), path)));
  });

  it("a day changed: its teacher changes it, kept with who; its student reads it; others do neither", async () => {
    const change = (person, extra = {}) => ({ kind: "cancelled", date: "2026-12-08", toDate: "", from: "", to: "", online: false, place: "",
      link: "", reason: "Study break", by: "Treasurer", byEmail: person.email, ...stamp(person), ...extra });
    const at = `${path}/changes/ch1`;
    await assertSucceeds(setDoc(doc(as(treasurer), at), change(treasurer)));
    // Kept with who did it: someone else's email is refused.
    await assertFails(setDoc(doc(as(treasurer), `${path}/changes/ch2`), change(treasurer, { byEmail: member.email })));
    await assertFails(setDoc(doc(as(member), `${path}/changes/ch3`), change(member)));
    await assertSucceeds(getDoc(doc(as(member), at)));
    await assertFails(getDoc(doc(as(stranger), at)));
    await assertFails(deleteDoc(doc(as(member), at)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), at)));
  });

  it("asking to be excused: the student asks for themselves, the teacher answers, nobody else sees it", async () => {
    const ask = (extra = {}) => ({ date: "2026-12-08", reason: "Sick", key: "m:1", name: "Member", email: member.email, status: "asked", answer: "",
      answeredBy: "", askedOn: "2026-12-04", ...stamp(member), ...extra });
    const at = `${path}/excuses/e1`;
    await assertSucceeds(setDoc(doc(as(member), at), ask()));
    // As another student (another key), or already answered: refused.
    await assertFails(setDoc(doc(as(member), `${path}/excuses/e2`), ask({ key: "m:9" })));
    await assertFails(setDoc(doc(as(member), `${path}/excuses/e3`), ask({ status: "accepted" })));
    await assertSucceeds(getDoc(doc(as(treasurer), at)));
    await assertFails(getDoc(doc(as(stranger), at)));
    // The teacher answers only the answer's fields.
    await assertFails(updateDoc(doc(as(treasurer), at), { status: "accepted", reason: "Changed", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(treasurer), at), { status: "accepted", answer: "Get well", answeredBy: "Teacher", ...stamp(treasurer) }));
    // Answered: the student can no longer change or take it back.
    await assertFails(setDoc(doc(as(member), at), ask({ reason: "Other" })));
    await assertFails(deleteDoc(doc(as(member), at)));
  });

  it("a teacher asks to be excused; only those who look after the class answer it (owner, 2026-12-29)", async () => {
    const ask = (person, extra = {}) => ({ date: "2026-12-08", reason: "Workshop", key: "t:1", name: "Teacher", email: person.email, status: "asked",
      answer: "", answeredBy: "", askedOn: "2026-12-04", teacher: true, ...stamp(person), ...extra });
    const at = `${path}/excuses/t1`;
    await assertSucceeds(setDoc(doc(as(treasurer), at), ask(treasurer)));
    // A student cannot ask as a teacher, nor a teacher as a student without the student's key.
    await assertFails(setDoc(doc(as(member), `${path}/excuses/t2`), ask(member)));
    await assertFails(setDoc(doc(as(treasurer), `${path}/excuses/t3`), ask(treasurer, { teacher: false })));
    // The teacher never answers a teacher's request, their own included; the one who looks after the class does.
    await assertFails(updateDoc(doc(as(treasurer), at), { status: "accepted", answer: "", answeredBy: "Teacher", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(owner), at), { status: "accepted", answer: "Cover arranged", answeredBy: "Owner", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(treasurer), at), ask(treasurer, { reason: "Other" })));
  });

  it("lots drawn for places: by those who manage classes, read by everyone in classes, never changed", async () => {
    const draw = (person, extra = {}) => ({ among: ["c1/m:1", "c1/m:2"], order: ["c1/m:2", "c1/m:1"], by: person.email, byEmail: person.email,
      on: "2026-12-20", ...stamp(person), ...extra });
    const at = `organizations/${ORG}/classDraws/d1`;
    await assertFails(setDoc(doc(as(treasurer), at), draw(treasurer)));
    await assertSucceeds(setDoc(doc(as(owner), at), draw(owner)));
    await assertSucceeds(getDoc(doc(as(member), at)));
    await assertFails(setDoc(doc(as(owner), at), draw(owner, { order: ["c1/m:1", "c1/m:2"] })));
    await assertFails(getDoc(doc(as(stranger), at)));
  });

  it("the academic calendar: everyone in classes reads it, only those who manage classes keep it", async () => {
    const entry = (person, extra = {}) => ({ title: "National Day", from: "2026-12-10", to: "", kind: "noClasses", classes: [], note: "",
      ...stamp(person), ...extra });
    const at = `organizations/${ORG}/calendar/e1`;
    await assertSucceeds(setDoc(doc(as(owner), at), entry(owner)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/calendar/e2`), entry(owner, { kind: "party" })));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/calendar/e3`), entry(treasurer)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/calendar/e4`), entry(member)));
    // The student and the teacher read it; someone from outside the organisation does not.
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/calendar`)));
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/calendar`)));
    await assertFails(getDocs(collection(as(stranger), `organizations/${ORG}/calendar`)));
    await assertFails(deleteDoc(doc(as(member), at)));
    await assertSucceeds(deleteDoc(doc(as(owner), at)));
  });

  it("the calendar's draft: only those who manage classes plan it and publish it in one step", async () => {
    const entry = (person, extra = {}) => ({ title: "Final exams", from: "2026-12-10", to: "2026-12-13", kind: "exams", classes: [], note: "",
      ...stamp(person), ...extra });
    const draft = `organizations/${ORG}/calendarDraft`;
    await assertSucceeds(setDoc(doc(as(owner), `${draft}/e1`), entry(owner)));
    await assertSucceeds(setDoc(doc(as(owner), `${draft}/e2`), { removed: true, ...stamp(owner) }));
    await assertFails(setDoc(doc(as(owner), `${draft}/e3`), { removed: true, title: "x", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(treasurer), `${draft}/e4`), entry(treasurer)));
    // Nobody else reads the plan, not the teacher nor the student.
    await assertSucceeds(getDocs(collection(as(owner), draft)));
    await assertFails(getDocs(collection(as(treasurer), draft)));
    await assertFails(getDocs(collection(as(member), draft)));
    // Published: the calendar written and the draft emptied together.
    const odb = as(owner);
    const b = writeBatch(odb);
    b.set(doc(odb, `organizations/${ORG}/calendar/e1`), entry(owner));
    b.delete(doc(odb, `${draft}/e1`));
    b.delete(doc(odb, `${draft}/e2`));
    await assertSucceeds(b.commit());
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/calendar/e1`)));
  });

  it("a guest examiner marks the recitation tests' sheets and sees nothing else of the class", async () => {
    // The former member (an account of the organisation with no part in classes) is chosen as the guest examiner.
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "classes", "recitation"] });
      await setDoc(doc(db, `organizations/${ORG}/accounts/${formerMember.email}`), account(formerMember.email, { permissions: [] }));
      await updateDoc(doc(db, path), { examinerEmails: [formerMember.email] });
      await setDoc(doc(db, `${path}/tests/r1`), test(owner, { how: "recitation", marks: {}, sheets: {} }));
      await setDoc(doc(db, `${path}/tests/t1`), test(owner));
    });
    await assertSucceeds(getDoc(doc(as(formerMember), path)));
    await assertSucceeds(getDoc(doc(as(formerMember), `${path}/roster/current`)));
    await assertSucceeds(getDoc(doc(as(formerMember), `${path}/tests/r1`)));
    await assertFails(getDoc(doc(as(formerMember), `${path}/tests/t1`)));
    await assertFails(getDocs(collection(as(formerMember), `${path}/sessions`)));
    await assertSucceeds(updateDoc(doc(as(formerMember), `${path}/tests/r1`), { "sheets.m:1": { from: 1, to: 3, finished: true }, "marks.m:1": 92, ...stamp(formerMember) }));
    await assertFails(updateDoc(doc(as(formerMember), `${path}/tests/r1`), { released: true, ...stamp(formerMember) }));
    // Teachers keep how much each student has memorised; the examiner reads it; a student does not.
    const ranges = (person) => ({ ranges: { "m:1": { from: 1, to: 7 } }, ...stamp(person) });
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/roster/memorised`), ranges(treasurer)));
    await assertFails(setDoc(doc(as(formerMember), `${path}/roster/memorised`), ranges(formerMember)));
    await assertSucceeds(getDoc(doc(as(formerMember), `${path}/roster/memorised`)));
    await assertFails(getDoc(doc(as(member), `${path}/roster/memorised`)));
    // Without the feature, nothing.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "classes"] }));
    await assertFails(getDoc(doc(as(formerMember), `${path}/tests/r1`)));
  });

  it("a student keeps their own answers until handed in; others' answers are not theirs to read", async () => {
    const mine = `${path}/answers/w1__${member.email}`;
    const answers = (extra = {}) => ({ work: "w1", email: member.email, answers: { q1: ["Paris"] }, handedIn: false, handedInOn: "", ...stamp(member), ...extra });
    await assertSucceeds(getDoc(doc(as(member), mine)));
    await assertSucceeds(setDoc(doc(as(member), mine), answers()));
    await assertSucceeds(setDoc(doc(as(member), mine), answers({ handedIn: true, handedInOn: "2026-12-02" })));
    await assertFails(setDoc(doc(as(member), mine), answers({ answers: { q1: ["Rome"] } })));
    // Not under someone else's name, nor for someone else.
    await assertFails(setDoc(doc(as(member), `${path}/answers/w1__${treasurer.email}`), answers()));
    await assertFails(getDoc(doc(as(formerMember), mine)));
    // The teacher reads them.
    await assertSucceeds(getDoc(doc(as(treasurer), mine)));
  });

  it("marks of a part that needs approval are released only by one who looks after the class", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), path), { plan: { parts: [], approvalParts: ["p1"] } });
    });
    // The teacher saves marks and asks; releasing them is refused; the owner (manages classes) releases them.
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/tests/t1`), test(treasurer, { releaseAsked: true })));
    await assertFails(setDoc(doc(as(treasurer), `${path}/tests/t1`), test(treasurer, { released: true })));
    await assertSucceeds(setDoc(doc(as(owner), `${path}/tests/t1`), test(owner, { released: true })));
    // Once approved, the teacher may still correct the work without taking the release back.
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/tests/t1`), test(treasurer, { released: true, instructions: "Pages 4 to 6" })));
    // Another part's marks the teacher releases as before.
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/tests/t2`), test(treasurer, { part: "p2", released: true })));
  });

  it("a student never reads the list of students, marks being entered, or another's view", async () => {
    await assertFails(getDoc(doc(as(member), `${path}/roster/current`)));
    await assertSucceeds(getDoc(doc(as(treasurer), `${path}/roster/current`)));
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/tests/t1`), test(treasurer)));
    await assertFails(setDoc(doc(as(member), `${path}/tests/t2`), test(member)));
    await assertFails(getDoc(doc(as(member), `${path}/tests/t1`)));
    await assertSucceeds(getDoc(doc(as(member), `${path}/mine/${member.email}`)));
    await assertFails(setDoc(doc(as(member), `${path}/mine/${member.email}`), { email: member.email, org: ORG, marks: { t1: { mark: 20 } }, ...stamp(member) }));
    await assertFails(getDoc(doc(as(member), `${path}/mine/${treasurer.email}`)));
    // A teacher keeps a student's view up, but only those who look after the class make one.
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/mine/${member.email}`), { email: member.email, org: ORG, marks: {}, ...stamp(treasurer) }, { merge: true }));
    await assertFails(setDoc(doc(as(treasurer), `${path}/mine/${stranger.email}`), { email: stranger.email, org: ORG, ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), `${path}/mine/${stranger.email}`), { email: stranger.email, org: ORG, ...stamp(owner) }));
  });

  it("those who only view classes see released marks unless the class lets them see all", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `${path}/tests/t1`), test(treasurer));
      await setDoc(doc(c.firestore(), `${path}/tests/t2`), test(treasurer, { released: true }));
    });
    await assertFails(getDocs(collection(as(formerMember), `${path}/tests`)));
    await assertFails(getDoc(doc(as(formerMember), `${path}/tests/t1`)));
    await assertSucceeds(getDoc(doc(as(formerMember), `${path}/tests/t2`)));
    await assertSucceeds(getDocs(query(collection(as(formerMember), `${path}/tests`), where("released", "==", true))));
  });

  it("a teacher releases report cards only when the class does not need approval", async () => {
    const release = { reportsReleased: true, reportsReleasedOn: "2026-11-17", reportsApprovedBy: "", ...stamp(treasurer) };
    await assertFails(updateDoc(doc(as(treasurer), path), release));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { reportsNeedApproval: false }));
    await assertSucceeds(updateDoc(doc(as(treasurer), path), release));
    await assertFails(updateDoc(doc(as(treasurer), path), { name: "Mine now", ...stamp(treasurer) }));
  });

  it("a teacher changes the class's online link and nothing else that way", async () => {
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { onlineLink: "https://meet.google.com/abc-defg-hij", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), path), { onlineLink: "https://zoom.us/j/1", name: "Mine now", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(member), path), { onlineLink: "https://zoom.us/j/1", ...stamp(member) }));
  });

  it("a committee that runs a class sees it, and looks after it when the class says so", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { name: "Education committee", emails: [formerMember.email], monitors: [],
        reach: [], permissions: [] });
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${formerMember.email}`), { permissions: [] });
      await updateDoc(doc(c.firestore(), path), { runBy: "edu", committeeKeeps: false });
    });
    await assertSucceeds(getDocs(query(collection(as(formerMember), `organizations/${ORG}/classes`), where("runBy", "==", "edu"))));
    await assertFails(setDoc(doc(as(formerMember), `${path}/sessions/s1`), session(formerMember)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { committeeKeeps: true }));
    await assertSucceeds(setDoc(doc(as(formerMember), `${path}/sessions/s1`), session(formerMember)));
  });

  it("one chosen to mark the teachers' attendance marks only that", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), path), { teacherAttendance: true, markerEmails: [member.email] });
      await setDoc(doc(c.firestore(), `${path}/sessions/s1`), session(treasurer, { present: ["m:1"] }));
    });
    await assertSucceeds(updateDoc(doc(as(member), `${path}/sessions/s1`), { teachersPresent: ["e:t"], ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `${path}/sessions/s1`), { present: [], ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), `${path}/sessions/s2`), session(member, { teachersPresent: ["e:t"] })));
    await assertFails(setDoc(doc(as(member), `${path}/sessions/s3`), session(member, { present: ["m:1"] })));
    // On leave and absent too (owner, 2026-12-07).
    await assertSucceeds(updateDoc(doc(as(member), `${path}/sessions/s1`), { teachersPresent: [], teachersExcused: ["e:t"], teachersAbsent: ["e:u"],
      ...stamp(member) }));
  });

  it("a teacher never marks the teachers' attendance, their own included, unless chosen to", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), path), { teacherAttendance: true, markerEmails: [member.email] });
      await setDoc(doc(c.firestore(), `${path}/sessions/s1`), session(treasurer, { teachersAbsent: ["e:t"] }));
    });
    // Their students' marks, yes; the teachers' marks, no.
    await assertSucceeds(updateDoc(doc(as(treasurer), `${path}/sessions/s1`), { present: ["m:1"], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), `${path}/sessions/s1`), { teachersAbsent: [], teachersPresent: ["e:t"], ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/sessions/s2`), session(treasurer, { present: ["m:1"] })));
    await assertFails(setDoc(doc(as(treasurer), `${path}/sessions/s3`), session(treasurer, { teachersPresent: ["e:t"] })));
    // Chosen to mark it, they may.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), path), { markerEmails: [treasurer.email] }));
    await assertSucceeds(updateDoc(doc(as(treasurer), `${path}/sessions/s1`), { teachersAbsent: [], teachersPresent: ["e:t"], ...stamp(treasurer) }));
  });

  it("who marked the teachers is only ever oneself", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), path), { teacherAttendance: true, markerEmails: [member.email] });
      await setDoc(doc(c.firestore(), `${path}/sessions/s1`), session(treasurer, { teachersPresent: ["e:t"], teachersMarkedBy: "someone@x.mv", teachersMarkedAt: 1 }));
    });
    // Signed with their own email, yes; with another's, no; changing only who marked it, no.
    await assertSucceeds(updateDoc(doc(as(member), `${path}/sessions/s1`), { teachersPresent: [], teachersAbsent: ["e:t"],
      teachersMarkedBy: member.email, teachersMarkedAt: 2, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `${path}/sessions/s1`), { teachersAbsent: [], teachersPresent: ["e:t"],
      teachersMarkedBy: "someone@x.mv", teachersMarkedAt: 3, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(treasurer), `${path}/sessions/s1`), { teachersMarkedBy: "someone@x.mv", ...stamp(treasurer) }));
    // The teacher saving their students' day keeps who marked the teachers as it was.
    await assertSucceeds(updateDoc(doc(as(treasurer), `${path}/sessions/s1`), { present: ["m:1"], ...stamp(treasurer) }));
    await assertFails(setDoc(doc(as(member), `${path}/sessions/s9`), session(member, { teachersOnly: true, teachersPresent: ["e:t"],
      teachersMarkedBy: "someone@x.mv" })));
  });
});

describe("policies", () => {
  // The platform gave this organisation the feature (a feature added later is off until given).
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`),
      { features: ["people", "activities", "meetings", "finance", "reports", "policies"] }));
  });
  const policy = { title: "Rules of the society", about: "", ackRequired: true, version: 1, text: "1. One\n2. Two",
    effectiveOn: "2026-11-12", approvedBy: "", reviewOn: "", publishedOn: "2026-11-12", publishedByName: "Owner" };
  const path = `organizations/${ORG}/policies/p1`;
  const ack = (person, version) => ({ email: person.email, name: "Someone", version, on: "2026-11-12", at: serverTimestamp() });

  it("class and quiz rules are kept by those who make them, who reach no other policy (owner, 2027-01-01)", async () => {
    const giveTo = (email, permissions) => env.withSecurityRulesDisabled((c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`),
      { features: ["people", "activities", "meetings", "finance", "reports", "policies", "classes", "quizzes"] }));
    await giveTo(member.email, ["policies.class"]);
    await giveTo(treasurer.email, ["quizzes.manage"]);
    const draft = { ...policy, version: 0, text: "" };
    const classRule = `organizations/${ORG}/policies/cr`;
    // A class rule, made by one given class rules alone; read by them before it is published.
    await assertSucceeds(setDoc(doc(as(member), classRule), { ...draft, area: "classes", classes: ["c1"], ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(member), classRule)));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/policies`), where("area", "==", "classes"))));
    await assertSucceeds(setDoc(doc(as(member), `${classRule}/draft/current`), { text: "1. Tests 30%", ...stamp(member) }));
    // It stays a class rule, for at least one class.
    await assertFails(updateDoc(doc(as(member), classRule), { area: "", classes: [], ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/policies/cr2`), { ...draft, area: "classes", classes: [], ...stamp(member) }));
    // No other policy: not made, not read before it is published.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/policies/general`), { ...draft, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/policies/general`), { ...draft, ...stamp(owner) }));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/policies/general`)));
    // Managing quizzes makes quiz rules, never class rules.
    const quizRule = `organizations/${ORG}/policies/qr`;
    await assertSucceeds(setDoc(doc(as(treasurer), quizRule), { ...draft, area: "quizzes", quizzes: ["q1"], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), classRule), { title: "Changed", ...stamp(treasurer) }));
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/policies/qr2`), { ...draft, area: "quizzes", quizzes: ["q1"], classes: ["c1"], ...stamp(treasurer) }));
    // Those who manage policies keep them all.
    await assertSucceeds(updateDoc(doc(as(owner), classRule), { title: "Class rules", ...stamp(owner) }));
  });

  it("those who manage policies write them; everyone reads what is published; a policy not published yet only they see", async () => {
    // Made unpublished, then published with its first version kept (auditor, round 4: never published at creation).
    await assertFails(setDoc(doc(as(owner), path), { ...policy, ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), path), { ...policy, version: 0, text: "", ...stamp(owner) }));
    const odb = as(owner);
    const pb = writeBatch(odb);
    pb.set(doc(odb, path), { ...policy, ...stamp(owner) });
    pb.set(doc(odb, `${path}/versions/1`), { version: 1, text: policy.text, ...stamp(owner) });
    await assertSucceeds(pb.commit());
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/policies/p2`), { ...policy, version: 0, text: "", ...stamp(member) }));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/policies/p3`), { ...policy, title: "", ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDoc(doc(as(stranger), path)));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/policies/p4`), { ...policy, version: 0, text: "", ...stamp(owner) }));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/policies/p4`)));
    await assertSucceeds(getDoc(doc(as(owner), `organizations/${ORG}/policies/p4`)));
    // Members list only the published ones, as the app asks.
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/policies`), where("version", ">", 0))));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/policies`)));
  });

  it("the draft is seen only by those who manage; versions are kept and never changed", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), policy));
    await assertSucceeds(setDoc(doc(as(owner), `${path}/draft/current`), { text: "1. One changed", changedOn: "2026-11-12", changedByName: "Owner",
      email: owner.email, ...stamp(owner) }));
    await assertFails(getDoc(doc(as(member), `${path}/draft/current`)));
    await assertFails(setDoc(doc(as(member), `${path}/draft/current`), { text: "x" }));
    const version = { version: 1, text: "1. One", effectiveOn: "2026-11-12", approvedBy: "", publishedOn: "2026-11-12" };
    await assertSucceeds(setDoc(doc(as(owner), `${path}/versions/1`), { ...version, ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), `${path}/versions/1`)));
    await assertFails(setDoc(doc(as(owner), `${path}/versions/1`), { ...version, text: "changed", ...stamp(owner) }));
    await assertFails(setDoc(doc(as(member), `${path}/versions/2`), { ...version, version: 2, ...stamp(member) }));
  });

  it("those given the drafts read a policy not published yet and its draft, and change neither (owner, 2026-12-12)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/policies/p5`), { ...policy, version: 0, text: "" });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/policies/p5/draft/current`), { text: "1. New", changedOn: "2026-12-12" });
      await updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["policies.drafts"] });
    });
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/policies/p5`)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/policies`)));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/policies/p5/draft/current`)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/policies/p5/draft/current`), { text: "changed", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/policies/p5`), { title: "Changed", ...stamp(member) }));
    // Others still do not.
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/policies/p5/draft/current`)));
  });

  it("a policy open for comments: those asked read it and its draft and comment; others do not; closing ends it (owner, 2026-12-13)", async () => {
    const p6 = `organizations/${ORG}/policies/p6`;
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/cmt`), { name: "Policy committee", emails: [member.email], closed: false });
      await setDoc(doc(db, p6), { ...policy, version: 0, text: "", commentsEveryone: false, commentsGroups: ["cmt"] });
      await setDoc(doc(db, `${p6}/draft/current`), { text: "1. New", changedOn: "2026-12-13" });
      await setDoc(doc(db, `organizations/${ORG}/groups/cmt/policyComments/p6`), { title: policy.title });
    });
    const comment = (person, extra = {}) => ({ text: "Point 1 is unclear", part: "1.", replyTo: "", byEmail: person.email, byName: "Someone",
      at: serverTimestamp(), ...extra });
    // In the committee asked: reads the policy, its draft, the comments and where it is found; comments as themselves only.
    await assertSucceeds(getDoc(doc(as(member), p6)));
    await assertSucceeds(getDoc(doc(as(member), `${p6}/draft/current`)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/groups/cmt/policyComments`)));
    await assertSucceeds(setDoc(doc(as(member), `${p6}/comments/c1`), comment(member)));
    await assertFails(setDoc(doc(as(member), `${p6}/comments/c2`), comment(treasurer)));
    await assertFails(setDoc(doc(as(member), `${p6}/comments/c3`), comment(member, { text: "" })));
    await assertSucceeds(getDocs(collection(as(member), `${p6}/comments`)));
    // Changes only the words of their own, and says when.
    await assertSucceeds(updateDoc(doc(as(member), `${p6}/comments/c1`), { text: "Point 1.2 is unclear", changedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(member), `${p6}/comments/c1`), { byName: "Another", changedAt: serverTimestamp() }));
    // Not asked: reads and writes nothing of it.
    await assertFails(getDoc(doc(as(treasurer), p6)));
    await assertFails(getDoc(doc(as(treasurer), `${p6}/draft/current`)));
    await assertFails(getDocs(collection(as(treasurer), `${p6}/comments`)));
    await assertFails(setDoc(doc(as(treasurer), `${p6}/comments/c4`), comment(treasurer)));
    await assertFails(getDocs(collection(as(treasurer), `organizations/${ORG}/groups/cmt/policyComments`)));
    await assertFails(updateDoc(doc(as(treasurer), `${p6}/comments/c1`), { text: "x", changedAt: serverTimestamp() }));
    // Only those who manage policies open it (to at most 3 committees) and write where it is found.
    await assertFails(updateDoc(doc(as(member), p6), { commentsEveryone: true, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/policyComments/p6`), { title: "x" }));
    await assertFails(updateDoc(doc(as(owner), p6), { commentsGroups: ["a", "b", "c", "d"], ...stamp(owner) }));
    // Open for every member: anyone in the organisation comments; the list for all is read by members.
    await assertSucceeds(updateDoc(doc(as(owner), p6), { commentsEveryone: true, commentsGroups: [], ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/policyComments/p6`), { title: policy.title }));
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/policyComments`)));
    await assertSucceeds(setDoc(doc(as(treasurer), `${p6}/comments/c5`), comment(treasurer, { replyTo: "c1", part: "" })));
    await assertFails(getDocs(collection(as(stranger), `organizations/${ORG}/policyComments`)));
    // Closed: those asked no longer read or comment; those who manage still read the comments and take any off.
    await assertSucceeds(updateDoc(doc(as(owner), p6), { commentsEveryone: false, commentsGroups: [], ...stamp(owner) }));
    await assertFails(getDoc(doc(as(member), p6)));
    await assertFails(setDoc(doc(as(member), `${p6}/comments/c6`), comment(member)));
    await assertSucceeds(getDocs(collection(as(owner), `${p6}/comments`)));
    await assertSucceeds(deleteDoc(doc(as(owner), `${p6}/comments/c5`)));
    // One's own comment can be taken off even after closing.
    await assertSucceeds(deleteDoc(doc(as(member), `${p6}/comments/c1`)));
  });

  it("each member confirms only for themselves, and only the version in force; only those who manage see everyone's", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), policy));
    await assertSucceeds(setDoc(doc(as(member), `${path}/acks/${member.email}`), ack(member, 1)));
    await assertFails(setDoc(doc(as(member), `${path}/acks/${treasurer.email}`), ack(treasurer, 1)));
    await assertFails(setDoc(doc(as(treasurer), `${path}/acks/${treasurer.email}`), ack(treasurer, 2)));
    await assertSucceeds(getDoc(doc(as(member), `${path}/acks/${member.email}`)));
    await assertFails(getDoc(doc(as(treasurer), `${path}/acks/${member.email}`)));
    await assertFails(getDocs(collection(as(member), `${path}/acks`)));
    await assertSucceeds(getDocs(collection(as(owner), `${path}/acks`)));
  });

  it("without policies turned on, members read none", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), path), policy);
      await updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people"] });
    });
    await assertFails(getDoc(doc(as(member), path)));
  });
});

describe("notes", () => {
  // The platform gave this organisation the feature (a feature added later is off until given).
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`),
      { features: ["people", "activities", "meetings", "finance", "reports", "notes"] }));
  });
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  const note = (person) => ({ title: "Ideas", text: "Ask the council for a hall", author: person.email, authorName: "Someone",
    meetingGroup: "", meetingId: "", meetingName: "", writtenOn: "2026-11-12", changedOn: "", ...stamp(person) });

  it("my notes are seen and changed only by me, not even by an owner", async () => {
    const path = `organizations/${ORG}/myNotes/n1`;
    await assertSucceeds(setDoc(doc(as(member), path), note(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/myNotes/n2`), note(treasurer)));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDoc(doc(as(owner), path)));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/myNotes`), where("author", "==", member.email))));
    await assertFails(getDocs(collection(as(owner), `organizations/${ORG}/myNotes`)));
    await assertFails(updateDoc(doc(as(owner), path), { text: "changed", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(owner), path)));
    // A note is never empty, and stays its writer's.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/myNotes/n3`), { ...note(member), title: "", text: "" }));
    await assertFails(updateDoc(doc(as(member), path), { author: owner.email, ...stamp(member) }));
    await assertSucceeds(deleteDoc(doc(as(member), path)));
  });

  it("a group's notes are read and changed by everyone in the group, removed only by their writer", async () => {
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `organizations/${ORG}/groups/board`),
      group("Board", { emails: [member.email, treasurer.email] })));
    const path = `organizations/${ORG}/groups/board/notes/n1`;
    await assertSucceeds(setDoc(doc(as(member), path), note(member)));
    await assertSucceeds(getDoc(doc(as(treasurer), path)));
    await assertFails(getDoc(doc(as(owner), path)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/groups/board/notes/n2`), note(owner)));
    // Teamwork: another in the group changes it, the writer staying who wrote it; someone outside cannot.
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { text: "changed", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), path), { author: treasurer.email, ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(owner), path), { text: "changed again", ...stamp(owner) }));
    await assertFails(deleteDoc(doc(as(treasurer), path)));
    // Each change kept with who made it, only as themselves, never changed afterwards.
    const change = { byEmail: treasurer.email, byName: "Treasurer", on: "2026-12-05", before: "a", after: "b", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/changes/c1`), change));
    await assertFails(setDoc(doc(as(treasurer), `${path}/changes/c2`), { ...change, byEmail: member.email }));
    await assertFails(setDoc(doc(as(owner), `${path}/changes/c3`), { ...change, byEmail: owner.email }));
    await assertFails(updateDoc(doc(as(treasurer), `${path}/changes/c1`), { after: "c" }));
    await assertSucceeds(getDoc(doc(as(member), `${path}/changes/c1`)));
    // Who has seen it: each marks their own once, as themselves; everyone in the group reads who and when.
    const seen = { name: "Treasurer", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(treasurer), `${path}/reads/${treasurer.email}`), seen));
    await assertFails(setDoc(doc(as(treasurer), `${path}/reads/${member.email}`), seen));
    await assertFails(setDoc(doc(as(owner), `${path}/reads/${owner.email}`), { ...seen, name: "Owner" }));
    await assertFails(setDoc(doc(as(treasurer), `${path}/reads/${treasurer.email}`), { ...seen, name: "Changed" }));
    await assertFails(setDoc(doc(as(member), `${path}/reads/${member.email}`), { ...seen, name: "Member", extra: 1 }));
    await assertSucceeds(getDocs(collection(as(member), `${path}/reads`)));
    await assertFails(getDocs(collection(as(owner), `${path}/reads`)));
    await assertSucceeds(deleteDoc(doc(as(member), path)));
  });

  it("with notices on, a group's quiet posts are posted, changed and taken down as its notices are (owner, 2026-12-13)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "notes", "notices"] });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`),
        group("Education", { emails: [member.email, treasurer.email], chairEmails: [treasurer.email] }));
    });
    // Chairs post (the default): the chair writes one; another in the group does not, yet still reads and changes it.
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/notes/n1`), note(treasurer)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n2`), note(member)));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1`)));
    // Everyone in it posts: then anyone in the group writes one.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { postersAll: true }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n3`), note(member)));
    // Changed as its notices are: the writer and the chairs; anyone in it once the group lets everyone change them.
    const changed = (p) => ({ text: "Changed", ...stamp(p) });
    const log = (p) => ({ byEmail: p.email, byName: "Someone", on: "2026-12-13", before: "a", after: "b", at: serverTimestamp() });
    await assertSucceeds(updateDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/notes/n3`), changed(treasurer)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { postersAll: false }));
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1`), changed(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1/changes/c1`), log(member)));
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/groups/edu`), { noticesChangedByAll: true }));
    await assertSucceeds(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1`), changed(member)));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1/changes/c1`), log(member)));
    // Taken down by its writer or a chair, never by another in the group.
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/groups/edu/notes/n1`)));
    await assertSucceeds(deleteDoc(doc(as(treasurer), `organizations/${ORG}/groups/edu/notes/n3`)));
  });

  it("a committee's note about a joint meeting kept by another committee stays the committee's own (owner and reviewer, 2026-12-27)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/hingaa`), group("Hingaa committee", { emails: [member.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/hingaa/meetings/j1`), { date: "2026-12-21", present: [], decisions: [], jointWith: ["edu"] });
    });
    const path = `organizations/${ORG}/groups/edu/notes/jn1`;
    // Written in the education committee's notes, for the meeting the Hingaa committee keeps.
    await assertSucceeds(setDoc(doc(as(treasurer), path), { ...note(treasurer), meetingGroup: "hingaa", meetingId: "j1", meetingName: "21 Dec 2026" }));
    // The committee keeping the meeting never reads it, nor the owner outside the committee, nor another organisation.
    await assertFails(getDoc(doc(as(member), path)));
    await assertFails(getDoc(doc(as(owner), path)));
    await assertFails(getDoc(doc(as(stranger), path)));
    await assertSucceeds(getDoc(doc(as(treasurer), path)));
  });

  it("without notes turned on, nobody writes new ones", async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people"] }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/myNotes/n1`), note(member)));
  });
});

describe("annual report", () => {
  it("those who see reports read them, those who make them write, nobody deletes", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["reports.view"] });
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["reports.view", "reports.edit"] });
    });
    const path = `organizations/${ORG}/annualReports/2026`;
    const report = (p) => ({ year: "2026", sections: [{ id: "s1", title: "About", kind: "written", help: "" }], texts: {}, done: [], ...stamp(p) });
    await assertFails(setDoc(doc(as(member), path), report(member)));
    await assertSucceeds(setDoc(doc(as(treasurer), path), report(treasurer)));
    await assertSucceeds(getDoc(doc(as(member), path)));
    await assertFails(getDoc(doc(as(stranger), path)));
    await assertSucceeds(setDoc(doc(as(treasurer), path), { texts: { s1: "We grew." }, ...stamp(treasurer) }, { merge: true }));
    // What goes in each section, chosen before filling, saved with the report.
    await assertSucceeds(updateDoc(doc(as(treasurer), path), { "choices.s1": { categories: [{ id: "c1", name: "Education" }], placed: { "a:x": "c1" } }, ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(member), path), { "choices.s1": { placed: {} }, ...stamp(member) }));
    await assertFails(deleteDoc(doc(as(treasurer), path)));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/settings/reportFormat`), { sections: [], ...stamp(treasurer) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/reportFormat`), { sections: [], ...stamp(member) }));
  });
});

describe("people in the organisation's own roles", () => {
  it("a member student is in Students under their member record, added by one who manages classes; Students then sees their answers (owner, 2026-12-30)", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "classes", "meetings"] });
      await setDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), account(member.email, { permissions: ["classes.manage"] }));
      await setDoc(doc(db, `organizations/${ORG}/accounts/${treasurer.email}`), account(treasurer.email,
        { permissions: ["people.view", "people.role.students.view", "people.role.students.edit"] }));
      await setDoc(doc(db, `organizations/${ORG}/people/mem1`), { name: "Ali", status: "current" });
      await setDoc(doc(db, `organizations/${ORG}/personDetails/mem1`), { values: { blood: "O+" }, readers: ["people.view", "people.edit"],
        editors: ["people.edit"], sensitiveReaders: ["people.sensitive"] });
    });
    const student = { name: "Ali", status: "current", member: true, since: "2026-12-30", until: "", values: {}, ...stamp(member) };
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/roleMembers/students/people/mem1`), student));
    // One who manages classes never shows a member's answers to Students; one who may change Students does.
    const joining = (who) => ({ values: { blood: "O+" }, readers: ["people.view", "people.edit", "people.role.students.view", "people.role.students.edit",
      "people.role.students.sensitive"], editors: ["people.edit", "people.role.students.edit"],
      sensitiveReaders: ["people.sensitive", "people.role.students.sensitive"], joining: "students", ...stamp(who) });
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/personDetails/mem1`), joining(member)));
    await assertSucceeds(setDoc(doc(as(treasurer), `organizations/${ORG}/personDetails/mem1`), joining(treasurer)));
    // One who manages classes changes nothing else of them in Students.
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/roleMembers/students/people/mem1`), { status: "former", ...stamp(member) }));
  });

  const VOL = "rvol1";
  const SERVED = "rserved1";
  const path = (role, id) => `organizations/${ORG}/roleMembers/${role}/people/${id}`;
  const person = (who, extra = {}) => ({ name: "Hassan", status: "current", member: false, since: "2026-12-01", until: "", values: {}, ...stamp(who), ...extra });
  const give = (permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions }));
  const seed = () => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, path(VOL, "v1")), { name: "Mariyam", status: "current", member: false, values: {}, updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, path(SERVED, "s1")), { name: "Ali", status: "current", member: false, values: {}, updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, path(VOL, "p1")), { name: "Aminath", status: "current", member: true, values: {}, updatedBy: "seed", updatedAt: new Date() });
  });

  it("someone given a role's permission sees that role's people, and not another role's or the members", async () => {
    await seed();
    await give([`people.role.${VOL}.view`]);
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/roleMembers/${VOL}/people`)));
    await assertSucceeds(getDoc(doc(as(member), path(VOL, "v1"))));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/roleMembers/${SERVED}/people`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/people`)));
  });

  it("groups by answers are made by those who set up members; changing people is not enough", async () => {
    const groups = `organizations/${ORG}/settings/answerGroups`;
    await give(["people.list", "people.view", "people.edit"]);
    await assertFails(setDoc(doc(as(member), groups), { groups: [], ...stamp(member) }));
    await give(["people.list", "people.view", "people.setup"]);
    await assertSucceeds(setDoc(doc(as(member), groups), { groups: [{ id: "a1", name: "Blind people", base: "@members", who: "current", conditions: [] }], ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(member), groups)));
  });

  it("records said not to be one person are kept by those who change people; others may not", async () => {
    const apart = `organizations/${ORG}/settings/peopleApart`;
    await give(["people.list", "people.view"]);
    await assertFails(setDoc(doc(as(member), apart), { pairs: ["a|b"], ...stamp(member) }));
    await give(["people.list", "people.view", "people.edit"]);
    await assertSucceeds(setDoc(doc(as(member), apart), { pairs: ["a|b"], ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), apart), { pairs: "a|b", ...stamp(member) }));
  });

  it("seeing members does not show the people of other roles", async () => {
    await seed();
    await give(["people.list", "people.view", "people.edit"]);
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/roleMembers/${VOL}/people`)));
  });

  it("only those who add and change a role's people add, change or remove them; seeing is not enough", async () => {
    await seed();
    await give([`people.role.${VOL}.view`]);
    await assertFails(setDoc(doc(as(member), path(VOL, "v2")), person(member)));
    await give([`people.role.${VOL}.edit`]);
    await assertSucceeds(setDoc(doc(as(member), path(VOL, "v2")), person(member)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/roleMembers/${VOL}/people`)));
    await assertSucceeds(setDoc(doc(as(member), path(VOL, "v2")), person(member, { status: "former", until: "2026-12-31" })));
    await assertSucceeds(deleteDoc(doc(as(member), path(VOL, "v2"))));
    await assertFails(setDoc(doc(as(member), path(SERVED, "s2")), person(member)));
  });

  it("a record needs a name, a known status and whether the person is a member", async () => {
    await give([`people.role.${VOL}.edit`]);
    await assertFails(setDoc(doc(as(member), path(VOL, "v3")), person(member, { name: "" })));
    await assertFails(setDoc(doc(as(member), path(VOL, "v3")), person(member, { status: "active" })));
    await assertFails(setDoc(doc(as(member), path(VOL, "v3")), { name: "Hassan", status: "current", values: {}, ...stamp(member) }));
  });

  it("whoever changes members keeps a member's name in step in their roles, and nothing else", async () => {
    await seed();
    await give(["people.list", "people.view", "people.edit"]);
    await assertSucceeds(updateDoc(doc(as(member), path(VOL, "p1")), { name: "Aminath Ali", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), path(VOL, "p1")), { status: "former", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), path(VOL, "p1")), { values: { f1: "x" }, ...stamp(member) }));
  });

  it("whoever records activities adds guests, and whoever records money adds those paid or paying, each only to their own group", async () => {
    await give(["activities.edit"]);
    await assertSucceeds(setDoc(doc(as(member), path("guests", "g1")), person(member)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/roleMembers/guests/people`)));
    await assertFails(setDoc(doc(as(member), path("payees", "c1")), person(member)));
    await assertFails(setDoc(doc(as(member), path(VOL, "v5")), person(member)));
    // Changing or removing them stays with People.
    await assertFails(setDoc(doc(as(member), path("guests", "g1")), person(member, { name: "Other" })));
    await assertFails(deleteDoc(doc(as(member), path("guests", "g1"))));
    await give(["finance.record", "finance.view"]);
    await assertSucceeds(setDoc(doc(as(member), path("payees", "c1")), person(member)));
    await assertFails(setDoc(doc(as(member), path("guests", "g2")), person(member)));
  });

  it("whoever records money takes out of Paid or paying someone held there only as a name, never one with details, a member, or a guest", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      const stamp = { updatedBy: "seed", updatedAt: new Date() };
      const name = (n, member = false) => ({ name: n, status: "current", member, since: "", until: "", values: {}, ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/shop`), name("Seagull Cafe"));
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/kept`), name("Hawwa Leeshaa"));
      await setDoc(doc(db, `organizations/${ORG}/personDetails/kept`), { name: "Hawwa Leeshaa", values: {}, readers: [], editors: [], sensitiveReaders: [], ...stamp });
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/p1`), name("Aminath", true));
      await setDoc(doc(db, `organizations/${ORG}/roleMembers/guests/people/g1`), name("Ali"));
      await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record"] });
    });
    const db = as(member);
    await assertFails(deleteDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/kept`)));
    await assertFails(deleteDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/p1`)));
    await assertFails(deleteDoc(doc(db, `organizations/${ORG}/roleMembers/guests/people/g1`)));
    await assertSucceeds(deleteDoc(doc(db, `organizations/${ORG}/roleMembers/payees/people/shop`)));
  });

  it("the owner sees and changes every role's people", async () => {
    await seed();
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/roleMembers/${SERVED}/people`)));
    await assertSucceeds(setDoc(doc(as(owner), path(SERVED, "s3")), person(owner)));
  });

  it("the roles and their questions are set up by those who set up members; every member reads them", async () => {
    const roles = { roles: [{ id: VOL, name: "Volunteers", on: true }] };
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/roles`), { ...roles, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/roleForm_${VOL}`), { fields: [], ...stamp(member) }));
    await give(["org.manage"]);
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/roles`), { ...roles, ...stamp(member) }));
    await give(["people.setup", "people.list"]);
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/roles`), { ...roles, ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/roleForm_${VOL}`), { fields: [], ...stamp(member) }));
    await give([]);
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/settings/roles`)));
  });

  it("which group People opens on is chosen by those who set up people, not by those who manage the organisation", async () => {
    const view = { opensOn: "@members" };
    await give(["org.manage"]);
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/settings/peopleView`), { ...view, ...stamp(member) }));
    await give(["people.setup", "people.list"]);
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/settings/peopleView`), { ...view, ...stamp(member) }));
    await give([]);
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/settings/peopleView`)));
  });
});

describe("a person's answers, kept once and seen through any of their groups", () => {
  const path = (id) => `organizations/${ORG}/personDetails/${id}`;
  const VOLV = "people.role.rvol.view";
  const VOLE = "people.role.rvol.edit";
  const give = (permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions }));
  const seed = () => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, path("v1")), { values: { q1: "7771234" }, readers: [VOLV, VOLE], editors: [VOLE], sensitiveReaders: ["people.role.rvol.sensitive"], updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, path("p1")), { values: { q1: "7770000" }, readers: ["people.view", "people.edit", VOLV, VOLE], editors: ["people.edit", VOLE], updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, path("s1")), { values: {}, readers: ["people.role.rserved.view"], editors: [], updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `${path("v1")}/sensitive/answers`), { values: { q9: "yes" }, updatedBy: "seed", updatedAt: new Date() });
  });

  it("someone who sees one of the person's groups reads their answers; others do not", async () => {
    await seed();
    await give([VOLV]);
    await assertSucceeds(getDoc(doc(as(member), path("v1"))));
    await assertSucceeds(getDoc(doc(as(member), path("p1"))));
    await assertFails(getDoc(doc(as(member), path("s1"))));
    await give(["people.view"]);
    await assertSucceeds(getDoc(doc(as(member), path("p1"))));
    await assertFails(getDoc(doc(as(member), path("v1"))));
  });

  it("a group's answers are listed by asking for that group", async () => {
    await seed();
    await give([VOLV]);
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/personDetails`), where("readers", "array-contains", VOLV))));
    await assertFails(getDocs(query(collection(as(member), `organizations/${ORG}/personDetails`), where("readers", "array-contains", "people.view"))));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/personDetails`)));
  });

  it("only those who change one of the person's groups change their answers, and keep themselves among the editors", async () => {
    await seed();
    const after = (extra) => ({ values: { q1: "7779999" }, readers: [VOLV, VOLE], editors: [VOLE], ...stamp(member), ...extra });
    await give([VOLV]);
    await assertFails(setDoc(doc(as(member), path("v1")), after()));
    await give([VOLE]);
    await assertSucceeds(setDoc(doc(as(member), path("v1")), after()));
    await assertFails(setDoc(doc(as(member), path("v1")), after({ editors: ["people.edit"], readers: ["people.edit"] })));
    // Someone not in the writer's group yet (a member, say): no record of answers is started for them.
    await assertFails(setDoc(doc(as(member), path("v2")), after()));
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/roleMembers/rvol/people/v2`), { name: "Ali", status: "current", member: false, values: {}, updatedBy: "seed", updatedAt: new Date() });
    });
    // Editors are always readers too.
    await assertFails(setDoc(doc(as(member), path("v2")), after({ readers: [VOLV] })));
    await assertSucceeds(setDoc(doc(as(member), path("v2")), after()));
    // Added to the group and answered in one step, as the app does: allowed.
    const db = as(member);
    const batch = writeBatch(db);
    batch.set(doc(db, `organizations/${ORG}/roleMembers/rvol/people/v3`), { name: "Hawwa", status: "current", member: false, values: {}, ...stamp(member) });
    batch.set(doc(db, path("v3")), after());
    await assertSucceeds(batch.commit());
  });

  it("sensitive answers need the sensitive permission of one of the person's own groups", async () => {
    await seed();
    const VOLS = "people.role.rvol.sensitive";
    await give([VOLV]);
    await assertFails(getDoc(doc(as(member), `${path("v1")}/sensitive/answers`)));
    // Members' sensitive permission does not show a volunteer's sensitive answers.
    await give([VOLV, "people.sensitive"]);
    await assertFails(getDoc(doc(as(member), `${path("v1")}/sensitive/answers`)));
    await give([VOLV, VOLS]);
    await assertSucceeds(getDoc(doc(as(member), `${path("v1")}/sensitive/answers`)));
    await assertFails(setDoc(doc(as(member), `${path("v1")}/sensitive/answers`), { values: { q9: "no" }, ...stamp(member) }));
    await give([VOLE, VOLS]);
    await assertSucceeds(setDoc(doc(as(member), `${path("v1")}/sensitive/answers`), { values: { q9: "no" }, ...stamp(member) }));
  });

  it("whoever adds someone to their group joins that group to the person's answers, and nothing more", async () => {
    await seed();
    // p1 is a member (in people/) and a volunteer; s1 is someone the organisation serves, now added to Volunteers.
    await env.withSecurityRulesDisabled(async (c) => {
      await setDoc(doc(c.firestore(), `organizations/${ORG}/roleMembers/rvol/people/s1`), { name: "Ali", status: "current", member: false, values: {}, updatedBy: "seed", updatedAt: new Date() });
    });
    const joined = (extra) => ({ values: {}, readers: ["people.role.rserved.view", VOLV, VOLE], editors: [VOLE],
      sensitiveReaders: ["people.role.rvol.sensitive"], joining: "rvol", ...stamp(member), ...extra });
    await give([VOLE]);
    await assertFails(getDoc(doc(as(member), path("s1"))));
    // Taking another group's place away, changing an answer, or adding another group's permission: refused.
    await assertFails(setDoc(doc(as(member), path("s1")), joined({ readers: [VOLV, VOLE] })));
    await assertFails(setDoc(doc(as(member), path("s1")), joined({ values: { q1: "x" } })));
    await assertFails(setDoc(doc(as(member), path("s1")), joined({ readers: ["people.role.rserved.view", VOLV, VOLE, "people.view"] })));
    await assertSucceeds(setDoc(doc(as(member), path("s1")), joined()));
    await assertSucceeds(getDoc(doc(as(member), path("s1"))));
    // Not in that group: refused (v1 is not a member).
    await give(["people.edit", "people.view"]);
    await assertFails(setDoc(doc(as(member), path("v1")), { values: { q1: "7771234" }, readers: [VOLV, VOLE, "people.view", "people.edit"],
      editors: [VOLE, "people.edit"], sensitiveReaders: ["people.role.rvol.sensitive"], joining: "@members", ...stamp(member) }));
  });

  it("joining two records: written once by someone who changes the kept person's details, read by every member", async () => {
    await seed();
    const j = (from, into) => doc(as(member), `organizations/${ORG}/joinedPeople/${from}`);
    await give([VOLV]);
    await assertFails(setDoc(j("v9", "v1"), { into: "v1", ...stamp(member) }));
    await give([VOLE]);
    await assertFails(setDoc(j("v1", "v1"), { into: "v1", ...stamp(member) }));
    await assertSucceeds(setDoc(j("v9", "v1"), { into: "v1", ...stamp(member) }));
    await assertFails(setDoc(j("v9", "v1"), { into: "p1", ...stamp(member) }));
    await give([]);
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/joinedPeople`)));
  });

  it("whoever records money adds someone new to Paid or paying with their answers, in one step, and nothing more", async () => {
    await env.withSecurityRulesDisabled((c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["finance.view", "finance.record"] }));
    const P = ["people.role.payees.view", "people.role.payees.edit", "people.role.payees.sensitive"];
    const details = (extra = {}) => ({ values: { q1: "A123456" }, readers: P, editors: ["people.role.payees.edit"],
      sensitiveReaders: ["people.role.payees.sensitive"], ...stamp(member), ...extra });
    const added = async (id, extra = {}) => {
      const db = as(member);
      const b = writeBatch(db);
      b.set(doc(db, `organizations/${ORG}/roleMembers/payees/people/${id}`), { name: "Ali", status: "current", member: false, values: {}, ...stamp(member) });
      b.set(doc(db, path(id)), details(extra));
      return b.commit();
    };
    await assertSucceeds(added("n1"));
    // Another group's permissions, or someone already kept: refused.
    await assertFails(added("n2", { readers: [...P, "people.view"] }));
    await assertFails(setDoc(doc(as(member), path("n1")), details()));
    await assertFails(setDoc(doc(as(member), path("v9")), details()));
  });

  it("the owner sees and changes everyone's answers", async () => {
    await seed();
    await assertSucceeds(getDoc(doc(as(owner), path("s1"))));
    await assertSucceeds(getDocs(collection(as(owner), `organizations/${ORG}/personDetails`)));
  });
});

describe("people linked by the email they sign in with (personLinks)", () => {
  it("the owner's app keeps the links; each person reads only their own link and their own everyday answers", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/personDetails/s1`), { values: { mail: "member@bvism.mv" }, readers: ["people.role.students.view"],
        editors: [], sensitiveReaders: [], updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/personDetails/s2`), { values: {}, readers: ["people.role.students.view"],
        editors: [], sensitiveReaders: [], updatedBy: "seed", updatedAt: new Date() });
    });
    const link = `organizations/${ORG}/personLinks/${member.email}`;
    // Only the owner keeps them.
    await assertFails(setDoc(doc(as(treasurer), link), { person: "s1", name: "Zara", ...stamp(treasurer) }));
    await assertFails(setDoc(doc(as(member), link), { person: "s1", name: "Zara", ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(owner), link), { person: "s1", name: "Zara", ...stamp(owner) }));
    // Each reads their own link, nobody else's.
    await assertSucceeds(getDoc(doc(as(member), link)));
    await assertFails(getDoc(doc(as(treasurer), link)));
    // Their own everyday answers, not another person's.
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/personDetails/s1`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/personDetails/s2`)));
    await assertFails(getDoc(doc(as(treasurer), `organizations/${ORG}/personDetails/s1`)));
    // Not their sensitive answers.
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/personDetails/s1/sensitive/answers`)));
  });
});

describe("self-audit 2026-12-18: the rest of the app", () => {
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  const meetingPath = `organizations/${ORG}/groups/edu/meetings/m1`;
  const seedEdu = (meeting, groupExtra = {}) => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, `organizations/${ORG}/groups/edu`), group("Education committee", { emails: [member.email, treasurer.email, owner.email], ...groupExtra }));
    await updateDoc(doc(db, `organizations/${ORG}/accounts/${member.email}`), { permissions: ["meetings.record"] });
    if (meeting) await setDoc(doc(db, meetingPath), meeting);
  });
  const decision = (extra = {}) => ({ id: "d1", text: "Buy 10 braille books", how: "all", shared: true, sharedAlone: false, options: [], ...extra });
  const approvedMeeting = { date: "2026-10-27", held: true, present: ["m:1"], decisions: [decision()], minutes: "", followUps: [],
    status: "approved", approvers: [member.email, treasurer.email, owner.email], approvalsNeeded: 2, approvals: [treasurer.email, owner.email] };

  it("one person's named vote is one ballot, even when two are sent in one write", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await setDoc(doc(db, `organizations/${ORG}/groups/board`), group("Board", { emails: [member.email, treasurer.email] }));
      await setDoc(doc(db, `organizations/${ORG}/groups/board/meetings/m1`), { date: "2026-10-27", held: false, present: [], decisions: [],
        live: true, openVote: "v1", openVoteSecret: false, openVoteEnds: 0, presentEmails: [member.email, treasurer.email] });
    });
    const base = `organizations/${ORG}/groups/board/meetings/m1`;
    // Two ballots with one name among those who voted, in one write: refused.
    let db = as(member);
    let batch = writeBatch(db);
    batch.set(doc(db, `${base}/voters/v1_${member.email}`), { vote: "v1" });
    batch.set(doc(db, `${base}/ballots/x1`), { vote: "v1", choice: "for", name: "Member" });
    batch.set(doc(db, `${base}/ballots/x2`), { vote: "v1", choice: "for", name: "Member" });
    await assertFails(batch.commit());
    // Numbered by the count, one more with each voter: accepted once.
    const cast = (person, n, choice, extra = []) => {
      const d = as(person);
      const b = writeBatch(d);
      b.set(doc(d, `${base}/voters/v1_${person.email}`), { vote: "v1" });
      b.set(doc(d, `${base}/ballotCount/v1`), { n });
      b.set(doc(d, `${base}/ballots/v1_${n}`), { vote: "v1", choice, name: person.email });
      extra.forEach((id) => b.set(doc(d, `${base}/ballots/${id}`), { vote: "v1", choice, name: person.email }));
      return b.commit();
    };
    await assertFails(cast(member, 1, "for", ["v1_2"]));
    await assertSucceeds(cast(member, 1, "for"));
    await assertFails(cast(member, 2, "against"));
    // The next voter takes the next number, never one already used nor one skipped.
    await assertFails(cast(treasurer, 1, "against"));
    await assertFails(cast(treasurer, 3, "against"));
    await assertSucceeds(cast(treasurer, 2, "against"));
  });

  it("those who record minutes never write anyone's approval", async () => {
    await seedEdu({ date: "2026-10-27", held: true, present: [], decisions: [], status: "draft", approvers: [], approvalsNeeded: 0, approvals: [] });
    // Sent for approval with others' approvals already in it: refused; sent with none: accepted.
    await assertFails(updateDoc(doc(as(member), meetingPath), { status: "approval", approvers: [member.email, treasurer.email, owner.email],
      approvalsNeeded: 2, approvals: [treasurer.email], ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { status: "approval", approvers: [member.email, treasurer.email, owner.email],
      approvalsNeeded: 2, approvals: [], ...stamp(member) }));
    // While it waits, adding an approval by recording, or changing who approves without starting again: refused.
    await assertFails(updateDoc(doc(as(member), meetingPath), { approvals: [owner.email], ...stamp(member) }));
    // Where most of the group approves, asking only oneself, or needing too few: refused.
    await assertFails(updateDoc(doc(as(member), meetingPath), { approvers: [member.email], approvalsNeeded: 1, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { approvers: [member.email, treasurer.email, owner.email], approvalsNeeded: 1,
      ...stamp(member) }));
    // A new record cannot start with approvals in it either.
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/m2`), { date: "2026-10-28", held: true, present: [],
      decisions: [], status: "approval", approvers: [treasurer.email], approvalsNeeded: 1, approvals: [treasurer.email], ...stamp(member) }));
  });

  it("approved minutes stay as approved: changing what was approved sends them back for approval", async () => {
    await seedEdu(approvedMeeting);
    // Changing who came, or a decision's words, while staying approved: refused.
    await assertFails(updateDoc(doc(as(member), meetingPath), { present: ["m:1", "m:2"], ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { decisions: [decision({ text: "Buy 100 braille books" })], ...stamp(member) }));
    // What was discussed, the notes and who took part are approved too (reviewer, 2026-12-27): changing them while
    // staying approved is refused.
    await assertFails(updateDoc(doc(as(member), meetingPath), { minutes: "Talked about the library", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { discussed: [{ id: "n1", title: "Library", notes: "", agendaItem: -1 }], ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { jointWith: ["fin"], ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { outsideOrgs: ["Ministry"], ...stamp(member) }));
    // Whether it was held, official or brought in from old records is approved too.
    await assertFails(updateDoc(doc(as(member), meetingPath), { official: false, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { held: false, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), meetingPath), { imported: true, ...stamp(member) }));
    // Sharing a decision and follow-ups need no new approval.
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { decisions: [decision({ shared: false })], ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { followUps: [{ id: "f1", what: "Call", who: "", due: "", done: true, decision: "" }], ...stamp(member) }));
    // Its number moves on when an earlier meeting of the year is recorded later.
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { number: "2026/02", ...stamp(member) }));
    // Changed and sent back to those who approve, starting again with no approvals: accepted.
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { decisions: [decision({ text: "Buy 100 braille books" })],
      status: "approval", approvals: [], ...stamp(member) }));
  });

  it("a group that needs no approval keeps its minutes as recorded", async () => {
    await seedEdu({ ...approvedMeeting, approvers: [], approvalsNeeded: 0, approvals: [] }, { approval: "@none" });
    await assertSucceeds(updateDoc(doc(as(member), meetingPath), { present: ["m:1", "m:2"], ...stamp(member) }));
  });

  it("who may use the app changes only with its history entry, and no history says so without the change", async () => {
    const path = `organizations/${ORG}/accounts/new@bvism.mv`;
    const entry = (person) => ({ email: "new@bvism.mv", active: true, owner: false, permissions: ["finance.approve"], ...stamp(person) });
    // Without its history: refused (a changed app could otherwise give access without a trace).
    await assertFails(setDoc(doc(as(treasurer), path), entry(treasurer)));
    await assertSucceeds(setA(treasurer, path, entry(treasurer), "access.added"));
    await assertFails(updateDoc(doc(as(treasurer), path), { permissions: ["finance.approve", "finance.record"], ...stamp(treasurer) }));
    await assertSucceeds(updA(treasurer, path, { permissions: ["finance.record"], ...stamp(treasurer) }, "access.changed"));
    // A history entry saying access changed, with no change: refused.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/auditLog/fake1`),
      history(treasurer, ["accounts/new@bvism.mv"], "access.changed")));
    // Removing one added by mistake: with its history entry, named after the access removed.
    await assertFails(deleteDoc(doc(as(treasurer), path)));
    const now = (await env.withSecurityRulesDisabled(async (c) => {
      const snap = await getDoc(doc(c.firestore(), path));
      out = snap.data().updatedAt.toMillis();
    }), out);
    await assertSucceeds(audited(treasurer, path, (b, db) => b.delete(doc(db, path)), `new@bvism.mv-removed-${now}`, [], "access.removed"));
  });

  it("marks that needed approval stay as approved: the teacher may take them back, never change them while released", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "classes"] });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1`), { name: "Arabic class", teacherEmails: [treasurer.email], plan: { parts: [], approvalParts: ["p1"] },
        finished: false, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1/tests/t1`), { name: "Test 1", part: "p1", outOf: 20, marks: { "m:1": 12 }, released: true,
        updatedBy: "seed", updatedAt: new Date() });
    });
    const t = `organizations/${ORG}/classes/c1/tests/t1`;
    const test = (extra) => ({ name: "Test 1", part: "p1", outOf: 20, marks: { "m:1": 12 }, released: true, ...stamp(treasurer), ...extra });
    await assertFails(setDoc(doc(as(treasurer), t), test({ marks: { "m:1": 19 } })));
    await assertFails(setDoc(doc(as(treasurer), t), test({ part: "p2", marks: { "m:1": 19 } })));
    await assertFails(setDoc(doc(as(treasurer), t), test({ outOf: 50 })));
    await assertSucceeds(setDoc(doc(as(treasurer), t), test({ instructions: "Pages 4 to 6" })));
    await assertSucceeds(setDoc(doc(as(treasurer), t), test({ released: false })));
  });

  it("a published policy's words change only as a new version, and its versions stay", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "policies"] });
      await setDoc(doc(db, `organizations/${ORG}/policies/p1`), { title: "Rules", about: "", ackRequired: true, version: 1, text: "1. One",
        effectiveOn: "2026-11-12", updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/policies/p1/versions/1`), { version: 1, text: "1. One", updatedBy: "seed", updatedAt: new Date() });
    });
    const p = `organizations/${ORG}/policies/p1`;
    const policy = (extra) => ({ title: "Rules", about: "", ackRequired: true, version: 1, text: "1. One", effectiveOn: "2026-11-12", ...stamp(owner), ...extra });
    // Words changed under the same version (members' confirmations would cover words they never read): refused.
    await assertFails(setDoc(doc(as(owner), p), policy({ text: "1. Changed" })));
    // Its details may change; a new version with its copy kept is published.
    await assertSucceeds(setDoc(doc(as(owner), p), policy({ title: "Rules of the society" })));
    const db = as(owner);
    const batch = writeBatch(db);
    batch.set(doc(db, p), policy({ title: "Rules of the society", version: 2, text: "1. Changed" }));
    batch.set(doc(db, `${p}/versions/2`), { version: 2, text: "1. Changed", ...stamp(owner) });
    await assertSucceeds(batch.commit());
    // A version is never taken off while its policy stays.
    await assertFails(deleteDoc(doc(as(owner), `${p}/versions/1`)));
  });

  it("asking about an email before signing in says only whether it may sign in, never which organisation added it", async () => {
    const k = createHash("sha256").update(member.email).digest("hex");
    const say = (entry, by) => {
      const db = as(treasurer);
      const b = writeBatch(db);
      b.set(doc(db, `signIn/${k}`), entry);
      if (by) b.set(doc(db, `signInBy/${k}`), { by, at: serverTimestamp() });
      return b.commit();
    };
    // Someone else's entry is not read by anyone but its owner, signed in and confirmed (auditor, round 4: while one
    // organisation uses the platform, even "may sign in" says which).
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `signIn/${k}`), { added: true }));
    await assertFails(getDoc(doc(nobody(), `signIn/${k}`)));
    await assertFails(getDoc(doc(as(stranger), `signIn/${k}`)));
    // Neither the list of organisations nor who added it goes in the entry (auditor, round 4).
    await assertFails(say({ orgs: [ORG] }, ORG));
    await assertFails(say({ added: true, by: ORG }, ORG));
    await assertSucceeds(say({ added: true }, ORG));
    const seen = (await env.withSecurityRulesDisabled(async (c) => { out = (await getDoc(doc(c.firestore(), `signIn/${k}`))).data(); }), out);
    if (Object.keys(seen).some((f) => f !== "added" && f !== "platform")) throw new Error("the entry says more than may sign in");
    // An entry from before, naming organisations (a former member's, say), is never read again, not even by its owner;
    // it is rewritten in the new form when access is next given.
    await env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), `signIn/${k}`), { orgs: [OTHER], by: OTHER }));
    await assertFails(getDoc(doc(as(member), `signIn/${k}`)));
    await assertSucceeds(say({ added: true }, ORG));
    await assertSucceeds(getDoc(doc(as(member), `signIn/${k}`)));
  });
});

describe("auditor round 4 (2026-12-18): other ways in", () => {
  const group = (name, extra = {}) => ({ name, purpose: "", parent: null, ancestors: [], temporary: false, endsOn: "", closed: false,
    permissions: [], positions: [], people: [], emails: [], monitors: [], shareWithParent: false, reach: [], ...extra });
  const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => setDoc(doc(c.firestore(), path), data));
  const perms = (who, permissions, extra = {}) => env.withSecurityRulesDisabled(async (c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${who.email}`), { permissions, ...extra }));
  const M = `organizations/${ORG}/groups/edu/meetings/m1`;
  const decision = (extra = {}) => ({ id: "d1", text: "Buy 10 braille books", how: "all", shared: true, sharedAlone: false, options: [], ...extra });

  it("minutes always say their status: one left out would read as approved", async () => {
    await seed(`organizations/${ORG}/groups/edu`, group("Education committee", { emails: [member.email, treasurer.email] }));
    await perms(member, ["meetings.record"]);
    await assertFails(setDoc(doc(as(member), M), { date: "2026-10-27", held: true, present: [], decisions: [], ...stamp(member) }));
    await assertSucceeds(setDoc(doc(as(member), M), { date: "2026-10-27", held: true, present: [], decisions: [], status: "draft", ...stamp(member) }));
    // Written again without it: refused.
    await assertFails(setDoc(doc(as(member), M), { date: "2026-10-27", held: true, present: [], decisions: [], ...stamp(member) }));
    // Minutes from before statuses existed (none): changed only as they were approved.
    await seed(`organizations/${ORG}/groups/edu/meetings/old`, { date: "2025-01-01", held: true, present: ["m:1"], decisions: [decision()] });
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/old`), { present: ["m:1", "m:2"], ...stamp(member) }));
    // Their notes are approved words too (reviewer, 2026-12-27); follow-ups being done are not.
    await assertFails(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/old`), { minutes: "Notes", ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), `organizations/${ORG}/groups/edu/meetings/old`), { followUps: [], ...stamp(member) }));
  });

  it("an approval given never counts for words changed after it: changing them while waiting starts again", async () => {
    await seed(`organizations/${ORG}/groups/edu`, group("Education committee", { emails: [member.email, treasurer.email, owner.email] }));
    await perms(member, ["meetings.record"]);
    await seed(M, { date: "2026-10-27", held: true, present: ["m:1"], decisions: [decision()], status: "approval",
      approvers: [member.email, treasurer.email, owner.email], approvalsNeeded: 2, approvals: [treasurer.email], updatedBy: "seed", updatedAt: new Date() });
    await assertFails(updateDoc(doc(as(member), M), { decisions: [decision({ text: "Buy 100 braille books" })], ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), M), { decisions: [decision({ text: "Buy 100 braille books" })], approvals: [], ...stamp(member) }));
  });

  it("where a position approves the minutes, only whoever holds it now approves", async () => {
    await seed(`organizations/${ORG}/groups/edu`, group("Education committee", { emails: [member.email, treasurer.email, owner.email],
      approval: "gp_secretary", approverEmails: [owner.email], approverPositions: [], approverHolders: [] }));
    await seed(M, { date: "2026-10-27", held: true, present: [], decisions: [], status: "approval",
      approvers: [treasurer.email, owner.email], approvalsNeeded: 1, approvals: [], updatedBy: "seed", updatedAt: new Date() });
    await perms(treasurer, ["meetings.record"]);
    await assertFails(updateDoc(doc(as(treasurer), M), { approvals: [treasurer.email], status: "approved", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(owner), M), { approvals: [owner.email], status: "approved", ...stamp(owner) }));
  });

  it("most of a group that has people by position, or every member, approves only with more than half asked", async () => {
    await seed(`organizations/${ORG}/groups/edu`, group("Education committee", { emails: [member.email], orgPositions: ["pos_x"] }));
    await perms(member, ["meetings.record"]);
    await perms(treasurer, [], { position: "pos_x" });
    const send = (path, approvers, needed) => setDoc(doc(as(member), path), { date: "2026-10-27", held: true, present: [], decisions: [],
      status: "approval", approvers, approvalsNeeded: needed, approvals: [], ...stamp(member) });
    // Those in it by position are worked out by the app and asked; more than half are needed.
    await assertFails(send(M, [member.email, treasurer.email], 1));
    await assertSucceeds(send(M, [member.email, treasurer.email], 2));
    await assertSucceeds(updateDoc(doc(as(treasurer), M), { approvals: [treasurer.email], status: "approval", ...stamp(treasurer) }));
    // A group of all members.
    await seed(`organizations/${ORG}/groups/assembly`, group("General assembly", { allMembers: true, emails: [] }));
    await perms(member, ["meetings.record"]);
    const A = `organizations/${ORG}/groups/assembly/meetings/agm`;
    await assertFails(send(A, [member.email, treasurer.email, owner.email], 1));
    await assertSucceeds(send(A, [member.email, treasurer.email, owner.email], 2));
  });

  it("a guest examiner never changes marks already approved and released", async () => {
    await env.withSecurityRulesDisabled(async (c) => {
      const db = c.firestore();
      await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "classes", "recitation"] });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1`), { name: "Quran class", teacherEmails: [treasurer.email], examinerEmails: [stranger.email],
        plan: { parts: [], approvalParts: ["p1"] }, finished: false, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/classes/c1/tests/t1`), { name: "Recitation", how: "recitation", part: "p1", outOf: 20,
        marks: { "m:1": 12 }, sheets: {}, released: true, updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(db, `organizations/${ORG}/accounts/${stranger.email}`), account(stranger.email, { permissions: [] }));
    });
    const t = `organizations/${ORG}/classes/c1/tests/t1`;
    await assertFails(updateDoc(doc(as(stranger), t), { marks: { "m:1": 19 }, ...stamp(stranger) }));
    await assertSucceeds(updateDoc(doc(as(stranger), t), { sheets: { "m:1": { note: "Good" } }, ...stamp(stranger) }));
  });

  it("a secret vote: one more on one choice with each voter, never a name alone, never a count read while open", async () => {
    await seed(`organizations/${ORG}/groups/board`, group("Board", { emails: [member.email, treasurer.email] }));
    const base = `organizations/${ORG}/groups/board/meetings/m1`;
    await seed(base, { date: "2026-10-27", held: false, present: [], decisions: [], live: true, openVote: "v1", openVoteSecret: true,
      openVoteEnds: 0, presentEmails: [member.email, treasurer.email] });
    const write = (person, tally) => {
      const db = as(person);
      const b = writeBatch(db);
      b.set(doc(db, `${base}/voters/v1_${person.email}`), { vote: "v1" });
      if (tally) b.set(doc(db, `${base}/tally/v1`), tally, { merge: true });
      return b.commit();
    };
    // Marked as having voted without a vote: refused (it would also stop them voting).
    await assertFails(write(member, null));
    // Two on one choice, or one on two: refused.
    await assertFails(write(member, { for: increment(2), n: increment(2) }));
    await assertFails(write(member, { for: increment(1), against: increment(1), n: increment(1) }));
    await assertSucceeds(write(member, { for: increment(1), n: increment(1) }));
    await assertFails(getDoc(doc(as(member), `${base}/tally/v1`)));
    // Closed: the count is read, and says only how many chose each.
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), base), { openVote: "" }));
    await assertSucceeds(getDoc(doc(as(member), `${base}/tally/v1`)));
  });

  const openSecretVote = async () => {
    await seed(`organizations/${ORG}/groups/board`, group("Board", { emails: [member.email, owner.email] }));
    await seed(`organizations/${ORG}/groups/board/meetings/m1`, { date: "2026-10-27", held: false, present: [], decisions: [], live: true,
      openVote: "v1", openVoteSecret: true, openVoteEnds: 0, presentEmails: [member.email, owner.email], status: "draft" });
    return `organizations/${ORG}/groups/board/meetings/m1`;
  };
  const castTally = (base, person, tally) => {
    const db = as(person);
    const b = writeBatch(db);
    b.set(doc(db, `${base}/voters/v1_${person.email}`), { vote: "v1" });
    b.set(doc(db, `${base}/tally/v1`), tally, { merge: true });
    return b.commit();
  };

  it("a secret vote's count holds whole numbers only: never half a vote on each of two choices", async () => {
    const base = await openSecretVote();
    await assertFails(castTally(base, member, { for: 0.5, against: 0.5, n: 1 }));
    await assertSucceeds(castTally(base, member, { for: increment(1), n: increment(1) }));
  });

  it("a secret vote's count is never read while it is open, not even by the owner while trying the app", async () => {
    const base = await openSecretVote();
    await assertSucceeds(castTally(base, member, { for: increment(1), n: increment(1) }));
    // Real use not started (no settings/live): the owner may clear test entries, yet not read an open count.
    await env.withSecurityRulesDisabled(async (c) => deleteDoc(doc(c.firestore(), `organizations/${ORG}/settings/live`)));
    await assertFails(getDoc(doc(as(owner), `${base}/tally/v1`)));
  });

  it("a secret vote is never turned named halfway, nor opened again once closed", async () => {
    const base = await openSecretVote();
    await assertSucceeds(castTally(base, member, { for: increment(1), n: increment(1) }));
    await perms(member, ["meetings.record"]);
    await assertFails(updateDoc(doc(as(member), base), { openVoteSecret: false, ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), base), { openVote: "", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), base), { openVote: "v1", openVoteSecret: true, ...stamp(member) }));
    // A new vote opens, named: no new secret vote until a server counts them (counted on the phones, each voter is told
    // the new total, so the next could work out the last one's choice).
    await assertFails(updateDoc(doc(as(member), base), { openVote: "v2", openVoteSecret: true, ...stamp(member) }));
    await assertSucceeds(updateDoc(doc(as(member), base), { openVote: "v2", openVoteSecret: false, ...stamp(member) }));
  });

  it("a named vote: the name among those who voted only with its ballot", async () => {
    await seed(`organizations/${ORG}/groups/board`, group("Board", { emails: [member.email] }));
    const base = `organizations/${ORG}/groups/board/meetings/m1`;
    await seed(base, { date: "2026-10-27", held: false, present: [], decisions: [], live: true, openVote: "v1", openVoteSecret: false,
      openVoteEnds: 0, presentEmails: [member.email] });
    await assertFails(setDoc(doc(as(member), `${base}/voters/v1_${member.email}`), { vote: "v1" }));
  });

  it("only a payment counts on a request, however it is written", async () => {
    await perms(treasurer, ["finance.view", "finance.record", "finance.approve"]);
    await seed(`organizations/${ORG}/settings/finance`, { accounts: [], approve: { in: { on: true, needed: 1 }, out: { on: true, needed: 1 } }, notOwn: true });
    await seed(`organizations/${ORG}/requests/r1`, { kind: "request", about: "Banner", lines: [{ amount: 50000, kind: "@supplies" }], amount: 50000,
      by: member.email, status: "approved", approvals: [owner.email], approvedBy: ["Owner"], covered: 0, payments: [], updatedBy: "seed", updatedAt: new Date() });
    await seed(`organizations/${ORG}/finance/in1`, { type: "in", date: "2026-12-18", account: "main", lines: [{ amount: 20000, kind: "@donation" }],
      amount: 20000, status: "waiting", approvals: [], approvedBy: [], recordedBy: member.email, request: "r1", editors: [], updatedBy: "seed", updatedAt: new Date() });
    const db = as(treasurer);
    const b = writeBatch(db);
    const id = doc(collection(db, `organizations/${ORG}/auditLog`)).id;
    b.update(doc(db, `organizations/${ORG}/finance/in1`), { status: "approved", approvals: [treasurer.email], approvedBy: ["T"], auditId: id, ...stamp(treasurer) });
    b.update(doc(db, `organizations/${ORG}/requests/r1`), { payments: ["in1"], covered: 20000, auditId: id, ...stamp(treasurer) });
    b.set(doc(db, `organizations/${ORG}/auditLog/${id}`), history(treasurer, ["finance/in1", "requests/r1"], "finance.approved"));
    await assertFails(b.commit());
  });

  it("a paper's pieces are written only as it is added and taken off only with it", async () => {
    await perms(treasurer, ["finance.view", "finance.record"]);
    await env.withSecurityRulesDisabled(async (c) => {
      await updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "finance"] });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/documents/q1`), { kind: "bill", type: "application/pdf", name: "Bill.pdf", size: 10, pieces: 1,
        entry: "e1", request: "", requestBy: "", addedByName: "T", addedOn: "2026-12-18", updatedBy: "seed", updatedAt: new Date() });
      await setDoc(doc(c.firestore(), `organizations/${ORG}/documents/q1/pieces/0`), { data: Bytes.fromUint8Array(new Uint8Array([1, 2])), updatedBy: "seed", updatedAt: new Date() });
    });
    // A piece added to a paper already there (its file changed without a trace): refused; a piece taken off alone: refused.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/documents/q1/pieces/1`), { data: Bytes.fromUint8Array(new Uint8Array([9])), ...stamp(treasurer) }));
    await assertFails(deleteDoc(doc(as(treasurer), `organizations/${ORG}/documents/q1/pieces/0`)));
  });

  it("a policy is made unpublished, and never again under the id of one removed", async () => {
    await env.withSecurityRulesDisabled(async (c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "policies"] }));
    const P = `organizations/${ORG}/policies/p1`;
    const policy = (extra) => ({ title: "Rules", about: "", ackRequired: true, version: 0, text: "", ...stamp(owner), ...extra });
    // Published at once, with no version kept: refused.
    await assertFails(setDoc(doc(as(owner), P), policy({ version: 3, text: "1. One" })));
    await assertSucceeds(setDoc(doc(as(owner), P), policy()));
    // Removed only with its id kept as removed; then never made again under it.
    await assertFails(deleteDoc(doc(as(owner), P)));
    const db = as(owner);
    const b = writeBatch(db);
    b.delete(doc(db, P));
    b.set(doc(db, `organizations/${ORG}/removedPolicies/p1`), { at: serverTimestamp() });
    await assertSucceeds(b.commit());
    await assertFails(setDoc(doc(as(owner), P), policy()));
  });
});

describe("skills (2026-12-18)", () => {
  const skills = (person, extra = {}) => ({ list: [{ name: "@swimming", teaches: true }, { name: "Guitar", teaches: false }],
    names: ["@swimming", "Guitar"], name: "Aminath", ...stamp(person), ...extra });
  const link = () => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "Other", status: "active", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/skills/p2`), { list: [], names: [], name: "Other", updatedBy: "seed", updatedAt: new Date() });
  });

  it("a member lists their own skills, under the name their record has; nobody else's", async () => {
    await link();
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/skills/p1`), skills(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skills/p1`), skills(member, { name: "Someone else" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skills/p2`), skills(member, { name: "Other" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skills/p1`), skills(member, { names: ["@swimming"] })));
    const many = Array.from({ length: 21 }, (_, i) => ({ name: `S${i}`, teaches: false }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skills/p1`), skills(member, { list: many, names: many.map((m) => m.name) })));
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/skills/p1`)));
  });

  it("skills are read by the member, by those who see people's details, and by every member only where it is allowed", async () => {
    await link();
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/skills/p2`)));
    await assertSucceeds(getDocs(query(collection(as(treasurer), `organizations/${ORG}/skills`), where("names", "array-contains", "@swimming"))));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/skills/p2`)));
    // Only those who set up members open the search to everyone.
    await assertFails(setDoc(doc(as(treasurer), `organizations/${ORG}/settings/skills`), { everyone: true, ...stamp(treasurer) }));
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/settings/skills`), { everyone: true, ...stamp(owner) }));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/skills/p2`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/skills/p2`)));
  });

  it("skill names: added once by any member, written one way, never changed", async () => {
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/skillNames/sign language`), { name: "Sign language" }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skillNames/swim`), { name: "Swimming" }));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/skillNames/sign language`), { name: "Sign Language" }));
    await assertFails(setDoc(doc(as(stranger), `organizations/${ORG}/skillNames/drums`), { name: "Drums" }));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/skillNames`)));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/skillNames/sign language`)));
  });
});

describe("photos (2026-12-18)", () => {
  const jpeg = (size) => Bytes.fromUint8Array(new Uint8Array(size).fill(7));
  const photo = (person, size = 50000) => ({ jpeg: jpeg(size), ...stamp(person) });
  const asking = (memberId, changes) => ({ member: memberId, memberName: "Aminath", email: member.email, changes, status: "waiting", ...stamp(member) });
  const link = () => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/people/p2`), { name: "Other", status: "active", updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `organizations/${ORG}/photos/p2`), { jpeg: jpeg(10), updatedBy: "seed", updatedAt: new Date() });
  });
  const formSetting = (data) => env.withSecurityRulesDisabled((c) =>
    setDoc(doc(c.firestore(), `organizations/${ORG}/settings/memberForm`), { fields: [], ...data, updatedBy: "seed", updatedAt: new Date() }));

  it("a member's new photo waits for approval: sent alone, small, as their own; never put straight away", async () => {
    await link();
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r1`), asking("p1", { "@photo": jpeg(50000) })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r2`), asking("p1", { "@photo": jpeg(102401) })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r3`), asking("p1", { "@photo": "not a picture" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r4`), asking("p1", { "@photo": jpeg(100), phone: "7779999" })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r5`), asking("p2", { "@photo": jpeg(100) })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/photos/p1`), photo(member)));
    // Approving puts it: those who change people.
    await assertSucceeds(setDoc(doc(as(owner), `organizations/${ORG}/photos/p1`), photo(owner)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/photos/p1`), photo(owner, 102401)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/photos/p1`), { ...photo(owner), caption: "x" }));
    // The member may always take their own off, never someone else's.
    await assertSucceeds(deleteDoc(doc(as(member), `organizations/${ORG}/photos/p1`)));
    await assertFails(deleteDoc(doc(as(member), `organizations/${ORG}/photos/p2`)));
  });

  it("where the organisation needs no approval the member puts their own photo; where photos are off nobody does", async () => {
    await link();
    await formSetting({ photoApproval: false });
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/photos/p1`), photo(member)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/photos/p2`), photo(member)));
    await formSetting({ photos: false, photoApproval: false });
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/photos/p1`), photo(member)));
    await assertFails(setDoc(doc(as(owner), `organizations/${ORG}/photos/p1`), photo(owner)));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/changeRequests/r1`), asking("p1", { "@photo": jpeg(100) })));
  });

  it("photos are seen by those who see the members list and by the member, nobody else", async () => {
    await link();
    await assertSucceeds(getDoc(doc(as(treasurer), `organizations/${ORG}/photos/p2`)));
    await assertFails(getDoc(doc(as(member), `organizations/${ORG}/photos/p2`)));
    await assertSucceeds(getDoc(doc(as(member), `organizations/${ORG}/photos/p1`)));
    await assertFails(getDoc(doc(as(stranger), `organizations/${ORG}/photos/p2`)));
  });
});

describe("published finance summaries (2026-12-18)", () => {
  const P = `organizations/${ORG}/financeSummaries/year-2025`;
  const yearPart = { currency: "MVR", raised: 500000, spent: 300000, opening: 10000, closing: 210000,
    raisedByKind: [{ kind: "@donation", amount: 500000 }], spentByKind: [{ kind: "@food", amount: 300000 }], events: [{ name: "Camp", raised: 100, spent: 50 }] };
  const summary = (person, extra = {}) => ({ kind: "year", title: "2025", from: "2025-01-01", to: "2025-12-31", parts: [yearPart],
    publishedBy: "Treasurer", ...stamp(person), ...extra });
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const withdraw = async (person) => {
    let before;
    await env.withSecurityRulesDisabled(async (c) => { before = (await getDoc(doc(c.firestore(), P))).data(); });
    const db = as(person);
    const b = writeBatch(db);
    b.delete(doc(db, P));
    b.set(doc(db, `organizations/${ORG}/auditLog/year-2025-removed-${before.updatedAt.toMillis()}`),
      history(person, ["financeSummaries/year-2025"], "finance.summary_withdrawn"));
    return b.commit();
  };

  it("the treasurer (records money) and those who approve publish totals only, with their history; others cannot (owner, 2026-12-31)", async () => {
    await give(treasurer.email, ["finance.view", "finance.approve"]);
    await give(member.email, ["finance.view"]);
    await assertFails(setA(member, P, summary(member), "finance.summary_published"));
    await assertFails(setDoc(doc(as(treasurer), P), summary(treasurer)));
    await assertFails(setA(treasurer, P, summary(treasurer), "finance.changed"));
    // Nothing beyond totals: no entries, no givers' names.
    await assertFails(setA(treasurer, P, summary(treasurer, { entries: [] }), "finance.summary_published"));
    await assertFails(setA(treasurer, P, summary(treasurer, { parts: [{ ...yearPart, givers: { "Ali": 100 } }] }), "finance.summary_published"));
    await assertFails(setA(treasurer, P, summary(treasurer, { kind: "event", parts: [yearPart] }), "finance.summary_published"));
    await assertSucceeds(setA(treasurer, P, summary(treasurer), "finance.summary_published"));
    await assertSucceeds(setA(treasurer, `organizations/${ORG}/financeSummaries/event-a1`, summary(treasurer, { kind: "event", title: "Camp",
      parts: [{ currency: "MVR", raised: 100, spent: 50, passed: 80 }] }), "finance.summary_published"));
    // Withdrawn by those who publish, with its history; a member who only sees finance cannot.
    await assertFails(withdraw(member));
    await assertSucceeds(withdraw(treasurer));
    // Who records the money publishes too, and withdraws.
    await give(member.email, ["finance.view", "finance.record"]);
    await assertSucceeds(setA(member, P, summary(member), "finance.summary_published"));
    await assertSucceeds(withdraw(member));
  });

  it("summaries are read with See finance summaries or See finance; entries never with summaries alone", async () => {
    await give(treasurer.email, ["finance.view", "finance.approve"]);
    await assertSucceeds(setA(treasurer, P, summary(treasurer), "finance.summary_published"));
    await give(member.email, []);
    await assertFails(getDoc(doc(as(member), P)));
    await give(member.email, ["finance.summary"]);
    await assertSucceeds(getDoc(doc(as(member), P)));
    await assertSucceeds(getDocs(collection(as(member), `organizations/${ORG}/financeSummaries`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/finance`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/budgets`)));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/contacts`)));
    await assertFails(getDoc(doc(as(stranger), P)));
    await give(member.email, ["finance.view"]);
    await assertSucceeds(getDoc(doc(as(member), P)));
  });
});


describe("tasks (2026-12-18)", () => {
  const T = (id) => `organizations/${ORG}/tasks/${id}`;
  const task = (giver, to, extra = {}) => ({ title: "Write the camp report", details: "", priority: "normal", due: "2027-01-10", group: "",
    giver: giver.email, giverName: "Giver", to: to.map((p) => p.email), toNames: to.map(() => "Name"), mode: "each", parts: {},
    cancelled: false, createdAt: serverTimestamp(), ...stamp(giver), ...extra });
  const committee = (extra = {}) => env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), `organizations/${ORG}/groups/g1`), {
    name: "Executive committee", parent: null, ancestors: [], emails: [member.email, treasurer.email], monitors: [], permissions: [], reach: [],
    people: [], positions: [], closed: false, chairEmails: [owner.email], updatedBy: "seed", updatedAt: new Date(), ...extra }));
  const seed = (id, data) => env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), T(id)), { ...data, createdAt: new Date(), updatedAt: new Date() }));
  // The whole map of parts, as the app writes it (an email's dots would split a field path).
  // The platform gives the organisation Tasks first (as Notices or Classes).
  beforeEach(() => env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`),
    { features: ["people", "meetings", "tasks"] })));
  const answer = async (person, id, part, extra = {}) => {
    let parts;
    await env.withSecurityRulesDisabled(async (c) => { parts = (await getDoc(doc(c.firestore(), T(id)))).data().parts; });
    return updateDoc(doc(as(person), T(id)), { parts: { ...parts, [part]: extra }, ...stamp(person) });
  };

  it("nobody uses tasks until the platform gives the organisation Tasks", async () => {
    await env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people"] }));
    await assertFails(setDoc(doc(as(member), T("t1")), task(member, [member])));
  });

  it("anyone keeps their own tasks; giving to someone else needs a committee of both or Give tasks to anyone", async () => {
    await assertSucceeds(setDoc(doc(as(member), T("t1")), task(member, [member])));
    await assertFails(setDoc(doc(as(member), T("t2")), task(member, [treasurer])));
    await assertFails(setDoc(doc(as(member), T("t3")), task(treasurer, [treasurer])));
    await assertFails(setDoc(doc(as(member), T("t4")), { ...task(member, [member]), parts: { [member.email]: { status: "done" } } }));
    await env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${member.email}`), { permissions: ["tasks.give"] }));
    await assertSucceeds(setDoc(doc(as(member), T("t2")), task(member, [treasurer])));
  });

  it("in a committee everyone gives tasks unless it chooses places; a closed committee gives none", async () => {
    await committee();
    await assertSucceeds(setDoc(doc(as(member), T("t1")), task(member, [treasurer], { group: "g1" })));
    await assertFails(setDoc(doc(as(stranger), T("t2")), task(stranger, [member], { group: "g1" })));
    await committee({ taskGiversAll: false, taskGiverEmails: [treasurer.email] });
    await assertFails(setDoc(doc(as(member), T("t3")), task(member, [treasurer], { group: "g1" })));
    await assertSucceeds(setDoc(doc(as(treasurer), T("t4")), task(treasurer, [member], { group: "g1" })));
    // An all-members group: only its chairs, unless it says otherwise.
    await committee({ allMembers: true, emails: [] });
    await assertFails(setDoc(doc(as(member), T("t5")), task(member, [treasurer], { group: "g1" })));
    await committee({ closed: true });
    await assertFails(setDoc(doc(as(member), T("t6")), task(member, [treasurer], { group: "g1" })));
  });

  it("a receiver answers only for their own part, never approves it, never moves its date", async () => {
    await committee();
    await seed("t1", task(member, [treasurer, owner], { group: "g1" }));
    await assertSucceeds(answer(treasurer, "t1", treasurer.email, { status: "accepted" }));
    await assertSucceeds(answer(treasurer, "t1", treasurer.email, { status: "submitted", at: serverTimestamp() }));
    await assertFails(answer(treasurer, "t1", treasurer.email, { status: "submitted", at: new Date("2027-01-01") }));
    await assertSucceeds(answer(treasurer, "t1", treasurer.email, { status: "more_time", asked: "2027-02-01", note: "Waiting for receipts" }));
    await assertFails(answer(treasurer, "t1", treasurer.email, { status: "done" }));
    await assertFails(answer(treasurer, "t1", treasurer.email, { status: "submitted", due: "2027-03-01" }));
    await assertFails(answer(treasurer, "t1", owner.email, { status: "declined" }));
    await assertFails(updateDoc(doc(as(treasurer), T("t1")), { title: "Something else", ...stamp(treasurer) }));
    await assertFails(answer(stranger, "t1", stranger.email, { status: "accepted" }));
    // The giver approves, gives more time, and may not pretend someone else gave it.
    await assertSucceeds(answer(member, "t1", treasurer.email, { status: "done", due: "2027-02-01" }));
    await assertFails(updateDoc(doc(as(member), T("t1")), { giver: treasurer.email, ...stamp(member) }));
    await assertFails(answer(member, "t1", stranger.email, { status: "done" }));
    // Cancelled: nobody answers it any more.
    await assertSucceeds(updateDoc(doc(as(member), T("t1")), { cancelled: true, ...stamp(member) }));
    await assertFails(answer(treasurer, "t1", treasurer.email, { status: "working" }));
    await assertFails(deleteDoc(doc(as(member), T("t1"))));
  });

  it("a receiver ticks the checklist in their own part; only the giver writes its steps or makes it repeat", async () => {
    await committee();
    await seed("t1", task(member, [treasurer], { group: "g1", checklist: ["Collect receipts", "Write the report"], repeat: "monthly" }));
    await assertSucceeds(answer(treasurer, "t1", treasurer.email, { status: "working", checked: [0] }));
    await assertFails(updateDoc(doc(as(treasurer), T("t1")), { checklist: ["Nothing"], ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), T("t1")), { repeat: "", ...stamp(treasurer) }));
    await assertSucceeds(updateDoc(doc(as(member), T("t1")), { checklist: ["Collect receipts"], repeat: "yearly", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), T("t1")), { repeat: "daily", ...stamp(member) }));
  });

  it("a task done together has one part, answered by any of them", async () => {
    await seed("t1", task(member, [treasurer, owner], { mode: "together" }));
    await assertSucceeds(answer(owner, "t1", "all", { status: "working" }));
    await assertFails(answer(owner, "t1", owner.email, { status: "working" }));
  });

  it("a task is seen by its giver, its receivers, the committee's chairs and tasks.all; its timeline likewise, never changed", async () => {
    await committee();
    await seed("t1", task(member, [treasurer], { group: "g1" }));
    await assertSucceeds(getDoc(doc(as(treasurer), T("t1"))));
    await assertSucceeds(getDoc(doc(as(owner), T("t1"))));
    await assertFails(getDoc(doc(as(stranger), T("t1"))));
    await assertSucceeds(getDocs(query(collection(as(treasurer), `organizations/${ORG}/tasks`), where("to", "array-contains", treasurer.email))));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/tasks`), where("giver", "==", member.email))));
    await assertFails(getDocs(collection(as(treasurer), `organizations/${ORG}/tasks`)));
    // A committee's people see its tasks (a team's plan); a task given across the organisation stays with those in it.
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/tasks`), where("group", "==", "g1"))));
    await seed("t9", task(treasurer, [owner]));
    await assertFails(getDoc(doc(as(member), T("t9"))));
    const log = { by: treasurer.uid, name: "Treasurer", kind: "accepted", note: "", date: "", at: serverTimestamp() };
    await assertSucceeds(setDoc(doc(as(treasurer), `${T("t1")}/log/l1`), log));
    await assertFails(setDoc(doc(as(stranger), `${T("t1")}/log/l2`), { ...log, by: stranger.uid }));
    await assertFails(updateDoc(doc(as(treasurer), `${T("t1")}/log/l1`), { note: "changed" }));
    await assertSucceeds(getDocs(collection(as(member), `${T("t1")}/log`)));
  });
});

describe("the organisation's look and letter designs (2026-12-18)", () => {
  const look = (person, extra = {}) => ({ main: 0xFF143047, accent: 0xFF087F80, font: "sans", letterhead: "Hithadhoo, Addu City",
    footer: "bvism2010@gmail.com", ...stamp(person), ...extra });
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));

  it("those who run the organisation change its look live; a letter's look is kept only as the look is now", async () => {
    await give(treasurer.email, ["org.manage"]);
    const L = `organizations/${ORG}/settings/look`;
    const logo = Bytes.fromUint8Array(new Uint8Array(60000).fill(3));
    await assertSucceeds(setDoc(doc(as(treasurer), L), look(treasurer, { logo })));
    await assertFails(setDoc(doc(as(treasurer), L), look(treasurer, { logo: Bytes.fromUint8Array(new Uint8Array(153601)) })));
    await assertFails(setDoc(doc(as(treasurer), L), look(treasurer, { font: "comic" })));
    await assertFails(setDoc(doc(as(member), L), look(member)));
    // Kept by one who issues letters, exactly as it is now; never another look, never changed afterwards.
    await give(member.email, ["letters.write"]);
    const V = `organizations/${ORG}/lookVersions/v1`;
    await assertFails(setDoc(doc(as(member), V), look(member, { logo, footer: "made up" })));
    await assertFails(setDoc(doc(as(member), V), look(member)));
    await assertSucceeds(setDoc(doc(as(member), V), look(member, { logo })));
    await assertFails(updateDoc(doc(as(member), V), { footer: "changed", ...stamp(member) }));
    await assertFails(setDoc(doc(as(stranger), `organizations/${ORG}/lookVersions/v2`), look(stranger, { logo })));
    await assertSucceeds(getDoc(doc(as(member), V)));
    // Its own letterhead (2026-12-20): its parts and a picture; a kept version copies them exactly.
    const head = { kind: "own", top: "", logoSide: "right", names: "BVISM", left: "M. Alunthila", right: "", line: 4293094410, lineWidth: 2, motto: "To create equal access" };
    await assertSucceeds(setDoc(doc(as(treasurer), L), look(treasurer, { logo, head })));
    await assertFails(setDoc(doc(as(treasurer), L), look(treasurer, { logo, head, headPicture: Bytes.fromUint8Array(new Uint8Array(307201)) })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v3`), look(member, { logo })));
    await assertFails(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v3`), look(member, { logo, head: { ...head, names: "Other" } })));
    await assertSucceeds(setDoc(doc(as(member), `organizations/${ORG}/lookVersions/v3`), look(member, { logo, head })));
  });

  it("letters' design is kept by those who set up members; an issued letter keeps its design", async () => {
    await give(member.email, ["people.setup"]);
    const L = `organizations/${ORG}/settings/letters`;
    await assertSucceeds(setDoc(doc(as(member), L), { heading: "", closing: "", signers: [], design: { layout: "modern", hidden: [] }, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), L), { heading: "", closing: "", signers: [], extra: 1, ...stamp(member) }));
    await assertFails(setDoc(doc(as(stranger), L), { heading: "", closing: "", signers: [], ...stamp(stranger) }));
  });
});


describe("fees (2026-12-19)", () => {
  const PAY = (id) => `organizations/${ORG}/feePayments/${id}`;
  const SETTINGS = `organizations/${ORG}/settings/fees`;
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const payment = (person, extra = {}) => ({ person: "p1", personName: "Aishath Ali", fee: "f1", from: "2027-01-01", periods: 3,
    amount: 30000, date: "2027-01-05", recordedBy: person.email, recordedByName: "Treasurer", note: "", financeEntry: "",
    cancelled: false, cancelReason: "", ...stamp(person), ...extra });
  const settings = (person, extra = {}) => ({ currency: "MVR", fees: [{ id: "f1", name: "Membership", amount: 10000, period: "monthly",
    startsOn: "2027-01-01", kinds: [], stoppedOn: "" }], ...stamp(person), ...extra });
  // The platform gives the organisation Fees first; the member p1 is linked to member@ (their own fee card).
  beforeEach(() => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "finance", "fees"] });
    await setDoc(doc(db, `organizations/${ORG}/selfLinks/${member.email}`), { member: "p1", updatedBy: "seed", updatedAt: new Date() });
  }));

  it("nobody records fees until the platform gives the organisation Fees", async () => {
    await give(treasurer.email, ["fees.record"]);
    await env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "finance"] }));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer), "fees.recorded"));
  });

  it("fees are set by those who set them up, each change with its history", async () => {
    await give(treasurer.email, ["fees.record"]);
    await assertFails(setA(treasurer, SETTINGS, settings(treasurer), "fees.setup"));
    await give(treasurer.email, ["fees.setup", "fees.record"]);
    await assertFails(setDoc(doc(as(treasurer), SETTINGS), settings(treasurer)));
    await assertFails(setA(treasurer, SETTINGS, settings(treasurer, { other: 1 }), "fees.setup"));
    await assertSucceeds(setA(treasurer, SETTINGS, settings(treasurer), "fees.setup"));
  });

  it("payments are recorded with their history, by those who record fees, as themselves, sound and not cancelled", async () => {
    await assertFails(setA(member, PAY("a1"), payment(member), "fees.recorded"));
    await give(treasurer.email, ["fees.record"]);
    await assertFails(setDoc(doc(as(treasurer), PAY("a1")), payment(treasurer)));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer), "finance.added"));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer, { recordedBy: owner.email }), "fees.recorded"));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer, { amount: 0 }), "fees.recorded"));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer, { periods: 121 }), "fees.recorded"));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer, { from: "1 January" }), "fees.recorded"));
    await assertFails(setA(treasurer, PAY("a1"), payment(treasurer, { cancelled: true, cancelReason: "x" }), "fees.recorded"));
    await assertSucceeds(setA(treasurer, PAY("a1"), payment(treasurer), "fees.recorded"));
  });

  it("a payment is only ever cancelled, once, with why; never changed or removed", async () => {
    await give(treasurer.email, ["fees.record"]);
    await assertSucceeds(setA(treasurer, PAY("a1"), payment(treasurer), "fees.recorded"));
    await assertFails(updA(treasurer, PAY("a1"), { amount: 1, ...stamp(treasurer) }, "fees.cancelled"));
    await assertFails(updA(treasurer, PAY("a1"), { cancelled: true, cancelReason: "", ...stamp(treasurer) }, "fees.cancelled"));
    await assertFails(updA(treasurer, PAY("a1"), { cancelled: true, cancelReason: "Recorded twice", ...stamp(treasurer) }, "fees.recorded"));
    await assertSucceeds(updA(treasurer, PAY("a1"), { cancelled: true, cancelReason: "Recorded twice", ...stamp(treasurer) }, "fees.cancelled"));
    await assertFails(updA(treasurer, PAY("a1"), { cancelled: true, cancelReason: "Again", ...stamp(treasurer) }, "fees.cancelled"));
    await assertFails(deleteDoc(doc(as(treasurer), PAY("a1"))));
    // Only the owner, clearing test entries before real use (never once real use has started).
    await assertFails(deleteDoc(doc(as(owner), PAY("a1"))));
    await env.withSecurityRulesDisabled((c) => deleteDoc(doc(c.firestore(), `organizations/${ORG}/settings/live`)));
    await assertSucceeds(deleteDoc(doc(as(owner), PAY("a1"))));
  });

  it("each member reads their own payments only; those who record fees read all", async () => {
    await give(treasurer.email, ["fees.record"]);
    await assertSucceeds(setA(treasurer, PAY("a1"), payment(treasurer), "fees.recorded"));
    await assertSucceeds(setA(treasurer, PAY("a2"), payment(treasurer, { person: "p2", personName: "Ahmed" }), "fees.recorded"));
    await give(member.email, []);
    await assertSucceeds(getDoc(doc(as(member), PAY("a1"))));
    await assertSucceeds(getDocs(query(collection(as(member), `organizations/${ORG}/feePayments`), where("person", "==", "p1"))));
    await assertFails(getDoc(doc(as(member), PAY("a2"))));
    await assertFails(getDocs(collection(as(member), `organizations/${ORG}/feePayments`)));
    await assertSucceeds(getDocs(collection(as(treasurer), `organizations/${ORG}/feePayments`)));
    await assertFails(getDoc(doc(as(stranger), PAY("a1"))));
  });
});

describe("where a notice's response stands (2026-12-19)", () => {
  const path = `organizations/${ORG}/notices/n1`;
  const H = `${path}/responses/${member.email}/handling/status`;
  const handling = (by, extra = {}) => ({ status: "handling", handler: by.email, handlerName: "Treasurer", by: by.email, byName: "Treasurer",
    at: serverTimestamp(), ...extra });
  beforeEach(() => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await updateDoc(doc(db, `organizations/${ORG}`), { features: ["people", "notices"] });
    await setDoc(doc(db, path), { title: "Class opening", text: "Apply", pinned: false, until: "", postedOn: "2026-12-19",
      postedBy: owner.email, postedByName: "Owner", changedOn: "", responding: { fromRecord: [], questions: [], closesOn: "", most: 0 },
      updatedBy: "seed", updatedAt: new Date() });
    await setDoc(doc(db, `${path}/responses/${member.email}`), { name: "Member", record: [], values: {}, on: "2026-12-19", changedOn: "", at: new Date() });
  }));

  it("those who see the responses say where one stands; the sender reads it and cannot change it", async () => {
    await assertFails(setDoc(doc(as(treasurer), H), handling(treasurer)));
    await env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${treasurer.email}`), { permissions: ["notices.responses"] }));
    await assertFails(setDoc(doc(as(treasurer), H), handling(treasurer, { status: "lost" })));
    await assertFails(setDoc(doc(as(treasurer), H), handling(treasurer, { by: owner.email })));
    await assertFails(setDoc(doc(as(treasurer), H), handling(treasurer, { extra: 1 })));
    await assertSucceeds(setDoc(doc(as(treasurer), H), handling(treasurer)));
    await assertSucceeds(setDoc(doc(as(treasurer), H), handling(treasurer, { status: "done" })));
    await assertSucceeds(getDoc(doc(as(member), H)));
    await assertFails(setDoc(doc(as(member), H), handling(member, { status: "done" })));
    await assertFails(getDoc(doc(as(stranger), H)));
  });
});

describe("posting one kind of notice on the board (2026-12-19)", () => {
  const P = (id) => `organizations/${ORG}/notices/${id}`;
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const notice = (person, extra = {}) => ({ title: "Arabic class opens", text: "Apply", pinned: false, until: "", postedOn: "2026-12-19",
    postedBy: person.email, postedByName: "Someone", changedOn: "", ...stamp(person), ...extra });
  const opening = { responding: { fromRecord: [], questions: [], closesOn: "", most: 0, joinsClasses: [{ id: "c1", name: "Arabic" }] } };
  beforeEach(() => env.withSecurityRulesDisabled((c) => updateDoc(doc(c.firestore(), `organizations/${ORG}`), { features: ["people", "notices"] })));

  it("one given class openings posts only those, as themselves, and manages only their own", async () => {
    await give(member.email, ["notices.classes"]);
    await assertFails(setDoc(doc(as(member), P("a")), notice(member)));
    await assertFails(setDoc(doc(as(member), P("a")), notice(member, { responding: { fromRecord: [], questions: [], closesOn: "", most: 0 } })));
    await assertFails(setDoc(doc(as(member), P("a")), notice(treasurer, opening)));
    await assertSucceeds(setDoc(doc(as(member), P("a")), notice(member, opening)));
    await assertSucceeds(updateDoc(doc(as(member), P("a")), { text: "Apply by Friday", ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), P("a")), { responding: null, ...stamp(member) }));
    // They see who read it and the requests to join; not another's notice.
    await assertSucceeds(getDocs(collection(as(member), `${P("a")}/reads`)));
    await assertSucceeds(getDocs(collection(as(member), `${P("a")}/responses`)));
    await assertSucceeds(setDoc(doc(as(owner), P("b")), notice(owner, opening)));
    await assertFails(updateDoc(doc(as(member), P("b")), { text: "Mine now", ...stamp(member) }));
    await assertFails(deleteDoc(doc(as(member), P("b"))));
    await assertFails(getDocs(collection(as(member), `${P("b")}/responses`)));
    await assertSucceeds(deleteDoc(doc(as(member), P("a"))));
  });
});

describe("the organisation's profile (2026-12-20)", () => {
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const P = `organizations/${ORG}/settings/profile`;
  const words = (person, extra = {}) => ({ otherNames: "", mission: "Equal access in all aspects of life.", vision: "", founded: "2010",
    registration: "", address: "", contacts: "", achievements: [{ id: "a1", title: "Annual camp", date: "2026", about: "" }], ...stamp(person), ...extra });

  it("its words by those who run the organisation; read by every member, nobody outside", async () => {
    await assertFails(setDoc(doc(as(member), P), words(member)));
    await give(member.email, ["org.manage"]);
    await assertSucceeds(setDoc(doc(as(member), P), words(member)));
    await assertFails(setDoc(doc(as(member), P), words(member, { secret: 1 })));
    await assertFails(setDoc(doc(as(member), P), words(member, { mission: "x".repeat(1001) })));
    await assertSucceeds(getDoc(doc(as(treasurer), P)));
    await assertFails(getDoc(doc(as(stranger), P)));
  });

  it("its name in each language and a short name (2026-12-21); the earlier app's profile still saves", async () => {
    await give(member.email, ["org.manage"]);
    await assertSucceeds(setDoc(doc(as(member), P), words(member, { names: { en: "Blind and Visually Impaired Society of Maldives", dv: "ބީވިސަމް" }, shortName: "BVISM" })));
    await assertSucceeds(setDoc(doc(as(member), P), words(member), { merge: true }));
    // Any language the app may add (owner, 2026-12-29), a few at most.
    await assertSucceeds(setDoc(doc(as(member), P), words(member, { names: { en: "BVISM", fr: "Société" } })));
    await assertFails(setDoc(doc(as(member), P), words(member, { names: Object.fromEntries([...Array(13).keys()].map((i) => ["l" + i, "x"])) })));
    await assertFails(setDoc(doc(as(member), P), words(member, { names: { en: "x".repeat(151) } })));
    await assertFails(setDoc(doc(as(member), P), words(member, { shortName: "x".repeat(21) })));
    await assertFails(setDoc(doc(as(member), P), words(member, { names: "BVISM" })));
  });

  it("its member counts (numbers only) are kept by those who may list members, who change nothing else", async () => {
    await env.withSecurityRulesDisabled((c) => setDoc(doc(c.firestore(), P), words({ uid: "seed" }, { updatedAt: new Date() })));
    const counts = { total: 3, on: "2026-12-20", byCategory: [{ name: "General member", n: 2 }] };
    await assertFails(setDoc(doc(as(member), P), { counts, ...stamp(member) }, { merge: true }));
    await give(member.email, ["people.list"]);
    await assertSucceeds(setDoc(doc(as(member), P), { counts, ...stamp(member) }, { merge: true }));
    await assertFails(setDoc(doc(as(member), P), { mission: "Changed", ...stamp(member) }, { merge: true }));
    await assertFails(setDoc(doc(as(member), P), { counts: { ...counts, names: ["Ali"] }, ...stamp(member) }, { merge: true }));
  });
});

describe("signatures (2026-12-20)", () => {
  const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
    updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
  const img = Bytes.fromUint8Array(new Uint8Array(2000).fill(7));
  const mine = (person, extra = {}) => ({ image: img, approved: false, approvedBy: "", name: "A member", ...stamp(person), ...extra });

  it("each adds their own, which waits; those who manage access approve; documents keep only the approved one", async () => {
    const S = `organizations/${ORG}/signatures/${member.email}`;
    await assertSucceeds(setDoc(doc(as(member), S), mine(member)));
    await assertFails(setDoc(doc(as(member), S), mine(member, { approved: true })));
    await assertFails(setDoc(doc(as(treasurer), S), mine(treasurer)));
    await assertFails(setDoc(doc(as(member), S), mine(member, { image: Bytes.fromUint8Array(new Uint8Array(61441)) })));
    // Waiting: read by its owner and those who approve, not by other members.
    await give(treasurer.email, ["people.view"]);
    await assertFails(getDoc(doc(as(treasurer), S)));
    const V = `organizations/${ORG}/signatureVersions/v1`;
    await assertFails(setDoc(doc(as(member), V), { email: member.email, image: img, ...stamp(member) }));
    await assertFails(updateDoc(doc(as(member), S), { approved: true, approvedBy: "Me", ...stamp(member) }));
    await give(treasurer.email, ["access.manage"]);
    await assertSucceeds(getDoc(doc(as(treasurer), S)));
    await assertSucceeds(updateDoc(doc(as(treasurer), S), { approved: true, approvedBy: "Treasurer", ...stamp(treasurer) }));
    await assertFails(updateDoc(doc(as(treasurer), S), { image: Bytes.fromUint8Array(new Uint8Array(5)), ...stamp(treasurer) }));
    // Approved: every member reads it, and a document keeps it exactly, never changed.
    await give(treasurer.email, ["people.view"]);
    await assertSucceeds(getDoc(doc(as(treasurer), S)));
    await assertFails(setDoc(doc(as(owner), V), { email: member.email, image: Bytes.fromUint8Array(new Uint8Array(3)), ...stamp(owner) }));
    await assertSucceeds(setDoc(doc(as(owner), V), { email: member.email, image: img, ...stamp(owner) }));
    await assertFails(updateDoc(doc(as(owner), V), { image: img, ...stamp(owner) }));
    await assertFails(getDoc(doc(as(stranger), V)));
    // Changed by its owner: it waits again.
    await assertSucceeds(setDoc(doc(as(member), S), mine(member, { image: Bytes.fromUint8Array(new Uint8Array(10).fill(1)) })));
  });
});

describe("the annual report's design (2026-12-20)", () => {
  it("is kept by those who make the report, read by members", async () => {
    const give = (email, permissions) => env.withSecurityRulesDisabled((c) =>
      updateDoc(doc(c.firestore(), `organizations/${ORG}/accounts/${email}`), { permissions }));
    const D = `organizations/${ORG}/settings/reportDesign`;
    const design = { layout: "classic", hidden: [], elements: [{ id: "f", kind: "box", x: 25, y: 25, w: 545, h: 792, pages: "every" }] };
    await assertFails(setDoc(doc(as(member), D), { design, ...stamp(member) }));
    await give(member.email, ["reports.edit"]);
    await assertSucceeds(setDoc(doc(as(member), D), { design, ...stamp(member) }));
    await assertFails(setDoc(doc(as(member), D), { design, other: 1, ...stamp(member) }));
    await assertSucceeds(getDoc(doc(as(treasurer), D)));
  });
});
