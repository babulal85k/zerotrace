import React, { useCallback, useEffect, useState } from "react";
import {
  Activity,
  BarChart3,
  Briefcase,
  CreditCard,
  FileSpreadsheet,
  Flag,
  Gift,
  LayoutDashboard,
  Link2,
  LogOut,
  Megaphone,
  Menu,
  Power,
  Radio,
  RotateCcw,
  ScrollText,
  Settings,
  Shield,
  Sliders,
  ToggleLeft,
  Users
} from "lucide-react";
import { multiFactor, onAuthStateChanged, signInWithEmailAndPassword, signOut } from "firebase/auth";
import { auth } from "./firebase";
import {
  buildEnableAllFeaturesPayload,
  buildFeatureTogglePayload,
  buildGlobalDisableConfigPayload
} from "./utils/dashboardUtils";
import {
  bootstrapAdminClaims,
  createBusinessAccountAdmin,
  fetchAdminSection,
  fetchPlatformControlData,
  fetchRevenueDashboard,
  grantPromotionalAccess,
  removeBusinessMemberAdmin,
  revokeInviteToken,
  revokePromotionalAccess,
  setAdminRole,
  updateAbuseReport,
  updateAdConfiguration,
  updateSystemConfig,
  updateUserModeration
} from "./api";
import { OverviewSection, RevenueAnalyticsSection } from "./components/OverviewAndRevenue";
import {
  AuditLogsSection,
  BusinessesSection,
  PaymentEventsSection,
  RefundsSection,
  SubscriptionsSection
} from "./components/MonetizationTables";
import {
  AdManagementSection,
  MonetizationSettingsSection,
  PromotionsSection,
  ReportsSection
} from "./components/ControlsAndReports";
import {
  AbuseReportsSection,
  FeatureControlsSection,
  InvitesGrowthSection,
  LiveActivitySection,
  PlatformUsersSection,
  SystemControlsSection
} from "./components/PlatformControls";

const NAV_ITEMS = [
  { id: "overview", label: "Overview", icon: LayoutDashboard, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "users", label: "Users & Moderation", icon: Users, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "features", label: "Feature Controls", icon: ToggleLeft, roles: ["super_admin"] },
  { id: "abuseReports", label: "Abuse Reports", icon: Flag, roles: ["super_admin", "subscription_manager"] },
  { id: "invites", label: "Invites & Growth", icon: Link2, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "system", label: "System & Banners", icon: Sliders, roles: ["super_admin"] },
  { id: "revenue", label: "Revenue Analytics", icon: BarChart3, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "subscriptions", label: "Subscriptions", icon: CreditCard, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "businesses", label: "Business Accounts", icon: Briefcase, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "promotions", label: "Promotions", icon: Gift, roles: ["super_admin", "subscription_manager"] },
  { id: "ads", label: "Advertisement Mgmt", icon: Megaphone, roles: ["super_admin"] },
  { id: "events", label: "Payment Events", icon: Activity, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "refunds", label: "Refunds", icon: RotateCcw, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "liveActivity", label: "Live Activity", icon: Radio, roles: ["super_admin"] },
  { id: "auditLogs", label: "Audit Logs", icon: ScrollText, roles: ["super_admin"] },
  { id: "reports", label: "CSV Exports", icon: FileSpreadsheet, roles: ["super_admin", "subscription_manager", "finance_readonly"] },
  { id: "settings", label: "RBAC & Hardening", icon: Settings, roles: ["super_admin", "subscription_manager", "finance_readonly"] }
];

export default function App() {
  const [user, setUser] = useState(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [claims, setClaims] = useState({ role: "", super_admin: false });
  const [mfaEnrolled, setMfaEnrolled] = useState(false);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loginError, setLoginError] = useState("");
  const [toast, setToast] = useState("");

  const [activeTab, setActiveTab] = useState("overview");
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [loadingData, setLoadingData] = useState(false);

  const [range, setRange] = useState("30d");
  const [customDates, setCustomDates] = useState({ start: "", end: "" });
  const [dashboard, setDashboard] = useState(null);
  const [platformData, setPlatformData] = useState({
    systemConfig: null,
    users: [],
    reports: [],
    invites: [],
    inviteSummary: {},
    activity: []
  });
  const [sections, setSections] = useState({
    subscriptions: [],
    users: [],
    businesses: [],
    promotions: [],
    events: [],
    refunds: [],
    auditLogs: []
  });
  const [promoPrefillUid, setPromoPrefillUid] = useState("");

  const syncUserClaims = useCallback(async (firebaseUser) => {
    if (!firebaseUser) {
      setClaims({ role: "", super_admin: false });
      setMfaEnrolled(false);
      return;
    }
    const tokenRes = await firebaseUser.getIdTokenResult();
    const role = tokenRes.claims?.role || (tokenRes.claims?.super_admin ? "super_admin" : "");
    setClaims({ role, super_admin: Boolean(tokenRes.claims?.super_admin) });
    try {
      setMfaEnrolled(multiFactor(firebaseUser).enrolledFactors.length > 0);
    } catch (_e) {
      setMfaEnrolled(false);
    }
  }, []);

  useEffect(() => {
    const unsub = onAuthStateChanged(auth, async (u) => {
      setUser(u);
      await syncUserClaims(u);
      setAuthLoading(false);
    });
    return () => unsub();
  }, [syncUserClaims]);

  const effectiveRole = claims.role || (claims.super_admin ? "super_admin" : "");
  const hasAdminAccess = ["super_admin", "subscription_manager", "finance_readonly"].includes(effectiveRole);
  const isSuperAdmin = effectiveRole === "super_admin";
  const canManagePromos = effectiveRole === "super_admin" || effectiveRole === "subscription_manager";

  const loadAllData = useCallback(async (targetRange = range, startDate = customDates.start, endDate = customDates.end) => {
    if (!hasAdminAccess) return;
    setLoadingData(true);
    try {
      const [dash, platform] = await Promise.all([
        fetchRevenueDashboard({ range: targetRange, startDate, endDate }),
        fetchPlatformControlData().catch(() => null)
      ]);
      setDashboard(dash);
      if (platform) {
        setPlatformData(platform);
      }

      const listCalls = [
        ["subscriptions", fetchAdminSection("subscriptions", 100)],
        ["users", fetchAdminSection("users", 100)],
        ["businesses", fetchAdminSection("businesses", 100)],
        ["promotions", fetchAdminSection("promotions", 100)],
        ["events", fetchAdminSection("events", 100)],
        ["refunds", fetchAdminSection("refunds", 100)]
      ];
      if (isSuperAdmin) {
        listCalls.push(["auditLogs", fetchAdminSection("auditLogs", 100)]);
      }

      const settled = await Promise.allSettled(listCalls.map(([, p]) => p));
      setSections((prev) => {
        const nextSections = { ...prev };
        listCalls.forEach(([key], idx) => {
          if (settled[idx].status === "fulfilled") {
            nextSections[key] = settled[idx].value.items || [];
          }
        });
        return nextSections;
      });
    } catch (err) {
      setToast(err.message || "Failed to load admin control telemetry.");
    } finally {
      setLoadingData(false);
    }
  }, [hasAdminAccess, isSuperAdmin, range, customDates.start, customDates.end]);

  useEffect(() => {
    if (hasAdminAccess) {
      loadAllData();
    }
  }, [hasAdminAccess]);

  const notify = (msg) => {
    setToast(msg);
    setTimeout(() => setToast(""), 4500);
  };

  const handleSignIn = async (e) => {
    e.preventDefault();
    setLoginError("");
    try {
      const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
      await syncUserClaims(cred.user);
    } catch (err) {
      setLoginError(err.message || "Sign-in failed.");
    }
  };

  const handleBootstrapClaim = async () => {
    setLoginError("");
    try {
      await bootstrapAdminClaims();
      await syncUserClaims(auth.currentUser);
      notify("Super Admin custom claims activated.");
    } catch (err) {
      setLoginError(err.message || "Claim bootstrap failed.");
    }
  };

  if (authLoading) {
    return <div style={{ display: "grid", placeItems: "center", minHeight: "100vh" }}>Loading ZeroTrace Super Admin...</div>;
  }

  if (!user) {
    return (
      <div style={{ display: "grid", placeItems: "center", minHeight: "100vh", padding: "20px" }}>
        <form className="card card-elevated" onSubmit={handleSignIn} style={{ width: "100%", maxWidth: "420px", display: "grid", gap: "14px" }}>
          <div style={{ display: "flex", alignItems: "center", gap: "12px" }}>
            <div className="brand-badge">ZT</div>
            <div>
              <h2 style={{ margin: 0, fontSize: "19px" }}>ZeroTrace Super Admin Portal</h2>
              <small style={{ color: "var(--text-secondary)" }}>Role-verified Firebase Authentication required</small>
            </div>
          </div>
          <input className="input" type="email" placeholder="Admin Email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          <input className="input" type="password" placeholder="Password" value={password} onChange={(e) => setPassword(e.target.value)} required />
          {loginError && <div style={{ color: "#fca5a5", fontSize: "12.5px" }}>{loginError}</div>}
          <button type="submit" className="btn">Sign In</button>
        </form>
      </div>
    );
  }

  if (!hasAdminAccess) {
    return (
      <div style={{ display: "grid", placeItems: "center", minHeight: "100vh", padding: "20px" }}>
        <div className="card card-elevated" style={{ maxWidth: "460px", display: "grid", gap: "14px" }}>
          <div style={{ display: "flex", alignItems: "center", gap: "10px" }}>
            <Shield size={22} color="#25c1ff" />
            <h2 style={{ margin: 0, fontSize: "18px" }}>Admin Claim Required</h2>
          </div>
          <p style={{ margin: 0, color: "var(--text-secondary)", fontSize: "13.5px" }}>
            Signed in as <strong>{user.email || user.uid}</strong>. This portal requires a server-assigned `super_admin`, `subscription_manager`, or `finance_readonly` Firebase custom claim.
          </p>
          {loginError && <div style={{ color: "#fca5a5", fontSize: "12.5px" }}>{loginError}</div>}
          <div style={{ display: "flex", gap: "10px", flexWrap: "wrap" }}>
            <button className="btn" onClick={handleBootstrapClaim}>Verify Locked Super Admin Claim</button>
            <button className="btn btn-outline" onClick={() => signOut(auth)}>Sign Out</button>
          </div>
        </div>
      </div>
    );
  }

  const allowedNav = NAV_ITEMS.filter((item) => item.roles.includes(effectiveRole));
  const mergedUsers = platformData.users?.length ? platformData.users : sections.users;

  return (
    <div className="layout-shell">
      <aside className={`sidebar ${sidebarOpen ? "open" : ""}`}>
        <div className="brand-box">
          <div className="brand-badge">ZT</div>
          <div>
            <div style={{ fontWeight: 800, fontSize: "14.5px" }}>ZeroTrace Super Admin</div>
            <div style={{ fontSize: "11px", color: "var(--text-secondary)" }}>Platform & SaaS Control</div>
          </div>
        </div>

        {allowedNav.map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              className={`nav-item ${activeTab === item.id ? "active" : ""}`}
              onClick={() => {
                setActiveTab(item.id);
                setSidebarOpen(false);
              }}
            >
              <Icon size={16} />
              <span>{item.label}</span>
            </button>
          );
        })}

        <div style={{ marginTop: "auto", paddingTop: "14px", borderTop: "1px solid var(--border-subtle)" }}>
          <div style={{ fontSize: "11.5px", color: "var(--text-secondary)", marginBottom: "8px", padding: "0 6px" }}>
            {user.email || user.uid}
            <br />
            <span className="pill pill-blue" style={{ marginTop: "4px" }}>{effectiveRole}</span>
          </div>
          <button className="nav-item" onClick={() => signOut(auth)}>
            <LogOut size={16} /> <span>Sign Out</span>
          </button>
        </div>
      </aside>

      <main className="main-pane">
        <div className="topbar">
          <div style={{ display: "flex", alignItems: "center", gap: "12px" }}>
            <button className="btn btn-outline mobile-toggle" onClick={() => setSidebarOpen(!sidebarOpen)}>
              <Menu size={16} />
            </button>
            <div>
              <h1 style={{ margin: 0, fontSize: "22px" }}>
                {allowedNav.find((n) => n.id === activeTab)?.label || "Overview"}
              </h1>
              <small style={{ color: "var(--text-secondary)" }}>Firebase Project: connect-cd680 • Region: asia-southeast1</small>
            </div>
          </div>
          <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
            {isSuperAdmin && (
              <button
                type="button"
                className="btn"
                disabled={loadingData}
                style={{
                  display: "inline-flex",
                  alignItems: "center",
                  gap: "6px",
                  background: platformData.systemConfig?.maintenanceMode ? "#16a34a" : "#dc2626",
                  color: "#ffffff"
                }}
                onClick={async () => {
                  const nextDisabled = !Boolean(platformData.systemConfig?.maintenanceMode);
                  const payload = buildGlobalDisableConfigPayload(platformData.systemConfig, nextDisabled);
                  await updateSystemConfig(payload);
                  notify(nextDisabled ? "App disabled for all users." : "App re-enabled for all users.");
                  await loadAllData();
                }}
              >
                <Power size={15} />
                <span>{platformData.systemConfig?.maintenanceMode ? "Re-enable App" : "Disable App for All"}</span>
              </button>
            )}
            {!mfaEnrolled && (
              <span className="pill pill-amber">Security Notice: Enroll MFA on Admin Auth Account</span>
            )}
          </div>
        </div>

        {toast && (
          <div className="card" style={{ marginBottom: "14px", borderColor: "var(--border-strong)" }}>
            {toast}
          </div>
        )}

        {activeTab === "overview" && (
          <OverviewSection dashboard={dashboard} platformData={platformData} loading={loadingData} onRefresh={() => loadAllData()} />
        )}
        {activeTab === "users" && (
          <PlatformUsersSection
            users={mergedUsers}
            canModerate={isSuperAdmin}
            canManagePromos={canManagePromos}
            onQuickGrantPromo={(uid) => {
              setPromoPrefillUid(uid);
              setActiveTab("promotions");
            }}
            onUpdateModeration={async (payload) => {
              await updateUserModeration(payload);
              notify(payload.forceDisconnect ? "User disconnected & moderation saved." : "User moderation updated.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "abuseReports" && (
          <AbuseReportsSection
            rows={platformData.reports || []}
            canModerate={isSuperAdmin}
            onUpdateReport={async (payload) => {
              await updateAbuseReport(payload);
              notify(`Report updated (${payload.status}).`);
              await loadAllData();
            }}
            onQuickModerate={async (payload) => {
              await updateUserModeration(payload);
              notify("Reported user suspended and disconnected.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "invites" && (
          <InvitesGrowthSection
            invites={platformData.invites || []}
            summary={platformData.inviteSummary}
            canManage={isSuperAdmin}
            onRevokeInvite={async (payload) => {
              await revokeInviteToken(payload);
              notify("Invite token revoked across link, QR, and referral code.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "features" && (
          <FeatureControlsSection
            systemConfig={platformData.systemConfig}
            canManage={isSuperAdmin}
            onToggleFeature={async (feature, enabled) => {
              const payload = buildFeatureTogglePayload(platformData.systemConfig, feature.key, enabled);
              await updateSystemConfig(payload);
              setPlatformData((prev) => ({ ...prev, systemConfig: { ...(prev.systemConfig || {}), ...payload } }));
              notify(`${feature.title} ${enabled ? "enabled" : "disabled"}.`);
              await loadAllData();
            }}
            onEnableAllFeatures={async () => {
              const payload = buildEnableAllFeaturesPayload(platformData.systemConfig);
              await updateSystemConfig(payload);
              setPlatformData((prev) => ({ ...prev, systemConfig: { ...(prev.systemConfig || {}), ...payload } }));
              notify("All features enabled.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "system" && (
          <SystemControlsSection
            systemConfig={platformData.systemConfig}
            canManage={isSuperAdmin}
            onSaveSystemConfig={async (cfg) => {
              await updateSystemConfig(cfg);
              notify("System configuration published.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "revenue" && (
          <RevenueAnalyticsSection
            dashboard={dashboard}
            range={range}
            onChangeRange={(nextRange, start, end) => {
              setRange(nextRange);
              setCustomDates({ start, end });
              loadAllData(nextRange, start, end);
            }}
          />
        )}
        {activeTab === "subscriptions" && <SubscriptionsSection rows={sections.subscriptions} />}
        {activeTab === "businesses" && (
          <BusinessesSection
            rows={sections.businesses}
            canManage={isSuperAdmin}
            onCreateBusiness={async (payload) => {
              await createBusinessAccountAdmin(payload);
              notify("Business workspace created.");
              await loadAllData();
            }}
            onRemoveMember={async (payload) => {
              await removeBusinessMemberAdmin(payload);
              notify("Business member removed and entitlements updated.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "promotions" && (
          <PromotionsSection
            rows={sections.promotions}
            canManage={canManagePromos}
            prefillUid={promoPrefillUid}
            onClearPrefillUid={() => setPromoPrefillUid("")}
            onGrantPromo={async (payload) => {
              await grantPromotionalAccess(payload);
              notify("Promotional access granted.");
              await loadAllData();
            }}
            onRevokePromo={async (payload) => {
              await revokePromotionalAccess(payload);
              notify("Promotional access revoked.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "ads" && (
          <AdManagementSection
            adConfig={dashboard?.adConfiguration}
            canManage={isSuperAdmin}
            onSaveAdConfig={async (updates) => {
              await updateAdConfiguration(updates);
              notify("AdMob configuration saved.");
              await loadAllData();
            }}
          />
        )}
        {activeTab === "events" && <PaymentEventsSection rows={sections.events} />}
        {activeTab === "refunds" && <RefundsSection rows={sections.refunds} />}
        {activeTab === "liveActivity" && <LiveActivitySection rows={platformData.activity || []} />}
        {activeTab === "auditLogs" && <AuditLogsSection rows={sections.auditLogs} />}
        {activeTab === "reports" && (
          <ReportsSection
            dashboard={dashboard}
            subscriptions={sections.subscriptions}
            businesses={sections.businesses}
            promotions={sections.promotions}
          />
        )}
        {activeTab === "settings" && (
          <MonetizationSettingsSection
            adminClaims={claims}
            mfaEnrolled={mfaEnrolled}
            canManageRoles={isSuperAdmin}
            onSetAdminRole={async (payload) => {
              await setAdminRole(payload);
              notify("Admin RBAC role updated.");
            }}
          />
        )}
      </main>
    </div>
  );
}
