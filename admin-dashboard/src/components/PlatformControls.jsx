import React, { useEffect, useState } from "react";
import {
  AlertTriangle,
  Ban,
  Download,
  Flag,
  Link2,
  Power,
  ShieldCheck,
  Sliders,
  ToggleLeft,
  UserCheck
} from "lucide-react";
import {
  buildCsv,
  extractFeatureFlags,
  FEATURE_DEFINITIONS,
  filterPlatformUsers,
  filterRowsByQuery,
  formatTimestamp,
  validateSystemConfigInput
} from "../utils/dashboardUtils";

function downloadText(filename, content, mime = "text/plain;charset=utf-8;") {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export function PlatformUsersSection({
  users,
  canModerate,
  canManagePromos,
  onQuickGrantPromo,
  onUpdateModeration
}) {
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState("ALL");
  const [selectedUser, setSelectedUser] = useState(null);
  const [modDraft, setModDraft] = useState({
    isSuspended: false,
    canSendMessages: true,
    canMakeCalls: true,
    canPostStatus: true,
    reason: ""
  });
  const [saving, setSaving] = useState(false);

  const filtered = filterPlatformUsers(users, query, filter);

  const openModeration = (u) => {
    setSelectedUser(u);
    setModDraft({
      isSuspended: Boolean(u.isSuspended),
      canSendMessages: u.canSendMessages !== false,
      canMakeCalls: u.canMakeCalls !== false,
      canPostStatus: u.canPostStatus !== false,
      reason: u.moderationReason || ""
    });
  };

  const filterOptions = [
    ["ALL", `All (${users.length})`],
    ["ONLINE", `Online (${users.filter((u) => u.isOnline).length})`],
    ["FREE", "Free"],
    ["PLUS", "Plus"],
    ["PRO", "Pro"],
    ["BUSINESS", "Business"],
    ["SUSPENDED", `Suspended (${users.filter((u) => u.isSuspended).length})`],
    ["RESTRICTED", "Restricted"]
  ];

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
        <h3 style={{ margin: 0 }}>Platform Users, Entitlements & Moderation ({filtered.length})</h3>
        <input
          className="input"
          style={{ maxWidth: "300px" }}
          placeholder="Search name, email, phone, handle, UID..."
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
      </div>

      <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", marginBottom: "14px" }}>
        {filterOptions.map(([key, label]) => (
          <button
            key={key}
            className={filter === key ? "btn" : "btn btn-outline"}
            style={{ padding: "6px 11px", fontSize: "12px" }}
            onClick={() => setFilter(key)}
          >
            {label}
          </button>
        ))}
      </div>

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>User</th>
              <th>Presence</th>
              <th>Tier / Source</th>
              <th>Ad-Free</th>
              <th>Telemetry</th>
              <th>Moderation</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((u) => (
              <tr key={u.uid}>
                <td>
                  <strong>{u.name}</strong> {u.username ? <span style={{ color: "var(--text-secondary)" }}>@{u.username}</span> : null}
                  <br />
                  <small style={{ color: "var(--text-secondary)" }}>{u.email || u.phoneNumber || u.connectId || u.uid}</small>
                  <br />
                  <code style={{ fontSize: "11px" }}>{u.uid}</code>
                </td>
                <td>
                  <span className={`pill ${u.isOnline ? "pill-green" : "pill-blue"}`}>
                    {u.isOnline ? "ONLINE" : "OFFLINE"}
                  </span>
                  <div style={{ fontSize: "11px", color: "var(--text-secondary)", marginTop: "4px" }}>
                    {u.lastSeen > 0 ? formatTimestamp(u.lastSeen) : "—"}
                  </div>
                </td>
                <td>
                  <span className="pill pill-blue">{u.tier || "FREE"}</span>
                  <div style={{ fontSize: "11px", color: "var(--text-secondary)", marginTop: "4px" }}>
                    {u.status || "FREE"} • {u.source || "NONE"}
                  </div>
                </td>
                <td>{u.adFree ? "Yes" : "No"}</td>
                <td>
                  <small style={{ color: "var(--text-secondary)" }}>
                    Msg: {u.messagesSentCount || 0} • Calls: {u.callsStartedCount || 0}
                    <br />
                    Status: {u.statusesPostedCount || 0} • Reports: {u.reportsSubmittedCount || 0}
                  </small>
                </td>
                <td>
                  {u.isSuspended ? (
                    <span className="pill pill-red">SUSPENDED</span>
                  ) : (!u.canSendMessages || !u.canMakeCalls || !u.canPostStatus) ? (
                    <span className="pill pill-amber">RESTRICTED</span>
                  ) : (
                    <span className="pill pill-green">CLEAR</span>
                  )}
                </td>
                <td>
                  <div style={{ display: "flex", gap: "6px", flexWrap: "wrap" }}>
                    {canManagePromos && (
                      <button
                        className="btn btn-outline"
                        style={{ padding: "5px 9px", fontSize: "12px" }}
                        onClick={() => onQuickGrantPromo(u.uid)}
                      >
                        Promo
                      </button>
                    )}
                    {canModerate && (
                      <button
                        className="btn"
                        style={{ padding: "5px 9px", fontSize: "12px" }}
                        onClick={() => openModeration(u)}
                      >
                        Moderate
                      </button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr>
                <td colSpan={7} style={{ color: "var(--text-secondary)" }}>No matching users found.</td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {selectedUser && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "12px" }}>
            <h3 style={{ margin: 0 }}>Moderate User • {selectedUser.name}</h3>
            <small style={{ color: "var(--text-secondary)" }}>UID: <code>{selectedUser.uid}</code></small>

            <label style={{ display: "flex", alignItems: "center", gap: "8px", color: "#fca5a5", fontWeight: 700 }}>
              <input
                type="checkbox"
                checked={modDraft.isSuspended}
                onChange={(e) => setModDraft({ ...modDraft, isSuspended: e.target.checked })}
              />
              Suspend Account (Full Lockout)
            </label>

            <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
              <input
                type="checkbox"
                checked={modDraft.canSendMessages}
                onChange={(e) => setModDraft({ ...modDraft, canSendMessages: e.target.checked })}
              />
              Allow Sending Encrypted Messages
            </label>

            <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
              <input
                type="checkbox"
                checked={modDraft.canMakeCalls}
                onChange={(e) => setModDraft({ ...modDraft, canMakeCalls: e.target.checked })}
              />
              Allow Voice & Video Calls
            </label>

            <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
              <input
                type="checkbox"
                checked={modDraft.canPostStatus}
                onChange={(e) => setModDraft({ ...modDraft, canPostStatus: e.target.checked })}
              />
              Allow Posting Statuses
            </label>

            <input
              className="input"
              placeholder="Moderation reason (shown if suspended)"
              value={modDraft.reason}
              onChange={(e) => setModDraft({ ...modDraft, reason: e.target.value })}
            />

            <div style={{ display: "flex", justifyContent: "space-between", gap: "8px", flexWrap: "wrap", marginTop: "6px" }}>
              <button
                className="btn btn-danger"
                disabled={saving}
                onClick={async () => {
                  setSaving(true);
                  try {
                    await onUpdateModeration({
                      targetUid: selectedUser.uid,
                      targetName: selectedUser.name,
                      ...modDraft,
                      forceDisconnect: true
                    });
                    setSelectedUser(null);
                  } finally {
                    setSaving(false);
                  }
                }}
              >
                <Power size={14} /> Force Disconnect
              </button>
              <div style={{ display: "flex", gap: "8px" }}>
                <button className="btn btn-outline" onClick={() => setSelectedUser(null)}>Cancel</button>
                <button
                  className="btn"
                  disabled={saving}
                  onClick={async () => {
                    setSaving(true);
                    try {
                      await onUpdateModeration({
                        targetUid: selectedUser.uid,
                        targetName: selectedUser.name,
                        ...modDraft,
                        forceDisconnect: false
                      });
                      setSelectedUser(null);
                    } finally {
                      setSaving(false);
                    }
                  }}
                >
                  Save Moderation
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function AbuseReportsSection({ rows, canModerate, onUpdateReport, onQuickModerate }) {
  const [filter, setFilter] = useState("OPEN_ACTIVE");
  const [query, setQuery] = useState("");
  const [selectedReport, setSelectedReport] = useState(null);
  const [adminNotes, setAdminNotes] = useState("");
  const [saving, setSaving] = useState(false);

  const filtered = filterRowsByQuery(rows, query, ["id", "reporterName", "reportedName", "reason", "details", "messagePreview"])
    .filter((r) => {
      if (filter === "OPEN_ACTIVE") return r.status === "OPEN" || r.status === "UNDER_REVIEW";
      if (filter === "ALL") return true;
      return r.status === filter;
    });

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
        <h3 style={{ margin: 0, display: "flex", alignItems: "center", gap: "8px" }}>
          <Flag size={16} color="#ef4444" /> Abuse & Trust Reports ({filtered.length})
        </h3>
        <input className="input" style={{ maxWidth: "280px" }} placeholder="Search reporter, reported, reason..." value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>

      <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", marginBottom: "14px" }}>
        {[
          ["OPEN_ACTIVE", "Needs Review"],
          ["ALL", "All"],
          ["OPEN", "Open"],
          ["UNDER_REVIEW", "Under Review"],
          ["RESOLVED", "Resolved"],
          ["DISMISSED", "Dismissed"]
        ].map(([k, label]) => (
          <button
            key={k}
            className={filter === k ? "btn" : "btn btn-outline"}
            style={{ padding: "6px 11px", fontSize: "12px" }}
            onClick={() => setFilter(k)}
          >
            {label}
          </button>
        ))}
      </div>

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Time</th>
              <th>Reported User</th>
              <th>Reporter</th>
              <th>Reason</th>
              <th>Status</th>
              <th>Review</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((r) => (
              <tr key={r.id}>
                <td>{formatTimestamp(r.createdAt)}</td>
                <td><strong>{r.reportedName}</strong><br /><code style={{ fontSize: "11px" }}>{r.reportedUid}</code></td>
                <td>{r.reporterName}<br /><code style={{ fontSize: "11px" }}>{r.reporterUid}</code></td>
                <td>{r.reason}</td>
                <td>
                  <span className={`pill ${r.status === "OPEN" ? "pill-red" : r.status === "UNDER_REVIEW" ? "pill-amber" : "pill-green"}`}>
                    {r.status}
                  </span>
                </td>
                <td>
                  <button
                    className="btn btn-outline"
                    style={{ padding: "5px 10px", fontSize: "12px" }}
                    onClick={() => {
                      setSelectedReport(r);
                      setAdminNotes(r.adminNotes || "");
                    }}
                  >
                    Inspect
                  </button>
                </td>
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr><td colSpan={6} style={{ color: "var(--text-secondary)" }}>No matching abuse reports.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {selectedReport && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "12px" }}>
            <h3 style={{ margin: 0 }}>Review Report • {selectedReport.reason}</h3>
            <div style={{ fontSize: "12.5px", color: "var(--text-secondary)" }}>
              Reported: <strong>{selectedReport.reportedName}</strong> (<code>{selectedReport.reportedUid}</code>)
              <br />
              Reporter: <strong>{selectedReport.reporterName}</strong> (<code>{selectedReport.reporterUid}</code>)
            </div>
            {selectedReport.details && <div style={{ fontSize: "13px" }}>Details: {selectedReport.details}</div>}
            {selectedReport.messagePreview && (
              <div style={{ padding: "10px", borderRadius: "10px", background: "rgba(239, 68, 68, 0.12)", border: "1px solid rgba(239, 68, 68, 0.35)", fontSize: "13px" }}>
                <strong>Reported Message Preview:</strong>
                <div style={{ marginTop: "4px" }}>{selectedReport.messagePreview}</div>
              </div>
            )}
            <textarea
              className="input"
              rows={3}
              placeholder="Super Admin review notes..."
              value={adminNotes}
              disabled={!canModerate}
              onChange={(e) => setAdminNotes(e.target.value)}
            />
            {canModerate && (
              <>
                <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
                  {["UNDER_REVIEW", "RESOLVED", "DISMISSED"].map((nextStatus) => (
                    <button
                      key={nextStatus}
                      className={nextStatus === "RESOLVED" ? "btn" : "btn btn-outline"}
                      disabled={saving}
                      onClick={async () => {
                        setSaving(true);
                        try {
                          await onUpdateReport({ reportId: selectedReport.id, status: nextStatus, adminNotes });
                          setSelectedReport(null);
                        } finally {
                          setSaving(false);
                        }
                      }}
                    >
                      {nextStatus.replace("_", " ")}
                    </button>
                  ))}
                </div>
                {selectedReport.reportedUid && (
                  <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", paddingTop: "8px", borderTop: "1px solid var(--border-subtle)" }}>
                    <button
                      className="btn btn-danger"
                      disabled={saving}
                      onClick={async () => {
                        setSaving(true);
                        try {
                          await onQuickModerate({
                            targetUid: selectedReport.reportedUid,
                            targetName: selectedReport.reportedName,
                            isSuspended: true,
                            canSendMessages: false,
                            canMakeCalls: false,
                            canPostStatus: false,
                            forceDisconnect: true,
                            reason: `Suspended following abuse report: ${selectedReport.reason}`
                          });
                          setSelectedReport(null);
                        } finally {
                          setSaving(false);
                        }
                      }}
                    >
                      <Ban size={14} /> Suspend Reported User
                    </button>
                  </div>
                )}
              </>
            )}
            <button className="btn btn-outline" onClick={() => setSelectedReport(null)}>Close</button>
          </div>
        </div>
      )}
    </div>
  );
}

export function InvitesGrowthSection({ invites, summary, canManage, onRevokeInvite }) {
  const [filter, setFilter] = useState("ALL");
  const [query, setQuery] = useState("");
  const [pendingRevoke, setPendingRevoke] = useState(null);

  const filtered = filterRowsByQuery(invites, query, ["inviteId", "inviterName", "inviterUid", "method", "status"])
    .filter((inv) => filter === "ALL" || inv.status === filter);

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      <div className="kpi-grid">
        <div className="card"><div className="kpi-label">Total Invites Created</div><div className="kpi-value">{summary?.total ?? invites.length}</div></div>
        <div className="card"><div className="kpi-label">Active Invites</div><div className="kpi-value" style={{ color: "#5eead4" }}>{summary?.active ?? 0}</div></div>
        <div className="card"><div className="kpi-label">Total Redemptions</div><div className="kpi-value">{summary?.totalRedemptions ?? 0}</div></div>
        <div className="card"><div className="kpi-label">Expired / Revoked</div><div className="kpi-value">{(summary?.expired ?? 0) + (summary?.revoked ?? 0)}</div></div>
      </div>

      <div className="card">
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
          <h3 style={{ margin: 0, display: "flex", alignItems: "center", gap: "8px" }}>
            <Link2 size={16} color="#25c1ff" /> Invite Tokens & Referral Lifecycle ({filtered.length})
          </h3>
          <input className="input" style={{ maxWidth: "280px" }} placeholder="Search invite ID, inviter, method..." value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>

        <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", marginBottom: "14px" }}>
          {["ALL", "ACTIVE", "USED", "EXPIRED", "REVOKED"].map((st) => (
            <button
              key={st}
              className={filter === st ? "btn" : "btn btn-outline"}
              style={{ padding: "6px 11px", fontSize: "12px" }}
              onClick={() => setFilter(st)}
            >
              {st}
            </button>
          ))}
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Invite ID</th>
                <th>Inviter</th>
                <th>Method</th>
                <th>Usage</th>
                <th>Status</th>
                <th>Expires</th>
                {canManage && <th>Action</th>}
              </tr>
            </thead>
            <tbody>
              {filtered.map((inv) => (
                <tr key={inv.tokenHash}>
                  <td><code>{inv.inviteId || inv.tokenHash.slice(0, 12)}</code></td>
                  <td>{inv.inviterName}<br /><code style={{ fontSize: "11px" }}>{inv.inviterUid}</code></td>
                  <td><span className="pill pill-blue">{inv.method}</span></td>
                  <td>{inv.usedCount} / {inv.maxUses}</td>
                  <td>
                    <span className={`pill ${inv.status === "ACTIVE" ? "pill-green" : inv.status === "REVOKED" ? "pill-red" : "pill-amber"}`}>
                      {inv.status}
                    </span>
                  </td>
                  <td>{formatTimestamp(inv.expiresAt)}</td>
                  {canManage && (
                    <td>
                      {inv.status === "ACTIVE" && (
                        <button className="btn btn-danger" style={{ padding: "5px 10px", fontSize: "12px" }} onClick={() => setPendingRevoke(inv)}>
                          Revoke
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr><td colSpan={canManage ? 7 : 6} style={{ color: "var(--text-secondary)" }}>No invite tokens found.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {pendingRevoke && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "12px" }}>
            <h3 style={{ margin: 0 }}>Revoke Invite Token?</h3>
            <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "13px" }}>
              Invite <code>{pendingRevoke.inviteId}</code> by <strong>{pendingRevoke.inviterName}</strong> will immediately become unusable across link, QR, and referral code redemption.
            </p>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "8px" }}>
              <button className="btn btn-outline" onClick={() => setPendingRevoke(null)}>Cancel</button>
              <button
                className="btn btn-danger"
                onClick={async () => {
                  await onRevokeInvite({ tokenHash: pendingRevoke.tokenHash, reason: "Revoked via Super Admin Portal" });
                  setPendingRevoke(null);
                }}
              >
                Confirm Revoke
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function FeatureControlsSection({
  systemConfig,
  canManage,
  onToggleFeature,
  onEnableAllFeatures
}) {
  const [categoryFilter, setCategoryFilter] = useState("ALL");
  const [query, setQuery] = useState("");
  const [busyKey, setBusyKey] = useState("");

  const flags = extractFeatureFlags(systemConfig);
  const totalCount = FEATURE_DEFINITIONS.length;
  const enabledCount = FEATURE_DEFINITIONS.filter((f) => flags[f.key]).length;
  const disabledCount = totalCount - enabledCount;
  const categories = [...new Set(FEATURE_DEFINITIONS.map((f) => f.category))];
  const needle = String(query || "").trim().toLowerCase();

  const visibleFeatures = FEATURE_DEFINITIONS.filter((f) => {
    const matchesCategory = categoryFilter === "ALL" || f.category === categoryFilter;
    const matchesQuery =
      !needle ||
      f.title.toLowerCase().includes(needle) ||
      f.description.toLowerCase().includes(needle) ||
      f.key.toLowerCase().includes(needle);
    return matchesCategory && matchesQuery;
  });

  const groupedCategories = categories
    .map((cat) => ({
      category: cat,
      items: visibleFeatures.filter((f) => f.category === cat)
    }))
    .filter((g) => g.items.length > 0);

  return (
    <div style={{ display: "grid", gap: "16px" }}>
      <div className="card" style={{ display: "grid", gap: "12px" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap" }}>
          <div>
            <h3 style={{ margin: 0, display: "flex", alignItems: "center", gap: "8px" }}>
              <ToggleLeft size={18} color="#25c1ff" /> Real-Time Feature Controls
            </h3>
            <small style={{ color: "var(--text-secondary)" }}>
              Enable or disable any ZeroTrace feature anytime across RTDB rules, Cloud Functions, and client apps.
            </small>
          </div>
          <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
            <span className={`pill ${disabledCount === 0 ? "pill-green" : "pill-amber"}`}>
              {enabledCount} / {totalCount} ON
            </span>
            {canManage && disabledCount > 0 && (
              <button
                type="button"
                className="btn"
                disabled={Boolean(busyKey)}
                onClick={async () => {
                  setBusyKey("__ALL__");
                  try {
                    await onEnableAllFeatures();
                  } finally {
                    setBusyKey("");
                  }
                }}
              >
                {busyKey === "__ALL__" ? "Enabling..." : `Enable All Features (${disabledCount} off)`}
              </button>
            )}
          </div>
        </div>

        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
          <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
            <button
              type="button"
              className={categoryFilter === "ALL" ? "btn" : "btn btn-outline"}
              style={{ padding: "6px 11px", fontSize: "12px" }}
              onClick={() => setCategoryFilter("ALL")}
            >
              All ({totalCount})
            </button>
            {categories.map((cat) => {
              const catItems = FEATURE_DEFINITIONS.filter((f) => f.category === cat);
              const catOn = catItems.filter((f) => flags[f.key]).length;
              return (
                <button
                  type="button"
                  key={cat}
                  className={categoryFilter === cat ? "btn" : "btn btn-outline"}
                  style={{ padding: "6px 11px", fontSize: "12px" }}
                  onClick={() => setCategoryFilter(cat)}
                >
                  {cat} ({catOn}/{catItems.length})
                </button>
              );
            })}
          </div>
          <input
            className="input"
            style={{ maxWidth: "260px" }}
            placeholder="Filter features..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
      </div>

      {groupedCategories.map((group) => (
        <div className="card" key={group.category} style={{ display: "grid", gap: "12px" }}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
            <h4 style={{ margin: 0, color: "#56a9ff" }}>{group.category}</h4>
            <small style={{ color: "var(--text-secondary)" }}>
              {group.items.filter((f) => flags[f.key]).length} / {group.items.length} active
            </small>
          </div>
          <div style={{ display: "grid", gap: "10px" }}>
            {group.items.map((feature) => {
              const isOn = flags[feature.key];
              const pausedByCalls = feature.key === "videoCallsEnabled" && !flags.callsEnabled;
              const isSavingThis = busyKey === feature.key;
              return (
                <div
                  key={feature.key}
                  style={{
                    display: "flex",
                    justifyContent: "space-between",
                    alignItems: "center",
                    gap: "14px",
                    padding: "10px 12px",
                    borderRadius: "10px",
                    background: "rgba(255, 255, 255, 0.03)",
                    border: "1px solid var(--border-subtle)"
                  }}
                >
                  <div>
                    <div style={{ display: "flex", alignItems: "center", gap: "8px", flexWrap: "wrap" }}>
                      <strong>{feature.title}</strong>
                      <span className={`pill ${isOn && !pausedByCalls ? "pill-green" : "pill-red"}`}>
                        {pausedByCalls ? "PAUSED" : isOn ? "ON" : "OFF"}
                      </span>
                    </div>
                    <div style={{ fontSize: "12.5px", color: "var(--text-secondary)", marginTop: "3px" }}>
                      {pausedByCalls
                        ? `${feature.description} (paused while Voice & Video Calling is OFF)`
                        : feature.description}
                    </div>
                  </div>
                  {canManage && (
                    <button
                      type="button"
                      className={isOn ? "btn btn-outline" : "btn"}
                      style={{
                        minWidth: "105px",
                        borderColor: isOn ? "#ef4444" : "#22c55e",
                        color: isOn ? "#fca5a5" : "#ffffff",
                        background: isOn ? "transparent" : "#16a34a"
                      }}
                      disabled={Boolean(busyKey)}
                      onClick={async () => {
                        setBusyKey(feature.key);
                        try {
                          await onToggleFeature(feature, !isOn);
                        } finally {
                          setBusyKey("");
                        }
                      }}
                    >
                      {isSavingThis ? "Saving..." : isOn ? "Disable" : "Enable"}
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      ))}
    </div>
  );
}

export function SystemControlsSection({ systemConfig, canManage, onSaveSystemConfig }) {
  const [draft, setDraft] = useState({
    maintenanceMode: Boolean(systemConfig?.maintenanceMode),
    maintenanceMessage: systemConfig?.maintenanceMessage || "ZeroTrace is undergoing scheduled maintenance. Please check back shortly.",
    announcementText: systemConfig?.announcementText || "",
    announcementLevel: systemConfig?.announcementLevel || "INFO",
    requireProForApp: Boolean(systemConfig?.requireProForApp),
    subscriptionsMenuEnabled: systemConfig?.subscriptionsMenuEnabled === undefined ? true : Boolean(systemConfig.subscriptionsMenuEnabled)
  });
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (systemConfig) {
      setDraft({
        maintenanceMode: Boolean(systemConfig.maintenanceMode),
        maintenanceMessage: systemConfig.maintenanceMessage || "ZeroTrace is undergoing scheduled maintenance. Please check back shortly.",
        announcementText: systemConfig.announcementText || "",
        announcementLevel: systemConfig.announcementLevel || "INFO",
        requireProForApp: Boolean(systemConfig.requireProForApp),
        subscriptionsMenuEnabled: systemConfig.subscriptionsMenuEnabled === undefined ? true : Boolean(systemConfig.subscriptionsMenuEnabled)
      });
    }
  }, [systemConfig]);

  const handleSave = async (e) => {
    e.preventDefault();
    const err = validateSystemConfigInput(draft);
    if (err) {
      setError(err);
      return;
    }
    setError("");
    setSaving(true);
    try {
      await onSaveSystemConfig({
        ...extractFeatureFlags(systemConfig),
        ...draft
      });
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="card" onSubmit={handleSave} style={{ display: "grid", gap: "14px" }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "10px" }}>
        <h3 style={{ margin: 0, display: "flex", alignItems: "center", gap: "8px" }}>
          <Sliders size={16} color="#25c1ff" /> Global App Access, Maintenance & Announcements
        </h3>
        {systemConfig?.updatedAt > 0 && (
          <small style={{ color: "var(--text-secondary)" }}>Last updated: {formatTimestamp(systemConfig.updatedAt)}</small>
        )}
      </div>

      <label style={{ display: "flex", alignItems: "center", gap: "10px", fontWeight: 700, color: draft.maintenanceMode ? "#fca5a5" : "var(--text-primary)" }}>
        <input type="checkbox" checked={draft.maintenanceMode} disabled={!canManage} onChange={(e) => setDraft({ ...draft, maintenanceMode: e.target.checked })} />
        Maintenance Mode (Lock regular users behind maintenance screen)
      </label>

      <div>
        <div className="kpi-label" style={{ marginBottom: "6px" }}>Maintenance Banner Message</div>
        <textarea
          className="input"
          rows={2}
          disabled={!canManage}
          value={draft.maintenanceMessage}
          onChange={(e) => setDraft({ ...draft, maintenanceMessage: e.target.value })}
        />
      </div>

      <label style={{ display: "flex", alignItems: "center", gap: "10px", fontWeight: 700 }}>
        <input type="checkbox" checked={draft.requireProForApp} disabled={!canManage} onChange={(e) => setDraft({ ...draft, requireProForApp: e.target.checked })} />
        Require Active Paid Subscription (Plus / Pro / Business) for App Access
      </label>

      <label style={{ display: "flex", alignItems: "center", gap: "10px", fontWeight: 700 }}>
        <input type="checkbox" checked={draft.subscriptionsMenuEnabled} disabled={!canManage} onChange={(e) => setDraft({ ...draft, subscriptionsMenuEnabled: e.target.checked })} />
        Enable Subscriptions &amp; Billing Menu in Mobile App
      </label>

      <div style={{ display: "grid", gridTemplateColumns: "2fr 1fr", gap: "12px" }}>
        <div>
          <div className="kpi-label" style={{ marginBottom: "6px" }}>Global Announcement Banner (leave blank to hide)</div>
          <input
            className="input"
            disabled={!canManage}
            placeholder="System-wide notice shown to signed-in users..."
            value={draft.announcementText}
            onChange={(e) => setDraft({ ...draft, announcementText: e.target.value })}
          />
        </div>
        <div>
          <div className="kpi-label" style={{ marginBottom: "6px" }}>Severity Level</div>
          <select
            className="select"
            disabled={!canManage}
            value={draft.announcementLevel}
            onChange={(e) => setDraft({ ...draft, announcementLevel: e.target.value })}
          >
            <option value="INFO">INFO</option>
            <option value="WARNING">WARNING</option>
            <option value="CRITICAL">CRITICAL</option>
          </select>
        </div>
      </div>

      {error && <div style={{ color: "#fca5a5", fontSize: "12.5px" }}>{error}</div>}
      {canManage && (
        <div>
          <button type="submit" className="btn" disabled={saving}>
            {saving ? "Publishing..." : "Publish System Configuration"}
          </button>
        </div>
      )}
    </form>
  );
}

export function LiveActivitySection({ rows }) {
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("ALL");

  const filtered = filterRowsByQuery(rows, query, ["uid", "userName", "userHandle", "action", "detail"])
    .filter((ev) => {
      if (category === "ALL") return true;
      if (category === "AUTH") return ev.action === "SIGNED_IN" || ev.action === "SIGNED_OUT";
      if (category === "INVITE") return String(ev.action).includes("INVITE");
      if (category === "MOD") return ev.action === "ADMIN_MODERATION" || ev.action === "ADMIN_DISCONNECT";
      if (category === "MONETIZATION") return String(ev.action).includes("SUBSCRIPTION") || String(ev.action).includes("PROMO");
      if (category === "SYSTEM") return ev.action === "ADMIN_SYSTEM";
      return ev.action === category;
    });

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
        <h3 style={{ margin: 0 }}>Live App Activity & Moderation Stream ({filtered.length})</h3>
        <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
          <input className="input" style={{ maxWidth: "240px" }} placeholder="Filter activity..." value={query} onChange={(e) => setQuery(e.target.value)} />
          <button
            className="btn btn-outline"
            onClick={() => {
              const csv = buildCsv(
                ["timestamp", "action", "uid", "userName", "userHandle", "detail"],
                filtered.map((e) => [e.timestamp, e.action, e.uid, e.userName, e.userHandle, e.detail])
              );
              downloadText("zerotrace-live-activity.csv", csv, "text/csv;charset=utf-8;");
            }}
          >
            <Download size={14} /> CSV
          </button>
        </div>
      </div>

      <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", marginBottom: "14px" }}>
        {[
          ["ALL", "All"],
          ["AUTH", "Auth"],
          ["MESSAGE_SENT", "Messages"],
          ["CALL_STARTED", "Calls"],
          ["INVITE", "Invites"],
          ["MONETIZATION", "Subscriptions"],
          ["MOD", "Moderation"],
          ["SYSTEM", "System"]
        ].map(([k, label]) => (
          <button
            key={k}
            className={category === k ? "btn" : "btn btn-outline"}
            style={{ padding: "5px 10px", fontSize: "12px" }}
            onClick={() => setCategory(k)}
          >
            {label}
          </button>
        ))}
      </div>

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Time</th>
              <th>Action</th>
              <th>User</th>
              <th>Detail</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((ev) => (
              <tr key={ev.id}>
                <td>{formatTimestamp(ev.timestamp)}</td>
                <td><span className="pill pill-blue">{ev.action}</span></td>
                <td>{ev.userName}<br /><code style={{ fontSize: "11px" }}>{ev.uid}</code></td>
                <td style={{ whiteSpace: "normal", minWidth: "240px" }}>{ev.detail}</td>
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr><td colSpan={4} style={{ color: "var(--text-secondary)" }}>No matching activity events.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
