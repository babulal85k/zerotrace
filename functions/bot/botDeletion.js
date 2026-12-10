"use strict";

const crypto = require("crypto");
const { makeError } = require("../monetization/monetizationService");
const { BOT_STATUS, JOB_STATUS } = require("./botConstants");
const { assertActiveAdminActor, assertSuperAdminActor, getGlobalBotPolicy } = require("./botAdmin");
const { writeBotAuditLog } = require("./botAudit");

async function deleteSingleBotResources({ firestore, bot, actorUid, now = Date.now() }) {
  const botId = bot.botId;

  // 1. Remove bot memberships from every group this bot belongs to
  const botGroupsSnap = await firestore.collection(`botGroupIndex/${botId}/groups`).get();
  for (const gDoc of botGroupsSnap.docs) {
    const gData = gDoc.data() || {};
    const groupId = gData.groupId || gDoc.id;
    if (groupId) {
      await firestore.doc(`groups/${groupId}/botMembers/${botId}`).delete().catch(() => {});
      await firestore.doc(`groups/${groupId}/members/${botId}`).delete().catch(() => {});
    }
    await gDoc.ref.delete().catch(() => {});
  }

  // Fallback scan on groups collection if botGroupIndex missed any
  if (Array.isArray(bot.groupIds)) {
    for (const groupId of bot.groupIds) {
      if (!groupId) continue;
      await firestore.doc(`groups/${groupId}/botMembers/${botId}`).delete().catch(() => {});
      await firestore.doc(`groups/${groupId}/members/${botId}`).delete().catch(() => {});
    }
  }

  // 2. Delete username reservation
  if (bot.usernameLower) {
    await firestore.doc(`botUsernames/${bot.usernameLower}`).delete().catch(() => {});
  }

  // 3. Delete configuration & rate limit transient state
  await firestore.doc(`bots/${botId}/configuration/default`).delete().catch(() => {});
  await firestore.doc(`botRateLimits/${botId}`).delete().catch(() => {});

  // 4. Mark bot document DELETED (preserved tombstone for audit/idempotency integrity)
  await firestore.doc(`bots/${botId}`).set({
    ...bot,
    status: BOT_STATUS.DELETED,
    deletedAt: now,
    deletedBy: actorUid,
    updatedAt: now,
    updatedBy: actorUid,
  });
}

async function requestDeleteAllOwnedBots({
  firestore,
  actor,
  targetOwnerUid = "",
  confirmPhrase = "",
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);

  const effectiveOwnerUid =
    actor.isSuperAdmin && targetOwnerUid ? String(targetOwnerUid).trim() : actor.uid;

  if (String(confirmPhrase || "").trim() !== "DELETE ALL MY BOTS" && !actor.isSuperAdmin) {
    throw makeError(
      "Confirmation phrase must exactly match 'DELETE ALL MY BOTS'.",
      400,
      "CONFIRMATION_REQUIRED"
    );
  }

  const ownedSnap = await firestore
    .collection("bots")
    .where("ownerAdminId", "==", effectiveOwnerUid)
    .get();

  const targetBotIds = [];
  for (const doc of ownedSnap.docs) {
    const b = doc.data() || {};
    const botId = b.botId || doc.id;
    if (b.status === BOT_STATUS.DELETED) continue;
    targetBotIds.push(botId);
    if (b.status !== BOT_STATUS.DELETION_PENDING) {
      await doc.ref.set({
        ...b,
        status: BOT_STATUS.DELETION_PENDING,
        deletionRequestedAt: now,
        updatedAt: now,
        updatedBy: actor.uid,
      });
    }
  }

  const jobId = `bjob_${now}_${crypto.randomBytes(5).toString("hex")}`;
  const job = {
    jobId,
    jobType: "DELETE_ALL_OWNED_BOTS",
    ownerAdminId: effectiveOwnerUid,
    requestedBy: actor.uid,
    status: targetBotIds.length === 0 ? JOB_STATUS.COMPLETED : JOB_STATUS.PENDING,
    targetBotIds,
    processedBotIds: [],
    failedBotIds: [],
    totalBots: targetBotIds.length,
    processedCount: 0,
    failedCount: 0,
    createdAt: now,
    updatedAt: now,
    completedAt: targetBotIds.length === 0 ? now : 0,
    errorSummary: "",
  };

  await firestore.doc(`botJobs/${jobId}`).set(job);

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BULK_BOT_DELETE_REQUESTED",
    ownerAdminId: effectiveOwnerUid,
    jobId,
    requestId,
    metadata: { totalBots: targetBotIds.length },
    now,
  });

  if (targetBotIds.length > 0) {
    const processed = await processBotDeletionJob({
      firestore,
      actor,
      jobId,
      maxBatches: 1,
      requestId,
      now,
    });
    return { job: processed.job };
  }

  return { job };
}

async function processBotDeletionJob({
  firestore,
  actor,
  jobId,
  maxBatches = 10,
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);
  const cleanJobId = String(jobId || "").trim();
  if (!cleanJobId) throw makeError("jobId is required.", 400, "MISSING_JOB_ID");

  const jobRef = firestore.doc(`botJobs/${cleanJobId}`);
  const jobSnap = await jobRef.get();
  if (!jobSnap.exists) throw makeError("Deletion job not found.", 404, "JOB_NOT_FOUND");
  let job = jobSnap.data() || {};

  if (!actor.isSuperAdmin && job.ownerAdminId !== actor.uid) {
    throw makeError("You do not own this deletion job.", 403, "FORBIDDEN_JOB_ACCESS");
  }

  if (job.status === JOB_STATUS.COMPLETED || job.status === JOB_STATUS.CANCELED) {
    return { job };
  }

  const policy = await getGlobalBotPolicy({ firestore });
  const batchSize = Math.max(1, Math.min(100, Number(policy.deletionBatchSize || 25)));

  const processedSet = new Set(Array.isArray(job.processedBotIds) ? job.processedBotIds : []);
  const failedSet = new Set(Array.isArray(job.failedBotIds) ? job.failedBotIds : []);
  const remaining = (Array.isArray(job.targetBotIds) ? job.targetBotIds : []).filter(
    (id) => !processedSet.has(id)
  );

  job = {
    ...job,
    status: JOB_STATUS.RUNNING,
    updatedAt: now,
  };
  await jobRef.set(job);

  const batchesToRun = Math.max(1, Number(maxBatches || 10));
  let batchesExecuted = 0;

  for (let i = 0; i < remaining.length && batchesExecuted < batchesToRun; i += batchSize) {
    batchesExecuted += 1;
    const chunk = remaining.slice(i, i + batchSize);
    for (const botId of chunk) {
      // Re-check cancellation between chunks/items
      const latestSnap = await jobRef.get();
      if (latestSnap.exists && latestSnap.data()?.status === JOB_STATUS.CANCELED) {
        return { job: latestSnap.data() };
      }

      try {
        const botSnap = await firestore.doc(`bots/${botId}`).get();
        if (!botSnap.exists) {
          processedSet.add(botId);
          continue;
        }
        const bot = botSnap.data() || {};
        if (bot.status === BOT_STATUS.DELETED) {
          processedSet.add(botId);
          continue;
        }
        await deleteSingleBotResources({ firestore, bot, actorUid: job.requestedBy || actor.uid, now: Date.now() });
        processedSet.add(botId);
        failedSet.delete(botId);
      } catch (err) {
        failedSet.add(botId);
        job.errorSummary = String(err?.message || "Partial deletion failure").slice(0, 240);
      }
    }

    const doneAll = processedSet.size >= (job.targetBotIds || []).length;
    const finalStatus = doneAll
      ? (failedSet.size > 0 ? JOB_STATUS.FAILED : JOB_STATUS.COMPLETED)
      : JOB_STATUS.RUNNING;

    job = {
      ...job,
      status: finalStatus,
      processedBotIds: [...processedSet],
      failedBotIds: [...failedSet],
      processedCount: processedSet.size,
      failedCount: failedSet.size,
      updatedAt: Date.now(),
      completedAt: finalStatus === JOB_STATUS.COMPLETED ? Date.now() : 0,
    };
    await jobRef.set(job);
  }

  if (job.status === JOB_STATUS.COMPLETED) {
    await writeBotAuditLog({
      firestore,
      actorUid: actor.uid,
      actorRole: actor.role,
      action: "BULK_BOT_DELETE_COMPLETED",
      ownerAdminId: job.ownerAdminId,
      jobId: cleanJobId,
      requestId,
      metadata: { processedCount: job.processedCount, failedCount: job.failedCount },
      now: Date.now(),
    });
  }

  return { job };
}

async function getBotDeletionJobStatus({ firestore, actor, jobId }) {
  assertActiveAdminActor(actor);
  const cleanJobId = String(jobId || "").trim();
  if (!cleanJobId) throw makeError("jobId is required.", 400, "MISSING_JOB_ID");

  const snap = await firestore.doc(`botJobs/${cleanJobId}`).get();
  if (!snap.exists) throw makeError("Deletion job not found.", 404, "JOB_NOT_FOUND");
  const job = snap.data() || {};
  if (!actor.isSuperAdmin && job.ownerAdminId !== actor.uid) {
    throw makeError("You do not own this deletion job.", 403, "FORBIDDEN_JOB_ACCESS");
  }
  return { job };
}

async function listBotDeletionJobs({ firestore, actor, limit = 30 }) {
  assertActiveAdminActor(actor);
  const query = actor.isSuperAdmin
    ? firestore.collection("botJobs")
    : firestore.collection("botJobs").where("ownerAdminId", "==", actor.uid);

  const snap = await query.get();
  const jobs = snap.docs
    .map((d) => d.data() || {})
    .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
    .slice(0, Math.min(100, Math.max(1, Number(limit || 30))));

  return { jobs };
}

async function cancelBotDeletionJob({ firestore, actor, jobId, requestId = "", now = Date.now() }) {
  assertSuperAdminActor(actor);
  const cleanJobId = String(jobId || "").trim();
  if (!cleanJobId) throw makeError("jobId is required.", 400, "MISSING_JOB_ID");

  const ref = firestore.doc(`botJobs/${cleanJobId}`);
  const snap = await ref.get();
  if (!snap.exists) throw makeError("Deletion job not found.", 404, "JOB_NOT_FOUND");
  const job = snap.data() || {};

  if (job.status === JOB_STATUS.COMPLETED) {
    throw makeError("Completed deletion job cannot be canceled.", 409, "JOB_ALREADY_COMPLETED");
  }

  const updated = {
    ...job,
    status: JOB_STATUS.CANCELED,
    canceledAt: now,
    canceledBy: actor.uid,
    updatedAt: now,
  };
  await ref.set(updated);

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BULK_BOT_DELETE_CANCELED",
    ownerAdminId: job.ownerAdminId,
    jobId: cleanJobId,
    requestId,
    metadata: { processedCount: job.processedCount, totalBots: job.totalBots },
    now,
  });

  return { job: updated };
}

module.exports = {
  deleteSingleBotResources,
  requestDeleteAllOwnedBots,
  processBotDeletionJob,
  getBotDeletionJobStatus,
  listBotDeletionJobs,
  cancelBotDeletionJob,
};
