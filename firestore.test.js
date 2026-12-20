const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validDevicePayload(userId, now) {
  return {
    userId,
    deviceName: "Google Pixel 9",
    manufacturer: "Google",
    model: "Pixel 9",
    androidRelease: "15",
    sdkInt: 35,
    securityPatch: "2026-11-05",
    overallScore: 86,
    criticalCount: 1,
    watchCount: 2,
    stableCount: 28,
    totalApps: 31,
    launcherPackage: "com.google.android.apps.nexuslauncher",
    launcherName: "Pixel Launcher",
    launcherVersion: "15.1",
    launcherScore: 92,
    launcherCount: 2,
    freeStorageMb: 42000,
    totalStorageMb: 128000,
    availableMemoryMb: 3100,
    totalMemoryMb: 12000,
    lowRamProfile: false,
    legacyOs: false,
    issueCount: 2,
    systemIssues: ["Multiple launchers competing", "1 app critical target API"],
    createdAt: now,
    updatedAt: now,
  };
}

function validIncidentPayload(userId, now) {
  return {
    userId,
    deviceId: "dev_pixel_9",
    deviceLabel: "Google Pixel 9",
    packageName: "com.google.android.apps.nexuslauncher",
    appName: "Pixel Launcher",
    versionNameAtLog: "15.1",
    versionCodeAtLog: 15100,
    symptomType: "FREEZE_ANR",
    severity: "HIGH",
    note: "Home screen froze when returning from split screen",
    resolved: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validPrefsPayload(userId, now) {
  return {
    userId,
    stalenessThresholdDays: 180,
    includeSystemApps: true,
    localAlertsEnabled: true,
    themePreference: "DARK",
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

test("Unauthenticated users cannot read or write any AppGuard collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set(validDevicePayload(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("incidents").doc("inc_1").set(validIncidentPayload(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set(validPrefsPayload(ALICE_UID, now))
  );
});

test("Owner can create, list, update, and delete device stability reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_pixel_9");

  await assertSucceeds(ref.set(validDevicePayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").get());

  await assertSucceeds(
    ref.update({
      overallScore: 94,
      issueCount: 0,
      systemIssues: [],
      updatedAt: updated,
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_ghost").set({
      ...validDevicePayload(ALICE_UID, created),
      id: "dev_ghost",
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_future").set(
      validDevicePayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject immutable createdAt mutation
  await assertFails(ref.update({ createdAt: updated, updatedAt: updated }));

  // Reject out-of-bounds score
  await assertFails(ref.update({ overallScore: 150, updatedAt: updated }));

  await assertSucceeds(ref.delete());
});

test("Cross-user isolation blocks reading or mutating another user's devices and incidents", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("devices").doc("bob_dev").set(validDevicePayload(BOB_UID, created));
    await db.collection("users").doc(BOB_UID).collection("incidents").doc("bob_inc").set(validIncidentPayload(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("devices").doc("bob_dev").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("devices").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("incidents").doc("bob_inc").update({ resolved: true }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("incidents").doc("bob_inc").delete());
});

test("Owner can manage synced incidents with optional note omission and enum validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("incidents").doc("inc_launcher_1");

  const payloadWithoutNote = { ...validIncidentPayload(ALICE_UID, created) };
  delete payloadWithoutNote.note;
  await assertSucceeds(ref.set(payloadWithoutNote));

  await assertSucceeds(ref.update({ resolved: true, updatedAt: updated }));

  // Invalid enum rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("incidents").doc("inc_bad_enum").set({
      ...validIncidentPayload(ALICE_UID, created),
      symptomType: "UNKNOWN_TYPE",
    })
  );

  // Explicit null note rejected because Kotlin strips null optional fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("incidents").doc("inc_null_note").set({
      ...validIncidentPayload(ALICE_UID, created),
      note: null,
    })
  );
});

test("Owner can save preferences only under doc id 'settings' with valid bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings");

  await assertSucceeds(ref.set(validPrefsPayload(ALICE_UID, created)));
  await assertSucceeds(ref.update({ stalenessThresholdDays: 90, themePreference: "LIGHT", updatedAt: updated }));

  // Wrong document ID denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("other").set(validPrefsPayload(ALICE_UID, created))
  );

  // Out-of-bounds threshold denied
  await assertFails(ref.update({ stalenessThresholdDays: 1, updatedAt: updated }));
});
