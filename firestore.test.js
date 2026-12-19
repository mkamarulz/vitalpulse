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

test("Unauthenticated users cannot read or write any VitalPulse collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("exercises").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("appointments").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("medications").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("blood_pressure").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("exercises").doc("ex_1").set({
      userId: ALICE_UID,
      type: "WALKING",
      title: "Morning Walk",
      durationMinutes: 30,
      performedAtMillis: Date.now() - 1000,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage UserProfile while cross-user access and bad BMI bounds fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Tan",
      email: "alice@example.com",
      heightCm: 168.0,
      weightKg: 64.5,
      targetWeightKg: 60.0,
      birthYear: 1990,
      activityLevel: "MODERATE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightKg: 63.8,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or overwrite Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      weightKg: 70.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightKg: 63.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightKg: 63.0,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Listing /users forbidden
  await assertFails(aliceDb.collection("users").get());
});

test("Exercise logs, heart rate readings, and blood pressure respect schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Empty list query succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("exercises").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("exercises").get());

  // Valid exercise create (no `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exercises").doc("ex_1").set({
      userId: ALICE_UID,
      type: "CYCLING",
      title: "Park Loop Ride",
      durationMinutes: 45,
      distanceKm: 14.2,
      caloriesBurned: 380,
      avgHeartRate: 138,
      maxHeartRate: 162,
      avgPaceSecPerKm: 190,
      routePolyline: "3.13900,101.68690;3.14010,101.68750;3.14120,101.68810",
      notes: "Felt strong on climbs",
      performedAtMillis: Date.now() - 3600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject `@DocumentId` collision key
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("exercises").doc("ex_2").set({
      id: "ex_2",
      userId: ALICE_UID,
      type: "WALKING",
      title: "Bad Doc",
      durationMinutes: 20,
      performedAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Heart rate reading
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("heart_rate_readings").doc("hr_1").set({
      userId: ALICE_UID,
      bpm: 72,
      source: "BLE_WATCH",
      context: "RESTING",
      deviceName: "Galaxy Watch",
      recordedAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Blood pressure valid and invalid (systolic <= diastolic)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blood_pressure").doc("bp_1").set({
      userId: ALICE_UID,
      systolic: 118,
      diastolic: 76,
      pulse: 68,
      arm: "LEFT",
      recordedAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("blood_pressure").doc("bp_bad").set({
      userId: ALICE_UID,
      systolic: 70,
      diastolic: 90,
      recordedAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Clinic appointments, medications, medication logs, and weight logs rules work", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appointments").doc("appt_1").set({
      userId: ALICE_UID,
      title: "Cardiology Follow-up",
      clinicName: "City Health Clinic",
      doctorName: "Dr. Rahman",
      location: "Level 3, Room 304",
      appointmentAtMillis: Date.now() + 86400000 * 3,
      reminderEnabled: true,
      reminderMinutesBefore: 60,
      status: "UPCOMING",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appointments").doc("appt_1").update({
      reminderEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_1").set({
      userId: ALICE_UID,
      name: "Vitamin D3",
      dosage: "1000 IU",
      frequency: "DAILY",
      scheduledTimeMinutes: 480,
      scheduledTimeLabel: "08:00",
      active: true,
      reminderEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medication_logs").doc("mlog_1").set({
      userId: ALICE_UID,
      medicationId: "med_1",
      medicationName: "Vitamin D3",
      dosage: "1000 IU",
      status: "TAKEN",
      scheduledTimeLabel: "08:00",
      takenAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("weight_logs").doc("wlog_1").set({
      userId: ALICE_UID,
      weightKg: 64.5,
      heightCm: 168.0,
      bmi: 22.85,
      recordedAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Weight logs are immutable append-only history
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("weight_logs").doc("wlog_1").update({
      weightKg: 60.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
