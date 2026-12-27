const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_01";
const BOB_UID = "bob_uid_02";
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated access is denied everywhere", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("bookings").get());
});

test("User profile create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Aarav Kulkarni",
      email: "aarav@example.com",
      minArrivalSoc: 15,
      preferredSpeed: "FAST_DC",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      minArrivalSoc: 20,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      minArrivalSoc: 15,
      preferredSpeed: "ALL",
      isAdmin: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hack", updatedAt: ts }));
});

test("EV vehicles CRUD, list query, and @DocumentId absence check", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("nexon_ev_lr").set({
      userId: ALICE_UID,
      name: "Tata Nexon.ev LR",
      make: "Tata Motors",
      batteryCapacityKwh: 45.0,
      efficiencyKmPerKwh: 7.4,
      maxDcPowerKw: 60.0,
      connectorType: "CCS2",
      currentSocPercent: 78,
      active: true,
      starterPreset: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("nexon_ev_lr").update({
      currentSocPercent: 65,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject stray `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("zs_ev").set({
      id: "zs_ev",
      userId: ALICE_UID,
      name: "MG ZS EV",
      make: "MG",
      batteryCapacityKwh: 50.3,
      efficiencyKmPerKwh: 7.2,
      maxDcPowerKw: 50.0,
      connectorType: "CCS2",
      currentSocPercent: 80,
      active: false,
      starterPreset: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
});

test("Favourites, charging sessions terminal lock, and bookings demo flags", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favourites").doc("stn_hinjewadi_1").set({
      userId: ALICE_UID,
      stationId: "stn_hinjewadi_1",
      name: "Hinjewadi Phase 2 DC Hub",
      operator: "Tata Power EZ Charge (Demo)",
      locality: "Hinjewadi",
      maxPowerKw: 60.0,
      pricePerKwh: 19.5,
      createdAt: ts,
    })
  );

  // Charging session create + finalize + terminal lock
  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_01");
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      vehicleId: "nexon_ev_lr",
      vehicleName: "Tata Nexon.ev LR",
      stationId: "stn_hinjewadi_1",
      stationName: "Hinjewadi Phase 2 DC Hub",
      locality: "Hinjewadi",
      connectorType: "CCS2",
      startSocPercent: 28,
      endSocPercent: 28,
      energyKwh: 0.0,
      avgPowerKw: 48.0,
      durationSeconds: 0,
      estimatedCostInr: 0.0,
      demoSession: true,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    sessionRef.update({
      endSocPercent: 80,
      energyKwh: 23.4,
      durationSeconds: 1800,
      estimatedCostInr: 456.3,
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subsequent edit after COMPLETED must fail
  await assertFails(
    sessionRef.update({
      estimatedCostInr: 1.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Booking must set demoPayment == true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookings").doc("bk_bad").set({
      userId: ALICE_UID,
      stationId: "stn_baner_1",
      stationName: "Baner High Street Fast Hub",
      locality: "Baner",
      operator: "Statiq (Demo)",
      connectorType: "CCS2",
      slotLabel: "Today, 6:00 PM - 6:45 PM",
      estimatedKwh: 20.0,
      pricePerKwh: 18.0,
      totalCostInr: 360.0,
      upiRef: "DEMO-UPI-12345",
      invoiceNumber: "NV-DEMO-1001",
      demoPayment: false,
      status: "CONFIRMED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const bookingRef = aliceDb.collection("users").doc(ALICE_UID).collection("bookings").doc("bk_ok");
  await assertSucceeds(
    bookingRef.set({
      userId: ALICE_UID,
      stationId: "stn_baner_1",
      stationName: "Baner High Street Fast Hub",
      locality: "Baner",
      operator: "Statiq (Demo)",
      connectorType: "CCS2",
      slotLabel: "Today, 6:00 PM - 6:45 PM",
      estimatedKwh: 20.0,
      pricePerKwh: 18.0,
      totalCostInr: 360.0,
      upiRef: "DEMO-UPI-12345",
      invoiceNumber: "NV-DEMO-1001",
      demoPayment: true,
      status: "CONFIRMED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bookingRef.update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
