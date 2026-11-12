import { useMemo, useState } from 'react';

type Point = [number, number];
export type RoadData = { roads?: { id?: string; name?: string; class?: string; coordinates?: Point[] }[]; bounds?: number[]; source?: string };
const valid = (p: unknown): p is Point => Array.isArray(p) && p.length >= 2 && p.every(Number.isFinite) && Math.abs(p[0]) <= 180 && Math.abs(p[1]) <= 90;

/** Geographic base only: never infer a mission route from this regional extract. */
export function GeographicRoadMap({ data }: { data: RoadData }) {
  const [zoom, setZoom] = useState(1);
  const [pan, setPan] = useState({x:0,y:0});
  const roads = useMemo(() => (data.roads ?? []).map(r => ({...r, coordinates:(r.coordinates ?? []).filter(valid)})).filter(r => r.coordinates.length > 1), [data]);
  const points = roads.flatMap(r => r.coordinates);
  if (!points.length) return <p role="status">正在加载地理道路底图；若加载失败，请刷新页面重试。</p>;
  const bounds = data.bounds?.length === 4 && data.bounds.every(Number.isFinite) ? data.bounds : [Math.min(...points.map(p=>p[0])),Math.min(...points.map(p=>p[1])),Math.max(...points.map(p=>p[0])),Math.max(...points.map(p=>p[1]))];
  const [west,south,east,north]=bounds;
  const factor=Math.cos((south+north)*Math.PI/360);
  const scale=Math.min(940/Math.max((east-west)*factor,0.00001),560/Math.max(north-south,0.00001));
  const project=([lng,lat]:Point)=>`${500+(lng-(west+east)/2)*factor*scale},${310-(lat-(south+north)/2)*scale}`;
  return <div className="geographicRoadMap">
    <div className="mapToolbar"><strong>北碚区地理道路底图</strong><button className="ghostButton" aria-label="放大地图" onClick={()=>setZoom(z=>Math.min(16,z*1.5))}>＋</button><button className="ghostButton" aria-label="缩小地图" onClick={()=>setZoom(z=>Math.max(1,z/1.5))}>−</button><button className="ghostButton" onClick={()=>{setZoom(1);setPan({x:0,y:0});}}>全图</button><span>拖动平移</span></div>
    <svg viewBox="0 0 1000 620" role="img" aria-label="真实地理道路底图" style={{width:'100%',height:'min(68vh, 720px)',minHeight:480,background:'#10252d',touchAction:'none',cursor:'grab'}} onPointerDown={e=>e.currentTarget.setPointerCapture?.(e.pointerId)} onPointerMove={e=>{if(e.buttons===1){const rect=e.currentTarget.getBoundingClientRect();setPan(p=>({x:p.x+e.movementX*1000/rect.width,y:p.y+e.movementY*620/rect.height}));}}}>
      <g transform={`translate(${500+pan.x} ${310+pan.y}) scale(${zoom}) translate(-500 -310)`}>
        {roads.map((r,i)=><polyline key={r.id ?? i} points={r.coordinates.map(project).join(' ')} fill="none" stroke={['motorway','trunk','primary'].includes(r.class ?? '')?'#f2c77a':'#80b6c3'} strokeWidth={['motorway','trunk','primary'].includes(r.class ?? '')?2:1} vectorEffect="non-scaling-stroke"><title>{r.name || 'OSM 道路'}</title></polyline>)}
      </g>
    </svg>
    <p className="sourceNote">© OpenStreetMap contributors · ODbL · 北碚区离线道路几何。底图可浏览；本次任务路线、车辆和交通状态需在数据绑定后显示。</p>
  </div>;
}
