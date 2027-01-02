const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_echo_1";
const ADMIN_EMAIL = "echo.cloud76@gmail.com";
const STUDENT_UID = "student_alice_1";
const OTHER_STUDENT_UID = "student_bob_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_99", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function studentContext(uid = STUDENT_UID) {
  return testEnv.authenticatedContext(uid, {
    email: `${uid}@campus.edu`,
    email_verified: true,
  });
}

function validSubjectPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    name: "Python",
    slug: "python",
    colorKey: "teal",
    description: "Core syntax, scripts, and notebooks",
    visibility: "published",
    sortOrder: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validDocPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Python Basics Notes",
    description: "Variables, loops, and functions",
    subjectId: "python",
    subjectName: "Python",
    fileName: "python_basics.pdf",
    fileExtension: "pdf",
    mimeType: "application/pdf",
    sizeBytes: 245760,
    driveFileId: "1AbCdEfGhIjKlMnOpQrStUvWxYz",
    driveFolderId: "0FolderId123",
    driveDownloadUrl: "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz",
    driveWebViewLink: "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view",
    visibility: "published",
    uploaderUid: ADMIN_UID,
    uploaderName: "Admin Instructor",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated users cannot read or write subjects, documents, or profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("subjects").where("visibility", "==", "published").get());
  await assertFails(unauthDb.collection("documents").where("visibility", "==", "published").get());
  await assertFails(unauthDb.collection("subjects").doc("python").set(validSubjectPayload()));
  await assertFails(unauthDb.collection("documents").doc("doc_1").set(validDocPayload()));
});

test("Verified admin can create, update, list all, and delete subjects and documents", async () => {
  const db = adminContext().firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(db.collection("subjects").doc("python").set(validSubjectPayload({ createdAt: created, updatedAt: created })));
  await assertSucceeds(db.collection("documents").doc("doc_pub").set(validDocPayload({ visibility: "published", createdAt: created, updatedAt: created })));
  await assertSucceeds(db.collection("documents").doc("doc_draft").set(validDocPayload({ visibility: "draft", createdAt: created, updatedAt: created })));

  // Admin can list all documents including drafts
  await assertSucceeds(db.collection("documents").get());
  await assertSucceeds(db.collection("subjects").get());

  // Partial update preserving immutable fields succeeds
  await assertSucceeds(
    db.collection("documents").doc("doc_draft").update({
      title: "Python Basics Updated",
      visibility: "published",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating createdAt or uploaderUid
  await assertFails(
    db.collection("documents").doc("doc_pub").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    db.collection("documents").doc("doc_pub").update({
      uploaderUid: "other_uid",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field & @DocumentId 'id' key on create
  await assertFails(
    db.collection("documents").doc("doc_ghost").set(validDocPayload({ isVerified: true }))
  );
  await assertFails(
    db.collection("documents").doc("doc_with_id").set(validDocPayload({ id: "doc_with_id" }))
  );

  await assertSucceeds(db.collection("documents").doc("doc_draft").delete());
});

test("Email spoofing with email_verified=false is denied admin privileges", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  await assertFails(spoofDb.collection("subjects").doc("java").set(validSubjectPayload({ name: "Java", slug: "java" })));
  await assertFails(spoofDb.collection("documents").doc("doc_spoof").set(validDocPayload({ uploaderUid: "spoof_99" })));
  await assertFails(spoofDb.collection("documents").get());
});

test("Students can read published subjects and documents but cannot access drafts or unfiltered lists", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("subjects").doc("python").set(validSubjectPayload({ visibility: "published" }));
    await db.collection("subjects").doc("secret").set(validSubjectPayload({ name: "Secret", slug: "secret", visibility: "draft" }));
    await db.collection("documents").doc("doc_pub").set(validDocPayload({ visibility: "published" }));
    await db.collection("documents").doc("doc_draft").set(validDocPayload({ visibility: "draft" }));
  });

  const stuDb = studentContext().firestore();

  // Matching Kotlin queries with visibility == "published" succeed
  await assertSucceeds(stuDb.collection("subjects").where("visibility", "==", "published").get());
  await assertSucceeds(stuDb.collection("documents").where("visibility", "==", "published").get());
  await assertSucceeds(stuDb.collection("documents").doc("doc_pub").get());

  // Draft get and unfiltered list fail
  await assertFails(stuDb.collection("subjects").doc("secret").get());
  await assertFails(stuDb.collection("documents").doc("doc_draft").get());
  await assertFails(stuDb.collection("documents").get());
  await assertFails(stuDb.collection("subjects").get());

  // Students cannot write or delete documents or subjects
  await assertFails(stuDb.collection("documents").doc("doc_stu").set(validDocPayload({ uploaderUid: STUDENT_UID })));
  await assertFails(stuDb.collection("documents").doc("doc_pub").update({ title: "Hacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(stuDb.collection("documents").doc("doc_pub").delete());
  await assertFails(stuDb.collection("subjects").doc("python").delete());
});

test("User profiles are strictly owner-isolated and block role escalation", async () => {
  const aliceDb = studentContext(STUDENT_UID).firestore();
  const bobDb = studentContext(OTHER_STUDENT_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_UID).set({
      userId: STUDENT_UID,
      displayName: "Alice Student",
      lastOpenedDocIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_UID).update({
      lastOpenedDocIds: ["doc_pub"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject role injection
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Student can save registration details and accept Terms & Conditions
  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_UID).update({
      fullName: "Alice Student",
      branch: "CSE",
      email: "alice@campus.edu",
      phoneNumber: "9876543210",
      address: "Hostel Block B, Room 204",
      registrationCompleted: true,
      acceptedTermsVersion: 1,
      termsAcceptedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(STUDENT_UID).get());
  await assertFails(bobDb.collection("users").doc(STUDENT_UID).update({ displayName: "Bob", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(aliceDb.collection("admins").doc(STUDENT_UID).set({ enabled: true }));
});

test("Portal config is readable by signed-in users and writable only by verified admin", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const stuDb = studentContext().firestore();
  const admDb = adminContext().firestore();
  const created = new Date(Date.now() - 5000);

  const validConfig = {
    greetingTitle: "Welcome to CampusVault",
    greetingMessage: "Read all notes and PDFs securely in-app.",
    showGreetingPopup: true,
    termsTitle: "CampusVault Terms & Conditions",
    termsContent: "Materials are for enrolled student study only. Screenshots and downloads are disabled.",
    termsVersion: 1,
    updatedByUid: ADMIN_UID,
    createdAt: created,
    updatedAt: created,
  };

  // Non-admin & unauthenticated writes are rejected
  await assertFails(unauthDb.collection("portal_config").doc("default").get());
  await assertFails(stuDb.collection("portal_config").doc("default").set(validConfig));
  await assertFails(admDb.collection("portal_config").doc("other").set(validConfig));

  // Admin can create and update 'default' config
  await assertSucceeds(admDb.collection("portal_config").doc("default").set(validConfig));
  await assertSucceeds(
    admDb.collection("portal_config").doc("default").update({
      greetingMessage: "Updated semester greeting!",
      termsVersion: 2,
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Students can read 'default', cannot update/delete or list collection
  await assertSucceeds(stuDb.collection("portal_config").doc("default").get());
  await assertFails(stuDb.collection("portal_config").get());
  await assertFails(
    stuDb.collection("portal_config").doc("default").update({
      greetingTitle: "Hacked",
      updatedByUid: STUDENT_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(admDb.collection("portal_config").doc("default").delete());
});

test("Future timestamps and oversized fields are rejected", async () => {
  const db = adminContext().firestore();
  const future = new Date(Date.now() + 60000);
  await assertFails(db.collection("documents").doc("doc_future").set(validDocPayload({ createdAt: future, updatedAt: future })));
  await assertFails(db.collection("documents").doc("doc_big").set(validDocPayload({ title: "x".repeat(200) })));
});
