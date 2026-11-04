import { Link, useLocation } from "react-router-dom";
import { TopicsPage } from "./TopicsPage";
import { DevicesPage } from "./DevicesPage";
export function CommunicationsPage() {
 const { pathname } = useLocation();
 const devices = ["/devices", "/agents"].includes(pathname);
 return <div className="stackPage">
  <header className="engineeringHeading"><span className="eyebrow">ENGINEERING / COMMUNICATION</span><h1>通信与设备</h1><p>从任务契约追踪主题，再核对设备建议的来源。主题目录与在线标记本身不能证明真实设备已接入。</p></header>
  <nav className="sectionTabs" aria-label="通信与设备视图"><Link className={!devices ? "active" : ""} to="/dds">发布订阅与消息</Link><Link className={devices ? "active" : ""} to="/devices">设备 Agent</Link></nav>
  {devices ? <DevicesPage/> : <TopicsPage/>}
 </div>;
}
