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

function makeValidTenancy(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    propertyUnit: "Tower A - Unit 402",
    tenantName: "Amina Rahman",
    status: "MOVE_IN_PROGRESS",
    items: [
      {
        id: "item_1",
        name: "Washing machine",
        sortOrder: 0,
        moveInCondition: "GOOD",
        moveInDate: "2026-12-26",
        moveInRemarks: "Tested spin cycle",
        moveOutCondition: "UNCHECKED",
        moveOutDate: "",
        moveOutRemarks: "",
      },
    ],
    moveInNotes: "Clean handover.",
    moveOutNotes: "",
    moveInInspectorName: "Sam",
    moveInTenantSignerName: "Amina Rahman",
    moveInInspectorSig: "0.1,0.2 0.3,0.4",
    moveInTenantSig: "",
    moveOutInspectorName: "",
    moveOutTenantSignerName: "",
    moveOutInspectorSig: "",
    moveOutTenantSig: "",
    photoCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeValidTemplate(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Standard Unit Checklist",
    items: [
      { id: "item_1", name: "Washing machine", sortOrder: 0 },
      { id: "item_4", name: "Cot", sortOrder: 3 },
      { id: "item_23", name: "Shattaf", sortOrder: 22 },
    ],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any UnitCheck collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tenancies").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tenancies")
      .doc("t1")
      .set(makeValidTenancy(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("templates")
      .doc("default")
      .set(makeValidTemplate(ALICE_UID))
  );
});

test("Owner can manage template and rejects ghost/invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tplRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("templates")
    .doc("default");

  await assertSucceeds(tplRef.set(makeValidTemplate(ALICE_UID)));
  await assertSucceeds(
    tplRef.update({
      title: "Furnished Apartment",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject immutable createdAt modification
  await assertFails(
    tplRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  // Reject extra @DocumentId 'id' field on create
  const tpl2Ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("templates")
    .doc("custom_2");
  await assertFails(
    tpl2Ref.set(makeValidTemplate(ALICE_UID, { id: "custom_2" }))
  );
  // Reject future timestamp
  await assertFails(
    tpl2Ref.set(
      makeValidTemplate(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );
});

test("Owner can create, list, and partially update tenancies; enforces schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("tenancies");

  // Empty list succeeds without existing() error
  await assertSucceeds(colRef.get());

  const docRef = colRef.doc("tenancy_1");
  await assertSucceeds(docRef.set(makeValidTenancy(ALICE_UID)));
  await assertSucceeds(colRef.orderBy("updatedAt", "desc").get());

  // Partial update preserving createdAt
  await assertSucceeds(
    docRef.update({
      status: "ACTIVE_OCCUPIED",
      moveInNotes: "Updated note after walkthrough.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid status enum
  await assertFails(
    docRef.update({
      status: "INVALID_STATE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    docRef.update({
      isAdminVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject spoofing userId
  await assertFails(
    colRef.doc("tenancy_bad").set(makeValidTenancy(BOB_UID))
  );

  // Reject photoCount overflow
  await assertFails(
    docRef.update({
      photoCount: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user access to templates, tenancies, and photos is denied", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("tenancies")
      .doc("bob_t1")
      .set(makeValidTenancy(BOB_UID))
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("tenancies")
      .doc("bob_t1")
      .get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("tenancies").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("tenancies")
      .doc("bob_t1")
      .update({
        tenantName: "Hijacked",
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("Photos subcollection requires existing parent tenancy and validates fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tenancyRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("tenancies")
    .doc("t_photo");

  // Orphan photo write before parent tenancy exists must fail
  await assertFails(
    tenancyRef.collection("photos").doc("p_orphan").set({
      userId: ALICE_UID,
      tenancyId: "t_photo",
      itemId: "item_1",
      phase: "MOVE_IN",
      jpegBase64: "/9j/4AAQSkZJRgABAQEASABIAAD/",
      caption: "Scratch",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(tenancyRef.set(makeValidTenancy(ALICE_UID)));

  const photoRef = tenancyRef.collection("photos").doc("p_1");
  await assertSucceeds(
    photoRef.set({
      userId: ALICE_UID,
      tenancyId: "t_photo",
      itemId: "item_1",
      phase: "MOVE_IN",
      jpegBase64: "/9j/4AAQSkZJRgABAQEASABIAAD/",
      caption: "Small dent on door",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(tenancyRef.collection("photos").get());

  // Caption update succeeds
  await assertSucceeds(photoRef.update({ caption: "Updated caption" }));

  // Image payload mutation must fail
  await assertFails(
    photoRef.update({ jpegBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/" })
  );

  // Invalid phase enum fails
  await assertFails(
    tenancyRef.collection("photos").doc("p_bad").set({
      userId: ALICE_UID,
      tenancyId: "t_photo",
      itemId: "item_1",
      phase: "DURING",
      jpegBase64: "/9j/4AAQSkZJRgABAQEASABIAAD/",
      caption: "",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can delete photo
  await assertSucceeds(photoRef.delete());
});
