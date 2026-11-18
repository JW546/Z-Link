import { useEffect, useState } from "react";
import type { ReactNode } from "react";
import { Link, NavLink, Navigate, Route, Routes, useLocation } from "react-router-dom";
import { useWsBridge } from "./hooks/useWsBridge";
import { AwarenessPage } from "./pages/AwarenessPage";
import { CommunicationsPage } from "./pages/CommunicationsPage";
import { LoginPage } from "./pages/LoginPage";
import { WorkbenchPage } from "./pages/WorkbenchPage";
import { MissionsPage } from "./pages/MissionsPage";
import { TripHistoryPage } from "./pages/TripHistoryPage";
import { LogsPage } from "./pages/LogsPage";
import { CapabilitiesPage } from "./pages/CapabilitiesPage";
import { UsersPage } from "./pages/UsersPage";
import { SettingsPage } from "./pages/SettingsPage";
import { useAppStore } from "./store/useAppStore";

function Layout({ children }: { children: ReactNode }) {
  const health = useAppStore(s => s.health);
  const user = useAppStore(s => s.currentUser);
  const logout = useAppStore(s => s.logout);
  const [toolsOpen, setToolsOpen] = useState(false);
  return <div className="appShell vehicleShell simulationShell">
    <header className="topbar vehicleTopbar">
      <Link className="brandBlock" to="/simulation"><img className="brandLogo" src="/z-link-logo.png" alt="Z-Link"/><div><strong>Z-Link</strong><span>智通无阻 · 协同仿真实验室</span></div></Link>
      <nav className="vehicleNav" aria-label="主要导航">
        <NavLink to="/simulation">仿真工作台</NavLink>
        <NavLink to="/policy">策略评估</NavLink>
        <NavLink to="/logs">运行日志</NavLink>
      </nav>
      <div className="topbarActions"><span className="vehicleConnection"><i className={health?.mode === "remote" && health.ok ? "online" : ""}/>{health?.mode === "remote" && health.ok ? "服务已连接" : health?.mode?.startsWith("mock") ? "离线预览" : "服务未连接"}</span><button className="ghostButton" aria-label="设置与工具" aria-expanded={toolsOpen} onClick={() => setToolsOpen(!toolsOpen)}>设置</button></div>
    </header>
    <main className="vehicleContent">{children}</main>
    {toolsOpen && <aside className="vehicleTools cardPanel" aria-label="设置与工具"><div className="panelHeader"><h3>设置与工具</h3><button className="ghostButton" onClick={() => setToolsOpen(false)}>关闭</button></div><p>{user?.displayName}</p><nav onClick={() => setToolsOpen(false)}><Link to="/settings">偏好设置</Link><Link to="/devices">通信与设备详情</Link><Link to="/policy">工程验证与策略评估</Link><Link to="/mission-archive">任务档案详情</Link><Link to="/logs">运行日志</Link><Link to="/capabilities">后端能力目录</Link><Link to="/users">本地账户</Link></nav><button className="ghostButton" onClick={() => void logout()}>退出登录</button></aside>}
  </div>;
}

function RequireAuth({ children }: { children: ReactNode }) {
  const currentUser = useAppStore((state) => state.currentUser);
  const location = useLocation();

  if (!currentUser) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }

  return <Layout>{children}</Layout>;
}

export default function App() {
  const bootstrap = useAppStore((state) => state.bootstrap);
  const currentUser = useAppStore((state) => state.currentUser);
  const preferences = useAppStore((state) => state.preferences);

  useEffect(() => {
    document.documentElement.dataset.theme = preferences.themeMode;
    document.documentElement.style.colorScheme = preferences.themeMode;
    document.body.dataset.theme = preferences.themeMode;
  }, [preferences.themeMode]);

  useEffect(() => {
    if (!currentUser) return;
    void bootstrap();
  }, [bootstrap, currentUser]);

  useWsBridge();

  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<Navigate to="/simulation" replace />} />
      <Route path="/overview" element={<RequireAuth><Navigate to="/simulation" replace /></RequireAuth>} />
      <Route path="/workbench" element={<RequireAuth><Navigate to="/simulation" replace /></RequireAuth>} />
      <Route path="/simulation" element={<RequireAuth><WorkbenchPage view="simulation" /></RequireAuth>} />
      <Route path="/missions" element={<RequireAuth><TripHistoryPage /></RequireAuth>} />
      <Route path="/mission-archive" element={<RequireAuth><MissionsPage /></RequireAuth>} />
      <Route path="/topics" element={<RequireAuth><AwarenessPage /></RequireAuth>} />
      <Route path="/dds" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/devices" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/agents" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/conflict" element={<RequireAuth><Navigate to="/simulation" replace /></RequireAuth>} />
      <Route path="/policy" element={<RequireAuth><WorkbenchPage view="experiments" /></RequireAuth>} />
      <Route path="/logs" element={<RequireAuth><LogsPage /></RequireAuth>} />
      <Route path="/capabilities" element={<RequireAuth><CapabilitiesPage /></RequireAuth>} />
      <Route path="/users" element={<RequireAuth><UsersPage /></RequireAuth>} />
      <Route path="/settings" element={<RequireAuth><SettingsPage /></RequireAuth>} />
      <Route path="*" element={<Navigate to="/simulation" replace />} />
    </Routes>
  );
}
