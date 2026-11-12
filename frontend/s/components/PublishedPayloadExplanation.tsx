import type {Event} from '../lib/topicMessages';
import {explainPublishedPayload} from '../lib/explainPublishedPayload';
export function PublishedPayloadExplanation({event}:{event:Event}){
 const rows=explainPublishedPayload(event);
 if(!rows.length)return <p>本条发布消息没有提供载荷，无法解释具体内容。</p>;
 const priority=['currentRoadName','positionLabel','speedMps','signalPhase','signalSecondsRemaining','intersection','congestionLevel','road_event','queueLengthM','followingRisk','riskScore','observedRoute','route','recommendation','reason'];
 const rank=(key:string)=>priority.includes(key)?priority.indexOf(key):priority.length;
 const content=rows.filter(row=>!['sceneContext','roadEvidence'].includes(row.key)).sort((a,b)=>rank(a.key)-rank(b.key));
 return <section className="publishedPayloadExplanation" aria-label="发布信息逐项解释">
  <strong>本条发布信息解释</strong>
  <div className="publishedPayloadScroll"><table><thead><tr><th>发布字段</th><th>本条消息的值</th><th>这个信息是什么意思</th></tr></thead><tbody>{content.map(row=><tr key={row.key}><td><b>{row.label}</b><code>{row.key}</code></td><td>{row.value}</td><td>{row.meaning}</td></tr>)}</tbody></table></div>
  <small>逐项解释本条实际发布载荷。模拟指标不代表高德实时交通或实测准确率。</small>
 </section>;
}
