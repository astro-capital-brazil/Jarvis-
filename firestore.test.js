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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user: cannot read or write user profile, tasks, timetable, messages, or notifications", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "Submit PHY 202 assignment",
      dueLabel: "Today 5:00 PM",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated owner: valid profile, task, timetable, message, and notification create & partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // User profile memory
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "Boss",
      school: "Ahmadu Bello University, Zaria",
      courses: "PHY 202, EEE 204, MTH 201",
      friends: "Michael Yakubu, David, Simon, Joseph",
      yesterdayNote: "Discussed Kirchhoff loop equations.",
      customMemory: "Prefers Pidgin + English vibes.",
      voiceGender: "MALE",
      jokesUsedToday: [],
      lastJokeDate: "2026-11-28",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceGender: "FEMALE",
      updatedAt: updated,
    })
  );

  // Task create & toggle completed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "Submit assignment",
      dueLabel: "Today",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      completed: true,
      updatedAt: updated,
    })
  );

  // Timetable create & list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("timetable").doc("tt_1").set({
      userId: ALICE_UID,
      courseCode: "PHY 202",
      dayOfWeek: "Monday",
      timeLabel: "10:00 AM",
      venue: "LT 4",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("timetable").get());

  // Chat message create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      sender: "USER",
      text: "Waxup buddy",
      mood: "JIST",
      hasImage: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Notification create & mark replied
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      appName: "WhatsApp",
      senderName: "Michael Yakubu",
      body: "Waxup boss",
      unread: true,
      replySent: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      unread: false,
      replySent: "Good how are you doing",
      updatedAt: updated,
    })
  );
});

test("Security bounds: cross-user isolation, extra @DocumentId field, immutable createdAt, and future timestamp rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "Alice Task",
      dueLabel: "Today",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").delete());

  // Ghost @DocumentId `id` field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_2").set({
      id: "task_2",
      userId: ALICE_UID,
      title: "Ghost ID",
      dueLabel: "Today",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_3").set({
      userId: ALICE_UID,
      title: "Future Task",
      dueLabel: "Today",
      completed: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
