import { auth, FUNCTIONS_BASE_URL } from "./firebase";

async function postFunction(name, payload = {}) {
  const user = auth.currentUser;
  if (!user) {
    throw new Error("Admin authentication required.");
  }
  const token = await user.getIdToken();
  const res = await fetch(`${FUNCTIONS_BASE_URL}/${name}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify(payload)
  });

  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function bootstrapAdminClaims() {
  const data = await postFunction("bootstrapAdminClaims", {});
  if (auth.currentUser) {
    await auth.currentUser.getIdToken(true);
  }
  return data;
}

export function fetchRevenueDashboard({ range = "30d", startDate = "", endDate = "" } = {}) {
  return postFunction("getRevenueDashboard", { range, startDate, endDate });
}

export function fetchAdminSection(section, limit = 100) {
  return postFunction("adminListMonetizationData", { section, limit });
}

export function fetchPlatformControlData() {
  return postFunction("adminGetPlatformControlData", {});
}

export function updateUserModeration({
  targetUid,
  targetName = "",
  isSuspended,
  canSendMessages,
  canMakeCalls,
  canPostStatus,
  forceDisconnect = false,
  reason = ""
}) {
  return postFunction("adminUpdateUserModeration", {
    targetUid,
    targetName,
    isSuspended,
    canSendMessages,
    canMakeCalls,
    canPostStatus,
    forceDisconnect,
    reason
  });
}

export function updateAbuseReport({ reportId, status, adminNotes = "" }) {
  return postFunction("adminUpdateAbuseReport", { reportId, status, adminNotes });
}

export function updateSystemConfig(config) {
  return postFunction("adminUpdateSystemConfig", { config });
}

export function revokeInviteToken({ tokenHash, reason = "Revoked by Super Admin" }) {
  return postFunction("adminRevokeInviteToken", { tokenHash, reason });
}

export function grantPromotionalAccess({ targetUid, tier, durationDays, reason }) {
  return postFunction("grantPromotionalAccess", {
    targetUid,
    tier,
    durationDays: Number(durationDays || 0),
    reason
  });
}

export function revokePromotionalAccess({ grantId = "", targetUid = "", reason = "" }) {
  return postFunction("revokePromotionalAccess", { grantId, targetUid, reason });
}

export function updateAdConfiguration(configUpdates) {
  return postFunction("updateAdConfiguration", { configUpdates });
}

export function createBusinessAccountAdmin({ ownerUid, name, category, description, supportEmail, isPublic, seatLimit }) {
  return postFunction("createBusinessAccount", {
    ownerUid,
    name,
    category,
    description,
    supportEmail,
    isPublic,
    seatLimit: Number(seatLimit || 10)
  });
}

export function removeBusinessMemberAdmin({ businessId, memberUid }) {
  return postFunction("removeBusinessMember", { businessId, memberUid });
}

export function setAdminRole({ targetUid, role }) {
  return postFunction("setAdminRole", { targetUid, role });
}
