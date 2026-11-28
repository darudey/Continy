const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dualbridge_1";
const BOB_UID = "bob_dualbridge_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write presets, tasks, or history", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(db.collection(`users/${ALICE_UID}/presets`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/history`).get());

  await assertFails(
    db.doc(`users/${ALICE_UID}/presets/preset_1`).set({
      userId: ALICE_UID,
      title: "Unauthorized",
      category: "BRIDGE",
      promptText: "Review this",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, list, partial update, and delete PromptPreset matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // List on empty subcollection succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/presets`).get());

  // Valid create (no @DocumentId 'id' field)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/presets/preset_1`).set({
      userId: ALICE_UID,
      title: "Code Review",
      category: "BRIDGE",
      promptText: "Review this output and list bugs:",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update (preserves createdAt and userId)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/presets/preset_1`).update({
      title: "Deep Code Review",
      category: "BRIDGE",
      promptText: "Inspect carefully for edge cases:",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field (shadow update attack)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/presets/preset_2`).set({
      id: "preset_2",
      userId: ALICE_UID,
      title: "Bad ID Field",
      category: "BRIDGE",
      promptText: "Test",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/presets/preset_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/presets/preset_future`).set({
      userId: ALICE_UID,
      title: "Future",
      category: "BRIDGE",
      promptText: "Test",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/presets/preset_1`).delete());
});

test("Cross-user isolation denies Bob from accessing Alice's presets, tasks, and history", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/presets/p1`).set({
      userId: ALICE_UID,
      title: "Private",
      category: "BRIDGE",
      promptText: "Secret template",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/presets/p1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/presets`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/presets/p1`).update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/presets/p1`).delete());
});

test("TaskCheckpoint enforces schema, updates, and terminal COMPLETED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task_1`).set({
      userId: ALICE_UID,
      targetProfile: "profile_A",
      status: "RUNNING",
      continuationPrompt: "Continue with the next batch.",
      completionMarker: "TASK_COMPLETE",
      batchesSent: 0,
      maxBatches: 5,
      lastResponseHash: "",
      stopReason: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Progress update succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      status: "COMPLETED",
      batchesSent: 3,
      lastResponseHash: "450:12345",
      stopReason: "Completion marker detected",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal COMPLETED lock prevents further updates
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      status: "RUNNING",
      batchesSent: 4,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ordered query matching Kotlin repository succeeds
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).orderBy("updatedAt", "desc").limit(10).get()
  );
});

test("BridgeHistoryEntry allows create/list/delete and blocks updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/history/hist_1`).set({
      userId: ALICE_UID,
      direction: "A_TO_B",
      previewText: "Bridged response snippet",
      charCount: 24,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/history/hist_1`).update({
      previewText: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/history`).orderBy("createdAt", "desc").limit(30).get()
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/history/hist_1`).delete());
});
