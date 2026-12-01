const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_vaishnavi";
const ADMIN_EMAIL = "queenvaishnavi643@gmail.com";
const ALICE_UID = "alice_123";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRemoteConfigPayload(now = new Date(Date.now() - 1000)) {
  return {
    minRequiredVersionCode: 2,
    minRequiredVersionName: "1.2",
    forceBanAll: false,
    maintenanceMode: false,
    blockedTitle: "Old Version Banned",
    blockedMessage:
      "Yeh purana version band kar diya gaya hai. Kripya naya Version 1.2 download karein.",
    allowFloatingBar: true,
    allowBackgroundPlayback: true,
    announcementBanner: "",
    githubReleaseUrl: "https://github.com/poison-inc/keyflow/releases/latest",
    updatedAt: now,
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

test("Public app client without login: can get remote_control doc only; cannot list, write, or read admins", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("app_config")
      .doc("remote_control")
      .set(validRemoteConfigPayload());
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("app_config").doc("remote_control").get());
  await assertFails(unauthDb.collection("app_config").doc("other_doc").get());
  await assertFails(unauthDb.collection("app_config").get());
  await assertFails(
    unauthDb
      .collection("app_config")
      .doc("remote_control")
      .set(validRemoteConfigPayload())
  );
  await assertFails(
    unauthDb.collection("app_config").doc("remote_control").update({
      forceBanAll: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
});

test("Email spoofing & non-admin attack: rejected on writes and admin queries", async () => {
  const spoofedAdminDb = testEnv
    .authenticatedContext("attacker_999", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofedAdminDb
      .collection("app_config")
      .doc("remote_control")
      .set(validRemoteConfigPayload())
  );

  const regularDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();

  await assertFails(regularDb.collection("app_config").get());
  await assertFails(
    regularDb
      .collection("app_config")
      .doc("remote_control")
      .set(validRemoteConfigPayload())
  );
});

test("Verified developer admin: can create and partial-update remote_control; invalid payloads rejected", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(
    adminDb
      .collection("app_config")
      .doc("remote_control")
      .set(validRemoteConfigPayload())
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("remote_control").update({
      minRequiredVersionCode: 3,
      minRequiredVersionName: "1.3",
      forceBanAll: true,
      maintenanceMode: true,
      blockedTitle: "Version Blocked",
      blockedMessage: "Developer closed old version.",
      allowFloatingBar: false,
      allowBackgroundPlayback: false,
      announcementBanner: "New build coming soon",
      githubReleaseUrl: "https://github.com/poison-inc/keyflow/releases/tag/v1.3",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  const withGhost = validRemoteConfigPayload();
  withGhost.ghost = "hack";
  await assertFails(
    adminDb.collection("app_config").doc("remote_control").set(withGhost)
  );

  // Reject @DocumentId 'id' field
  const withId = validRemoteConfigPayload();
  withId.id = "remote_control";
  await assertFails(
    adminDb.collection("app_config").doc("remote_control").set(withId)
  );

  // Reject future timestamp
  await assertFails(
    adminDb
      .collection("app_config")
      .doc("remote_control")
      .update({
        minRequiredVersionCode: 4,
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Reject delete
  await assertFails(adminDb.collection("app_config").doc("remote_control").delete());
});
