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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauth.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/folders`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/vault`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/notes/n1`).set({
      userId: ALICE_UID,
      title: "Nope",
      content: "Blocked",
      keyPoints: [],
      keywords: [],
      language: "en-IN",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile CRUD and cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredLang: "en-IN",
      lockTimeoutMinutes: 5,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(alice.doc(`users/${ALICE_UID}`).get());
  await assertFails(bob.doc(`users/${ALICE_UID}`).get());
  await assertFails(alice.collection("users").get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}`).update({
      preferredLang: "hi-IN",
      lockTimeoutMinutes: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field & future timestamp
  await assertFails(
    alice.doc(`users/${ALICE_UID}`).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}`).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Folders and Notes support Kotlin payloads and reject @DocumentId 'id' key", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/folders/f1`).set({
      userId: ALICE_UID,
      name: "Machine Learning",
      colorHex: "#22D3EE",
      favorite: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/folders`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/folders`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/notes/n1`).set({
      userId: ALICE_UID,
      folderId: "f1",
      title: "Supervised Learning",
      content: "# Overview\n- Classification\n- Regression",
      rawTranscript: "Supervised learning covers classification and regression",
      summary: "Core paradigm using labeled data.",
      revisionNotes: "Labeled inputs -> predictions.",
      keyPoints: ["Labeled dataset", "Loss minimization"],
      keywords: ["ML", "Supervised"],
      language: "en-IN",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/notes/n1`).update({
      favorite: true,
      title: "Supervised Learning Basics",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt edit
  await assertFails(
    alice.doc(`users/${ALICE_UID}/notes/n1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' field in create payload
  await assertFails(
    alice.doc(`users/${ALICE_UID}/notes/n2`).set({
      id: "n2",
      userId: ALICE_UID,
      title: "Bad Note",
      content: "Should fail",
      keyPoints: [],
      keywords: [],
      language: "en-IN",
      favorite: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Flowcharts, Media, Vault, and Chat subcollections enforce owner & schema rules", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/flowcharts/fc1`).set({
      userId: ALICE_UID,
      noteId: "n1",
      title: "ML Map",
      diagramType: "FLOWCHART",
      nodes: [{ id: "root", label: "Machine Learning", level: 0, parentId: "" }],
      edges: [{ from: "root", to: "c1", label: "branch" }],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/flowcharts/fc2`).set({
      userId: ALICE_UID,
      title: "Bad Diagram",
      diagramType: "UNKNOWN_TYPE",
      nodes: [],
      edges: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/media/m1`).set({
      userId: ALICE_UID,
      albumName: "Screenshots",
      fileName: "whiteboard.jpg",
      mimeType: "image/jpeg",
      localUri: "/data/user/0/com.aistudio.voxvault.kxmpzr/files/voxvault_media/m1.jpg",
      description: "Lecture whiteboard photo",
      ocrText: "Gradient Descent theta = theta - alpha",
      tags: ["ml", "math"],
      byteSize: 204800,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/vault/v1`).set({
      userId: ALICE_UID,
      title: "Bank PIN Backup",
      category: "Finance",
      cipherText: "YWJjZGVmMTIzNDU2",
      iv: "MTIzNDU2Nzg5MDEy",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(bob.doc(`users/${ALICE_UID}/vault/v1`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/chat/c1`).set({
      userId: ALICE_UID,
      role: "user",
      text: "Summarize my ML notes",
      refs: [],
      createdAt: past,
    })
  );
  // Chat messages are append-only (no update)
  await assertFails(
    alice.doc(`users/${ALICE_UID}/chat/c1`).update({
      text: "Tampered",
    })
  );
});
