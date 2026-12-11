/**
 * Movie Hub Firebase Cloud Functions v2
 * Manages provider registry delivery, discovery configuration, and provider health telemetry.
 * Never proxies video bytes and never exposes server-side secrets to client apps.
 */
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

function isSafeHttpsUrl(rawUrl) {
  if (typeof rawUrl !== "string") return false;
  try {
    const u = new URL(rawUrl.trim());
    if (u.protocol !== "https:") return false;
    const host = u.hostname.toLowerCase();
    if (
      host === "localhost" ||
      host.endsWith(".local") ||
      host.endsWith(".internal") ||
      host.startsWith("127.") ||
      host.startsWith("10.") ||
      host.startsWith("192.168.") ||
      host.startsWith("169.254.") ||
      host === "::1"
    ) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

exports.getDiscoveryConfig = onCall({ enforceAppCheck: true }, async () => {
  const [providersSnap, addonsSnap, configDoc] = await Promise.all([
    db.collection("providers").where("enabled", "==", true).get(),
    db.collection("addons_registry").where("enabled", "==", true).get(),
    db.collection("app_config").doc("discovery").get(),
  ]);

  const providers = providersSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const addons = addonsSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .filter((a) => isSafeHttpsUrl(a.manifestUrl));

  return {
    providers,
    addons,
    config: configDoc.exists ? configDoc.data() : {
      fastStartDiscoveryWindowMs: 900,
      maxConcurrentProviders: 6,
      enableNextEpisodePrefetch: true,
    },
    syncedAtMs: Date.now(),
  };
});

exports.reportProviderHealth = onCall({ enforceAppCheck: true }, async (request) => {
  const data = request.data || {};
  const providerId = String(data.providerId || "").trim().slice(0, 80);
  if (!providerId) {
    throw new HttpsError("invalid-argument", "providerId is required");
  }
  const latencyMs = Math.max(0, Math.min(Number(data.latencyMs || 0), 60000));
  const isSuccess = Boolean(data.isSuccess);
  const errorText = String(data.error || "").slice(0, 120);

  const ref = db.collection("provider_health").doc(providerId);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const prev = snap.exists ? snap.data() : { totalCount: 0, successCount: 0, avgLatencyMs: 0 };
    const totalCount = (prev.totalCount || 0) + 1;
    const successCount = (prev.successCount || 0) + (isSuccess ? 1 : 0);
    const avgLatencyMs = Math.round(((prev.avgLatencyMs || 0) * (totalCount - 1) + latencyMs) / totalCount);

    tx.set(ref, {
      providerId,
      totalCount,
      successCount,
      avgLatencyMs,
      lastStatus: isSuccess ? "ACTIVE" : "DEGRADED",
      lastError: isSuccess ? "" : errorText,
      updatedAtMs: Date.now(),
    }, { merge: true });
  });

  return { ok: true };
});
