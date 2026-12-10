"use strict";

const crypto = require("crypto");

/**
 * Delivers a group message document to active human members' existing RTDB /transit/{memberUid}/{msgId}
 * inbox queue using bounded chunks so existing Android clients pick it up over the validated transport.
 */
async function deliverGroupMessageFanout({
  firestore,
  rtdb,
  group,
  messageDoc,
  excludeUids = [],
  now = Date.now(),
}) {
  if (!rtdb || !firestore || !group || !messageDoc) {
    return { deliveredCount: 0, memberUids: [] };
  }

  const membersSnap = await firestore.collection(`groups/${group.groupId}/members`).get();
  const excludeSet = new Set(excludeUids.filter(Boolean));
  const targetMembers = [];
  for (const doc of membersSnap.docs) {
    const m = doc.data() || {};
    const uid = m.uid || doc.id;
    if (!uid || uid.startsWith("bot_")) continue;
    if (m.status && m.status !== "ACTIVE") continue;
    if (excludeSet.has(uid)) continue;
    targetMembers.push(m);
  }

  const chunkSize = 25;
  let deliveredCount = 0;

  for (let i = 0; i < targetMembers.length; i += chunkSize) {
    const chunk = targetMembers.slice(i, i + chunkSize);
    await Promise.all(
      chunk.map(async (member) => {
        const uid = member.uid;
        const msgId = messageDoc.id || `gmsg_${now}_${crypto.randomBytes(4).toString("hex")}`;
        const transitPayload = {
          id: msgId,
          conversationId: group.groupId,
          isGroup: true,
          groupId: group.groupId,
          groupName: String(group.name || "Group"),
          senderId: String(messageDoc.senderId || ""),
          senderName: String(messageDoc.senderDisplayName || messageDoc.senderName || "ZeroTrace Member"),
          senderHandle: String(messageDoc.senderHandle || ""),
          senderType: String(messageDoc.senderType || "HUMAN"),
          botId: String(messageDoc.botId || ""),
          botOwnerAdminId: String(messageDoc.botOwnerAdminId || ""),
          receiverId: uid,
          content: String(messageDoc.content || ""),
          type: String(messageDoc.type || "TEXT"),
          timestamp: Number(messageDoc.timestamp || now),
          isAnnouncement: Boolean(messageDoc.isAnnouncement),
          replyToMessageId: String(messageDoc.replyToMessageId || ""),
          replySenderName: String(messageDoc.replySenderName || ""),
          replyPreview: String(messageDoc.replyPreview || ""),
          replyType: String(messageDoc.replyType || ""),
          isForwarded: Boolean(messageDoc.isForwarded),
          forwardedFromName: String(messageDoc.forwardedFromName || ""),
          targetMessageId: String(messageDoc.targetMessageId || ""),
          reactionEmoji: String(messageDoc.reactionEmoji || ""),
          editedAt: Number(messageDoc.editedAt || 0),
          mediaDurationSeconds: Number(messageDoc.mediaDurationSeconds || 0),
          mediaFileName: String(messageDoc.mediaFileName || ""),
          mediaMimeType: String(messageDoc.mediaMimeType || ""),
          mediaSizeBytes: Number(messageDoc.mediaSizeBytes || 0),
          mediaBase64: String(messageDoc.mediaBase64 || ""),
          mediaGzipped: Boolean(messageDoc.mediaGzipped),
        };
        await rtdb.ref(`transit/${uid}/${msgId}`).set(transitPayload);
        deliveredCount += 1;
      })
    );
  }

  return {
    deliveredCount,
    memberUids: targetMembers.map((m) => m.uid),
  };
}

module.exports = {
  deliverGroupMessageFanout,
};
