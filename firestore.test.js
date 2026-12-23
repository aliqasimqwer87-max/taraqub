const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user cannot read or write profiles, queues, or rounds", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/answer_queue`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/rounds`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      showAvatars: true,
      autoAdvanceQueue: false,
      smartArabicMatch: true,
      privacyMaskInQueue: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create, read, and partially update UserProfile with HTTPS/WSS guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "ربيع العراقي",
      email: "rabie@gmail.com",
      tiktokUsername: "rabie_live",
      developerTiktokUrl: "https://www.tiktok.com/@rabie",
      wssBridgeUrl: "wss://ws.eulerstream.com/live",
      showAvatars: true,
      autoAdvanceQueue: false,
      smartArabicMatch: true,
      privacyMaskInQueue: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      showAvatars: false,
      tiktokUsername: "taraqqub_host",
      updatedAt: updated,
    })
  );

  // Reject insecure http/ws schemes
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      wssBridgeUrl: "ws://insecure.example.com",
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt tampering
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
});

test("Owner manages 40-answer queue items and bounds are enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/answer_queue`).doc("item_0").set({
      userId: ALICE_UID,
      orderIndex: 0,
      promptLabel: "الجولة 1",
      answers: ["الرياض", "مدينة الرياض"],
      normalizedAnswers: ["الرياض", "مدينه الرياض"],
      status: "WAITING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List matches repository query
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/answer_queue`).orderBy("orderIndex").get()
  );

  // Reject orderIndex > 39 (max 40 queued items)
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/answer_queue`).doc("item_40").set({
      userId: ALICE_UID,
      orderIndex: 40,
      promptLabel: "خارج الحد",
      answers: ["اختبار"],
      normalizedAnswers: ["اختبار"],
      status: "WAITING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject unexpected @DocumentId 'id' key
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/answer_queue`).doc("item_bad").set({
      id: "item_bad",
      userId: ALICE_UID,
      orderIndex: 1,
      promptLabel: "خاطئ",
      answers: ["جواب"],
      normalizedAnswers: ["جواب"],
      status: "WAITING",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Completed round history is immutable and isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/rounds`).doc("round_1").set({
      userId: ALICE_UID,
      promptLabel: "عاصمة المملكة",
      revealedAnswer: "الرياض",
      tiktokUsername: "taraqqub_host",
      totalParticipants: 18,
      topWinners: [
        { rank: 1, username: "ahmed", comment: "الرياض", deltaMs: 240 },
      ],
      mode: "SIMULATION",
      createdAt: created,
    })
  );

  // Updates to completed round history are denied
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/rounds`).doc("round_1").update({
      revealedAnswer: "جدة",
    })
  );

  // Cross-user read/list denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/rounds/round_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/answer_queue`).get());

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/rounds`).doc("round_future").set({
      userId: ALICE_UID,
      promptLabel: "مستقبلي",
      revealedAnswer: "اختبار",
      tiktokUsername: "taraqqub_host",
      totalParticipants: 1,
      topWinners: [],
      mode: "LIVE",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
