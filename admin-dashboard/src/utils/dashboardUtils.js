export function formatCurrencyInr(amount) {
  const numeric = Number(amount || 0);
  if (!Number.isFinite(numeric)) return "₹0.00";
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2
  }).format(numeric);
}

export function formatTimestamp(ms) {
  if (!ms || Number(ms) <= 0) return "—";
  try {
    return new Date(Number(ms)).toLocaleString("en-IN", {
      dateStyle: "medium",
      timeStyle: "short"
    });
  } catch (_e) {
    return String(ms);
  }
}

export function csvCell(value) {
  const text = String(value ?? "").replace(/"/g, '""');
  return `"${text}"`;
}

export function buildCsv(headers, rows) {
  const headerLine = headers.map(csvCell).join(",");
  const bodyLines = (rows || []).map((row) =>
    headers.map((_, idx) => csvCell(Array.isArray(row) ? row[idx] : "")).join(",")
  );
  return [headerLine, ...bodyLines].join("\n");
}

export function filterRowsByQuery(rows, query, fields) {
  const needle = String(query || "").trim().toLowerCase();
  if (!needle) return rows || [];
  return (rows || []).filter((item) =>
    fields.some((field) => String(item?.[field] ?? "").toLowerCase().includes(needle))
  );
}

export function filterPlatformUsers(users, query = "", filter = "ALL") {
  const needle = String(query || "").trim().toLowerCase();
  return (users || []).filter((u) => {
    const matchesFilter =
      filter === "ONLINE"
        ? Boolean(u.isOnline)
        : filter === "FREE"
          ? (u.tier || "FREE") === "FREE"
          : filter === "PLUS"
            ? u.tier === "PLUS"
            : filter === "PRO"
              ? u.tier === "PRO"
              : filter === "BUSINESS"
                ? u.tier === "BUSINESS" || u.tier === "ENTERPRISE"
                : filter === "SUSPENDED"
                  ? Boolean(u.isSuspended)
                  : filter === "RESTRICTED"
                    ? !u.canSendMessages || !u.canMakeCalls || !u.canPostStatus
                    : true;
    const matchesQuery =
      !needle ||
      ["uid", "name", "username", "email", "phoneNumber", "connectId", "tier"].some((f) =>
        String(u?.[f] ?? "").toLowerCase().includes(needle)
      );
    return matchesFilter && matchesQuery;
  });
}

export function validatePromoGrantInput({ targetUid, tier, durationDays, reason }) {
  if (!String(targetUid || "").trim()) {
    return "Target user UID is required.";
  }
  if (!["PLUS", "PRO", "BUSINESS", "ENTERPRISE"].includes(String(tier || "").toUpperCase())) {
    return "Select a valid tier (PLUS, PRO, BUSINESS, or ENTERPRISE).";
  }
  const days = Number(durationDays);
  if (!Number.isFinite(days) || days < 0 || days > 3650) {
    return "Duration must be between 0 (unlimited) and 3650 days.";
  }
  if (!String(reason || "").trim()) {
    return "Provide a clear audit reason for granting promotional access.";
  }
  return null;
}

export function validateAdConfigInput(cfg) {
  const cap = Number(cfg?.frequencyCapPerHour ?? 6);
  const interval = Number(cfg?.minIntervalSeconds ?? 45);
  if (!Number.isFinite(cap) || cap < 1 || cap > 30) {
    return "Frequency cap per hour must be between 1 and 30.";
  }
  if (!Number.isFinite(interval) || interval < 10 || interval > 3600) {
    return "Minimum interval seconds must be between 10 and 3600.";
  }
  return null;
}

export function validateSystemConfigInput(cfg) {
  if (cfg?.maintenanceMode && !String(cfg?.maintenanceMessage || "").trim()) {
    return "Maintenance message cannot be blank when maintenance mode is enabled.";
  }
  if (!["INFO", "WARNING", "CRITICAL"].includes(String(cfg?.announcementLevel || "INFO"))) {
    return "Announcement level must be INFO, WARNING, or CRITICAL.";
  }
  if (String(cfg?.maintenanceMessage || "").length > 400 || String(cfg?.announcementText || "").length > 400) {
    return "Messages must be 400 characters or fewer.";
  }
  return null;
}

export const DEFAULT_MAINTENANCE_MESSAGE =
  "ZeroTrace is undergoing scheduled maintenance. Please check back shortly.";
export const DEFAULT_APP_DISABLED_MESSAGE =
  "ZeroTrace is temporarily disabled by the administrator. Please check back later.";

export const FEATURE_DEFINITIONS = [
  {
    key: "messagingEnabled",
    title: "Chat Messaging",
    description: "Send and relay encrypted messages in chats",
    category: "Core Messaging"
  },
  {
    key: "liveTypingEnabled",
    title: "Live Send Typing",
    description: "Stream real-time typing drafts before sending",
    category: "Core Messaging"
  },
  {
    key: "messageEditingEnabled",
    title: "Message Editing",
    description: "Edit previously sent messages in place",
    category: "Core Messaging"
  },
  {
    key: "reactionsEnabled",
    title: "Emoji Reactions",
    description: "React to messages with quick or full emojis",
    category: "Core Messaging"
  },
  {
    key: "messageForwardingEnabled",
    title: "Forward & Share",
    description: "Forward messages in-app or share externally",
    category: "Core Messaging"
  },
  {
    key: "mediaSharingEnabled",
    title: "Media & File Attachments",
    description: "Send photos, videos, documents, and audio files",
    category: "Media, Voice & Calls"
  },
  {
    key: "voiceMessagesEnabled",
    title: "Voice Messages",
    description: "Record and send voice notes in chat",
    category: "Media, Voice & Calls"
  },
  {
    key: "callsEnabled",
    title: "Voice & Video Calling",
    description: "Initiate and receive encrypted WebRTC calls",
    category: "Media, Voice & Calls"
  },
  {
    key: "videoCallsEnabled",
    title: "Video Calling",
    description: "Allow camera video during WebRTC calls",
    category: "Media, Voice & Calls"
  },
  {
    key: "statusStoriesEnabled",
    title: "Status Stories",
    description: "Publish and view 24-hour status updates",
    category: "Media, Voice & Calls"
  },
  {
    key: "vaultEnabled",
    title: "Encrypted Vault",
    description: "Access local encrypted Vault media and notes",
    category: "AI & Privacy"
  },
  {
    key: "smartRepliesEnabled",
    title: "AI Smart Replies",
    description: "Cloud AI reply suggestions powered by Gemini",
    category: "AI & Privacy"
  },
  {
    key: "disappearingMessagesEnabled",
    title: "Disappearing Timers",
    description: "Configure auto-destruct timers on chats",
    category: "AI & Privacy"
  },
  {
    key: "peopleSearchEnabled",
    title: "People Search & Discovery",
    description: "Search users globally and match phonebook contacts",
    category: "Discovery, Invites & Business"
  },
  {
    key: "invitesEnabled",
    title: "Invites & Referrals",
    description: "Create, scan, and redeem invite links & QR passes",
    category: "Discovery, Invites & Business"
  },
  {
    key: "businessFeaturesEnabled",
    title: "Business Accounts",
    description: "Business directory, workspaces & staff invites",
    category: "Discovery, Invites & Business"
  },
  {
    key: "subscriptionsMenuEnabled",
    title: "Subscriptions & Upgrades",
    description: "Show subscription plans, billing & upgrade menus",
    category: "Discovery, Invites & Business"
  }
];

export const FEATURE_FLAG_KEYS = FEATURE_DEFINITIONS.map((f) => f.key);

export function extractFeatureFlags(systemConfig) {
  const current = systemConfig || {};
  const flags = {};
  for (const key of FEATURE_FLAG_KEYS) {
    flags[key] = current[key] === undefined ? true : Boolean(current[key]);
  }
  return flags;
}

export function buildFeatureTogglePayload(systemConfig, featureKey, enabled) {
  const current = systemConfig || {};
  const flags = extractFeatureFlags(current);
  if (FEATURE_FLAG_KEYS.includes(featureKey)) {
    flags[featureKey] = Boolean(enabled);
  }
  return {
    maintenanceMode: Boolean(current.maintenanceMode),
    maintenanceMessage: String(current.maintenanceMessage || DEFAULT_MAINTENANCE_MESSAGE),
    announcementText: String(current.announcementText || ""),
    announcementLevel: String(current.announcementLevel || "INFO"),
    requireProForApp: Boolean(current.requireProForApp),
    ...flags
  };
}

export function buildEnableAllFeaturesPayload(systemConfig) {
  const current = systemConfig || {};
  const allEnabled = {};
  for (const key of FEATURE_FLAG_KEYS) {
    allEnabled[key] = true;
  }
  return {
    maintenanceMode: Boolean(current.maintenanceMode),
    maintenanceMessage: String(current.maintenanceMessage || DEFAULT_MAINTENANCE_MESSAGE),
    announcementText: String(current.announcementText || ""),
    announcementLevel: String(current.announcementLevel || "INFO"),
    requireProForApp: Boolean(current.requireProForApp),
    ...allEnabled
  };
}

export function buildGlobalDisableConfigPayload(systemConfig, disable) {
  const current = systemConfig || {};
  const existingMsg = String(current.maintenanceMessage || "").trim();
  let nextMessage = existingMsg;
  if (disable) {
    if (!existingMsg || existingMsg === DEFAULT_MAINTENANCE_MESSAGE) {
      nextMessage = DEFAULT_APP_DISABLED_MESSAGE;
    }
  } else if (existingMsg === DEFAULT_APP_DISABLED_MESSAGE) {
    nextMessage = DEFAULT_MAINTENANCE_MESSAGE;
  }
  return {
    maintenanceMode: Boolean(disable),
    maintenanceMessage: nextMessage || DEFAULT_MAINTENANCE_MESSAGE,
    announcementText: String(current.announcementText || ""),
    announcementLevel: String(current.announcementLevel || "INFO"),
    requireProForApp: Boolean(current.requireProForApp),
    ...extractFeatureFlags(current)
  };
}
