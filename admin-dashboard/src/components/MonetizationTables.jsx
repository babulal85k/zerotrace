import React, { useState } from "react";
import { Plus, Search, Trash2 } from "lucide-react";
import { filterRowsByQuery, formatCurrencyInr, formatTimestamp } from "../utils/dashboardUtils";

export function SubscriptionsSection({ rows }) {
  const [query, setQuery] = useState("");
  const filtered = filterRowsByQuery(rows, query, ["uid", "productId", "tier", "status", "latestOrderId"]);

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
        <h3 style={{ margin: 0 }}>Verified Google Play Subscriptions ({filtered.length})</h3>
        <div style={{ position: "relative", minWidth: "250px" }}>
          <input className="input" placeholder="Filter by UID, SKU, order ID..." value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>UID</th>
              <th>SKU / Base Plan</th>
              <th>Tier</th>
              <th>Status</th>
              <th>Order ID</th>
              <th>Auto-Renew</th>
              <th>Expiry</th>
              <th>Type</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((item) => (
              <tr key={item.tokenHash}>
                <td><code>{item.uid}</code></td>
                <td>{item.productId} ({item.basePlanId || "—"})</td>
                <td><span className="pill pill-blue">{item.tier}</span></td>
                <td><span className={`pill ${item.status === "ACTIVE" ? "pill-green" : item.status === "REVOKED" ? "pill-red" : "pill-amber"}`}>{item.status}</span></td>
                <td>{item.latestOrderId || "—"}</td>
                <td>{item.autoRenewEnabled ? "Yes" : "No"}</td>
                <td>{formatTimestamp(item.expiryTimeMillis)}</td>
                <td>{item.isTestPurchase ? <span className="pill pill-amber">Test</span> : <span className="pill pill-green">Prod</span>}</td>
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr><td colSpan={8} style={{ color: "var(--text-secondary)" }}>No matching subscriptions found.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export function UsersSection({ rows, canManagePromos, onQuickGrantPromo }) {
  const [query, setQuery] = useState("");
  const filtered = filterRowsByQuery(rows, query, ["uid", "name", "username", "tier", "status", "source"]);

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", flexWrap: "wrap", marginBottom: "14px" }}>
        <h3 style={{ margin: 0 }}>Users & Verified Entitlements ({filtered.length})</h3>
        <input className="input" style={{ maxWidth: "280px" }} placeholder="Search user UID, name, tier..." value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>UID</th>
              <th>Tier</th>
              <th>Status</th>
              <th>Source</th>
              <th>Ad-Free</th>
              <th>Expiry</th>
              {canManagePromos && <th>Action</th>}
            </tr>
          </thead>
          <tbody>
            {filtered.map((u) => (
              <tr key={u.uid}>
                <td>{u.name} {u.username ? `(@${u.username})` : ""}</td>
                <td><code>{u.uid}</code></td>
                <td><span className="pill pill-blue">{u.tier}</span></td>
                <td>{u.status}</td>
                <td>{u.source}</td>
                <td>{u.adFree ? "Yes" : "No"}</td>
                <td>{formatTimestamp(u.expiresAt)}</td>
                {canManagePromos && (
                  <td>
                    <button className="btn btn-outline" style={{ padding: "5px 10px", fontSize: "12px" }} onClick={() => onQuickGrantPromo(u.uid)}>
                      Grant Promo
                    </button>
                  </td>
                )}
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr><td colSpan={canManagePromos ? 8 : 7} style={{ color: "var(--text-secondary)" }}>No users found.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export function BusinessesSection({ rows, canManage, onCreateBusiness, onRemoveMember }) {
  const [showCreate, setShowCreate] = useState(false);
  const [ownerUid, setOwnerUid] = useState("");
  const [name, setName] = useState("");
  const [category, setCategory] = useState("Technology");
  const [description, setDescription] = useState("");
  const [supportEmail, setSupportEmail] = useState("");
  const [seatLimit, setSeatLimit] = useState(10);
  const [selectedBiz, setSelectedBiz] = useState(null);

  const handleCreate = async (e) => {
    e.preventDefault();
    await onCreateBusiness({ ownerUid, name, category, description, supportEmail, isPublic: true, seatLimit });
    setShowCreate(false);
    setOwnerUid("");
    setName("");
  };

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "12px", marginBottom: "14px", flexWrap: "wrap" }}>
        <h3 style={{ margin: 0 }}>Business Accounts ({rows.length})</h3>
        {canManage && (
          <button className="btn" onClick={() => setShowCreate(true)}>
            <Plus size={15} /> Create Business Workspace
          </button>
        )}
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Business</th>
              <th>Category</th>
              <th>Owner UID</th>
              <th>Seats</th>
              <th>Status</th>
              <th>Auto-Reply</th>
              <th>Public</th>
              <th>Manage</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((b) => (
              <tr key={b.businessId}>
                <td><strong>{b.name}</strong><br /><small style={{ color: "var(--text-secondary)" }}>{b.businessId}</small></td>
                <td>{b.category}</td>
                <td><code>{b.ownerUid}</code></td>
                <td>{(b.memberUids || []).length} / {b.seatLimit || 10}</td>
                <td><span className={`pill ${b.status === "ACTIVE" ? "pill-green" : "pill-amber"}`}>{b.status}</span></td>
                <td>{b.autoReplyEnabled ? "Enabled" : "Off"}</td>
                <td>{b.isPublic ? "Public" : "Private"}</td>
                <td>
                  <button className="btn btn-outline" style={{ padding: "5px 10px", fontSize: "12px" }} onClick={() => setSelectedBiz(b)}>
                    Members
                  </button>
                </td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr><td colSpan={8} style={{ color: "var(--text-secondary)" }}>No Business accounts created yet.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {showCreate && (
        <div className="modal-backdrop">
          <form className="modal-card" onSubmit={handleCreate} style={{ display: "grid", gap: "10px" }}>
            <h3 style={{ margin: 0 }}>Provision Business Account</h3>
            <input className="input" placeholder="Owner User UID" value={ownerUid} onChange={(e) => setOwnerUid(e.target.value)} required />
            <input className="input" placeholder="Business Name" value={name} onChange={(e) => setName(e.target.value)} required />
            <input className="input" placeholder="Category" value={category} onChange={(e) => setCategory(e.target.value)} />
            <input className="input" placeholder="Support Email" value={supportEmail} onChange={(e) => setSupportEmail(e.target.value)} />
            <input className="input" placeholder="Description" value={description} onChange={(e) => setDescription(e.target.value)} />
            <input className="input" type="number" min={1} max={100} placeholder="Seat Limit" value={seatLimit} onChange={(e) => setSeatLimit(e.target.value)} />
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "8px", marginTop: "6px" }}>
              <button type="button" className="btn btn-outline" onClick={() => setShowCreate(false)}>Cancel</button>
              <button type="submit" className="btn">Create</button>
            </div>
          </form>
        </div>
      )}

      {selectedBiz && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ display: "grid", gap: "10px" }}>
            <h3 style={{ margin: 0 }}>{selectedBiz.name} • Seats</h3>
            {(selectedBiz.memberUids || []).map((uid) => (
              <div key={uid} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "8px", background: "#071022", borderRadius: "8px" }}>
                <code>{uid} {uid === selectedBiz.ownerUid ? "(Owner)" : ""}</code>
                {canManage && uid !== selectedBiz.ownerUid && (
                  <button
                    className="btn btn-danger"
                    style={{ padding: "4px 8px", fontSize: "12px" }}
                    onClick={async () => {
                      await onRemoveMember({ businessId: selectedBiz.businessId, memberUid: uid });
                      setSelectedBiz(null);
                    }}
                  >
                    <Trash2 size={13} /> Remove
                  </button>
                )}
              </div>
            ))}
            <button className="btn btn-outline" onClick={() => setSelectedBiz(null)}>Close</button>
          </div>
        </div>
      )}
    </div>
  );
}

export function PaymentEventsSection({ rows }) {
  return (
    <div className="card">
      <h3 style={{ margin: "0 0 14px" }}>Payment & RTDN Events ({rows.length})</h3>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Time</th>
              <th>Event Type</th>
              <th>Source</th>
              <th>UID</th>
              <th>SKU / Tier</th>
              <th>Status</th>
              <th>Est. Gross</th>
              <th>Type</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((ev) => (
              <tr key={ev.eventId}>
                <td>{formatTimestamp(ev.createdAt)}</td>
                <td><strong>{ev.eventType}</strong></td>
                <td>{ev.source}</td>
                <td><code>{ev.uid}</code></td>
                <td>{ev.productId} ({ev.tier})</td>
                <td>{ev.status}</td>
                <td>{formatCurrencyInr(ev.estimatedGrossInr)}</td>
                <td>{ev.isTestPurchase ? <span className="pill pill-amber">Test</span> : <span className="pill pill-green">Prod</span>}</td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr><td colSpan={8} style={{ color: "var(--text-secondary)" }}>No payment events logged yet.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export function RefundsSection({ rows }) {
  const totalRefunded = rows.reduce((sum, item) => sum + Number(item.refundInr || 0), 0);
  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "14px", flexWrap: "wrap", gap: "10px" }}>
        <h3 style={{ margin: 0 }}>Refunds & Voided Subscriptions ({rows.length})</h3>
        <span className="pill pill-red">Total Estimated Refunded: {formatCurrencyInr(totalRefunded)}</span>
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Time</th>
              <th>UID</th>
              <th>Product</th>
              <th>Order ID</th>
              <th>Refund Amount</th>
              <th>Source</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.eventId}>
                <td>{formatTimestamp(r.createdAt)}</td>
                <td><code>{r.uid}</code></td>
                <td>{r.productId} ({r.tier})</td>
                <td>{r.latestOrderId || "—"}</td>
                <td style={{ color: "#fca5a5" }}>{formatCurrencyInr(r.refundInr)}</td>
                <td>{r.source}</td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr><td colSpan={6} style={{ color: "var(--text-secondary)" }}>No refunds or voided purchases recorded.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export function AuditLogsSection({ rows }) {
  const [query, setQuery] = useState("");
  const filtered = filterRowsByQuery(rows, query, ["action", "actorUid", "targetId", "targetType"]);

  return (
    <div className="card">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "14px", gap: "12px", flexWrap: "wrap" }}>
        <h3 style={{ margin: 0 }}>Admin Audit Logs ({filtered.length})</h3>
        <input className="input" style={{ maxWidth: "280px" }} placeholder="Search action, actor, target..." value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Timestamp</th>
              <th>Actor UID</th>
              <th>Role</th>
              <th>Action</th>
              <th>Target</th>
              <th>Details</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((log) => (
              <tr key={log.logId}>
                <td>{formatTimestamp(log.createdAt)}</td>
                <td><code>{log.actorUid}</code></td>
                <td><span className="pill pill-blue">{log.actorRole || "super_admin"}</span></td>
                <td><strong>{log.action}</strong></td>
                <td>{log.targetType}: <code>{log.targetId}</code></td>
                <td><small style={{ color: "var(--text-secondary)" }}>{JSON.stringify(log.details || {})}</small></td>
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr><td colSpan={6} style={{ color: "var(--text-secondary)" }}>No audit logs found.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
