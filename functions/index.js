"use strict";

const { onRequest } = require("firebase-functions/v2/https");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");
const {
  CHANNEL,
  executeDiscoverableSearch,
  executeContactDiscovery,
  verifyTargetDiscoverability,
} = require("./discoverabilityPolicy");

const PRODUCTION_RTDB_URL = "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app";

if (!admin.apps.length) {
  const emulatorHost = process.env.FIREBASE_DATABASE_EMULATOR_HOST;
  const projectId = process.env.GCLOUD_PROJECT || "connect-cd680";
  const databaseURL = emulatorHost
    ? `http://${emulatorHost}?ns=${projectId}`
    : PRODUCTION_RTDB_URL;
  admin.initializeApp({ databaseURL });
}

setGlobalOptions({
  region: "asia-southeast1",
  maxInstances: 10,
});

function setNoStoreHeaders(res) {
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, private");
  res.set("Pragma", "no-cache");
  res.set("X-Content-Type-Options", "nosniff");
}

async function authenticateRequest(req) {
  const authHeader = req.get("Authorization") || req.get("authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    const err = new Error("Missing Bearer authentication token.");
    err.statusCode = 401;
    throw err;
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    const err = new Error("Empty authentication token.");
    err.statusCode = 401;
    throw err;
  }
  try {
    const decoded = await admin.auth().verifyIdToken(idToken);
    if (!decoded || !decoded.uid) {
      const err = new Error("Invalid authentication token.");
      err.statusCode = 401;
      throw err;
    }
    return decoded.uid;
  } catch (_e) {
    const err = new Error("Unauthorized: invalid or expired Firebase ID token.");
    err.statusCode = 401;
    throw err;
  }
}

function parseJsonBody(req) {
  if (req.body && typeof req.body === "object") {
    return req.body;
  }
  if (typeof req.body === "string" && req.body.trim()) {
    try {
      return JSON.parse(req.body);
    } catch (_e) {
      const err = new Error("Invalid JSON request body.");
      err.statusCode = 400;
      throw err;
    }
  }
  return {};
}

function handleError(res, err) {
  const status = typeof err?.statusCode === "number" ? err.statusCode : 500;
  const payload = {
    error: status === 500 ? "Internal discovery service error." : (err.message || "Request rejected."),
  };
  if (err?.rateLimit) {
    payload.rateLimit = err.rateLimit;
  }
  res.status(status).json(payload);
}

exports.searchDiscoverableUsers = onRequest(async (req, res) => {
  setNoStoreHeaders(res);
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed. Use POST." });
    return;
  }

  try {
    const requesterUid = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const db = admin.database();
    const out = await executeDiscoverableSearch({
      db,
      requesterUid,
      rawQuery: body.query,
      requestedChannel: body.channel || CHANNEL.AUTO,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.discoverContacts = onRequest(async (req, res) => {
  setNoStoreHeaders(res);
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed. Use POST." });
    return;
  }

  try {
    const requesterUid = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const db = admin.database();
    const out = await executeContactDiscovery({
      db,
      requesterUid,
      identifiers: body.identifiers,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.verifyDiscoverableTarget = onRequest(async (req, res) => {
  setNoStoreHeaders(res);
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed. Use POST." });
    return;
  }

  try {
    const requesterUid = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const db = admin.database();
    const out = await verifyTargetDiscoverability({
      db,
      requesterUid,
      targetUid: body.targetUid,
      channel: body.channel || CHANNEL.USERNAME,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});
