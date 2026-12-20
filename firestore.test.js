const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_001";
const USER_BOB_UID = "user_bob_002";
const USER_CAROL_UID = "user_carol_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validAdminOwnerPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    ownerUid: uid,
    ownerDeviceLabel: "Pixel 9 Pro",
    ownerDeviceAnchor: "anchor-pixel9-xyz",
    ownerVoiceEnrolled: true,
    ownerVoiceVerifyEnabled: true,
    voicePitchMeanHz: 158.4,
    voicePitchStdHz: 18.2,
    voiceCentroidHz: 940.0,
    voiceZcrMean: 0.082,
    voiceMelBands: [0.1, 0.25, 0.4, 0.35, 0.2, 0.15, 0.1, 0.08],
    voiceEnrolledAtMs: Date.now() - 5000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAppUserPayload(uid, role = "USER", overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: role === "ADMIN" ? "Boss Owner" : "Guest User",
    deviceId: `dev_${uid}`,
    role,
    deviceModel: "Android Phone",
    tempCodeUnlocked: false,
    createdAt: now,
    lastActiveAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAccessConfigPayload(ownerUid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    ownerUid,
    tempCodeEnabled: true,
    tempVerifyCodeHash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    tempCodeExpiresAtMs: Date.now() + 3600000,
    allowUserVoiceTalk: true,
    allowUserAutoPaste: false,
    callGuardianEnabled: true,
    callAutoRejectEnabled: true,
    callEscalatePhrase: "আমি ওর সাথে কথা বলতে চাই",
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("admin_meta").doc("owner").get());
  await assertFails(unauthDb.collection("admin_meta").doc("secrets").get());
  await assertFails(unauthDb.collection("app_config").doc("access").get());
  await assertFails(unauthDb.collection("app_users").doc(USER_BOB_UID).get());
  await assertFails(unauthDb.collection("app_users").get());
  await assertFails(
    unauthDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );
  await assertFails(
    unauthDb.collection("app_users").doc(USER_BOB_UID).set(validAppUserPayload(USER_BOB_UID))
  );
});

test("First installer claims permanent Admin lock & voiceprint; second user cannot overwrite or read owner lock", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();

  // First user claims singleton /admin_meta/owner
  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  // Admin can re-read their own /admin_meta/owner after uninstall/reinstall
  await assertSucceeds(adminDb.collection("admin_meta").doc("owner").get());

  // Second user cannot read /admin_meta/owner, overwrite it, or delete it
  await assertFails(bobDb.collection("admin_meta").doc("owner").get());
  await assertFails(
    bobDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(USER_BOB_UID))
  );
  await assertFails(
    bobDb.collection("admin_meta").doc("owner").update({ ownerUid: USER_BOB_UID })
  );
  await assertFails(adminDb.collection("admin_meta").doc("owner").delete());
  await assertFails(bobDb.collection("admin_meta").doc("owner").delete());
});

test("Admin can update voiceprint on /admin_meta/owner while createdAt & ownerUid remain immutable", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").update({
      voicePitchMeanHz: 162.5,
      voiceEnrolledAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt or ownerUid
  await assertFails(
    adminDb.collection("admin_meta").doc("owner").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    adminDb.collection("admin_meta").doc("owner").update({
      ownerUid: USER_BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject future timestamp
  await assertFails(
    adminDb.collection("admin_meta").doc("owner").update({
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Users directory: regular users cannot self-assign ADMIN or list all users; Admin can list all users", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  // Admin creates ADMIN user doc
  await assertSucceeds(
    adminDb.collection("app_users").doc(ADMIN_UID).set(validAppUserPayload(ADMIN_UID, "ADMIN"))
  );

  // Regular user cannot self-create with role ADMIN
  await assertFails(
    bobDb.collection("app_users").doc(USER_BOB_UID).set(validAppUserPayload(USER_BOB_UID, "ADMIN"))
  );

  // Regular user can create own doc with role USER
  await assertSucceeds(
    bobDb.collection("app_users").doc(USER_BOB_UID).set(validAppUserPayload(USER_BOB_UID, "USER"))
  );

  // Regular user cannot create shadow ID key or modify role
  await assertFails(
    bobDb.collection("app_users").doc(USER_CAROL_UID).set({
      ...validAppUserPayload(USER_CAROL_UID, "USER"),
      id: USER_CAROL_UID,
    })
  );
  await assertFails(
    bobDb.collection("app_users").doc(USER_BOB_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Regular user can update own displayName, email, tempCodeUnlocked & lastActiveAt
  await assertSucceeds(
    bobDb.collection("app_users").doc(USER_BOB_UID).update({
      displayName: "Bob Updated",
      email: "bob.new@example.com",
      tempCodeUnlocked: true,
      lastActiveAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized email (>120 chars)
  await assertFails(
    bobDb.collection("app_users").doc(USER_BOB_UID).update({
      email: `${"a".repeat(125)}@example.com`,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Regular user CANNOT list all users or read Admin's user doc
  await assertFails(bobDb.collection("app_users").get());
  await assertFails(bobDb.collection("app_users").doc(ADMIN_UID).get());

  // Admin CAN list all users directly & ordered by createdAt (mirrors AdminCloudRepository query)
  await assertSucceeds(adminDb.collection("app_users").get());
  await assertSucceeds(adminDb.collection("app_users").orderBy("createdAt", "asc").get());

  // Nobody can delete user accounts
  await assertFails(adminDb.collection("app_users").doc(USER_BOB_UID).delete());
});

test("Secrets & AccessConfig: only Admin reads/writes secrets; users read access config but cannot write", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  // Admin writes plaintext temp code in /admin_meta/secrets & hash/flags in /app_config/access
  await assertSucceeds(
    adminDb.collection("admin_meta").doc("secrets").set({
      ownerUid: ADMIN_UID,
      tempVerifyCode: "482910",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").set(validAccessConfigPayload(ADMIN_UID))
  );

  // Admin reads secrets & access config
  await assertSucceeds(adminDb.collection("admin_meta").doc("secrets").get());
  await assertSucceeds(adminDb.collection("app_config").doc("access").get());

  // Bob can read /app_config/access to verify temp code hash & check permissions, but NOT /admin_meta/secrets
  await assertSucceeds(bobDb.collection("app_config").doc("access").get());
  await assertFails(bobDb.collection("admin_meta").doc("secrets").get());

  // Admin can update taught Admin owner identity fields; regular user cannot
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").update({
      adminName: "Rafi Hasan",
      adminEmail: "rafi@example.com",
      adminDevice: "Pixel 9 Pro",
      adminBio: "App founder & owner",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    bobDb.collection("app_config").doc("access").update({
      adminName: "Fake Owner",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Bob cannot modify /app_config/access or /admin_meta/secrets
  await assertFails(
    bobDb.collection("app_config").doc("access").update({
      allowUserAutoPaste: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("admin_meta").doc("secrets").set({
      ownerUid: USER_BOB_UID,
      tempVerifyCode: "000000",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can broadcast Server Shutdown / Download New Update popup; regular user cannot
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").update({
      serverShutdownEnabled: true,
      updatePopupEnabled: true,
      broadcastPopupTitle: "Naira Server Shutdown",
      broadcastPopupMessage: "Server maintenance in progress. Download new update.",
      updateDownloadUrl: "https://example.com/naira-update",
      updatedAt: new Date(Date.now() - 350),
    })
  );
  // Admin CAN update Shared Gemini API Key, model/quota, global toggles & Creator Identity; regular user CANNOT modify them
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").update({
      sharedGeminiApiKey: "AIzaSyTestSharedAdminKeyForAllPhones12345",
      sharedGeminiKeyEnabled: true,
      selectedGeminiModel: "gemini-4-hydrogen",
      rateLimitRpm: 30,
      dailyQuotaLimit: 1500,
      offlineModeEnabled: true,
      globalVoiceVerifyEnabled: true,
      creatorName: "রাহাত আহমেদ",
      creatorBio: "Naira AI এর নির্মাতা ও ডেভেলপার",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("access").update({
      rateLimitRpm: 500,
      updatedAt: new Date(Date.now() - 280),
    })
  );
  await assertFails(
    bobDb.collection("app_config").doc("access").update({
      sharedGeminiApiKey: "AIzaSyHackerKeyOverwrite",
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertFails(
    bobDb.collection("app_config").doc("access").update({
      creatorName: "Fake Creator",
      updatedAt: new Date(Date.now() - 240),
    })
  );
});

test("Banned devices: only Admin can manual-ban, unban, or list; user can trigger own autoAbuseBan lock and never unban", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(USER_CAROL_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  const bobDeviceId = "dev_samsung_a54_abc123";
  const carolDeviceId = "dev_carol_pixel_xyz789";
  await assertSucceeds(
    bobDb.collection("app_users").doc(USER_BOB_UID).set(validAppUserPayload(USER_BOB_UID, "USER", { deviceId: bobDeviceId }))
  );

  const banPayload = {
    deviceId: bobDeviceId,
    deviceModel: "Samsung Galaxy A54",
    bannedByUid: ADMIN_UID,
    reason: "Banned by Admin",
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated or regular user cannot manual-ban without autoAbuseBan or list banned devices
  await assertFails(unauthDb.collection("banned_devices").doc(bobDeviceId).get());
  await assertFails(bobDb.collection("banned_devices").doc(bobDeviceId).set({ ...banPayload, bannedByUid: USER_BOB_UID }));
  await assertFails(bobDb.collection("banned_devices").get());

  // Regular user CANNOT auto-ban someone else's device
  await assertFails(
    bobDb.collection("banned_devices").doc(carolDeviceId).set({
      deviceId: carolDeviceId,
      deviceModel: "Pixel 8",
      bannedByUid: USER_BOB_UID,
      reason: "Abuse detected",
      autoAbuseBan: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user CAN trigger autoAbuseBan on their OWN device when Naira detects abuse, and CANNOT unban self
  await assertSucceeds(
    bobDb.collection("banned_devices").doc(bobDeviceId).set({
      deviceId: bobDeviceId,
      deviceModel: "Samsung Galaxy A54",
      bannedByUid: USER_BOB_UID,
      reason: "নায়রার সাথে গালি বা খারাপ ভাষা ব্যবহার করায় অটো-ব্যান করা হয়েছে",
      autoAbuseBan: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("banned_devices").doc(bobDeviceId).delete());

  // Admin can unban, then re-ban manually, and list all banned devices
  await assertSucceeds(adminDb.collection("banned_devices").doc(bobDeviceId).delete());
  await assertSucceeds(adminDb.collection("banned_devices").doc(bobDeviceId).set(banPayload));
  await assertSucceeds(adminDb.collection("banned_devices").get());

  // Any signed-in account on that device (even another Gmail like Carol) sees the ban via doc get
  await assertSucceeds(bobDb.collection("banned_devices").doc(bobDeviceId).get());
  await assertSucceeds(carolDb.collection("banned_devices").doc(bobDeviceId).get());

  // Admin CAN unban (delete) the device
  await assertSucceeds(adminDb.collection("banned_devices").doc(bobDeviceId).delete());
});

test("Groq & ElevenLabs secrets and telemetry stay Admin-only; /app_config/access blocks raw API keys and allows non-secret global voice selection", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("admin_meta").doc("secrets").set({
      ownerUid: ADMIN_UID,
      tempVerifyCode: "482910",
      groqApiKey: "gsk_test_admin_only_secret_12345",
      elevenLabsApiKey: "sk_test_admin_only_eleven_67890",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").set(validAccessConfigPayload(ADMIN_UID))
  );

  // Regular user MUST NOT read or write /admin_meta/secrets or /admin_meta/telemetry
  await assertFails(bobDb.collection("admin_meta").doc("secrets").get());
  const telemetryPayload = {
    ownerUid: ADMIN_UID,
    dayKey: "2026-12-08",
    monthKey: "2026-12",
    groqDailyRequests: 12,
    groqDailyTokens: 1450,
    groqMonthlyRequests: 40,
    groqMonthlyTokens: 9800,
    elevenLabsDailyChars: 420,
    elevenLabsMonthlyChars: 1850,
    groqLastStatus: "CONNECTED",
    elevenLabsLastStatus: "CONNECTED",
    updatedAt: now,
  };
  await assertFails(bobDb.collection("admin_meta").doc("telemetry").set(telemetryPayload));

  // Admin writes and reads telemetry; regular user cannot read or tamper with it
  await assertSucceeds(adminDb.collection("admin_meta").doc("telemetry").set(telemetryPayload));
  await assertSucceeds(adminDb.collection("admin_meta").doc("telemetry").get());
  await assertFails(bobDb.collection("admin_meta").doc("telemetry").get());
  await assertFails(
    bobDb.collection("admin_meta").doc("telemetry").update({
      groqDailyRequests: 999,
      updatedAt: now,
    })
  );

  // /app_config/access REJECTS any raw groqApiKey or elevenLabsApiKey field even by Admin
  await assertFails(
    adminDb.collection("app_config").doc("access").update({
      groqApiKey: "gsk_should_never_be_public",
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("access").update({
      elevenLabsApiKey: "sk_should_never_be_public",
      updatedAt: now,
    })
  );

  // Admin updates non-secret global voice & model config; all users can read it, users cannot write it
  await assertSucceeds(
    adminDb.collection("app_config").doc("access").update({
      groqEnabled: true,
      selectedGroqModel: "llama-3.3-70b-versatile",
      elevenLabsEnabled: true,
      selectedElevenLabsVoiceId: "21m00Tcm4TlvDq8ikWAM",
      selectedElevenLabsVoiceName: "Rachel",
      selectedElevenLabsVoicePreviewUrl: "https://storage.googleapis.com/eleven-public-prod/premade/voices/rachel.mp3",
      selectedVoiceLanguage: "bn",
      aiBackendProxyUrl: "https://us-central1-demo.cloudfunctions.net/nairaAiProxy",
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("app_config").doc("access").get());
  await assertFails(
    bobDb.collection("app_config").doc("access").update({
      selectedElevenLabsVoiceId: "tampered_voice",
      updatedAt: now,
    })
  );
});

test("Subscription, licenses, device quotas & web admin config stay locked against direct client writes/enumeration", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const bobDb = testEnv.authenticatedContext(USER_BOB_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_meta").doc("owner").set(validAdminOwnerPayload(ADMIN_UID))
  );

  // Nobody can write subscription_config, licenses, device_quotas, or web_admin_config from client SDK
  await assertFails(
    unauthDb.collection("subscription_config").doc("settings").set({ freeDailyMinutes: 999 })
  );
  await assertFails(
    bobDb.collection("subscription_config").doc("settings").set({ freeDailyMinutes: 999 })
  );
  await assertFails(
    adminDb.collection("subscription_config").doc("settings").set({ freeDailyMinutes: 999 })
  );

  await assertFails(unauthDb.collection("licenses").doc("BRSTI-AAAA-BBBB-CCCC").get());
  await assertFails(bobDb.collection("licenses").doc("BRSTI-AAAA-BBBB-CCCC").get());
  await assertFails(
    bobDb.collection("licenses").doc("BRSTI-AAAA-BBBB-CCCC").set({ status: "ACTIVE" })
  );

  await assertFails(unauthDb.collection("device_quotas").doc("dev_bob").get());
  await assertFails(bobDb.collection("device_quotas").doc("dev_bob").get());
  await assertFails(
    bobDb.collection("device_quotas").doc("dev_bob").set({ usedSecondsToday: 0, isPro: true })
  );

  await assertFails(unauthDb.collection("web_admin_config").doc("auth").get());
  await assertFails(adminDb.collection("web_admin_config").doc("auth").get());
  await assertFails(
    adminDb.collection("web_admin_config").doc("auth").set({ passcodeHash: "tamper" })
  );

  await assertFails(unauthDb.collection("admin_meta").doc("profile").get());
  await assertFails(bobDb.collection("admin_meta").doc("profile").get());
  await assertFails(adminDb.collection("admin_meta").doc("profile").get());
  await assertFails(
    adminDb.collection("admin_meta").doc("profile").set({ adminName: "Tamper" })
  );

  await assertFails(unauthDb.collection("pc_links").doc("dev_bob").get());
  await assertFails(bobDb.collection("pc_links").doc("dev_bob").get());
  await assertFails(adminDb.collection("pc_links").doc("dev_bob").get());
  await assertFails(
    bobDb.collection("pc_links").doc("dev_bob").set({ pairingCode: "123456" })
  );
});
