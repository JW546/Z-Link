import { useEffect, useState } from "react";
import type { ReactNode } from "react";
import { Link, NavLink, Navigate, Route, Routes, useLocation } from "react-router-dom";
import { useWsBridge } from "./hooks/useWsBridge";
import { CommunicationsPage } from "./pages/CommunicationsPage";
import { LoginPage } from "./pages/LoginPage";
import { WorkbenchPage } from "./pages/WorkbenchPage";
import { MissionsPage } from "./pages/MissionsPage";
import { LogsPage } from "./pages/LogsPage";
import { CapabilitiesPage } from "./pages/CapabilitiesPage";
import { UsersPage } from "./pages/UsersPage";
import { SettingsPage } from "./pages/SettingsPage";
import { useAppStore } from "./store/useAppStore";

function Layout({ children }: { children: ReactNode }) {
 const health = useAppStore(s => s.health);
 const user = useAppStore(s => s.currentUser);
 const logout = useAppStore(s => s.logout);
 const location = useLocation();
 const [toolsOpen, setToolsOpen] = useState(false);
 const isCommunication = ["/topics", "/dds", "/devices", "/agents"].includes(location.pathname);
 return <div className="appShell courseShell">
  <header className="topbar courseTopbar">
   <Link className="brandBlock" to="/workbench"><img className="brandLogo" src="/z-link-logo.png" alt="Z-Link"/><div><strong>智通无阻 · Z-Link</strong><span>自然语言意图驱动的无人设备协同</span></div></Link>
   <div className="topbarActions"><span className="softBadge">{health?.mode === "remote" && health.ok ? "后端 API 在线" : health?.mode?.startsWith("mock") ? "模拟 / 回退模式" : "API 待核对"}</span><button className="ghostButton" aria-expanded={toolsOpen} onClick={() => setToolsOpen(!toolsOpen)}>辅助工具</button></div>
  </header>
  <div className="workspaceShell">
   <aside className="sidebar cardPanel"><div className="sidebarSection"><span className="eyebrow">COURSE WALKTHROUGH</span><h3>项目讲解</h3></div>
    <nav className="sidebarLinks" aria-label="主要导航">
     <NavLink to="/workbench" className={({isActive}) => isActive ? "sidebarLink active" : "sidebarLink"}><span>01</span><strong>协同任务</strong><small>意图 → 契约 → 路线</small></NavLink>
     <NavLink to="/topics" className={() => isCommunication ? "sidebarLink active" : "sidebarLink"}><span>02</span><strong>通信与设备</strong><small>发布订阅与建议来源</small></NavLink>
     <NavLink to="/policy" className={({isActive}) => isActive ? "sidebarLink active" : "sidebarLink"}><span>03</span><strong>实验与评估</strong><small>baseline、重规划与优化</small></NavLink>
    </nav>
    <div className="sidebarMeta"><small>演示定位</small><p>前端呈现协同证据，决策与通信在后端实现。</p></div>
   </aside>
   <main className="pageShell">{children}</main>
  </div>
  {toolsOpen && <aside className="courseTools cardPanel" aria-label="辅助工具"><div className="panelHeader"><h3>辅助工具</h3><button className="ghostButton" onClick={() => setToolsOpen(false)}>关闭</button></div><p>{user?.displayName}</p><nav onClick={() => setToolsOpen(false)}><Link to="/missions">任务历史</Link><Link to="/logs">运行日志</Link><Link to="/capabilities">后端能力目录</Link><Link to="/settings">偏好设置</Link><Link to="/users">本地演示用户</Link></nav><button className="ghostButton" onClick={() => void logout()}>退出登录</button></aside>}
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
      <Route path="/" element={<Navigate to="/workbench" replace />} />
      <Route path="/overview" element={<RequireAuth><Navigate to="/workbench" replace /></RequireAuth>} />
      <Route path="/workbench" element={<RequireAuth><WorkbenchPage /></RequireAuth>} />
      <Route path="/missions" element={<RequireAuth><MissionsPage /></RequireAuth>} />
      <Route path="/topics" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/dds" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/devices" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/agents" element={<RequireAuth><CommunicationsPage /></RequireAuth>} />
      <Route path="/conflict" element={<RequireAuth><Navigate to="/workbench" replace /></RequireAuth>} />
      <Route path="/policy" element={<RequireAuth><WorkbenchPage view="experiments" /></RequireAuth>} />
      <Route path="/logs" element={<RequireAuth><LogsPage /></RequireAuth>} />
      <Route path="/capabilities" element={<RequireAuth><CapabilitiesPage /></RequireAuth>} />
      <Route path="/users" element={<RequireAuth><UsersPage /></RequireAuth>} />
      <Route path="/settings" element={<RequireAuth><SettingsPage /></RequireAuth>} />
      <Route path="*" element={<Navigate to="/workbench" replace />} />
    </Routes>
  );
}
