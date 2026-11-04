import { useNavigate } from "react-router-dom";
import { useAppStore } from "../store/useAppStore";
const labels = { pending: "已规划", running: "预览中", success: "已完成", failed: "未完成", paused: "已暂停" };

export function TripHistoryPage() {
  const missions = useAppStore(s => s.missions);
  const setInput = useAppStore(s => s.setInputText);
  const navigate = useNavigate();
  return <div className="tripHistory">
    <header><span className="eyebrow">YOUR JOURNEYS</span><h1>行程记录</h1><p>查看当前会话的路线规划与预览记录。</p></header>
    {!missions.length && <div className="awarenessEmpty"><h2>还没有行程记录</h2><p>规划一条路线，开始记录下一程。</p></div>}
    {missions.map(mission => <article key={mission.id} className="tripRecord"><div><h2>{mission.sourceText}</h2><small>{labels[mission.status] ?? mission.status} · {mission.createdAt || "时间未记录"}</small><details><summary>记录详情</summary><p>{mission.intent}</p><small>{mission.id}</small></details></div><button className="ghostButton" onClick={() => { setInput(mission.sourceText); navigate("/workbench"); }}>再次规划</button></article>)}
  </div>;
}
