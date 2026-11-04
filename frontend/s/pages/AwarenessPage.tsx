import { Link } from "react-router-dom";
import { useAppStore } from "../store/useAppStore";
import { asList, asMap, asText } from "./pageData";

export function AwarenessPage() {
  const plan = useAppStore(s => s.planResult);
  const trace = asMap(plan?.dashboardTrace);
  const advice = asList(trace.allAgentSuggestions).length
    ? asList(trace.allAgentSuggestions) : asList(asMap(plan?.collaboration).deviceAdvice);
  return <div className="awarenessPage">
    <header><span className="eyebrow">CONNECTED AWARENESS</span><h1>前路，多一份了解</h1><p>查看当前路线方案中，各协同节点提供的路况与建议。</p></header>
    {!plan && <div className="awarenessEmpty"><h2>还没有关联行程</h2><p>先设置目的地并规划路线，再查看协同建议。</p><Link to="/workbench">去规划路线 →</Link></div>}
    {plan && !advice.length && <p>本次方案没有提供设备建议。</p>}
    <div className="awarenessCardGrid">{advice.map((item, index) => <article className="cardPanel" key={index}><span className="eyebrow">{asText(item.role, "协同节点")}</span><h2>{asText(item.nodeId ?? item.sourceId)}</h2><p>{asText(item.advice ?? item.reason, "没有附带建议说明")}</p><small>建议路线：{asText(item.route)}</small><details><summary>来源与证据</summary><pre>{JSON.stringify(item, null, 2)}</pre></details></article>)}</div>
    <footer><p>信息来自当前方案响应；设备连接状态与实时通信记录可在详情中核对。</p><Link to="/devices">通信与设备详情 →</Link></footer>
  </div>;
}
