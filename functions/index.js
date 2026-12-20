const crypto = require("crypto");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp, getApps } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getAppCheck } = require("firebase-admin/app-check");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

if (!getApps().length) {
  initializeApp();
}

const DATABASE_ID = "ai-studio-android-brstiai-7e5e5437-4baf-46d0-a3dd-7bd34547fedd";
const DEFAULT_WEBSITE_URL = "https://gen-lang-client-0627018852.web.app";
const GROQ_API_KEY = defineSecret("GROQ_API_KEY");
const ELEVENLABS_API_KEY = defineSecret("ELEVENLABS_API_KEY");

const GROQ_BASE = "https://api.groq.com/openai/v1";
const ELEVEN_BASE = "https://api.elevenlabs.io/v1";

function redactSecrets(text) {
  return String(text || "")
    .replace(/gsk_[A-Za-z0-9_-]{8,}/g, "[KEY_HIDDEN]")
    .replace(/sk_[A-Za-z0-9_-]{8,}/g, "[KEY_HIDDEN]")
    .replace(/AIza[A-Za-z0-9_-]{12,}/g, "[KEY_HIDDEN]")
    .replace(/xi-api-key['":\s]+[A-Za-z0-9_-]+/gi, "xi-api-key:[KEY_HIDDEN]");
}

function db() {
  return getFirestore(DATABASE_ID);
}

function todayDateKey() {
  // Asia/Dhaka (UTC+6) daily quota rollover
  const nowDhaka = new Date(Date.now() + 6 * 3600 * 1000);
  return nowDhaka.toISOString().slice(0, 10);
}

function normalizeLicenseKey(raw) {
  return String(raw || "").trim().toUpperCase();
}

function maskLicenseKey(key) {
  const clean = normalizeLicenseKey(key);
  if (!clean) return "";
  const parts = clean.split("-");
  if (parts.length >= 4) {
    return `${parts[0]}-****-****-${parts[parts.length - 1]}`;
  }
  return `${clean.slice(0, 5)}****${clean.slice(-4)}`;
}

function generateLicenseKey() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const segment = () => {
    let out = "";
    const bytes = crypto.randomBytes(4);
    for (let i = 0; i < 4; i++) {
      out += alphabet[bytes[i] % alphabet.length];
    }
    return out;
  };
  return `BRSTI-${segment()}-${segment()}-${segment()}`;
}

function sanitizeId(raw, maxLen = 96) {
  return String(raw || "")
    .trim()
    .replace(/[^a-zA-Z0-9_\-]/g, "_")
    .slice(0, maxLen);
}

function extractApproxLocation(req, sourceObj = {}) {
  const headers = req?.headers || {};
  const cityRaw = String(headers["x-appengine-city"] || "").trim();
  const regionRaw = String(headers["x-appengine-region"] || "").trim();
  const countryHeader = String(headers["x-appengine-country"] || headers["cf-ipcountry"] || "").trim();
  const cleanHeader = (v) => {
    const s = String(v || "").trim();
    if (!s || s.toUpperCase() === "ZZ" || s.toUpperCase() === "XX" || s === "?") return "";
    return s.slice(0, 40);
  };
  const city = cleanHeader(cityRaw);
  const region = cleanHeader(regionRaw);
  const country = cleanHeader(countryHeader) || String(sourceObj.country || "").trim().slice(0, 40);
  const timezone = String(sourceObj.timezone || "").trim().slice(0, 64);

  const parts = [];
  if (city) parts.push(city);
  if (region && region.toLowerCase() !== city.toLowerCase()) parts.push(region);
  if (country) parts.push(country);
  let locationLabel = parts.join(", ");
  if (!locationLabel && timezone) {
    locationLabel = timezone.replace(/_/g, " ");
  }
  return {
    locationLabel: locationLabel.slice(0, 96),
    timezone,
  };
}

function setCorsHeaders(res) {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Firebase-AppCheck, X-Admin-Token");
}

function hashPasscode(passcode, salt) {
  return crypto.scryptSync(String(passcode), String(salt), 32).toString("hex");
}

function timingSafeEqualHex(aHex, bHex) {
  try {
    const a = Buffer.from(String(aHex), "hex");
    const b = Buffer.from(String(bHex), "hex");
    if (a.length !== b.length || a.length === 0) return false;
    return crypto.timingSafeEqual(a, b);
  } catch (_) {
    return false;
  }
}

function signAdminToken(secretHex) {
  const exp = Date.now() + 12 * 3600 * 1000;
  const payload = Buffer.from(JSON.stringify({ role: "web_admin", exp })).toString("base64url");
  const sig = crypto.createHmac("sha256", Buffer.from(secretHex, "hex")).update(payload).digest("base64url");
  return `${payload}.${sig}`;
}

function verifyAdminToken(token, secretHex) {
  try {
    const [payload, sig] = String(token || "").split(".");
    if (!payload || !sig || !secretHex) return false;
    const expectedSig = crypto.createHmac("sha256", Buffer.from(secretHex, "hex")).update(payload).digest("base64url");
    if (sig.length !== expectedSig.length) return false;
    if (!crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(expectedSig))) return false;
    const decoded = JSON.parse(Buffer.from(payload, "base64url").toString("utf8"));
    return decoded?.role === "web_admin" && Number(decoded?.exp || 0) > Date.now();
  } catch (_) {
    return false;
  }
}

const DEFAULT_CUSTOM_LINKS = [
  { label: "Buy Brsti Pro", url: DEFAULT_WEBSITE_URL },
];

const ALL_PREMIUM_FEATURES = [
  "chat",
  "ai_tools",
  "browser",
  "video_call",
  "screen_share",
  "photo_edit",
  "kids_study",
  "pc_link",
  "voice_talk",
];

const DEFAULT_SUBSCRIPTION_PLANS = [
  { id: "weekly_7", name: "Weekly Pro (7 Days)", priceBdt: 99, durationDays: 7 },
  { id: "monthly_30", name: "Monthly Pro (30 Days)", priceBdt: 299, durationDays: 30 },
  { id: "yearly_365", name: "Yearly Pro (365 Days)", priceBdt: 1999, durationDays: 365 },
];

function sanitizePremiumFeatures(list) {
  if (!Array.isArray(list)) return ["pc_link"];
  const set = new Set();
  for (const item of list) {
    const key = String(item || "").trim().toLowerCase();
    if (ALL_PREMIUM_FEATURES.includes(key)) {
      set.add(key);
    }
  }
  return Array.from(set);
}

function sanitizeSubscriptionPlans(list) {
  if (!Array.isArray(list)) return DEFAULT_SUBSCRIPTION_PLANS;
  const out = [];
  for (const item of list.slice(0, 8)) {
    if (!item || typeof item !== "object") continue;
    const id = sanitizeId(item.id || item.name || `plan_${out.length + 1}`, 40) || `plan_${out.length + 1}`;
    const name = String(item.name || "").trim().slice(0, 60);
    const priceBdt = Math.max(1, Math.min(100000, Math.round(Number(item.priceBdt || 0))));
    const durationDays = Math.max(1, Math.min(3650, Math.round(Number(item.durationDays || 30))));
    if (name && priceBdt > 0) {
      out.push({ id, name, priceBdt, durationDays });
    }
  }
  return out.length > 0 ? out : DEFAULT_SUBSCRIPTION_PLANS;
}

function sanitizeBkashAccountType(raw) {
  const clean = String(raw || "Personal").trim().toLowerCase();
  if (clean === "agent") return "Agent";
  if (clean === "merchant") return "Merchant";
  return "Personal";
}

function sanitizeHttpUrl(raw, maxLen = 300) {
  const s = String(raw || "").trim();
  if (!s) return "";
  const candidate = /^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//.test(s) ? s : `https://${s}`;
  try {
    const parsed = new URL(candidate);
    if (parsed.protocol !== "http:" && parsed.protocol !== "https:") return "";
    return parsed.toString().slice(0, maxLen);
  } catch (_) {
    return "";
  }
}

function sanitizeCustomLinks(list) {
  if (!Array.isArray(list)) return [];
  const out = [];
  for (const item of list.slice(0, 8)) {
    if (!item || typeof item !== "object") continue;
    const label = String(item.label || "").trim().slice(0, 40);
    const url = sanitizeHttpUrl(item.url, 300);
    if (label && url) {
      out.push({ label, url });
    }
  }
  return out;
}

function generatePairingCode() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = crypto.randomBytes(6);
  let out = "";
  for (let i = 0; i < 6; i++) {
    out += alphabet[bytes[i] % alphabet.length];
  }
  return out;
}

async function getOrBootstrapWebAdminAuth() {
  const authRef = db().collection("web_admin_config").doc("auth");
  const snap = await authRef.get();
  if (snap.exists && snap.data()?.passcodeHash && snap.data()?.salt && snap.data()?.tokenSecret) {
    return snap.data();
  }
  const initialPasscode = String(process.env.ADMIN_BOOTSTRAP_PASSCODE || "Brsti@2026").trim();
  const salt = crypto.randomBytes(16).toString("hex");
  const passcodeHash = hashPasscode(initialPasscode, salt);
  const tokenSecret = crypto.randomBytes(32).toString("hex");
  const payload = {
    salt,
    passcodeHash,
    tokenSecret,
    updatedAt: FieldValue.serverTimestamp(),
  };
  await authRef.set(payload);
  return payload;
}

async function getOrInitSubscriptionConfig() {
  const ref = db().collection("subscription_config").doc("settings");
  const snap = await ref.get();
  if (snap.exists) {
    const d = snap.data() || {};
    const links = Array.isArray(d.customLinks) ? sanitizeCustomLinks(d.customLinks) : DEFAULT_CUSTOM_LINKS;
    const pcReq = d.pcLinkRequiresPro !== false;
    const locked = Array.isArray(d.premiumLockedFeatures)
      ? sanitizePremiumFeatures(d.premiumLockedFeatures)
      : (pcReq ? ["pc_link"] : []);
    return {
      freeDailyMinutes: Math.max(1, Math.min(1440, Number(d.freeDailyMinutes ?? 15))),
      freeModeEnabled: d.freeModeEnabled !== false,
      licensePriceText: String(d.licensePriceText || "৳299 Monthly Pro").slice(0, 80),
      websiteUrl: d.websiteUrl !== undefined ? sanitizeHttpUrl(d.websiteUrl, 240) : DEFAULT_WEBSITE_URL,
      bkashNumber: String(d.bkashNumber || "").trim().slice(0, 24),
      bkashAccountType: sanitizeBkashAccountType(d.bkashAccountType),
      bkashInstructions: String(d.bkashInstructions || "bKash Send Money / Payment করে নিচে আপনার নম্বর ও TrxID দিন। অ্যাডমিন যাচাই করে Pro চালু করে দেবেন।").trim().slice(0, 400),
      subscriptionPlans: sanitizeSubscriptionPlans(d.subscriptionPlans),
      pcLinkRequiresPro: pcReq || locked.includes("pc_link"),
      premiumLockedFeatures: locked,
      customLinks: links,
      serverShutdownEnabled: Boolean(d.serverShutdownEnabled),
      updatePopupEnabled: Boolean(d.updatePopupEnabled),
      broadcastPopupTitle: String(d.broadcastPopupTitle || "").slice(0, 100),
      broadcastPopupMessage: String(d.broadcastPopupMessage || "").slice(0, 400),
      updateDownloadUrl: sanitizeHttpUrl(d.updateDownloadUrl, 300),
      updatedAtMs: d.updatedAt?.toMillis?.() || Date.now(),
    };
  }
  const initial = {
    freeDailyMinutes: 15,
    freeModeEnabled: true,
    licensePriceText: "৳299 Monthly Pro",
    websiteUrl: DEFAULT_WEBSITE_URL,
    bkashNumber: "",
    bkashAccountType: "Personal",
    bkashInstructions: "bKash Send Money / Payment করে নিচে আপনার নম্বর ও TrxID দিন। অ্যাডমিন যাচাই করে Pro চালু করে দেবেন।",
    subscriptionPlans: DEFAULT_SUBSCRIPTION_PLANS,
    pcLinkRequiresPro: true,
    premiumLockedFeatures: ["pc_link"],
    customLinks: DEFAULT_CUSTOM_LINKS,
    serverShutdownEnabled: false,
    updatePopupEnabled: false,
    broadcastPopupTitle: "",
    broadcastPopupMessage: "",
    updateDownloadUrl: "",
    updatedAt: FieldValue.serverTimestamp(),
  };
  await ref.set(initial);
  return {
    freeDailyMinutes: 15,
    freeModeEnabled: true,
    licensePriceText: "৳299 Monthly Pro",
    websiteUrl: DEFAULT_WEBSITE_URL,
    bkashNumber: "",
    bkashAccountType: "Personal",
    bkashInstructions: "bKash Send Money / Payment করে নিচে আপনার নম্বর ও TrxID দিন। অ্যাডমিন যাচাই করে Pro চালু করে দেবেন।",
    subscriptionPlans: DEFAULT_SUBSCRIPTION_PLANS,
    pcLinkRequiresPro: true,
    premiumLockedFeatures: ["pc_link"],
    customLinks: DEFAULT_CUSTOM_LINKS,
    serverShutdownEnabled: false,
    updatePopupEnabled: false,
    broadcastPopupTitle: "",
    broadcastPopupMessage: "",
    updateDownloadUrl: "",
    updatedAtMs: Date.now(),
  };
}

async function verifyWebAdminRequest(req) {
  const token = String(req.headers["x-admin-token"] || "").trim();
  const authData = await getOrBootstrapWebAdminAuth();
  const secretHex = String(authData?.tokenSecret || "");
  if (!verifyAdminToken(token, secretHex)) {
    throw Object.assign(new Error("Invalid or expired Admin session."), { statusCode: 401 });
  }
}

async function verifyAnyAdmin(req) {
  if (req.headers["x-admin-token"]) {
    await verifyWebAdminRequest(req);
    return "web_admin";
  }
  const decoded = await verifyCaller(req, { requireAdmin: true });
  return decoded.uid;
}

function sanitizeSiteSlug(raw, fallbackSeed = "") {
  const base = String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9\-]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48);
  if (base.length >= 3) return base;
  const fallback = String(fallbackSeed || "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9\-]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 32);
  const rand = crypto.randomBytes(3).toString("hex");
  return (fallback.length >= 3 ? `${fallback}-${rand}` : `site-${rand}`).slice(0, 64);
}

async function verifyCaller(req, { requireAdmin = false } = {}) {
  const authHeader = String(req.headers.authorization || "");
  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!match) {
    throw Object.assign(new Error("Missing Firebase Auth Bearer token"), { statusCode: 401 });
  }
  const decodedToken = await getAuth().verifyIdToken(match[1].trim());

  const appCheckHeader = req.headers["x-firebase-appcheck"];
  if (appCheckHeader) {
    await getAppCheck().verifyToken(String(appCheckHeader).trim());
  }

  const ownerSnap = await db().collection("admin_meta").doc("owner").get();
  const isAdmin = ownerSnap.exists && ownerSnap.data()?.ownerUid === decodedToken.uid;
  if (requireAdmin && !isAdmin) {
    throw Object.assign(new Error("Admin privileges required"), { statusCode: 403 });
  }

  return { uid: decodedToken.uid, isAdmin };
}

async function resolveProviderSecret(secretParam, firestoreField) {
  const fromSecret = (() => {
    try {
      return String(secretParam.value() || "").trim();
    } catch (_) {
      return "";
    }
  })();
  if (fromSecret) return fromSecret;

  const snap = await db().collection("admin_meta").doc("secrets").get();
  return snap.exists ? String(snap.data()?.[firestoreField] || "").trim() : "";
}

async function getAccessConfig() {
  const snap = await db().collection("app_config").doc("access").get();
  return snap.exists ? snap.data() || {} : {};
}

function forwardRateLimitHeaders(upstreamRes, res) {
  const headersToCopy = [
    "x-ratelimit-limit-requests",
    "x-ratelimit-remaining-requests",
    "x-ratelimit-reset-requests",
    "x-ratelimit-limit-tokens",
    "x-ratelimit-remaining-tokens",
    "x-ratelimit-reset-tokens",
    "retry-after",
  ];
  for (const name of headersToCopy) {
    const val = upstreamRes.headers.get(name);
    if (val) res.setHeader(name, val);
  }
}

function parseJsonSafe(rawText) {
  try {
    return JSON.parse(rawText);
  } catch (_) {
    return null;
  }
}

exports.nairaAiProxy = onRequest(
  {
    region: "us-central1",
    cors: false,
    timeoutSeconds: 60,
    memory: "512MiB",
    secrets: [GROQ_API_KEY, ELEVENLABS_API_KEY],
  },
  async (req, res) => {
    setCorsHeaders(res);
    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }

    try {
      let path = (req.path || "/").replace(/\/+$/, "") || "/";
      if (path.startsWith("/api/")) {
        path = path.slice(4) || "/";
      } else if (path === "/api") {
        path = "/";
      }

      // Health ping (no secrets exposed)
      if (req.method === "GET" && path === "/health") {
        res.status(200).json({ ok: true, service: "brsti-ai-backend" });
        return;
      }

      // Public website subscription config (no secrets)
      if (req.method === "GET" && path === "/app/public-config") {
        const subConfig = await getOrInitSubscriptionConfig();
        res.status(200).json({ ok: true, ...subConfig });
        return;
      }

      // Register / heartbeat device into Admin User List immediately (even before/without talking)
      if (req.method === "POST" && path === "/app/register-user") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const userName = String(body.userName || "").trim().slice(0, 60);
        const deviceModel = String(body.deviceModel || "").trim().slice(0, 80);
        const androidVersion = String(body.androidVersion || "").trim().slice(0, 32);
        const hasGeminiKey = Boolean(body.hasGeminiKey);
        const { locationLabel, timezone } = extractApproxLocation(req, body);

        const quotaRef = db().collection("device_quotas").doc(deviceId);
        const [quotaSnap, banSnap] = await Promise.all([
          quotaRef.get(),
          db().collection("banned_devices").doc(deviceId).get(),
        ]);
        const prev = quotaSnap.exists ? quotaSnap.data() || {} : {};
        const isAdminAccount = Boolean(prev.isAdminAccount);
        const isBanned = !isAdminAccount && banSnap.exists;

        await quotaRef.set(
          {
            deviceId,
            dateKey: prev.dateKey || todayDateKey(),
            usedSecondsToday: prev.dateKey === todayDateKey() ? Math.max(0, Number(prev.usedSecondsToday || 0)) : 0,
            userName: userName || prev.userName || "Brsti User",
            deviceModel: deviceModel || prev.deviceModel || "Android Device",
            androidVersion: androidVersion || prev.androidVersion || "",
            locationLabel: locationLabel || prev.locationLabel || "",
            timezone: timezone || prev.timezone || "",
            hasGeminiKey: body.hasGeminiKey !== undefined ? hasGeminiKey : Boolean(prev.hasGeminiKey),
            lastSeenAt: FieldValue.serverTimestamp(),
            lastSeenMs: Date.now(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        res.status(200).json({
          ok: true,
          deviceId,
          isAdminAccount,
          isBanned,
        });
        return;
      }

      // App subscription & daily quota sync
      if (req.method === "GET" && path === "/app/subscription-status") {
        const deviceId = sanitizeId(req.query.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const userName = String(req.query.userName || "").trim().slice(0, 60);
        const deviceModel = String(req.query.deviceModel || "").trim().slice(0, 80);
        const androidVersion = String(req.query.androidVersion || "").trim().slice(0, 32);
        const hasGeminiKeyQuery = req.query.hasGeminiKey;
        const { locationLabel, timezone } = extractApproxLocation(req, req.query || {});
        const subConfig = await getOrInitSubscriptionConfig();
        const dateKey = todayDateKey();

        // Check active bound license & active bKash subscription for this device
        const [licQuery, quotaSnap, banSnap, reqQuery] = await Promise.all([
          db().collection("licenses").where("boundDeviceId", "==", deviceId).limit(5).get(),
          db().collection("device_quotas").doc(deviceId).get(),
          db().collection("banned_devices").doc(deviceId).get(),
          db().collection("subscription_requests").where("deviceId", "==", deviceId).limit(10).get(),
        ]);
        const activeLicDoc = licQuery.docs.find((d) => d.data()?.status === "ACTIVE");
        const isLicensePro = Boolean(activeLicDoc);
        const licData = activeLicDoc?.data() || null;

        const quotaRef = db().collection("device_quotas").doc(deviceId);
        const existingQuota = quotaSnap.exists ? quotaSnap.data() || {} : {};
        const isAdminAccount = Boolean(existingQuota.isAdminAccount);
        const isBanned = !isAdminAccount && banSnap.exists;
        const subExpiresAtMs = Number(existingQuota.subscriptionExpiresAtMs || 0);
        const isManualPlanExpired = Boolean(existingQuota.manualProActive) && subExpiresAtMs > 0 && subExpiresAtMs <= Date.now();
        const isManualPlanActive = Boolean(existingQuota.manualProActive) &&
          (subExpiresAtMs === 0 || subExpiresAtMs > Date.now());
        const isPro = isLicensePro || isManualPlanActive || isAdminAccount;
        const usedSecondsToday =
          existingQuota.dateKey === dateKey ? Math.max(0, Number(existingQuota.usedSecondsToday || 0)) : 0;
        const nextHasGeminiKey =
          hasGeminiKeyQuery !== undefined
            ? String(hasGeminiKeyQuery) === "true"
            : Boolean(existingQuota.hasGeminiKey);

        const sortedReqs = reqQuery.docs
          .map((doc) => ({ id: doc.id, ...(doc.data() || {}) }))
          .sort((a, b) => Number(b.createdAtMs || 0) - Number(a.createdAtMs || 0));
        const pendingReq = sortedReqs.find((r) => r.status === "PENDING") || null;

        const nextPlanName = isAdminAccount
          ? "Brsti Ai Admin"
          : isLicensePro
            ? String(licData?.planName || "Brsti Ai Pro")
            : isManualPlanActive
              ? String(existingQuota.planName || "Brsti Ai Pro")
              : "Free Mode";

        await quotaRef.set(
          {
            deviceId,
            dateKey,
            usedSecondsToday,
            userName: userName || existingQuota.userName || "Brsti User",
            deviceModel: deviceModel || existingQuota.deviceModel || "Android Device",
            androidVersion: androidVersion || existingQuota.androidVersion || "",
            locationLabel: locationLabel || existingQuota.locationLabel || "",
            timezone: timezone || existingQuota.timezone || "",
            hasGeminiKey: nextHasGeminiKey,
            isPro: isLicensePro || isManualPlanActive,
            manualProActive: isManualPlanActive,
            giftedByAdmin: isManualPlanActive ? Boolean(existingQuota.giftedByAdmin) : false,
            subscriptionExpiresAtMs: isManualPlanActive ? subExpiresAtMs : (isManualPlanExpired ? 0 : 0),
            planName: nextPlanName,
            isAdminAccount,
            licenseKey: isLicensePro
              ? activeLicDoc.id
              : (isManualPlanActive ? String(existingQuota.licenseKey || "BKASH") : ""),
            lastSeenAt: FieldValue.serverTimestamp(),
            lastSeenMs: Date.now(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        const dailyQuotaSeconds = subConfig.freeModeEnabled ? subConfig.freeDailyMinutes * 60 : 0;
        const remainingSecondsToday = isAdminAccount
          ? 86400
          : ((isLicensePro || isManualPlanActive) ? dailyQuotaSeconds : Math.max(0, dailyQuotaSeconds - usedSecondsToday));

        const resolvedPlanName = isAdminAccount
          ? "Brsti Ai Admin"
          : isLicensePro
            ? String(licData?.planName || "Brsti Ai Pro")
            : isManualPlanActive
              ? String(existingQuota.planName || "Brsti Ai Pro")
              : "Free Mode";

        res.status(200).json({
          ok: true,
          deviceId,
          dateKey,
          isPro,
          isAdminAccount,
          isBanned,
          hasGeminiKey: nextHasGeminiKey,
          planName: resolvedPlanName,
          licenseMasked: isLicensePro
            ? maskLicenseKey(activeLicDoc.id)
            : (isManualPlanActive ? "bKash Verified" : ""),
          subscriptionExpiresAtMs: isManualPlanActive ? subExpiresAtMs : 0,
          pendingRequest: pendingReq ? {
            requestId: pendingReq.id,
            planName: String(pendingReq.planName || ""),
            amountBdt: Number(pendingReq.amountBdt || 0),
            durationDays: Number(pendingReq.durationDays || 30),
            senderNumber: String(pendingReq.senderNumber || ""),
            trxId: String(pendingReq.trxId || ""),
            status: String(pendingReq.status || "PENDING"),
            createdAtMs: Number(pendingReq.createdAtMs || 0),
          } : null,
          freeModeEnabled: subConfig.freeModeEnabled,
          freeDailyMinutes: subConfig.freeDailyMinutes,
          dailyQuotaSeconds,
          usedSecondsToday,
          remainingSecondsToday,
          licensePriceText: subConfig.licensePriceText,
          websiteUrl: subConfig.websiteUrl,
          bkashNumber: subConfig.bkashNumber,
          bkashAccountType: subConfig.bkashAccountType,
          bkashInstructions: subConfig.bkashInstructions,
          subscriptionPlans: subConfig.subscriptionPlans || DEFAULT_SUBSCRIPTION_PLANS,
          pcLinkRequiresPro: subConfig.pcLinkRequiresPro,
          premiumLockedFeatures: subConfig.premiumLockedFeatures || [],
          customLinks: subConfig.customLinks || [],
          serverShutdownEnabled: Boolean(subConfig.serverShutdownEnabled),
          updatePopupEnabled: Boolean(subConfig.updatePopupEnabled),
          broadcastPopupTitle: subConfig.broadcastPopupTitle || "",
          broadcastPopupMessage: subConfig.broadcastPopupMessage || "",
          updateDownloadUrl: subConfig.updateDownloadUrl || "",
        });
        return;
      }

      // Submit manual bKash subscription payment request (PENDING until Admin approves)
      if (req.method === "POST" && path === "/app/submit-bkash-request") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        const senderNumber = String(body.senderNumber || "").trim().replace(/[^0-9+]/g, "").slice(0, 20);
        const trxId = String(body.trxId || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 28);
        const userName = String(body.userName || "Brsti User").trim().slice(0, 60);
        const deviceModel = String(body.deviceModel || "Android Device").trim().slice(0, 80);
        const planId = sanitizeId(body.planId || "monthly_30", 40);
        const planName = String(body.planName || "Monthly Pro").trim().slice(0, 60);
        const amountBdt = Math.max(1, Math.min(100000, Math.round(Number(body.amountBdt || 0))));
        const durationDays = Math.max(1, Math.min(3650, Math.round(Number(body.durationDays || 30))));

        if (!deviceId || senderNumber.length < 10 || trxId.length < 5) {
          res.status(400).json({ error: "সঠিক bKash নম্বর এবং Transaction ID (TrxID) দিন।" });
          return;
        }

        const dupCheck = await db().collection("subscription_requests")
          .where("trxId", "==", trxId)
          .limit(3)
          .get();
        if (dupCheck.docs.some((d) => d.data()?.status !== "REJECTED")) {
          res.status(409).json({ error: "এই Transaction ID আগে থেকেই জমা দেওয়া আছে।" });
          return;
        }

        const { locationLabel, timezone } = extractApproxLocation(req, body);
        const nowMs = Date.now();
        const docRef = db().collection("subscription_requests").doc();
        const reqData = {
          requestId: docRef.id,
          deviceId,
          userName,
          deviceModel,
          locationLabel,
          timezone,
          planId,
          planName,
          amountBdt,
          durationDays,
          senderNumber,
          trxId,
          status: "PENDING",
          createdAtMs: nowMs,
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        };
        await docRef.set(reqData);

        res.status(200).json({
          ok: true,
          request: {
            requestId: docRef.id,
            planName,
            amountBdt,
            durationDays,
            senderNumber,
            trxId,
            status: "PENDING",
            createdAtMs: nowMs,
          },
          message: "আপনার bKash পেমেন্ট রিকোয়েস্ট জমা হয়েছে (PENDING)। অ্যাডমিন যাচাই করে Pro চালু করবেন।",
        });
        return;
      }

      // App usage heartbeat (increments used seconds for active voice session)
      if (req.method === "POST" && path === "/app/usage-heartbeat") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const addSeconds = Math.max(0, Math.min(60, Math.round(Number(body.addSeconds || 0))));
        const userName = String(body.userName || "").trim().slice(0, 60);
        const deviceModel = String(body.deviceModel || "").trim().slice(0, 80);
        const { locationLabel, timezone } = extractApproxLocation(req, body);

        const subConfig = await getOrInitSubscriptionConfig();
        const dateKey = todayDateKey();

        const licQuery = await db()
          .collection("licenses")
          .where("boundDeviceId", "==", deviceId)
          .limit(5)
          .get();
        const activeLicDoc = licQuery.docs.find((d) => d.data()?.status === "ACTIVE");
        const isLicensePro = Boolean(activeLicDoc);

        const quotaRef = db().collection("device_quotas").doc(deviceId);
        const result = await db().runTransaction(async (tx) => {
          const snap = await tx.get(quotaRef);
          const prev = snap.exists ? snap.data() || {} : {};
          const isAdminAccount = Boolean(prev.isAdminAccount);
          const subExpiresAtMs = Number(prev.subscriptionExpiresAtMs || 0);
          const isManualPlanActive = Boolean(prev.manualProActive) &&
            (subExpiresAtMs === 0 || subExpiresAtMs > Date.now());
          const hasPro = isLicensePro || isManualPlanActive || isAdminAccount;
          const prevUsed = prev.dateKey === dateKey ? Math.max(0, Number(prev.usedSecondsToday || 0)) : 0;
          const updatedUsed = hasPro ? prevUsed : prevUsed + addSeconds;
          tx.set(
            quotaRef,
            {
              deviceId,
              dateKey,
              usedSecondsToday: updatedUsed,
              userName: userName || prev.userName || "Brsti User",
              deviceModel: deviceModel || prev.deviceModel || "Android Device",
              locationLabel: locationLabel || prev.locationLabel || "",
              timezone: timezone || prev.timezone || "",
              isPro: isLicensePro || isManualPlanActive,
              manualProActive: isManualPlanActive,
              giftedByAdmin: isManualPlanActive ? Boolean(prev.giftedByAdmin) : false,
              subscriptionExpiresAtMs: isManualPlanActive ? subExpiresAtMs : 0,
              isAdminAccount,
              licenseKey: isLicensePro
                ? activeLicDoc.id
                : (isManualPlanActive ? String(prev.licenseKey || "BKASH") : ""),
              lastSeenAt: FieldValue.serverTimestamp(),
              lastSeenMs: Date.now(),
              updatedAt: FieldValue.serverTimestamp(),
            },
            { merge: true }
          );
          return { updatedUsed, isAdminAccount, isManualPlanActive };
        });

        const dailyQuotaSeconds = subConfig.freeModeEnabled ? subConfig.freeDailyMinutes * 60 : 0;
        const isPro = isLicensePro || result.isManualPlanActive || result.isAdminAccount;
        const remainingSecondsToday = result.isAdminAccount
          ? 86400
          : ((isLicensePro || result.isManualPlanActive) ? dailyQuotaSeconds : Math.max(0, dailyQuotaSeconds - result.updatedUsed));
        res.status(200).json({
          ok: true,
          isPro,
          isAdminAccount: result.isAdminAccount,
          freeDailyMinutes: subConfig.freeDailyMinutes,
          freeModeEnabled: subConfig.freeModeEnabled,
          dailyQuotaSeconds,
          usedSecondsToday: result.updatedUsed,
          remainingSecondsToday,
        });
        return;
      }

      // Activate Pro License (1 license = 1 hardware device ID)
      if (req.method === "POST" && path === "/app/license/activate") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const licenseKey = normalizeLicenseKey(body.licenseKey);
        const deviceId = sanitizeId(body.deviceId);
        const deviceModel = String(body.deviceModel || "Android Device").trim().slice(0, 80);
        const userName = String(body.userName || "Brsti User").trim().slice(0, 60);

        if (!licenseKey || !deviceId) {
          res.status(400).json({ error: "License key এবং Device ID প্রয়োজন।" });
          return;
        }

        const licRef = db().collection("licenses").doc(licenseKey);
        const licSnap = await licRef.get();
        if (!licSnap.exists) {
          res.status(404).json({ error: "ভুল লাইসেন্স কী। অনুগ্রহ করে সঠিক কী দিন।" });
          return;
        }

        const lic = licSnap.data() || {};
        if (lic.status !== "ACTIVE") {
          res.status(403).json({ error: "এই লাইসেন্স কী টি বাতিল (Revoked) করা হয়েছে।" });
          return;
        }

        const existingDevice = String(lic.boundDeviceId || "").trim();
        if (existingDevice && existingDevice !== deviceId) {
          const otherModel = String(lic.boundDeviceModel || "another device");
          res.status(409).json({
            error: `এই লাইসেন্স কী অন্য একটি ফোনে (${otherModel}) অ্যাক্টিভ আছে। ওয়েবসাইট ড্যাশবোর্ড থেকে আনলিংক করে আবার চেষ্টা করুন।`,
          });
          return;
        }

        await licRef.set(
          {
            boundDeviceId: deviceId,
            boundDeviceModel: deviceModel,
            activatedAt: lic.activatedAt || FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );

        await db()
          .collection("device_quotas")
          .doc(deviceId)
          .set(
            {
              deviceId,
              dateKey: todayDateKey(),
              userName,
              deviceModel,
              isPro: true,
              licenseKey,
              lastSeenAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            },
            { merge: true }
          );

        res.status(200).json({
          ok: true,
          isPro: true,
          planName: String(lic.planName || "Brsti Ai Pro"),
          licenseMasked: maskLicenseKey(licenseKey),
          message: "Brsti Ai Pro সফলভাবে অ্যাক্টিভ হয়েছে!",
        });
        return;
      }

      // Public Website License Lookup & 1-Device Unlink Portal
      if (req.method === "POST" && path === "/app/license/lookup") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const licenseKey = normalizeLicenseKey(body.licenseKey);
        if (!licenseKey) {
          res.status(400).json({ error: "License key দিন।" });
          return;
        }
        const snap = await db().collection("licenses").doc(licenseKey).get();
        if (!snap.exists) {
          res.status(404).json({ error: "লাইসেন্স কী খুঁজে পাওয়া যায়নি।" });
          return;
        }
        const d = snap.data() || {};
        res.status(200).json({
          ok: true,
          licenseMasked: maskLicenseKey(licenseKey),
          status: d.status || "ACTIVE",
          planName: d.planName || "Brsti Ai Pro",
          isBound: Boolean(d.boundDeviceId),
          boundDeviceModel: d.boundDeviceModel || "",
          activatedAtMs: d.activatedAt?.toMillis?.() || null,
        });
        return;
      }

      if (req.method === "POST" && path === "/app/license/unlink") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const licenseKey = normalizeLicenseKey(body.licenseKey);
        if (!licenseKey) {
          res.status(400).json({ error: "License key দিন।" });
          return;
        }
        const ref = db().collection("licenses").doc(licenseKey);
        const snap = await ref.get();
        if (!snap.exists) {
          res.status(404).json({ error: "লাইসেন্স কী খুঁজে পাওয়া যায়নি।" });
          return;
        }
        const prevDeviceId = String(snap.data()?.boundDeviceId || "").trim();
        await ref.set(
          {
            boundDeviceId: "",
            boundDeviceModel: "",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        if (prevDeviceId) {
          await db()
            .collection("device_quotas")
            .doc(prevDeviceId)
            .set(
              {
                isPro: false,
                licenseKey: "",
                updatedAt: FieldValue.serverTimestamp(),
              },
              { merge: true }
            );
        }
        res.status(200).json({
          ok: true,
          message: "ডিভাইস আনলিংক হয়েছে। এখন নতুন ফোনে অ্যাক্টিভ করতে পারবেন।",
        });
        return;
      }

      // Website & Hidden App Admin Panel Bootstrap / Auth / Config / Profile / Licenses
      if (req.method === "GET" && path === "/web-admin/bootstrap") {
        await getOrBootstrapWebAdminAuth();
        const subConfig = await getOrInitSubscriptionConfig();
        res.status(200).json({ ok: true, initialized: true, subscriptionConfig: subConfig });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/setup-passcode") {
        const authRef = db().collection("web_admin_config").doc("auth");
        const snap = await authRef.get();
        if (snap.exists && snap.data()?.passcodeHash) {
          res.status(409).json({ error: "Admin passcode already initialized. Please sign in." });
          return;
        }
        const passcode = String(req.body?.passcode || "").trim();
        if (passcode.length < 6 || passcode.length > 64) {
          res.status(400).json({ error: "Passcode must be between 6 and 64 characters." });
          return;
        }
        const salt = crypto.randomBytes(16).toString("hex");
        const passcodeHash = hashPasscode(passcode, salt);
        const tokenSecret = crypto.randomBytes(32).toString("hex");
        await authRef.set({
          salt,
          passcodeHash,
          tokenSecret,
          updatedAt: FieldValue.serverTimestamp(),
        });
        const token = signAdminToken(tokenSecret);
        res.status(200).json({ ok: true, token });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/login") {
        const d = await getOrBootstrapWebAdminAuth();
        const passcode = String(req.body?.passcode || "").trim();
        const attemptHash = hashPasscode(passcode, d.salt);
        if (!timingSafeEqualHex(attemptHash, d.passcodeHash)) {
          res.status(403).json({ error: "ভুল অ্যাডমিন পাসওয়ার্ড।" });
          return;
        }
        const token = signAdminToken(d.tokenSecret);
        res.status(200).json({ ok: true, token });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/change-passcode") {
        await verifyWebAdminRequest(req);
        const currentPasscode = String(req.body?.currentPasscode || "").trim();
        const newPasscode = String(req.body?.newPasscode || "").trim();
        if (newPasscode.length < 6 || newPasscode.length > 64) {
          res.status(400).json({ error: "নতুন পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।" });
          return;
        }
        const authRef = db().collection("web_admin_config").doc("auth");
        const d = await getOrBootstrapWebAdminAuth();
        const attemptHash = hashPasscode(currentPasscode, d.salt);
        if (!timingSafeEqualHex(attemptHash, d.passcodeHash)) {
          res.status(403).json({ error: "বর্তমান অ্যাডমিন পাসওয়ার্ড সঠিক নয়।" });
          return;
        }
        const nextSalt = crypto.randomBytes(16).toString("hex");
        const nextHash = hashPasscode(newPasscode, nextSalt);
        const nextSecret = crypto.randomBytes(32).toString("hex");
        await authRef.set({
          salt: nextSalt,
          passcodeHash: nextHash,
          tokenSecret: nextSecret,
          updatedAt: FieldValue.serverTimestamp(),
        });
        const token = signAdminToken(nextSecret);
        res.status(200).json({ ok: true, token, message: "Admin পাসওয়ার্ড পরিবর্তন হয়েছে!" });
        return;
      }

      if (req.method === "GET" && path === "/web-admin/dashboard") {
        await verifyWebAdminRequest(req);
        const subConfig = await getOrInitSubscriptionConfig();
        const [profileSnap, licSnap, quotaSnap, banSnap, subReqSnap] = await Promise.all([
          db().collection("admin_meta").doc("profile").get(),
          db().collection("licenses").orderBy("createdAt", "desc").limit(100).get(),
          db().collection("device_quotas").orderBy("updatedAt", "desc").limit(150).get(),
          db().collection("banned_devices").limit(200).get(),
          db().collection("subscription_requests").orderBy("createdAtMs", "desc").limit(120).get(),
        ]);
        const adminProfile = profileSnap.exists ? profileSnap.data() || {} : {};
        const bannedSet = new Set(banSnap.docs.map((doc) => doc.id));

        const licenses = licSnap.docs.map((doc) => {
          const d = doc.data() || {};
          return {
            licenseKey: doc.id,
            status: d.status || "ACTIVE",
            planName: d.planName || "Brsti Ai Pro",
            boundDeviceId: d.boundDeviceId || "",
            boundDeviceModel: d.boundDeviceModel || "",
            createdAtMs: d.createdAt?.toMillis?.() || 0,
            activatedAtMs: d.activatedAt?.toMillis?.() || 0,
          };
        });

        const subscriptionRequests = subReqSnap.docs.map((doc) => {
          const d = doc.data() || {};
          return {
            requestId: doc.id,
            deviceId: String(d.deviceId || ""),
            userName: String(d.userName || "Brsti User"),
            deviceModel: String(d.deviceModel || "Android Device"),
            planId: String(d.planId || ""),
            planName: String(d.planName || "Monthly Pro"),
            amountBdt: Number(d.amountBdt || 0),
            durationDays: Number(d.durationDays || 30),
            senderNumber: String(d.senderNumber || ""),
            trxId: String(d.trxId || ""),
            status: String(d.status || "PENDING"),
            createdAtMs: Number(d.createdAtMs || 0),
          };
        });

        const deviceQuotas = quotaSnap.docs.map((doc) => {
          const d = doc.data() || {};
          const isAdminAccount = Boolean(d.isAdminAccount);
          const lastSeenMs =
            Number(d.lastSeenMs || 0) ||
            d.lastSeenAt?.toMillis?.() ||
            d.updatedAt?.toMillis?.() ||
            0;
          const expiresMs = Number(d.subscriptionExpiresAtMs || 0);
          const isManualActive = Boolean(d.manualProActive) && (expiresMs === 0 || expiresMs > Date.now());
          const hasActiveLicenseKey = Boolean(d.licenseKey && d.licenseKey !== "BKASH" && d.licenseKey !== "ADMIN_GIFT");
          const effectivePro = isAdminAccount || isManualActive || (Boolean(d.isPro) && hasActiveLicenseKey);
          return {
            deviceId: doc.id,
            dateKey: d.dateKey || "",
            usedSecondsToday: Number(d.usedSecondsToday || 0),
            userName: d.userName || "Brsti User",
            deviceModel: d.deviceModel || "Android Device",
            androidVersion: String(d.androidVersion || ""),
            locationLabel: String(d.locationLabel || d.timezone || ""),
            timezone: String(d.timezone || ""),
            hasGeminiKey: Boolean(d.hasGeminiKey),
            isPro: effectivePro,
            giftedByAdmin: isManualActive && Boolean(d.giftedByAdmin),
            isAdminAccount,
            isBanned: !isAdminAccount && bannedSet.has(doc.id),
            licenseKey: d.licenseKey || "",
            planName: isAdminAccount ? "Brsti Ai Admin" : (effectivePro ? String(d.planName || "Brsti Ai Pro") : "Free Mode"),
            subscriptionExpiresAtMs: isManualActive ? expiresMs : 0,
            lastSeenMs,
            updatedAtMs: d.updatedAt?.toMillis?.() || 0,
          };
        });

        res.status(200).json({
          ok: true,
          subscriptionConfig: subConfig,
          adminProfile: {
            adminName: String(adminProfile.adminName || ""),
            adminEmail: String(adminProfile.adminEmail || ""),
            adminDevice: String(adminProfile.adminDevice || ""),
            adminBio: String(adminProfile.adminBio || ""),
            creatorName: String(adminProfile.creatorName || ""),
            creatorBio: String(adminProfile.creatorBio || ""),
          },
          licenses,
          deviceQuotas,
          subscriptionRequests,
        });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/subscription-request-action") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const requestId = sanitizeId(body.requestId, 80);
        const action = String(body.action || "").trim().toUpperCase();
        if (!requestId || !["APPROVE", "REJECT", "REVOKE"].includes(action)) {
          res.status(400).json({ error: "Invalid requestId or action." });
          return;
        }
        const reqRef = db().collection("subscription_requests").doc(requestId);
        const reqSnap = await reqRef.get();
        if (!reqSnap.exists) {
          res.status(404).json({ error: "Payment request পাওয়া যায়নি।" });
          return;
        }
        const r = reqSnap.data() || {};
        const deviceId = sanitizeId(r.deviceId);
        const durationDays = Math.max(1, Math.min(3650, Math.round(Number(r.durationDays || 30))));
        const nowMs = Date.now();
        if (action === "APPROVE") {
          const expiresAtMs = nowMs + durationDays * 24 * 60 * 60 * 1000;
          await reqRef.set({
            status: "APPROVED",
            approvedAtMs: nowMs,
            expiresAtMs,
            updatedAt: FieldValue.serverTimestamp(),
          }, { merge: true });
          if (deviceId) {
            await db().collection("device_quotas").doc(deviceId).set({
              deviceId,
              isPro: true,
              manualProActive: true,
              planName: String(r.planName || "Brsti Ai Pro"),
              subscriptionExpiresAtMs: expiresAtMs,
              licenseKey: "BKASH",
              updatedAt: FieldValue.serverTimestamp(),
            }, { merge: true });
          }
          res.status(200).json({ ok: true, status: "APPROVED", expiresAtMs });
          return;
        }
        const nextStatus = action === "REVOKE" ? "REVOKED" : "REJECTED";
        await reqRef.set({
          status: nextStatus,
          updatedAt: FieldValue.serverTimestamp(),
        }, { merge: true });
        if (action === "REVOKE" && deviceId) {
          await db().collection("device_quotas").doc(deviceId).set({
            isPro: false,
            manualProActive: false,
            subscriptionExpiresAtMs: 0,
            planName: "Free Mode",
            licenseKey: "",
            updatedAt: FieldValue.serverTimestamp(),
          }, { merge: true });
        }
        res.status(200).json({ ok: true, status: nextStatus });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/gift-subscription") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        const action = String(body.action || "").trim().toUpperCase();
        if (!deviceId || !["GIFT", "REVOKE"].includes(action)) {
          res.status(400).json({ error: "Invalid deviceId or action (use GIFT or REVOKE)." });
          return;
        }
        const quotaRef = db().collection("device_quotas").doc(deviceId);
        if (action === "GIFT") {
          const rawDays = Math.round(Number(body.durationDays ?? 30));
          const durationDays = rawDays <= 0 ? 0 : Math.max(1, Math.min(3650, rawDays));
          const expiresAtMs = durationDays === 0 ? 0 : Date.now() + durationDays * 24 * 60 * 60 * 1000;
          const defaultPlan = durationDays === 0 ? "Admin Gift • Lifetime" : `Admin Gift • ${durationDays} Days`;
          const planName = String(body.planName || defaultPlan).trim().slice(0, 60) || defaultPlan;
          const userName = String(body.userName || "").trim().slice(0, 60);
          const updateData = {
            deviceId,
            isPro: true,
            manualProActive: true,
            giftedByAdmin: true,
            planName,
            subscriptionExpiresAtMs: expiresAtMs,
            licenseKey: "ADMIN_GIFT",
            updatedAt: FieldValue.serverTimestamp(),
          };
          if (userName) updateData.userName = userName;
          await quotaRef.set(updateData, { merge: true });
          res.status(200).json({ ok: true, action: "GIFT", durationDays, expiresAtMs, planName });
          return;
        }
        await quotaRef.set({
          deviceId,
          isPro: false,
          manualProActive: false,
          giftedByAdmin: false,
          subscriptionExpiresAtMs: 0,
          planName: "Free Mode",
          licenseKey: "",
          updatedAt: FieldValue.serverTimestamp(),
        }, { merge: true });
        res.status(200).json({ ok: true, action: "REVOKE" });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/config") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const prev = await getOrInitSubscriptionConfig();
        const freeDailyMinutes = Math.max(1, Math.min(1440, Math.round(Number(body.freeDailyMinutes ?? prev.freeDailyMinutes))));
        const freeModeEnabled = body.freeModeEnabled !== undefined ? body.freeModeEnabled !== false : prev.freeModeEnabled;
        const premiumLockedFeatures = body.premiumLockedFeatures !== undefined
          ? sanitizePremiumFeatures(body.premiumLockedFeatures)
          : prev.premiumLockedFeatures;
        const pcLinkRequiresPro = body.premiumLockedFeatures !== undefined
          ? premiumLockedFeatures.includes("pc_link")
          : (body.pcLinkRequiresPro !== undefined ? body.pcLinkRequiresPro !== false : prev.pcLinkRequiresPro);
        const licensePriceText = body.licensePriceText !== undefined
          ? String(body.licensePriceText || "৳299 Monthly Pro").trim().slice(0, 80)
          : prev.licensePriceText;
        const websiteUrl = body.websiteUrl !== undefined
          ? sanitizeHttpUrl(body.websiteUrl, 240)
          : prev.websiteUrl;
        const bkashNumber = body.bkashNumber !== undefined
          ? String(body.bkashNumber || "").trim().slice(0, 24)
          : prev.bkashNumber;
        const bkashAccountType = body.bkashAccountType !== undefined
          ? sanitizeBkashAccountType(body.bkashAccountType)
          : prev.bkashAccountType;
        const bkashInstructions = body.bkashInstructions !== undefined
          ? String(body.bkashInstructions || "").trim().slice(0, 400)
          : prev.bkashInstructions;
        const subscriptionPlans = body.subscriptionPlans !== undefined
          ? sanitizeSubscriptionPlans(body.subscriptionPlans)
          : prev.subscriptionPlans;
        const customLinks = body.customLinks !== undefined
          ? sanitizeCustomLinks(body.customLinks)
          : prev.customLinks;
        const serverShutdownEnabled = body.serverShutdownEnabled !== undefined
          ? Boolean(body.serverShutdownEnabled)
          : prev.serverShutdownEnabled;
        const updatePopupEnabled = body.updatePopupEnabled !== undefined
          ? Boolean(body.updatePopupEnabled)
          : prev.updatePopupEnabled;
        const broadcastPopupTitle = body.broadcastPopupTitle !== undefined
          ? String(body.broadcastPopupTitle || "").trim().slice(0, 100)
          : prev.broadcastPopupTitle;
        const broadcastPopupMessage = body.broadcastPopupMessage !== undefined
          ? String(body.broadcastPopupMessage || "").trim().slice(0, 400)
          : prev.broadcastPopupMessage;
        const updateDownloadUrl = body.updateDownloadUrl !== undefined
          ? sanitizeHttpUrl(body.updateDownloadUrl, 300)
          : prev.updateDownloadUrl;

        await db()
          .collection("subscription_config")
          .doc("settings")
          .set(
            {
              freeDailyMinutes,
              freeModeEnabled,
              pcLinkRequiresPro,
              premiumLockedFeatures,
              licensePriceText,
              websiteUrl,
              bkashNumber,
              bkashAccountType,
              bkashInstructions,
              subscriptionPlans,
              customLinks,
              serverShutdownEnabled,
              updatePopupEnabled,
              broadcastPopupTitle,
              broadcastPopupMessage,
              updateDownloadUrl,
              updatedAt: FieldValue.serverTimestamp(),
            },
            { merge: true }
          );

        const updated = await getOrInitSubscriptionConfig();
        res.status(200).json({ ok: true, subscriptionConfig: updated });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/admin-profile") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const profilePayload = {
          adminName: String(body.adminName || "").trim().slice(0, 80),
          adminEmail: String(body.adminEmail || "").trim().slice(0, 120),
          adminDevice: String(body.adminDevice || "").trim().slice(0, 80),
          adminBio: String(body.adminBio || "").trim().slice(0, 400),
          creatorName: String(body.creatorName || "").trim().slice(0, 80),
          creatorBio: String(body.creatorBio || "").trim().slice(0, 400),
          updatedAt: FieldValue.serverTimestamp(),
        };
        await db().collection("admin_meta").doc("profile").set(profilePayload, { merge: true });
        res.status(200).json({
          ok: true,
          adminProfile: {
            adminName: profilePayload.adminName,
            adminEmail: profilePayload.adminEmail,
            adminDevice: profilePayload.adminDevice,
            adminBio: profilePayload.adminBio,
            creatorName: profilePayload.creatorName,
            creatorBio: profilePayload.creatorBio,
          },
        });
        return;
      }

      if (req.method === "GET" && path === "/web-admin/ai-settings") {
        await verifyWebAdminRequest(req);
        const access = await getAccessConfig();
        const secretsSnap = await db().collection("admin_meta").doc("secrets").get();
        const secrets = secretsSnap.exists ? secretsSnap.data() || {} : {};
        res.status(200).json({
          ok: true,
          groqKeySet: Boolean(secrets.groqApiKey),
          elevenLabsKeySet: Boolean(secrets.elevenLabsApiKey),
          sharedGeminiKeySet: Boolean(access.sharedGeminiApiKey),
          sharedGeminiKeyEnabled: Boolean(access.sharedGeminiKeyEnabled),
          selectedGeminiModel: String(access.selectedGeminiModel || "gemini-2.5-flash"),
          rateLimitRpm: Number(access.rateLimitRpm || 30),
          dailyQuotaLimit: Number(access.dailyQuotaLimit || 1500),
          groqEnabled: Boolean(access.groqEnabled),
          selectedGroqModel: String(access.selectedGroqModel || "llama-3.3-70b-versatile"),
          elevenLabsEnabled: Boolean(access.elevenLabsEnabled),
          selectedElevenLabsVoiceId: String(access.selectedElevenLabsVoiceId || ""),
          selectedElevenLabsVoiceName: String(access.selectedElevenLabsVoiceName || ""),
          selectedVoiceLanguage: String(access.selectedVoiceLanguage || "bn"),
        });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/ai-settings") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const secretsUpdate = { updatedAt: FieldValue.serverTimestamp() };
        if (typeof body.groqApiKey === "string" && body.groqApiKey.trim()) {
          secretsUpdate.groqApiKey = body.groqApiKey.trim().slice(0, 240);
        }
        if (typeof body.elevenLabsApiKey === "string" && body.elevenLabsApiKey.trim()) {
          secretsUpdate.elevenLabsApiKey = body.elevenLabsApiKey.trim().slice(0, 240);
        }
        if (Object.keys(secretsUpdate).length > 1) {
          await db().collection("admin_meta").doc("secrets").set(secretsUpdate, { merge: true });
        }

        const accessUpdate = { updatedAt: FieldValue.serverTimestamp() };
        if (typeof body.sharedGeminiApiKey === "string" && body.sharedGeminiApiKey.trim()) {
          accessUpdate.sharedGeminiApiKey = body.sharedGeminiApiKey.trim().slice(0, 160);
        }
        if (body.sharedGeminiKeyEnabled !== undefined) {
          accessUpdate.sharedGeminiKeyEnabled = Boolean(body.sharedGeminiKeyEnabled);
        }
        if (typeof body.selectedGeminiModel === "string" && body.selectedGeminiModel.trim()) {
          accessUpdate.selectedGeminiModel = body.selectedGeminiModel.trim().slice(0, 64);
        }
        if (body.rateLimitRpm !== undefined) {
          accessUpdate.rateLimitRpm = Math.max(1, Math.min(120, Math.round(Number(body.rateLimitRpm || 30))));
        }
        if (body.dailyQuotaLimit !== undefined) {
          accessUpdate.dailyQuotaLimit = Math.max(10, Math.min(50000, Math.round(Number(body.dailyQuotaLimit || 1500))));
        }
        if (body.groqEnabled !== undefined) {
          accessUpdate.groqEnabled = Boolean(body.groqEnabled);
        }
        if (typeof body.selectedGroqModel === "string" && body.selectedGroqModel.trim()) {
          accessUpdate.selectedGroqModel = body.selectedGroqModel.trim().slice(0, 100);
        }
        if (body.elevenLabsEnabled !== undefined) {
          accessUpdate.elevenLabsEnabled = Boolean(body.elevenLabsEnabled);
        }
        if (typeof body.selectedElevenLabsVoiceId === "string") {
          accessUpdate.selectedElevenLabsVoiceId = body.selectedElevenLabsVoiceId.trim().slice(0, 100);
        }
        if (typeof body.selectedElevenLabsVoiceName === "string") {
          accessUpdate.selectedElevenLabsVoiceName = body.selectedElevenLabsVoiceName.trim().slice(0, 120);
        }
        if (typeof body.selectedVoiceLanguage === "string" && body.selectedVoiceLanguage.trim()) {
          accessUpdate.selectedVoiceLanguage = body.selectedVoiceLanguage.trim().slice(0, 24);
        }
        await db().collection("app_config").doc("access").set(accessUpdate, { merge: true });
        res.status(200).json({ ok: true, message: "AI settings saved securely." });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/device-ban") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const ban = body.ban !== false;
        if (ban) {
          await db().collection("banned_devices").doc(deviceId).set({
            deviceId,
            deviceModel: String(body.deviceModel || "Android Device").trim().slice(0, 80),
            bannedByUid: "web_admin",
            reason: String(body.reason || "Banned by Admin").trim().slice(0, 240),
            autoAbuseBan: false,
            createdAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          }, { merge: true });
        } else {
          await db().collection("banned_devices").doc(deviceId).delete();
        }
        res.status(200).json({ ok: true, banned: ban });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/device-role") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const makeAdmin = Boolean(body.makeAdmin);
        await db().collection("device_quotas").doc(deviceId).set(
          {
            deviceId,
            isAdminAccount: makeAdmin,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        if (makeAdmin) {
          await db().collection("banned_devices").doc(deviceId).delete().catch(() => {});
        }
        res.status(200).json({ ok: true, deviceId, isAdminAccount: makeAdmin });
        return;
      }

      // PC <-> Phone pairing & shared clipboard/link relay
      if (req.method === "POST" && path === "/pc-link/pair") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId);
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const deviceModel = String(body.deviceModel || "Android Phone").trim().slice(0, 80);
        const userName = String(body.userName || "Brsti User").trim().slice(0, 60);
        const ref = db().collection("pc_links").doc(deviceId);
        const snap = await ref.get();
        const existingCode = snap.exists ? String(snap.data()?.pairingCode || "").trim() : "";
        const pairingCode = body.rotate === true || !existingCode ? generatePairingCode() : existingCode;
        const notes = snap.exists && Array.isArray(snap.data()?.notes) ? snap.data().notes : [];
        const connectedPcLabel = body.rotate === true ? "" : String(snap.data()?.connectedPcLabel || "");
        await ref.set(
          {
            deviceId,
            pairingCode,
            deviceModel,
            userName,
            connectedPcLabel,
            notes,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        res.status(200).json({
          ok: true,
          deviceId,
          pairingCode,
          deviceModel,
          userName,
          connectedPcLabel,
          notes,
        });
        return;
      }

      if (req.method === "GET" && path === "/pc-link/state") {
        const deviceId = sanitizeId(req.query.deviceId || "");
        const pairingCode = String(req.query.pairingCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
        let docSnap = null;
        if (deviceId) {
          docSnap = await db().collection("pc_links").doc(deviceId).get();
        } else if (pairingCode) {
          const q = await db().collection("pc_links").where("pairingCode", "==", pairingCode).limit(1).get();
          docSnap = q.docs[0] || null;
        }
        if (!docSnap || !docSnap.exists) {
          res.status(404).json({ error: "Pairing code পাওয়া যায়নি। ফোনে PC ⇄ Phone পেজ খুলে কোড নিন।" });
          return;
        }
        const d = docSnap.data() || {};
        res.status(200).json({
          ok: true,
          deviceId: docSnap.id,
          pairingCode: String(d.pairingCode || ""),
          deviceModel: String(d.deviceModel || "Android Phone"),
          userName: String(d.userName || "Brsti User"),
          connectedPcLabel: String(d.connectedPcLabel || ""),
          notes: Array.isArray(d.notes) ? d.notes : [],
        });
        return;
      }

      if (req.method === "POST" && path === "/pc-link/send") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId || "");
        const pairingCode = String(body.pairingCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
        const text = String(body.text || "").trim().slice(0, 600);
        const safeUrl = sanitizeHttpUrl(body.url, 300);
        const sender = String(body.sender || "PHONE").toUpperCase() === "PC" ? "PC" : "PHONE";
        const pcLabel = String(body.pcLabel || "").trim().slice(0, 60);

        if (!text && !safeUrl) {
          res.status(400).json({ error: "পাঠানোর জন্য টেক্সট বা লিংক লিখুন।" });
          return;
        }

        let targetRef = null;
        let docSnap = null;
        if (deviceId) {
          targetRef = db().collection("pc_links").doc(deviceId);
          docSnap = await targetRef.get();
        } else if (pairingCode) {
          const q = await db().collection("pc_links").where("pairingCode", "==", pairingCode).limit(1).get();
          docSnap = q.docs[0] || null;
          targetRef = docSnap ? docSnap.ref : null;
        }
        if (!targetRef || !docSnap || !docSnap.exists) {
          res.status(404).json({ error: "পেয়ার করা ফোন খুঁজে পাওয়া যায়নি।" });
          return;
        }
        const d = docSnap.data() || {};
        const prevNotes = Array.isArray(d.notes) ? d.notes : [];
        const entry = {
          id: crypto.randomBytes(6).toString("hex"),
          sender,
          text,
          url: safeUrl,
          createdAtMs: Date.now(),
        };
        const nextNotes = [entry, ...prevNotes].slice(0, 25);
        await targetRef.set(
          {
            notes: nextNotes,
            connectedPcLabel: pcLabel || d.connectedPcLabel || (sender === "PC" ? "Web Browser PC" : ""),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        res.status(200).json({
          ok: true,
          deviceId: docSnap.id,
          pairingCode: String(d.pairingCode || ""),
          connectedPcLabel: pcLabel || d.connectedPcLabel || "",
          notes: nextNotes,
        });
        return;
      }

      if (req.method === "POST" && path === "/pc-link/disconnect") {
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const deviceId = sanitizeId(body.deviceId || "");
        if (!deviceId) {
          res.status(400).json({ error: "deviceId is required" });
          return;
        }
        const nextCode = generatePairingCode();
        await db().collection("pc_links").doc(deviceId).set(
          {
            deviceId,
            pairingCode: nextCode,
            connectedPcLabel: "",
            notes: [],
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        res.status(200).json({ ok: true, pairingCode: nextCode, notes: [], connectedPcLabel: "" });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/licenses/generate") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const count = Math.max(1, Math.min(20, Math.round(Number(body.count || 1))));
        const planName = String(body.planName || "Brsti Ai Pro Lifetime").trim().slice(0, 80);
        const created = [];

        for (let i = 0; i < count; i++) {
          const key = generateLicenseKey();
          await db()
            .collection("licenses")
            .doc(key)
            .set({
              licenseKey: key,
              status: "ACTIVE",
              planName,
              boundDeviceId: "",
              boundDeviceModel: "",
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          created.push(key);
        }
        res.status(200).json({ ok: true, created });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/licenses/action") {
        await verifyWebAdminRequest(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const licenseKey = normalizeLicenseKey(body.licenseKey);
        const action = String(body.action || "").trim().toLowerCase();
        if (!licenseKey || !["revoke", "restore", "unlink"].includes(action)) {
          res.status(400).json({ error: "Invalid licenseKey or action." });
          return;
        }
        const ref = db().collection("licenses").doc(licenseKey);
        const snap = await ref.get();
        if (!snap.exists) {
          res.status(404).json({ error: "License not found." });
          return;
        }
        const prevDeviceId = String(snap.data()?.boundDeviceId || "").trim();

        if (action === "revoke") {
          await ref.set({ status: "REVOKED", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          if (prevDeviceId) {
            await db().collection("device_quotas").doc(prevDeviceId).set({ isPro: false, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          }
        } else if (action === "restore") {
          await ref.set({ status: "ACTIVE", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          if (prevDeviceId) {
            await db().collection("device_quotas").doc(prevDeviceId).set({ isPro: true, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          }
        } else if (action === "unlink") {
          await ref.set({ boundDeviceId: "", boundDeviceModel: "", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          if (prevDeviceId) {
            await db().collection("device_quotas").doc(prevDeviceId).set({ isPro: false, licenseKey: "", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
          }
        }

        res.status(200).json({ ok: true });
        return;
      }

      // Admin-only Live Website Hosting (Google / Firebase Hosting via /site/:siteId)
      if (req.method === "POST" && path === "/web-admin/sites/publish") {
        const ownerUid = await verifyAnyAdmin(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const title = String(body.title || "Brsti Ai Web Site").trim().slice(0, 100) || "Brsti Ai Web Site";
        const html = String(body.html || "").trim();
        if (!html) {
          res.status(400).json({ error: "Publish করার জন্য HTML কোড দিন।" });
          return;
        }
        if (html.length > 340000) {
          res.status(400).json({ error: "HTML ফাইলটি ৩৪০ কেবির কম হতে হবে।" });
          return;
        }
        const siteId = sanitizeSiteSlug(body.slug || body.siteId, title);
        const liveUrl = `${DEFAULT_WEBSITE_URL}/site/${siteId}`;
        const proxyUrl = `https://us-central1-gen-lang-client-0627018852.cloudfunctions.net/nairaAiProxy/site/${siteId}`;
        const ref = db().collection("published_sites").doc(siteId);
        const existing = await ref.get();
        await ref.set(
          {
            siteId,
            ownerUid,
            title,
            html,
            liveUrl,
            proxyUrl,
            sizeBytes: Buffer.byteLength(html, "utf8"),
            createdAt: existing.exists ? (existing.data()?.createdAt || FieldValue.serverTimestamp()) : FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        res.status(200).json({
          ok: true,
          site: {
            siteId,
            title,
            liveUrl,
            proxyUrl,
            sizeBytes: Buffer.byteLength(html, "utf8"),
            updatedAtMs: Date.now(),
          },
        });
        return;
      }

      if (req.method === "GET" && path === "/web-admin/sites") {
        await verifyAnyAdmin(req);
        const snap = await db().collection("published_sites").orderBy("updatedAt", "desc").limit(50).get();
        const sites = snap.docs.map((doc) => {
          const d = doc.data() || {};
          const sid = doc.id;
          return {
            siteId: sid,
            title: String(d.title || sid),
            liveUrl: String(d.liveUrl || `${DEFAULT_WEBSITE_URL}/site/${sid}`),
            proxyUrl: String(d.proxyUrl || `https://us-central1-gen-lang-client-0627018852.cloudfunctions.net/nairaAiProxy/site/${sid}`),
            sizeBytes: Number(d.sizeBytes || String(d.html || "").length || 0),
            updatedAtMs: d.updatedAt?.toMillis?.() || d.createdAt?.toMillis?.() || 0,
          };
        });
        res.status(200).json({ ok: true, sites });
        return;
      }

      if (req.method === "POST" && path === "/web-admin/sites/delete") {
        await verifyAnyAdmin(req);
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const siteId = sanitizeId(body.siteId, 96);
        if (!siteId) {
          res.status(400).json({ error: "siteId is required" });
          return;
        }
        await db().collection("published_sites").doc(siteId).delete();
        res.status(200).json({ ok: true, siteId });
        return;
      }

      // Published HTML websites from Admin Studio
      if (req.method === "GET" && path.startsWith("/site/")) {
        const siteId = sanitizeId(path.slice(6), 128);
        if (!siteId) {
          res.status(404).send("Not found");
          return;
        }
        const snap = await db().collection("published_sites").doc(siteId).get();
        if (!snap.exists) {
          res.status(404).send("Site not found");
          return;
        }
        const html = String(snap.data()?.html || "");
        res.status(200).type("text/html; charset=utf-8").send(html);
        return;
      }

      if (path === "/ai/groq-chat" && req.method === "POST") {
        await verifyCaller(req);
        const groqKey = await resolveProviderSecret(GROQ_API_KEY, "groqApiKey");
        if (!groqKey) {
          res.status(503).json({ error: "GROQ_API_KEY not configured in Secret Manager" });
          return;
        }
        const access = await getAccessConfig();
        const body = typeof req.body === "object" && req.body ? { ...req.body } : {};
        if (!body.model && access.selectedGroqModel) {
          body.model = access.selectedGroqModel;
        }

        const upstream = await fetch(`${GROQ_BASE}/chat/completions`, {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${groqKey}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify(body),
        });
        forwardRateLimitHeaders(upstream, res);
        const text = await upstream.text();
        res.status(upstream.status).type("application/json").send(redactSecrets(text));
        return;
      }

      if (path === "/ai/groq-transcribe" && req.method === "POST") {
        await verifyCaller(req);
        const groqKey = await resolveProviderSecret(GROQ_API_KEY, "groqApiKey");
        if (!groqKey) {
          res.status(503).json({ error: "GROQ_API_KEY not configured in Secret Manager" });
          return;
        }
        const { audioBase64, model = "whisper-large-v3-turbo", language = "bn", prompt = "" } = req.body || {};
        if (!audioBase64 || typeof audioBase64 !== "string") {
          res.status(400).json({ error: "audioBase64 is required" });
          return;
        }
        const wavBuffer = Buffer.from(audioBase64, "base64");
        const form = new FormData();
        form.append("file", new Blob([wavBuffer], { type: "audio/wav" }), "speech.wav");
        form.append("model", String(model));
        if (language) form.append("language", String(language));
        if (prompt) form.append("prompt", String(prompt));

        const upstream = await fetch(`${GROQ_BASE}/audio/transcriptions`, {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${groqKey}`,
          },
          body: form,
        });
        forwardRateLimitHeaders(upstream, res);
        const text = await upstream.text();
        res.status(upstream.status).type("application/json").send(redactSecrets(text));
        return;
      }

      if (path === "/ai/elevenlabs-tts" && req.method === "POST") {
        await verifyCaller(req);
        const elevenKey = await resolveProviderSecret(ELEVENLABS_API_KEY, "elevenLabsApiKey");
        if (!elevenKey) {
          res.status(503).json({ error: "ELEVENLABS_API_KEY not configured in Secret Manager" });
          return;
        }
        const access = await getAccessConfig();
        const body = typeof req.body === "object" && req.body ? req.body : {};
        const voiceId = String(body.voiceId || access.selectedElevenLabsVoiceId || "").trim();
        const text = String(body.text || "").trim();
        if (!voiceId || !text) {
          res.status(400).json({ error: "voiceId and text are required" });
          return;
        }
        const modelId = String(body.model_id || "eleven_multilingual_v2");
        const outputFormat = String(body.output_format || "mp3_44100_128");
        const payload = {
          text,
          model_id: modelId,
          voice_settings: body.voice_settings || {
            stability: 0.45,
            similarity_boost: 0.80,
            style: 0.35,
            use_speaker_boost: true,
          },
        };
        if (body.language_code) {
          payload.language_code = String(body.language_code);
        }

        const upstream = await fetch(
          `${ELEVEN_BASE}/text-to-speech/${encodeURIComponent(voiceId)}?output_format=${encodeURIComponent(outputFormat)}`,
          {
            method: "POST",
            headers: {
              "xi-api-key": elevenKey,
              "Content-Type": "application/json",
              "Accept": "audio/mpeg",
            },
            body: JSON.stringify(payload),
          }
        );
        const charCost = upstream.headers.get("character-cost");
        if (charCost) res.setHeader("character-cost", charCost);

        if (!upstream.ok) {
          const errText = await upstream.text();
          res.status(upstream.status).type("application/json").send(redactSecrets(errText));
          return;
        }
        const buf = Buffer.from(await upstream.arrayBuffer());
        res.status(200).type("audio/mpeg").send(buf);
        return;
      }

      if (path === "/admin/voices" && req.method === "GET") {
        if (req.headers["x-admin-token"]) {
          await verifyWebAdminRequest(req);
        } else {
          await verifyCaller(req, { requireAdmin: true });
        }
        const elevenKey = await resolveProviderSecret(ELEVENLABS_API_KEY, "elevenLabsApiKey");
        if (!elevenKey) {
          res.status(503).json({ error: "ELEVENLABS_API_KEY not configured" });
          return;
        }
        const upstream = await fetch(`${ELEVEN_BASE}/voices`, {
          headers: { "xi-api-key": elevenKey },
        });
        const text = await upstream.text();
        res.status(upstream.status).type("application/json").send(redactSecrets(text));
        return;
      }

      if (path === "/admin/monitoring" && req.method === "GET") {
        if (req.headers["x-admin-token"]) {
          await verifyWebAdminRequest(req);
        } else {
          await verifyCaller(req, { requireAdmin: true });
        }
        const groqKey = await resolveProviderSecret(GROQ_API_KEY, "groqApiKey");
        const elevenKey = await resolveProviderSecret(ELEVENLABS_API_KEY, "elevenLabsApiKey");

        let groqResult = { configured: Boolean(groqKey), ok: false, statusCode: 0, rateLimits: {}, error: "" };
        if (groqKey) {
          const gRes = await fetch(`${GROQ_BASE}/models`, {
            headers: { "Authorization": `Bearer ${groqKey}` },
          });
          const gBody = parseJsonSafe(await gRes.text());
          groqResult = {
            configured: true,
            ok: gRes.ok,
            statusCode: gRes.status,
            models: Array.isArray(gBody?.data) ? gBody.data.map((m) => m.id) : [],
            rateLimits: {
              limitRequests: gRes.headers.get("x-ratelimit-limit-requests"),
              remainingRequests: gRes.headers.get("x-ratelimit-remaining-requests"),
              resetRequests: gRes.headers.get("x-ratelimit-reset-requests"),
              limitTokens: gRes.headers.get("x-ratelimit-limit-tokens"),
              remainingTokens: gRes.headers.get("x-ratelimit-remaining-tokens"),
              resetTokens: gRes.headers.get("x-ratelimit-reset-tokens"),
              retryAfter: gRes.headers.get("retry-after"),
            },
            error: gRes.ok ? "" : redactSecrets(gBody?.error?.message || `HTTP ${gRes.status}`),
          };
        }

        let elevenResult = { configured: Boolean(elevenKey), ok: false, statusCode: 0, subscription: null, error: "" };
        if (elevenKey) {
          const eRes = await fetch(`${ELEVEN_BASE}/user/subscription`, {
            headers: { "xi-api-key": elevenKey },
          });
          const eText = await eRes.text();
          const eBody = parseJsonSafe(eText);
          elevenResult = {
            configured: true,
            ok: eRes.ok,
            statusCode: eRes.status,
            subscription: eRes.ok ? eBody : null,
            error: eRes.ok ? "" : redactSecrets(eBody?.detail?.message || eBody?.detail || `HTTP ${eRes.status}`),
          };
        }

        res.status(200).json({ groq: groqResult, elevenLabs: elevenResult });
        return;
      }

      res.status(404).json({ error: "Not found" });
    } catch (err) {
      const code = Number(err?.statusCode) || 500;
      res.status(code).json({ error: redactSecrets(err?.message || "Internal error") });
    }
  }
);
