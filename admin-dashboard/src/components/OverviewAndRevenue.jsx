import React, { useState } from "react";
import { Download, RefreshCw, TrendingUp } from "lucide-react";
import { buildCsv, formatCurrencyInr } from "../utils/dashboardUtils";

function downloadCsvFile(filename, csvText) {
  const blob = new Blob([csvText], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

export function OverviewSection({ dashboard, platformData, onRefresh, loading }) {
  const kpis = dashboard?.kpis || {};
  const dailySeries = dashboard?.dailySeries || [];
  const pUsers = platformData?.users || [];
  const pReports = platformData?.reports || [];
  const invSummary = platformData?.inviteSummary || {};
  const onlineNow = pUsers.filter((u) => u.isOnline).length;
  const openReports = pReports.filter((r) => r.status === "OPEN" || r.status === "UNDER_REVIEW").length;
  const suspendedUsers = pUsers.filter((u) => u.isSuspended).length;

  const cards = [
    { label: "Total Users", value: kpis.totalUsers ?? pUsers.length, note: `${onlineNow} online now • ${suspendedUsers} suspended` },
    { label: "Free Users", value: kpis.freeUsers ?? 0, note: "Core messaging, calls & basic Vault" },
    { label: "Plus Subscribers", value: kpis.plusSubscribers ?? 0, note: "Ad-free + themes + 5 GB" },
    { label: "Pro Subscribers", value: kpis.proSubscribers ?? 0, note: "25 GB + advanced backup + priority" },
    { label: "Business Subscribers", value: kpis.businessSubscribers ?? 0, note: `${kpis.activeBusinesses ?? 0} active business workspaces` },
    { label: "Estimated MRR", value: formatCurrencyInr(kpis.estimatedMrrInr), note: "Play Billing active recurring normalized" },
    { label: "Estimated ARR", value: formatCurrencyInr(kpis.estimatedArrInr), note: "Estimated MRR × 12" },
    { label: "Ad Revenue", value: formatCurrencyInr(kpis.adRevenueRangeInr), note: `Today: ${formatCurrencyInr(kpis.adRevenueTodayInr)}` },
    { label: "Active Invites", value: invSummary.active ?? 0, note: `${invSummary.totalRedemptions ?? 0} total accepted invites` },
    { label: "Open Abuse Reports", value: openReports, note: `${pReports.length} total submitted reports` }
  ];

  const totalTierCount = Math.max(
    1,
    Number(kpis.freeUsers || 0) +
      Number(kpis.plusSubscribers || 0) +
      Number(kpis.proSubscribers || 0) +
      Number(kpis.businessSubscribers || 0)
  );

  const maxGross = Math.max(1, ...dailySeries.map((d) => Number(d.estimatedGrossInr || 0)));

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      <div className="card card-elevated" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "12px" }}>
        <div>
          <span className="pill pill-blue">LIVE TELEMETRY</span>
          <h2 style={{ margin: "8px 0 4px", fontSize: "20px" }}>Hybrid Monetization Overview</h2>
          <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "13px" }}>
            {kpis.settlementStatusNote || "All values reflect verified Firestore & Google Play Developer API records."}
          </p>
        </div>
        <button className="btn btn-outline" onClick={onRefresh} disabled={loading}>
          <RefreshCw size={15} /> {loading ? "Syncing..." : "Refresh Metrics"}
        </button>
      </div>

      <div className="kpi-grid">
        {cards.map((c) => (
          <div className="card" key={c.label}>
            <div className="kpi-label">{c.label}</div>
            <div className="kpi-value">{c.value}</div>
            <div style={{ marginTop: "6px", fontSize: "11.5px", color: "var(--text-secondary)" }}>{c.note}</div>
          </div>
        ))}
      </div>

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(300px, 1fr))", gap: "16px" }}>
        <div className="card">
          <h3 style={{ margin: "0 0 12px", fontSize: "15px", display: "flex", alignItems: "center", gap: "8px" }}>
            <TrendingUp size={16} color="#25c1ff" /> Daily Estimated Gross Revenue (Last {dailySeries.length} Days)
          </h3>
          {dailySeries.length === 0 ? (
            <p style={{ color: "var(--text-secondary)", fontSize: "13px" }}>No verified transactions recorded in this window yet.</p>
          ) : (
            <div className="chart-bars">
              {dailySeries.slice(-14).map((d) => {
                const pct = Math.max(6, Math.round((Number(d.estimatedGrossInr || 0) / maxGross) * 100));
                return (
                  <div className="chart-bar-col" key={d.dayKey} title={`${d.dayKey}: ${formatCurrencyInr(d.estimatedGrossInr)}`}>
                    <div className="chart-bar-fill" style={{ height: `${pct}%` }} />
                    <span style={{ fontSize: "10px", color: "var(--text-secondary)", marginTop: "6px" }}>
                      {String(d.dayKey).slice(5)}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        <div className="card">
          <h3 style={{ margin: "0 0 12px", fontSize: "15px" }}>Subscription Tier Distribution</h3>
          {[
            { label: "Free", count: kpis.freeUsers || 0, color: "#64748b" },
            { label: "Plus", count: kpis.plusSubscribers || 0, color: "#0878f9" },
            { label: "Pro", count: kpis.proSubscribers || 0, color: "#25c1ff" },
            { label: "Business", count: kpis.businessSubscribers || 0, color: "#10b981" }
          ].map((row) => {
            const pct = Math.round((row.count / totalTierCount) * 100);
            return (
              <div key={row.label} style={{ marginBottom: "12px" }}>
                <div style={{ display: "flex", justifyContent: "space-between", fontSize: "12.5px", marginBottom: "5px" }}>
                  <span>{row.label}</span>
                  <span style={{ color: "var(--text-secondary)" }}>{row.count} ({pct}%)</span>
                </div>
                <div style={{ height: "8px", borderRadius: "99px", background: "#071022", overflow: "hidden" }}>
                  <div style={{ width: `${pct}%`, height: "100%", background: row.color }} />
                </div>
              </div>
            );
          })}
          <div style={{ marginTop: "14px", fontSize: "12px", color: "var(--text-secondary)" }}>
            Active Promotional Grants: <strong style={{ color: "var(--text-primary)" }}>{kpis.activePromoGrants ?? 0}</strong>
          </div>
        </div>
      </div>
    </div>
  );
}

export function RevenueAnalyticsSection({ dashboard, range, onChangeRange }) {
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");

  const kpis = dashboard?.kpis || {};
  const dailySeries = dashboard?.dailySeries || [];
  const monthlySeries = dashboard?.monthlySeries || [];
  const maxDaily = Math.max(1, ...dailySeries.map((d) => Number(d.estimatedGrossInr || 0)));
  const maxMonthly = Math.max(1, ...monthlySeries.map((m) => Number(m.estimatedGrossInr || 0)));

  const exportDailyCsv = () => {
    const csv = buildCsv(
      ["dayKey", "estimatedGrossInr", "refundsInr", "estimatedNetInr", "adRevenueInr", "paidTransactions", "settlementStatus", "payoutConfirmedInr"],
      dailySeries.map((d) => [
        d.dayKey,
        d.estimatedGrossInr ?? 0,
        d.refundsInr ?? 0,
        d.estimatedNetInr ?? 0,
        d.adRevenueInr ?? 0,
        d.paidTransactions ?? 0,
        d.settlementStatus || "ESTIMATED_PLAY_GROSS",
        d.payoutConfirmedInr ?? 0
      ])
    );
    downloadCsvFile(`zerotrace-revenue-${range}.csv`, csv);
  };

  return (
    <div style={{ display: "grid", gap: "18px" }}>
      <div className="card" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: "12px" }}>
        <div style={{ display: "flex", gap: "8px", flexWrap: "wrap", alignItems: "center" }}>
          {["today", "7d", "30d", "90d"].map((preset) => (
            <button
              key={preset}
              className={range === preset ? "btn" : "btn btn-outline"}
              onClick={() => onChangeRange(preset, "", "")}
            >
              {preset.toUpperCase()}
            </button>
          ))}
          <input
            type="date"
            className="input"
            style={{ width: "145px" }}
            value={startDate}
            onChange={(e) => setStartDate(e.target.value)}
          />
          <input
            type="date"
            className="input"
            style={{ width: "145px" }}
            value={endDate}
            onChange={(e) => setEndDate(e.target.value)}
          />
          <button
            className="btn btn-outline"
            onClick={() => onChangeRange("custom", startDate, endDate)}
            disabled={!startDate || !endDate}
          >
            Apply Custom
          </button>
        </div>

        <button className="btn" onClick={exportDailyCsv}>
          <Download size={15} /> Export CSV
        </button>
      </div>

      <div className="kpi-grid">
        <div className="card">
          <div className="kpi-label">Estimated Play Gross (Range)</div>
          <div className="kpi-value">{formatCurrencyInr(kpis.estimatedRangeGrossInr)}</div>
          <span className="pill pill-blue" style={{ marginTop: "8px" }}>ESTIMATED_PLAY_GROSS</span>
        </div>
        <div className="card">
          <div className="kpi-label">Refunds & Voided (Range)</div>
          <div className="kpi-value" style={{ color: "#fca5a5" }}>{formatCurrencyInr(kpis.rangeRefundsInr)}</div>
          <span className="pill pill-red" style={{ marginTop: "8px" }}>VOIDED / REVOKED</span>
        </div>
        <div className="card">
          <div className="kpi-label">AdMob Revenue (Range)</div>
          <div className="kpi-value">{formatCurrencyInr(kpis.adRevenueRangeInr)}</div>
          <span className="pill pill-amber" style={{ marginTop: "8px" }}>FREE TIER SURFACES ONLY</span>
        </div>
        <div className="card">
          <div className="kpi-label">Bank Settlement Confirmed Payout</div>
          <div className="kpi-value">{formatCurrencyInr(kpis.settlementConfirmedPayoutInr)}</div>
          <span className="pill pill-green" style={{ marginTop: "8px" }}>PLAY CONSOLE PAYOUT</span>
        </div>
      </div>

      <div className="card">
        <h3 style={{ margin: "0 0 12px", fontSize: "15px" }}>Daily Revenue Series</h3>
        {dailySeries.length === 0 ? (
          <p style={{ color: "var(--text-secondary)", fontSize: "13px" }}>No daily revenue entries for the selected date range.</p>
        ) : (
          <div className="chart-bars">
            {dailySeries.map((d) => {
              const pct = Math.max(6, Math.round((Number(d.estimatedGrossInr || 0) / maxDaily) * 100));
              return (
                <div className="chart-bar-col" key={d.dayKey} title={`${d.dayKey}: ${formatCurrencyInr(d.estimatedGrossInr)}`}>
                  <div className="chart-bar-fill" style={{ height: `${pct}%` }} />
                  <span style={{ fontSize: "10px", color: "var(--text-secondary)", marginTop: "6px" }}>
                    {String(d.dayKey).slice(5)}
                  </span>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <div className="card">
        <h3 style={{ margin: "0 0 12px", fontSize: "15px" }}>Monthly Revenue Rollup</h3>
        {monthlySeries.length === 0 ? (
          <p style={{ color: "var(--text-secondary)", fontSize: "13px" }}>No monthly rollups recorded yet.</p>
        ) : (
          <div className="chart-bars">
            {monthlySeries.map((m) => {
              const pct = Math.max(8, Math.round((Number(m.estimatedGrossInr || 0) / maxMonthly) * 100));
              return (
                <div className="chart-bar-col" key={m.monthKey} title={`${m.monthKey}: ${formatCurrencyInr(m.estimatedGrossInr)}`}>
                  <div className="chart-bar-fill" style={{ height: `${pct}%` }} />
                  <span style={{ fontSize: "10px", color: "var(--text-secondary)", marginTop: "6px" }}>{m.monthKey}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
