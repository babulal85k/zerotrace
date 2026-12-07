import React, { useEffect, useState } from "react";
import { Download, ShieldAlert, ShieldCheck } from "lucide-react";
import {
  buildCsv,
  formatTimestamp,
  validateAdConfigInput,
  validatePromoGrantInput
} from "../utils/dashboardUtils";

function downloadCsv(filename, text) {
  const blob = new Blob([text], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export function PromotionsSection({
  rows,
  canManage,
  prefillUid,
  onClearPrefillUid,
  onGrantPromo,
  onRevokePromo
}) {
  const [targetUid, setTargetUid] = useState(prefillUid || "");
  const [tier, setTier] = useState("PRO");
  const [durationDays, setDurationDays] = useState(30);
  const [reason, setReason] = useState("Creator / partner promotional grant");
  const [error, setError] = useState("");
  const [pendingRevoke, setPendingRevoke] = useState(null);

  useEffect(() => {
    if (prefillUid) {
      setTargetUid(prefillUid);
      onClearPrefillUid?.();
    }
  }, [prefillUid, onClearPrefillUid]);

  const handleGrant = async (e) => {
    e.preventDefault();
    const validationErr = validatePromoGrantInput({ targetUid, tier, durationDays, reason });
    if (validationErr) {
      setError(validationErr);
      return;
    }
    setError("");
    await onGrantPromo({ targetUid: targetUid.trim(), tier, durationDays: Number(durationDays), reason: reason.trim() });
    setTargetUid("");
  };

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      {canManage && (
        <form className="card card-elevated" onSubmit={handleGrant} style={{ display: "grid", gap: "12px" }}>
          <h3 style={{ margin: 0 }}>Grant Promotional Access</h3>
          <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(180px, 1fr))", gap: "10px" }}>
            <input className="input" placeholder="Target User UID" value={targetUid} onChange={(e) => setTargetUid(e.target.value)} />
            <select className="select" value={tier} onChange={(e) => setTier(e.target.value)}>
              <option value="PLUS">Plus</option>
              <option value="PRO">Pro</option>
              <option value="BUSINESS">Business</option>
              <option value="ENTERPRISE">Enterprise</option>
            </select>
            <input className="input" type="number" min={0} max={3650} placeholder="Days (0 = unlimited)" value={durationDays} onChange={(e) => setDurationDays(e.target.value)} />
            <input className="input" placeholder="Audit Reason" value={reason} onChange={(e) => setReason(e.target.value)} />
          </div>
          {error && <div style={{ color: "#fca5a5", fontSize: "12.5px" }}>{error}</div>}
          <div>
            <button type="submit" className="btn">Grant Promotional Access</button>
          </div>
        </form>
      )}

      <div className="card">
        <h3 style={{ margin: "0 0 14px" }}>Promotional Grants ({rows.length})</h3>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Grant ID</th>
                <th>Target UID</th>
                <th>Tier</th>
                <th>Status</th>
                <th>Expires</th>
                <th>Reason</th>
                {canManage && <th>Action</th>}
              </tr>
            </thead>
            <tbody>
              {rows.map((g) => (
                <tr key={g.grantId}>
                  <td><code>{g.grantId}</code></td>
                  <td><code>{g.targetUid}</code></td>
                  <td><span className="pill pill-blue">{g.tier}</span></td>
                  <td><span className={`pill ${g.status === "ACTIVE" ? "pill-green" : "pill-red"}`}>{g.status}</span></td>
                  <td>{g.expiresAt > 0 ? formatTimestamp(g.expiresAt) : "Unlimited"}</td>
                  <td>{g.reason}</td>
                  {canManage && (
                    <td>
                      {g.status === "ACTIVE" && (
                        <button className="btn btn-danger" style={{ padding: "5px 10px", fontSize: "12px" }} onClick={() => setPendingRevoke(g)}>
                          Revoke
                        </button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
              {rows.length === 0 && (
                <tr><td colSpan={canManage ? 7 : 6} style={{ color: "var(--text-secondary)" }}>No promotional grants issued yet.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {pendingRevoke && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "12px" }}>
            <h3 style={{ margin: 0 }}>Confirm Revoke Promotional Grant</h3>
            <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "13px" }}>
              Revoking grant <code>{pendingRevoke.grantId}</code> will immediately recompute entitlements for UID <code>{pendingRevoke.targetUid}</code>.
            </p>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "8px" }}>
              <button className="btn btn-outline" onClick={() => setPendingRevoke(null)}>Cancel</button>
              <button
                className="btn btn-danger"
                onClick={async () => {
                  await onRevokePromo({ grantId: pendingRevoke.grantId, reason: "Revoked via Admin Dashboard" });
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

export function AdManagementSection({ adConfig, canManage, onSaveAdConfig }) {
  const [draft, setDraft] = useState({
    enabled: Boolean(adConfig?.enabled),
    discoverPeople: Boolean(adConfig?.placements?.discoverPeople ?? true),
    businessDiscovery: Boolean(adConfig?.placements?.businessDiscovery ?? true),
    frequencyCapPerHour: Number(adConfig?.frequencyCapPerHour ?? 6),
    minIntervalSeconds: Number(adConfig?.minIntervalSeconds ?? 45),
    nonPersonalizedFallback: Boolean(adConfig?.nonPersonalizedFallback ?? true),
    requireUmpConsent: Boolean(adConfig?.requireUmpConsent ?? true)
  });
  const [error, setError] = useState("");
  const [confirmOpen, setConfirmOpen] = useState(false);

  useEffect(() => {
    if (adConfig) {
      setDraft({
        enabled: Boolean(adConfig.enabled),
        discoverPeople: Boolean(adConfig.placements?.discoverPeople ?? true),
        businessDiscovery: Boolean(adConfig.placements?.businessDiscovery ?? true),
        frequencyCapPerHour: Number(adConfig.frequencyCapPerHour ?? 6),
        minIntervalSeconds: Number(adConfig.minIntervalSeconds ?? 45),
        nonPersonalizedFallback: Boolean(adConfig.nonPersonalizedFallback ?? true),
        requireUmpConsent: Boolean(adConfig.requireUmpConsent ?? true)
      });
    }
  }, [adConfig]);

  const handleRequestSave = (e) => {
    e.preventDefault();
    const err = validateAdConfigInput(draft);
    if (err) {
      setError(err);
      return;
    }
    setError("");
    setConfirmOpen(true);
  };

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      <div className="card card-elevated">
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap" }}>
          <div>
            <h3 style={{ margin: 0 }}>Google AdMob Global Controls</h3>
            <p style={{ margin: "4px 0 0", color: "var(--text-secondary)", fontSize: "13px" }}>
              Ads only appear for Free users on approved discovery surfaces. Paid subscribers remain 100% ad-free.
            </p>
          </div>
          <span className={`pill ${draft.enabled ? "pill-green" : "pill-amber"}`}>
            {draft.enabled ? "ADS ENABLED" : "ADS DISABLED BY DEFAULT"}
          </span>
        </div>
      </div>

      <form className="card" onSubmit={handleRequestSave} style={{ display: "grid", gap: "14px" }}>
        <label style={{ display: "flex", alignItems: "center", gap: "10px", fontWeight: 700 }}>
          <input type="checkbox" checked={draft.enabled} disabled={!canManage} onChange={(e) => setDraft({ ...draft, enabled: e.target.checked })} />
          Master AdMob Switch (Show ads to Free users)
        </label>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: "12px" }}>
          <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <input type="checkbox" checked={draft.discoverPeople} disabled={!canManage} onChange={(e) => setDraft({ ...draft, discoverPeople: e.target.checked })} />
            Allow placement: Discover People
          </label>
          <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <input type="checkbox" checked={draft.businessDiscovery} disabled={!canManage} onChange={(e) => setDraft({ ...draft, businessDiscovery: e.target.checked })} />
            Allow placement: Business Discovery
          </label>
          <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <input type="checkbox" checked={draft.nonPersonalizedFallback} disabled={!canManage} onChange={(e) => setDraft({ ...draft, nonPersonalizedFallback: e.target.checked })} />
            Non-personalized fallback (NPA)
          </label>
          <label style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <input type="checkbox" checked={draft.requireUmpConsent} disabled={!canManage} onChange={(e) => setDraft({ ...draft, requireUmpConsent: e.target.checked })} />
            Require Google UMP Consent
          </label>
        </div>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(200px, 1fr))", gap: "12px" }}>
          <div>
            <div className="kpi-label" style={{ marginBottom: "6px" }}>Frequency Cap / Hour (1–30)</div>
            <input className="input" type="number" min={1} max={30} disabled={!canManage} value={draft.frequencyCapPerHour} onChange={(e) => setDraft({ ...draft, frequencyCapPerHour: e.target.value })} />
          </div>
          <div>
            <div className="kpi-label" style={{ marginBottom: "6px" }}>Min Interval Seconds (10–3600)</div>
            <input className="input" type="number" min={10} max={3600} disabled={!canManage} value={draft.minIntervalSeconds} onChange={(e) => setDraft({ ...draft, minIntervalSeconds: e.target.value })} />
          </div>
        </div>

        {error && <div style={{ color: "#fca5a5", fontSize: "12.5px" }}>{error}</div>}
        {canManage && (
          <div>
            <button type="submit" className="btn">Save Ad Configuration</button>
          </div>
        )}
      </form>

      <div className="card">
        <h4 style={{ margin: "0 0 8px", display: "flex", alignItems: "center", gap: "8px" }}>
          <ShieldCheck size={16} color="#10b981" /> Immutable Privacy & Blocked Surfaces Policy
        </h4>
        <p style={{ margin: "0 0 10px", fontSize: "13px", color: "var(--text-secondary)" }}>
          Enforced at both Firestore/Cloud Function APIs and the Android Ad SDK boundary (`AdSurface.isAllowed`):
        </p>
        <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
          {["privateChats", "vault", "calls", "securityDialogs", "notificationPreviews"].map((surf) => (
            <span className="pill pill-red" key={surf}>BLOCKED: {surf}</span>
          ))}
        </div>
      </div>

      {confirmOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "12px" }}>
            <h3 style={{ margin: 0, display: "flex", alignItems: "center", gap: "8px" }}>
              <ShieldAlert size={18} color="#f59e0b" /> Confirm Ad Configuration Change
            </h3>
            <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "13px" }}>
              Master AdMob switch will be set to <strong>{draft.enabled ? "ENABLED" : "DISABLED"}</strong> for Free-tier discovery surfaces and written to the admin audit log.
            </p>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "8px" }}>
              <button className="btn btn-outline" onClick={() => setConfirmOpen(false)}>Cancel</button>
              <button
                className="btn"
                onClick={async () => {
                  await onSaveAdConfig({
                    enabled: draft.enabled,
                    placements: {
                      discoverPeople: draft.discoverPeople,
                      businessDiscovery: draft.businessDiscovery
                    },
                    frequencyCapPerHour: Number(draft.frequencyCapPerHour),
                    minIntervalSeconds: Number(draft.minIntervalSeconds),
                    nonPersonalizedFallback: draft.nonPersonalizedFallback,
                    requireUmpConsent: draft.requireUmpConsent
                  });
                  setConfirmOpen(false);
                }}
              >
                Confirm & Apply
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function ReportsSection({ dashboard, subscriptions, businesses, promotions }) {
  const reports = [
    {
      title: "Daily Revenue Report",
      description: "Estimated Play gross, refunds, ad revenue, and payout reconciliation columns.",
      onExport: () => {
        const rows = (dashboard?.dailySeries || []).map((d) => [
          d.dayKey, d.estimatedGrossInr ?? 0, d.refundsInr ?? 0, d.estimatedNetInr ?? 0, d.adRevenueInr ?? 0, d.paidTransactions ?? 0
        ]);
        downloadCsv("zerotrace-daily-revenue.csv", buildCsv(["dayKey", "estimatedGrossInr", "refundsInr", "estimatedNetInr", "adRevenueInr", "paidTransactions"], rows));
      }
    },
    {
      title: "Monthly Revenue Report",
      description: "Aggregated monthly subscription gross, refunds, and ad revenue.",
      onExport: () => {
        const rows = (dashboard?.monthlySeries || []).map((m) => [
          m.monthKey, m.estimatedGrossInr ?? 0, m.refundsInr ?? 0, m.estimatedNetInr ?? 0, m.adRevenueInr ?? 0, m.paidTransactions ?? 0
        ]);
        downloadCsv("zerotrace-monthly-revenue.csv", buildCsv(["monthKey", "estimatedGrossInr", "refundsInr", "estimatedNetInr", "adRevenueInr", "paidTransactions"], rows));
      }
    },
    {
      title: "Verified Subscriptions Export",
      description: "Active, grace, canceled, and revoked Google Play purchases.",
      onExport: () => {
        const rows = (subscriptions || []).map((s) => [
          s.uid, s.productId, s.basePlanId, s.tier, s.status, s.latestOrderId, s.expiryTimeMillis, s.isTestPurchase
        ]);
        downloadCsv("zerotrace-subscriptions.csv", buildCsv(["uid", "productId", "basePlanId", "tier", "status", "latestOrderId", "expiryTimeMillis", "isTestPurchase"], rows));
      }
    },
    {
      title: "Business Workspaces & Promo Grants Export",
      description: "Business accounts, seat allocations, and promotional access grants.",
      onExport: () => {
        const rows = [
          ...(businesses || []).map((b) => ["BUSINESS", b.businessId, b.ownerUid, b.name, b.status, (b.memberUids || []).length, b.seatLimit]),
          ...(promotions || []).map((p) => ["PROMO", p.grantId, p.targetUid, p.tier, p.status, p.durationDays, p.reason])
        ];
        downloadCsv("zerotrace-business-and-promos.csv", buildCsv(["kind", "id", "uid", "nameOrTier", "status", "countOrDays", "extra"], rows));
      }
    }
  ];

  return (
    <div className="kpi-grid">
      {reports.map((rep) => (
        <div className="card" key={rep.title} style={{ display: "flex", flexDirection: "column", justifyContent: "space-between", gap: "12px" }}>
          <div>
            <h3 style={{ margin: "0 0 6px", fontSize: "15.5px" }}>{rep.title}</h3>
            <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "12.5px" }}>{rep.description}</p>
          </div>
          <button className="btn" onClick={rep.onExport}>
            <Download size={14} /> Download CSV
          </button>
        </div>
      ))}
    </div>
  );
}

export function MonetizationSettingsSection({ adminClaims, mfaEnrolled, canManageRoles, onSetAdminRole }) {
  const [targetUid, setTargetUid] = useState("");
  const [role, setRole] = useState("subscription_manager");

  const handleAssign = async (e) => {
    e.preventDefault();
    if (!targetUid.trim()) return;
    await onSetAdminRole({ targetUid: targetUid.trim(), role });
    setTargetUid("");
  };

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      <div className="card card-elevated">
        <h3 style={{ margin: "0 0 8px" }}>Current Session Security & Claims</h3>
        <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
          <span className="pill pill-blue">Role: {adminClaims.role || (adminClaims.super_admin ? "super_admin" : "none")}</span>
          <span className={`pill ${mfaEnrolled ? "pill-green" : "pill-amber"}`}>
            {mfaEnrolled ? "MFA Enrolled" : "MFA Recommended for Production Super Admin"}
          </span>
        </div>
      </div>

      {canManageRoles && (
        <form className="card" onSubmit={handleAssign} style={{ display: "grid", gap: "12px" }}>
          <h3 style={{ margin: 0 }}>Assign Admin RBAC Role</h3>
          <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: "10px" }}>
            <input className="input" placeholder="Target Firebase UID" value={targetUid} onChange={(e) => setTargetUid(e.target.value)} required />
            <select className="select" value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="super_admin">super_admin (Full Control)</option>
              <option value="subscription_manager">subscription_manager (Promos & Read)</option>
              <option value="finance_readonly">finance_readonly (Revenue & Reports Only)</option>
              <option value="none">Revoke Admin Role</option>
            </select>
          </div>
          <div>
            <button type="submit" className="btn">Update Admin Claim</button>
          </div>
        </form>
      )}

      <div className="card">
        <h3 style={{ margin: "0 0 10px" }}>Production Hardening Checklist</h3>
        <ul style={{ margin: 0, paddingLeft: "18px", color: "var(--text-secondary)", fontSize: "13px", lineHeight: 1.7 }}>
          <li>Enable Cloud Firestore `(default)` database and deploy `firestore.rules` + `firestore.indexes.json`.</li>
          <li>Configure `PLAY_SERVICE_ACCOUNT_JSON` secret/env on Cloud Functions for `subscriptionsv2` verification.</li>
          <li>Create Google Play SKUs `zerotrace_plus`, `zerotrace_pro`, `zerotrace_business` with `monthly` and `yearly` base plans.</li>
          <li>Link Pub/Sub topic `play-rtdn-subscriptions` in Google Play Console Monetization setup.</li>
          <li>Register Play Integrity in Firebase App Check and set `ENFORCE_APP_CHECK=true` + `REQUIRE_ADMIN_MFA=true` in production.</li>
        </ul>
      </div>
    </div>
  );
}
