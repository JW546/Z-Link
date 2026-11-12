import { gpsToAmap } from "../lib/coordinates";
import { useEffect, useRef, useState } from "react";
import type { MapOverlay, MapPoint } from "../types";

export const buildRoutePath = (overlay: MapOverlay, start: MapPoint | null) => {
  const path=overlay.routeCoordinates ?? [];
  if (start && (Math.abs((path[0]?.lat ?? Infinity)-(start.lat ?? Infinity))>.002 || Math.abs((path[0]?.lng ?? Infinity)-(start.lng ?? Infinity))>.002)) return [];
  return path;
};
export const applyTripOrigin = (overlay: MapOverlay, origin: {lat:number;lng:number;accuracy?:number}): MapOverlay => {
  const point={...overlay.origin,id:"user-location",label:"当前位置",type:"user" as const,...origin,status:origin.accuracy ? `${Math.round(origin.accuracy)}m` : "已定位"};
  const path=buildRoutePath(overlay,point);
  return {...overlay,origin:point,routeCoordinates:path,distanceKm:path.length ? overlay.distanceKm : undefined,durationMin:path.length ? overlay.durationMin : undefined};
};
let sdkPromise: Promise<any> | undefined;
export function loadNavigationSdk(): Promise<any> {
  const w=window as any;
  if(w.AMap?.Scale && w.AMap?.ToolBar) return Promise.resolve(w.AMap);
  if(w.AMap) return new Promise((resolve,reject)=>{
    const timer=setTimeout(()=>reject(new Error("地图控件加载超时，请刷新后重试")),12000);
    w.AMap.plugin(["AMap.ToolBar","AMap.Scale"],()=>{clearTimeout(timer);resolve(w.AMap);});
  });
  if(sdkPromise) return sdkPromise;
  const key=String(import.meta.env.VITE_AMAP_WEB_KEY ?? import.meta.env.VITE_AMAP_API_KEY ?? "").trim();
  if(!key) return Promise.reject(new Error("未配置高德 Web Key，无法加载导航地图。"));
  const securityJsCode=import.meta.env.VITE_AMAP_SECURITY_JS_CODE;
  if(securityJsCode) w._AMapSecurityConfig={securityJsCode};
  sdkPromise=new Promise((resolve,reject)=>{
    const script=document.createElement("script");
    const timer=setTimeout(()=>{script.remove();reject(new Error("高德地图加载超时，请检查网络和地图配置。"));},15000);
    script.src=`https://webapi.amap.com/maps?v=2.0&key=${encodeURIComponent(key)}&plugin=AMap.ToolBar,AMap.Scale`;
    script.onload=()=>{clearTimeout(timer);w.AMap?resolve(w.AMap):reject(new Error("高德地图组件未返回"));};
    script.onerror=()=>{clearTimeout(timer);script.remove();reject(new Error("高德地图加载失败，请检查网络和 Web Key。"));};
    document.head.appendChild(script);
  }).catch(error=>{sdkPromise=undefined;throw error;});
  return sdkPromise;
}
const safeLabel=(value:string)=>value.replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]!));
export type NavigationSummary={distance:number;time:number;instruction:string;arrivalTime?:string};
export function MissionMap({overlay,urgency="待识别",onRouteSummary}: {overlay:MapOverlay|null|undefined;presentation?:"full"|"vehicle";urgency?:string;onRouteSummary?:(value:NavigationSummary|null)=>void}) {
  const container=useRef<HTMLDivElement>(null), mapRef=useRef<any>(null), drivingRef=useRef<any>(null), markersRef=useRef<any[]>([]);
  const sequence=useRef(0), summaryCallback=useRef(onRouteSummary);
  summaryCallback.current=onRouteSummary;
  const [ready,setReady]=useState(false),[error,setError]=useState(""),[busy,setBusy]=useState(false);
  const [summary,setSummary]=useState<NavigationSummary|null>(null);
  const [retry,setRetry]=useState(0);
  const target=(overlay?.destination?.label ?? "").replace(/^目的地[：:]\s*/,"");
  const lat=overlay?.origin?.lat,lng=overlay?.origin?.lng;
  const hasOrigin=overlay?.origin?.label==="当前位置" && Number.isFinite(lat) && Number.isFinite(lng);
  useEffect(()=>{
    let disposed=false;
    loadNavigationSdk().then(A=>{
      if(disposed || !container.current)return;
      const map=new A.Map(container.current,{zoom:15,viewMode:"3D",pitch:35,resizeEnable:true,mapStyle:"amap://styles/normal"});
      map.addControl(new A.Scale());map.addControl(new A.ToolBar({position:"RB"}));
      mapRef.current=map;setReady(true);
    }).catch(e=>{if(!disposed)setError(e.message);});
    return ()=>{disposed=true;sequence.current++;drivingRef.current?.clear();mapRef.current?.destroy();};
  },[]);
  useEffect(()=>{
    const id=++sequence.current;
    const request=new AbortController();
    const deadline=setTimeout(()=>request.abort(),32000);
    setSummary(null);summaryCallback.current?.(null);setBusy(false);setError("");
    drivingRef.current?.clear();
    if(mapRef.current && markersRef.current.length)mapRef.current.remove(markersRef.current);
    markersRef.current=[];
    if(!ready || !hasOrigin){clearTimeout(deadline);return;}
    setBusy(true);
    const current=()=>id===sequence.current;
    loadNavigationSdk().then(A=>{
      if(!current())return;
      const start=gpsToAmap(lng!,lat!);
      mapRef.current.setZoomAndCenter(16,start);
      const startMarker=new A.Marker({position:start,title:"起点：当前位置",label:{content:"起点 · 当前位置",direction:"top"}});
      markersRef.current=[startMarker];mapRef.current.add(startMarker);
      if(!target.trim()){clearTimeout(deadline);setBusy(false);return;}
      fetch("/api/navigation/route",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({origin:{lng:start[0],lat:start[1]},destination:target.trim()}),signal:request.signal})
      .then(async response=>{
        const result=await response.json();
        if(!current())return;
        if(result.destination){
          const dest=result.destination;
          const end=[dest.lng,dest.lat];
          if(!end.every(Number.isFinite))throw new Error("高德返回的终点坐标无效");
          const title=`终点：${dest.name || target}`;
          const endMarker=new A.Marker({position:end,title,content:'<div class="navigationDestinationPin">终</div>',label:{content:`<span class="navigationDestinationLabel">${safeLabel(title)}</span>`,direction:"top"}});
          markersRef.current.push(endMarker);mapRef.current.add(endMarker);mapRef.current.setFitView(markersRef.current,false,[110,80,120,80]);
        }
        if(!response.ok || !result.ok)throw new Error(result.reason || "本次导航查询失败");
        const path=result.routeCoordinates;
        if(!Array.isArray(path)||path.length<2||!path.every((p:any)=>Array.isArray(p)&&p.length===2&&p.every(Number.isFinite)))throw new Error("本次路线无有效道路几何");
        if(!Number.isFinite(result.distanceMeters)||!Number.isFinite(result.durationSeconds))throw new Error("高德未返回距离或预计用时");
        const line=new A.Polyline({path,strokeColor:"#218cff",strokeWeight:7,strokeOpacity:.95,lineJoin:"round",showDir:true});
        mapRef.current.add(line);drivingRef.current={clear:()=>mapRef.current?.remove(line)};
        mapRef.current.setFitView([...markersRef.current,line],false,[110,80,120,80]);
        const value={distance:result.distanceMeters,time:result.durationSeconds,instruction:result.instruction || "沿当前道路行驶",arrivalTime:new Date(Date.now()+result.durationSeconds*1000).toLocaleTimeString("zh-CN",{hour:"2-digit",minute:"2-digit",hour12:false})};
        setSummary(value);summaryCallback.current?.(value);
      }).catch(e=>{if(current()){setSummary(null);summaryCallback.current?.(null);setError(e.name==="AbortError"?"终点与路线查询超时，请重试":e.message);}})
      .finally(()=>{clearTimeout(deadline);if(current())setBusy(false);});
    }).catch(e=>{clearTimeout(deadline);if(current()){setBusy(false);setError(e.message);}});
    return ()=>{sequence.current++;clearTimeout(deadline);request.abort();};
  },[ready,hasOrigin,lat,lng,target,retry]);
  return <section className="navigationMapStage">
    <div className="navigationMapCanvas" ref={container} aria-label="高德车载导航地图" style={{visibility:hasOrigin&&ready?'visible':'hidden'}}/>
    <div className="navigationMapTop"><span>↗ 行程导航 · 紧急程度：{urgency}</span><strong>{summary?.instruction ?? (busy?"正在标注本次起终点…":hasOrigin?target?`前往 ${target}`:"等待识别目的地":"请在右侧输入任务并提交")}</strong></div>
    <div className="navigationMapControls" aria-label="本次任务起终点"><span>起点：{hasOrigin?"浏览器当前位置":"等待本次定位"}</span><span>终点：{target || "等待任务识别"}</span><span>紧急程度：{urgency}</span></div>
    {error && <div className="navigationMapError"><p role="alert">{error}</p>{ready && hasOrigin && <button className="ghostButton" disabled={busy} onClick={()=>setRetry(value=>value+1)}>重新查询终点和路线</button>}</div>}
    <div className="navigationMapBottom">{summary?<strong>{(summary.distance/1000).toFixed(1)} 公里 · {Math.ceil(summary.time/60)} 分钟 · 预计到达 {summary.arrivalTime}</strong>:<span>{hasOrigin?busy?"正在查询驾车路线":"已获取本次起点":"提交右侧任务后，自动定位并显示起终点"}</span>}<small>高德驾车路线预览 · 仿真协同状态请查看虚拟场景</small></div>
  </section>;
}
