import {useState} from 'react';
type Item=Record<string,unknown>;
const text=(v:unknown)=>v==null?"":String(v);
const num=(v:unknown)=>typeof v==="number"&&Number.isFinite(v)?v:0;
export function SimulationTopology({nodes,edges,devices,signals,routes,routeId,tick,destination,bounds,source="",binding="",messages=[],showCommunicationCards=true}:{nodes:Item[];edges:Item[];devices:Item[];signals:Item[];routes:Item[];routeId:string;tick:string;destination:string;bounds?:unknown;source?:string;binding?:string;messages?:Item[];showCommunicationCards?:boolean}) {
 const [zoom,setZoom]=useState(1),[selectedId,setSelectedId]=useState("");
 const [geographic,setGeographic]=useState(true);
 const [showDetails,setShowDetails]=useState(false);
 const [showMessages,setShowMessages]=useState(false);
 const byId=new Map(nodes.map(n=>[text(n.nodeId),n]));
 const route=routes.find(r=>text(r.routeId)===routeId),selectedEdges=new Set(Array.isArray(route?.edgeIds)?route.edgeIds.map(text):[]);
 const pos=(n:Item)=>({x:50+num(!geographic && typeof n.schematicX==='number'?n.schematicX:n.x)*9,y:40+num(!geographic && typeof n.schematicY==='number'?n.schematicY:n.y)*5.2});
 const bbox=Array.isArray(bounds)&&bounds.length===4?bounds.map(num):null;
 const geo=(p:unknown)=>{if(!bbox||!Array.isArray(p))return null;return pos({x:8+(num(p[0])-bbox[0])/(bbox[2]-bbox[0])*84,y:92-(num(p[1])-bbox[1])/(bbox[3]-bbox[1])*84});};
 const devicePosition=(device:Item)=>geographic&&typeof device.lng==='number'&&typeof device.lat==='number'?geo([device.lng,device.lat]) ?? pos(device):pos(typeof device.schematicX==='number'?device:byId.get(text(device.roadNodeId))??device);
 const participant=new Map<string,{x:number;y:number}>();devices.forEach(d=>participant.set(text(d.deviceId),devicePosition(d)));signals.forEach(signal=>{const n=byId.get(text(signal.nodeId));if(n)participant.set(text(signal.signalId),pos(n));});
 const deliveries=messages.filter(m=>text(m.operation)==='SUBSCRIBE'&&num(m.tick)===Number(tick)).filter((m,i,all)=>all.findIndex(other=>other.publisherId===m.publisherId&&other.subscriberId===m.subscriberId)===i).slice(0,7);
 const longest=new Map<string,Item>();
 edges.forEach(e=>{const label=text(e.label);if(label&&num(e.lengthKm)>num(longest.get(label)?.lengthKm))longest.set(label,e);});
 const chosen=edges.find(e=>text(e.edgeId)===selectedId);
 const candidateEdges=new Set(routes.flatMap(r=>Array.isArray(r.edgeIds)?r.edgeIds.map(text):[]));
 const middleOf=(path:{x:number;y:number}[])=>{
   const lengths=path.slice(1).map((p,i)=>Math.hypot(p.x-path[i].x,p.y-path[i].y));let remaining=lengths.reduce((a,b)=>a+b,0)/2;
   for(let i=0;i<lengths.length;i++){if(remaining<=lengths[i]){const f=remaining/Math.max(.001,lengths[i]);return{x:path[i].x+(path[i+1].x-path[i].x)*f,y:path[i].y+(path[i+1].y-path[i].y)*f};}remaining-=lengths[i];}return path[0];
 };
 const signalGroups:{signals:Item[];position:{x:number;y:number}}[]=[];
 signals.forEach(signal=>{const n=byId.get(text(signal.nodeId));if(!n)return;const p=pos(n);const group=signalGroups.find(g=>Math.hypot(g.position.x-p.x,g.position.y-p.y)<32);if(group)group.signals.push(signal);else signalGroups.push({signals:[signal],position:p});});
 return <div className="simulationTopology">
  <div className="topologyLegend"><strong>{source?'西南大学周边真实道路拓扑':'仿真道路拓扑'} · Tick {tick}</strong><span>● 地点　━ 道路　<span style={{color:'#64f2bd'}}>━ 决策路线</span>　<span style={{color:'#efb868'}}>━ 拥堵</span>　<span style={{color:'#fb7d7d'}}>✖ 事故</span></span><div><button className="ghostButton" onClick={()=>setShowMessages(value=>!value)}>{showMessages?"隐藏通信连线":"显示通信连线（可选）"}</button><button className="ghostButton" onClick={()=>setShowDetails(value=>!value)}>{showDetails?"收起支路细节":"显示支路细节"}</button><button className="ghostButton" onClick={()=>setGeographic(value=>!value)}>{geographic?"切换拓扑布局":"查看地理走向"}</button><button className="ghostButton" aria-label="放大场景" onClick={()=>setZoom(z=>Math.min(2.5,z+.25))}>＋</button><button className="ghostButton" aria-label="缩小场景" onClick={()=>setZoom(z=>Math.max(.75,z-.25))}>−</button><button className="ghostButton" onClick={()=>setZoom(1)}>全景</button></div></div>
  {!nodes.length?<p role="status">正在加载校园地理环境；若加载失败，上方会显示原因。</p>:<svg viewBox="0 0 1000 620" role="img" aria-label="仿真道路拓扑图" style={{width:'100%',height:'min(68vh,720px)',minHeight:480}}>
   <g transform={`translate(500 310) scale(${zoom}) translate(-500 -310)`}>
   {edges.map(e=>{
    const a=byId.get(text(e.fromNodeId)),b=byId.get(text(e.toNodeId));if(!a||!b)return null;
    const p=pos(a),q=pos(b),active=selectedEdges.has(text(e.edgeId));
    const path=(Array.isArray(e.geometry)?e.geometry.map(geo).filter(Boolean):[]) as {x:number;y:number}[];
    const siblings=edges.filter(other=>[other.fromNodeId,other.toNodeId].map(text).sort().join('|')===[e.fromNodeId,e.toNodeId].map(text).sort().join('|'));
    const offset=(siblings.indexOf(e)-(siblings.length-1)/2)*16;
    const length=Math.max(1,Math.hypot(q.x-p.x,q.y-p.y));
    const coords=geographic&&path.length>1?path:siblings.length>1?[p,{x:(p.x+q.x)/2-(q.y-p.y)/length*offset,y:(p.y+q.y)/2+(q.x-p.x)/length*offset},q]:[p,q],middle=middleOf(coords);
    const incident=text(e.event).includes('事故')&&!text(e.event).includes('清除'),congested=num(e.congestionLevel)>.65;
    const label=text(e.label)||text(e.edgeId);
    const memberships=routes.map((r,i)=>Array.isArray(r.edgeIds)&&r.edgeIds.includes(e.edgeId)?`方案${i+1}`:null).filter(Boolean);
    return <g key={text(e.edgeId)} role="button" tabIndex={0} aria-label={`道路 ${label}`} onClick={()=>setSelectedId(text(e.edgeId))} onKeyDown={event=>{if(event.key==='Enter')setSelectedId(text(e.edgeId));}} style={{cursor:'pointer'}}>
     {active&&<polyline points={coords.map(p=>`${p.x},${p.y}`).join(' ')} fill="none" stroke="#54dcaa" strokeWidth="8" opacity=".85"/>}
     <polyline data-edge-id={text(e.edgeId)} data-selected={active} points={coords.map(p=>`${p.x},${p.y}`).join(' ')} fill="none" stroke={incident?'#fb7d7d':congested?'#efb868':active?'#54dcaa':'#718d9c'} opacity={showDetails||active||candidateEdges.has(text(e.edgeId))||!routes.length?1:.22} strokeWidth={selectedId===text(e.edgeId)?6:active?4:candidateEdges.has(text(e.edgeId))?2.5:1.5} strokeDasharray={incident?'9 5':undefined}><title>{label} · {memberships.join(" / ")} · 拥堵 {Math.round(num(e.congestionLevel)*100)}% · {text(e.event)}</title></polyline>
     {((longest.get(text(e.label))===e&&text(e.label)!=='校区/街区支路'&&(showDetails||active||candidateEdges.has(text(e.edgeId))||!routes.length))||incident)&&<text x={middle.x+8} y={middle.y-9} fontSize="14" fill={incident?'#ff9999':'#d4edf5'} paintOrder="stroke" stroke="#0c1922" strokeWidth="4">{incident?'✖ 模拟事故':label}</text>}
     {congested&&(showDetails||active||candidateEdges.has(text(e.edgeId)))&&<circle cx={middle.x} cy={middle.y} r="4" fill="#f7b252"><title>{label} 模拟拥堵 {Math.round(num(e.congestionLevel)*100)}%</title></circle>}
    </g>;
   })}
   {nodes.map(n=>{const p=pos(n),landmark=n.landmark===true||!source;return <g key={text(n.nodeId)}><circle cx={p.x} cy={p.y} r={landmark?10:showDetails?2:0} fill={landmark?'#f6cd76':'#91bdce'} stroke="#10232c" strokeWidth="2"/><title>{text(n.label)} · {text(n.lat)}, {text(n.lng)}</title>{landmark&&<text x={p.x} y={p.y-18} textAnchor="middle" fill="#e7f7fa" fontSize="16" fontWeight="700" paintOrder="stroke" stroke="#0c1922" strokeWidth="5">{text(n.label)}</text>}</g>;})}
   {signalGroups.map(group=>{const s=group.signals[0],p=group.position;const phase=group.signals.some(s=>s.phase==='RED')?'RED':group.signals.some(s=>s.phase==='YELLOW')?'YELLOW':'GREEN';return <g key={text(s.signalId)} data-signal-id={text(s.signalId)}><rect x={p.x+6} y={p.y-11} width={group.signals.length>1?40:20} height="24" rx="6" fill="#07141c" stroke="#65838c"/><circle cx={p.x+16} cy={p.y+1} r="6" fill={phase==='RED'?'#fb7575':phase==='YELLOW'?'#f6cd76':'#64f2bd'}/>{group.signals.length>1&&<text x={p.x+28} y={p.y+5} fill="#d3e5eb" fontSize="11">×{group.signals.length}</text>}<title>{group.signals.map(signal=>`${text(signal.intersectionName)} · ${text(signal.phase)} · ${text(signal.secondsRemaining)}s`).join('；')} · 模拟灯控</title></g>;})}
   {showMessages&&deliveries.map((message,index)=>{const a=participant.get(text(message.publisherId)),b=participant.get(text(message.subscriberId));if(!a||!b)return null;return <g key={`delivery-${index}`} data-message-topic={text(message.topic)}><line x1={a.x} y1={a.y} x2={b.x} y2={b.y} stroke="#81e0ff" strokeWidth="2" strokeDasharray="5 6" opacity=".7"/><circle cx={b.x} cy={b.y} r="6" fill="none" stroke="#81e0ff"/><title>Tick {tick} · {text(message.publisherId)} → {text(message.subscriberId)} · {text(message.topic)} · 已投递</title></g>;})}
   {devices.map(d=>{const p=devicePosition(d),id=text(d.deviceId),short=id.includes('UAV')?'机':id.includes('RSU')?'路':id.includes('PEER')?'邻':'车';return <g key={id} data-device-id={id} transform={`translate(${p.x},${p.y})`}><rect x="-11" y="-11" width="22" height="22" rx="6" fill={short==='机'?'#7a68b5':short==='车'?'#2587bb':'#426c7b'} stroke="#d0e9ed" strokeWidth="1.5"/><text textAnchor="middle" y="4" fill="white" fontSize="12" fontWeight="700">{short}</text><title>{id} · {text(d.status)} · tick {tick}</title></g>;})}
   </g>
  </svg>}
  {showCommunicationCards&&<section className="sceneCommunicationCards" aria-label="独立通信记录"><header><strong>本 tick 设备通信</strong><span>道路看上图，消息看这里；虚线是通信，不是道路。</span></header>
    {deliveries.length?<div>{deliveries.map((message,i)=><article key={i}><strong>{text(message.publisherId)} → {text(message.subscriberId)}</strong><span>{text(message.topic)}</span><small>Tick {tick} · 已投递</small></article>)}</div>:<p>本 tick 暂无设备投递记录；推进仿真后显示。</p>}
  </section>}
  {chosen&&<div className="sceneRoadInspector"><strong>{text(chosen.label)||text(chosen.edgeId)}</strong><span>长度 {Math.round(num(chosen.lengthKm)*1000)} 米 · 模拟拥堵 {Math.round(num(chosen.congestionLevel)*100)}% · 风险 {Math.round(num(chosen.riskScore)*100)}%</span><span>{text(chosen.event)||'本 tick 无事件'} · OSM 道路编号：{Array.isArray(chosen.osmWayIds)?chosen.osmWayIds.join('、'):'实验模板'}</span></div>}
  <details className="sceneSourceDetails"><summary>OSM 真实道路 · 高德地点锚点 · 模拟交通状态（来源与范围）</summary>
  {source&&<p className="sourceNote">地理来源：{source}。点为地点/路口道路锚点，线沿真实道路几何简化；地点锚点有约 45–100 米偏移。天生丽街附近车辆通道以天生路与街区支路表示。</p>}
  <p className="sourceNote">灯控、拥堵及事故为本项目仿真实验；信号灯位置为实验锚点，未核验现场灯控。局部道路按双向连接抽象，不作为实际驾车导航。</p></details>
  <p className="sourceNote">{geographic?"地理走向：保留道路折线。":"拓扑布局：保留连接关系，不按地理比例绘制。"} 灰色为道路，绿色为当前路线，橙色为拥堵；相邻灯控合并显示数量，详情见右侧。</p>
  {binding&&<p className="sourceNote">{binding}</p>}
 </div>;
}
