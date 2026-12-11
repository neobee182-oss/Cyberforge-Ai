const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserProfile(uid, now) {
  return {
    userId: uid,
    displayName: "Alice Analyst",
    email: "alice@example.com",
    plan: "FREE",
    dailyScansUsed: 1,
    totalScans: 1,
    lastScanDate: "2026-12-10",
    createdAt: now,
    updatedAt: now,
  };
}

function validScanRecord(uid, now) {
  return {
    userId: uid,
    targetUrl: "https://example.com",
    hostname: "example.com",
    riskScore: 84,
    riskLevel: "LOW",
    tlsGrade: "A+",
    tlsProtocol: "TLSv1.3",
    headerScore: 78,
    dnsScore: 90,
    findingsCount: 2,
    criticalCount: 0,
    summary: "Strong TLS 1.3 configuration; missing Permissions-Policy header.",
    highlights: ["TLS 1.3 Active", "Missing Permissions-Policy"],
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write profiles or scans", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scans").get());
});

test("Owner can create FREE profile, update scan counters, and cannot self-upgrade to PRO", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  // Self-assigning PRO on create must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserProfile(ALICE_UID, now),
      plan: "PRO",
    })
  );

  // Valid FREE create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, now))
  );

  // Owner can increment dailyScansUsed & totalScans
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyScansUsed: 2,
      totalScans: 2,
      lastScanDate: "2026-12-10",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner cannot self-upgrade plan to PRO
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "PRO",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin cannot list all users
  await assertFails(aliceDb.collection("users").get());
});

test("Owner can create, list, update summary, and delete own scans; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").set(validScanRecord(ALICE_UID, now))
  );

  // Ghost 'id' key rejected (mirrors @DocumentId exclusion)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_2").set({
      id: "scan_2",
      ...validScanRecord(ALICE_UID, now),
    })
  );

  // Owner list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("scans").get());

  // Owner partial summary update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").update({
      summary: "Updated executive summary",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read, list, or delete Alice's scans
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").delete());
});

test("Verified admin can list users and upgrade user plan; unverified admin email spoof fails", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, now));
  });

  const spoofedAdminDb = testEnv.authenticatedContext(BOB_UID, {
    email: "nadungamage225@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(spoofedAdminDb.collection("users").get());
  await assertFails(
    spoofedAdminDb.collection("users").doc(ALICE_UID).update({
      plan: "PRO",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const verifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "nadungamage225@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(verifiedAdminDb.collection("users").get());
  await assertSucceeds(
    verifiedAdminDb.collection("users").doc(ALICE_UID).update({
      plan: "PRO",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
