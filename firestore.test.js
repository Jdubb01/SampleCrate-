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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validScanPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    timestampMs: Date.now() - 2000,
    sourceType: "MIC",
    sourceLabel: "Mic Capture HD (8s)",
    recognized: true,
    originalTrack: {
      title: "Amen, Brother",
      artist: "The Winstons",
      album: "Color Him Father",
      releaseYear: "1969",
      genre: "Funk / Soul",
      bpmOrKey: "136 BPM • F Minor",
      confidence: "High",
      clipSummary: "Classic 4-bar funk drum break.",
    },
    sampledFrom: [],
    usedInTracks: [
      {
        title: "Straight Outta Compton",
        artist: "N.W.A",
        album: "Straight Outta Compton",
        releaseYear: "1988",
        elementSampled: "DRUMS",
        sampleDetails: "Chops the Amen break drum pattern.",
        timestampHint: "0:00",
      },
    ],
    externalAppearances: [
      {
        mediaTitle: "Futurama",
        category: "TV_COMMERCIAL",
        creatorOrNetwork: "Fox",
        yearOrEra: "1999",
        elementUsed: "DRUMS",
        usageDetails: "Theme song drum groove variation.",
      },
    ],
    melodyNotes: "",
    humAlternatives: [],
    searchableKeywords: ["amen brother", "the winstons", "straight outta compton"],
    libraryMatches: [],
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

test("Unauthenticated user cannot read or write profiles or scans", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan-1")
      .set(validScanPayload(ALICE_UID))
  );
});

test("Owner can create and update their private profile; enumeration is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice Producer",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice DJ",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing /users is always denied
  await assertFails(aliceDb.collection("users").get());

  // Cannot mutate uid or createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, update, list, and delete scans with Kotlin-mirrored payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scanRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("scans")
    .doc("scan-uuid-001");

  await assertSucceeds(scanRef.set(validScanPayload(ALICE_UID)));

  // List query matching CloudCrateRepository.observeUserScans()
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .orderBy("timestampMs", "desc")
      .get()
  );

  // Partial update mirroring expandAllAppearances / deepScanLibraryTracks
  await assertSucceeds(
    scanRef.update({
      usedInTracks: [
        {
          title: "Straight Outta Compton",
          artist: "N.W.A",
          album: "Straight Outta Compton",
          releaseYear: "1988",
          elementSampled: "DRUMS",
          sampleDetails: "Chops the Amen break drum pattern.",
          timestampHint: "0:00",
        },
        {
          title: "Firestarter",
          artist: "The Prodigy",
          album: "The Fat of the Land",
          releaseYear: "1996",
          elementSampled: "DRUMS",
          sampleDetails: "Filtered breakbeat chop.",
          timestampHint: "0:15",
        },
      ],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(scanRef.delete());
});

test("Cross-user access and schema violations are rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("scans")
      .doc("bob-scan-1")
      .set(validScanPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cross-user read, list, update, delete fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("scans")
      .doc("bob-scan-1")
      .get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("scans").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("scans")
      .doc("bob-scan-1")
      .delete()
  );

  // Ghost field / @DocumentId `id` field rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan-ghost")
      .set(validScanPayload(ALICE_UID, { id: "scan-ghost" }))
  );

  // Spoofed userId rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan-spoof")
      .set(validScanPayload(BOB_UID))
  );

  // Invalid enum rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan-bad-enum")
      .set(validScanPayload(ALICE_UID, { sourceType: "RADIO_HACK" }))
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan-future-ts")
      .set(
        validScanPayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 120000),
        })
      )
  );
});
