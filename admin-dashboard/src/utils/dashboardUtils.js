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
