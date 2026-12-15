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

function validCharacter(id, name) {
  return {
    id,
    name,
    avatarStyle: "HERO_BOY",
    colorHex: "#FF6B4A",
    voicePitch: 1.0,
    voiceRate: 1.0,
    voicePreset: "BALANCED",
    languageCode: "sw",
  };
}

function validLine(id, characterId, dialogue, sceneTheme) {
  const obj = {
    id,
    characterId,
    dialogue,
    emotion: "HAPPY",
    action: "WAVE",
    positionSlot: "LEFT",
    pauseAfterMs: 350,
  };
  if (sceneTheme) obj.sceneTheme = sceneTheme;
  return obj;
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

test("Unauthenticated user cannot read, list, or write projects or chapters", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("chapters").get()
  );
});

test("Authenticated owner can create project with continuity memory and manage chapters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceProjects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceProjects.doc("proj_1").set({
      userId: ALICE_UID,
      title: "Tamthilia ya Pwani",
      stageTheme: "HOSPITAL",
      animationStyle: "STORY_CARTOON",
      characters: [validCharacter("c1", "Juma")],
      lines: [],
      storySummary: "Juma anajiandaa kwa safari.",
      continuityNotes: ["Juma alichukua barua ya siri"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of storySummary, animationStyle and continuityNotes succeeds
  await assertSucceeds(
    aliceProjects.doc("proj_1").update({
      animationStyle: "PIXAR_3D",
      storySummary: "Sura ya 1 imekamilika, Juma amefika kijijini.",
      continuityNotes: ["Juma alichukua barua ya siri", "Amina alimkaribisha kijijini"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const chaptersCol = aliceProjects.doc("proj_1").collection("chapters");
  await assertSucceeds(chaptersCol.get());

  await assertSucceeds(
    chaptersCol.doc("chap_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      chapterNumber: 1,
      title: "Sura ya 1: Barua ya Siri",
      stageTheme: "VILLAGE",
      summary: "Juma alipokea barua sebuleni kisha akasafiri kijijini.",
      lines: [validLine("l1", "c1", "Hii barua ina siri kubwa!", "LIVING_ROOM")],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    chaptersCol.doc("chap_1").update({
      title: "Sura ya 1: Barua Iliyofichwa",
      stageTheme: "VILLAGE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(chaptersCol.doc("chap_1").delete());
});

test("Cross-user access to chapters is denied and invalid chapter payloads fail", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").set({
      userId: BOB_UID,
      title: "Bob Drama",
      stageTheme: "PARK",
      characters: [],
      lines: [],
      createdAt: created,
      updatedAt: created,
    });
  });

  // Alice cannot read or write Bob's chapters
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").collection("chapters").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").collection("chapters").doc("c1").set({
      userId: ALICE_UID,
      projectId: "bob_proj",
      chapterNumber: 1,
      title: "Hijack",
      stageTheme: "PARK",
      summary: "",
      lines: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot create chapter with mismatched projectId or chapterNumber 0
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").collection("chapters").doc("c_bad").set({
      userId: BOB_UID,
      projectId: "wrong_proj",
      chapterNumber: 1,
      title: "Bad",
      stageTheme: "PARK",
      summary: "",
      lines: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").collection("chapters").doc("c_bad2").set({
      userId: BOB_UID,
      projectId: "bob_proj",
      chapterNumber: 0,
      title: "Bad",
      stageTheme: "PARK",
      summary: "",
      lines: [],
      createdAt: created,
      updatedAt: created,
    })
  );
});
