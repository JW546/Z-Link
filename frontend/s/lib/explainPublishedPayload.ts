import {obj,text,displayValue} from './topicMessages';
import type {Event} from './topicMessages';

export type PayloadExplanation={key:string;label:string;value:string;meaning:string};
const definitions:Record<string,[string,string]>={
 intentText:['用户任务原文','用户本次输入的自然语言需求，后面的 DSL 与设备任务契约由这段话生成。'],
 contractType:['契约类别','DSL_TASK_CONTRACT 表示这条消息携带的是结构化任务契约。'],
 dslCode:['DSL 契约文本','用统一语法写明本次任务的起点、终点、优先级、参与设备及通信要求，供任务适配模块解析。'],
 structuredDsl:['结构化任务契约','与 DSL 文本对应的字段结构；以下逐项列出目标、时限、设备和约束。'],
 idlType:['IDL 消息类型','规定这条 DDS 消息应使用哪种字段结构，使发布者与订阅者按同一种格式交换信息。'],
 header:['消息头','保存消息编号、来源、接收对象、发布时间和序号，用于追踪这条消息。'],
 message_id:['消息编号','当前发布消息的标识，用来把发布记录与订阅接收记录对应起来。'],
 source_id:['发布来源','生成并发布这条消息的设备或适配模块标识。'],
 target_id:['接收对象','指定接收设备；ALL 表示发给该主题所有匹配的订阅者。'],
 timestamp_iso8601:['发布时间','消息生成时的实际时间，ISO 8601 格式；末尾 Z 表示 UTC，与仿真经过的秒数不同。'],
 frame_id:['场景参考标识','消息使用的场景或位置参考标识，用来判断不同消息的位置数据属于哪个场景。'],
 sample_sequence:['消息样本序号','该契约样本记录的序号，便于核对消息顺序；不是投递次数。'],
 mission_id:['运行任务编号','IDL 运行任务的标识，用于把设备收到的契约与同一次任务对应。'],
 natural_language:['用户任务原文','运行契约保留的用户需求原文，设备可据此核对结构化任务的来源。'],
 task_type:['任务类型','契约中识别的任务类别，说明本次要求设备完成哪一类工作。'],
 time_limit_minutes:['任务时间限制','运行契约填写的任务允许用时，单位分钟；属于任务条件，不是路线预计到达时间。'],
 origin_latitude:['起点纬度','本次运行契约中起点的纬度，单位度；虚拟场景使用场景道路锚点。'],
 origin_longitude:['起点经度','本次运行契约中起点的经度，单位度；与起点纬度一起确定场景起点。'],
 dsl_contract:['传递给设备的 DSL','IDL 适配器从已收到的 DSL 消息中取出的契约文本，用来把用户任务要求传给设备。'],
 required_agents:['所需 Agent 角色','运行契约要求参与的角色；EGO_CAR 为自车，UAV 为无人机，PEER_CAR 为邻车，RSU 为路侧单元。'],
 default_status_interval_ms:['状态上报间隔参数','运行契约声明的默认状态上报间隔，单位毫秒；500 毫秒等于 0.5 秒。当前手动 tick 展示实际消息，不代表已按此间隔自动上报。'],
 schemaVersion:['契约格式版本','标明结构化任务使用的字段格式版本，使解析方识别正确的契约结构。'],
 missionId:['DSL 任务编号','DSL 层本次任务的标识，用于关联任务文本、约束与生成结果。'],
 originalText:['原始输入','生成这份结构化契约时使用的用户任务原文。'],taskType:['任务类型','解析出的业务任务类别，用于确定参与设备及所需协同能力。'],
 priority:['任务优先级','契约中的任务优先级；HIGH 为高，MEDIUM 为中，LOW 为低。它是任务条件，不是车辆速度。'],
 source:['任务起点','本次任务从哪个地点出发；带场景道路锚点说明时使用局部仿真地点。'],
 sourceCoordinates:['起点坐标','任务起点的经纬度及坐标系，供设备把地点与道路位置对应。'],
 latitude:['纬度','地理位置的纬度值，单位度。'],longitude:['经度','地理位置的经度值，单位度。'],coordinateSystem:['坐标系','说明经纬度采用的参考系；WGS84 表示全球地理坐标系。'],
 devices:['参与设备','任务契约要求的设备类型，说明哪些设备需要参与协作。'],
 constraints:['执行约束','本次任务应遵守的条件，例如车辆自主决策、DDS 类型一致、链路异常降级和安全偏好。'],
 qosRequirement:['通信可靠性要求','契约声明的消息通信要求；BEST_EFFORT_ACCEPTABLE 表示可接受尽力交付，不表示每条消息必然到达。'],
 requiredTopics:['所需消息主题','完成任务需要使用的逻辑消息主题清单。'],publishTopics:['计划发布主题','DSL 契约声明需要发布的逻辑主题；实际发布是否发生应核对本阶段记录。'],
 subscribeTopics:['计划订阅主题','DSL 契约声明需要订阅的逻辑主题；实际接收是否成功应核对订阅投递记录。'],
 routeRequirement:['路线任务条件','路线评估所使用的起终点、时限、优先级和风险偏好。'],
 collaborationRequirement:['设备协同条件','任务要求哪些设备合作，以及调度、备用设备等协同条件。'],
 scheduler:['调度策略声明','契约中声明的任务调度方法；该字段本身不能证明已经完成某算法训练或部署。'],
 backupRequired:['是否要求备用方案','true 表示契约要求准备备用设备或方案，false 表示不要求；不是备用方案已执行的证明。'],
 expectedOutput:['预期输出','任务完成过程应产生的结果类别，例如路线方案、设备分配、风险提示和执行反馈。'],
 fallbackPolicy:['异常降级规则','道路不可达、设备离线或通信超时时，任务约定怎样使用备用方案。'],
 missingInfoHints:['待补信息','解析任务时发现缺少或使用默认值的信息提示；空列表表示此字段没有记录提示。'],
 riskFactors:['需关注的风险','从用户任务中识别出的风险因素，例如拥堵，供设备观测与路线比较使用。'],
 timeLimitMinutes:['任务时限','结构化任务填写的允许用时，单位分钟；不等于地图计算的预计到达时间。'],
 safetyPreference:['安全偏好','契约中的安全与时效取舍条件；BALANCED 表示均衡考虑。'],
 fiveW:['任务五要素','按参与者、任务、地点、时间和原因整理的任务内容。'],
 who:['谁参与','五要素中负责协作的设备类型。'],what:['做什么','五要素中要执行的任务类别。'],where:['在哪里','五要素中的任务起点和终点。'],
 from:['从哪里出发','任务起点地点。'],to:['到哪里去','任务终点地点。'],when:['何时完成','五要素中的允许用时，单位分钟；不是实际钟表时刻。'],why:['任务依据','五要素中记录的优先级及安全偏好，用来说明任务取舍。'],
 legacy:['兼容字段','为旧版解析接口保留的等价任务字段。'],task:['兼容任务类型','旧版字段记录的任务类别。'],qos:['兼容通信要求','旧版字段记录的通信可靠性要求。'],
 sceneFile:['场景数据文件','本任务使用的独立道路场景文件路径，便于追溯仿真地图来源。'],
 upstreamDslContract:['上游 DSL','载入本局部场景前传入的任务契约；空字符串表示本次没有传入上游 DSL。'],
 upstreamTaskContract:['上游任务结构','载入局部场景前传入的结构化任务；空对象表示本次没有上游结构。'],
 x:['场景横坐标','设备在示意场景中的横向位置，不是地理经度。'],y:['场景纵坐标','设备在示意场景中的纵向位置，不是地理纬度。'],
 speedMps:['速度','发布时设备运动状态中的速度，单位米/秒；乘以 3.6 可换算为公里/小时。0 表示当时没有移动。'],
 currentRoadName:['当前道路','发布设备在这条消息对应时刻所在的道路名称。'],positionLabel:['当前位置','发布设备所在道路或路口的名称。'],
 totalTravelMeters:['累计行驶距离','从本次仿真任务开始累计走过的距离，单位米；不是到终点的剩余距离。'],
 congestionLevel:['拥堵系数','本条消息报告的模拟拥堵指标，范围 0–1，越大越拥堵；它不是车速，也不是拥堵发生概率。'],
 riskScore:['风险系数','这条消息评估对象的模拟风险指标，范围 0–1，越大风险越高；它不是事故概率。'],
 affectedRiskScore:['受影响路线风险','affectedRoute 所指路线的模拟风险指标，用于比较路线安全性。'],
 signalPhase:['信号灯状态','发布路口当前的灯色：RED 为红灯，GREEN 为绿灯，YELLOW 为黄灯。'],
 signalSecondsRemaining:['灯态剩余时间','距离当前灯态切换还有多少秒；不是到达终点的时间。'],
 intersection:['发布路口','这条路侧消息对应的具体实验路口。灯态和剩余秒数只针对这个路口。'],
 controlledEdges:['受控道路','这个路口信号控制的道路编号，不能把该灯态套到整个路网。'],
 road_event:['道路事件','设备本次报告的道路事件，例如模拟占道事故、红灯排队；空字符串表示此字段未报告事件。'],
 queueLengthM:['排队长度','本条消息估算的模拟排队长度，单位米；不是排队车辆数量。'],
 queueEstimationModel:['队列计算方式','说明队列长度怎样从仿真路况计算得到，便于核对计算依据。'],
 followingRisk:['跟车风险','邻车报告的模拟跟车风险指标，越大表示跟车风险越高；不是碰撞概率。'],
 observedRoute:['被观测路线','无人机此次观测的是这条路线；它可以与建议路线 route 不同。'],
 observationRoadIds:['被观测道路编号','明确无人机本次观测涉及哪些道路，用来区别被观测路线与建议绕行路线。'],
 recommendedRoadNames:['建议经过的道路','设备提出的候选路线经过这些道路；这还不代表车辆已经切换路线。'],
 affectedRoute:['受影响路线','本条路况或风险证据影响的候选路线；空值表示没有匹配到候选路线。'],
 estimatedMinutes:['预计剩余时间','当前候选路线的仿真预计通行时间，单位分钟，随道路状态和剩余路线变化。'],
 timeAdvantage:['时效指标','用于路线建议比较的无量纲指标，预计时间越短通常越高；不是节省了多少秒。'],
 intentAlignment:['意图匹配度','设备建议与任务偏好的模拟匹配评分，越高表示越符合当前偏好。'],
 confidence:['证据置信度','系统给这条仿真证据使用的可信程度参数；不是经过实测验证的准确率。'],
 phase:['发布阶段','BEFORE_DECISION 为本 tick 决策前的感知快照；AFTER_DECISION 为决策执行后的反馈。'],
 missionStatus:['任务执行状态','说明自车在这一时刻正在行驶、等待还是已到达，用于观察决策执行效果。'],
 deviceStatus:['设备运动状态','进一步说明设备正在某条道路行驶、等待红灯、等待风险路段清除等具体状态。'],
 roadEdgeId:['所在道路编号','发布设备所在道路边的标识，用来与地图道路和道路快照对应；空值可能表示当前在节点上。'],
 positionNode:['所在节点编号','设备记录的道路节点标识；车辆行驶在边上时还需结合 roadEdgeId 和坐标判断位置。'],
 lat:['纬度','发布位置的地理纬度，单位度。'],lng:['经度','发布位置的地理经度，单位度。'],
 routeProgress:['行程进度','仿真根据累计里程与剩余路线估算的进度，范围 0–1；重规划后估计可能变化。'],
 tick:['仿真步编号','这条消息所属的仿真步，用它核对地图、路况、建议和执行反馈是否处于同一时刻。'],
 simulatedSeconds:['仿真时间','从实验开始经过的仿真秒数；当前每个 tick 为 5 秒。'],
 role:['发布者角色','说明消息来自自车、无人机、路侧单元或邻车中的哪类设备。'],
 observationMode:['观测方式','SCENE_STATE_ESTIMATE 表示依据仿真场景状态估算，不是实体无人机传感器实测。'],
 explanation:['发布者给出的理由','消息发布方附带的解释原文，用来说明本次观察、建议或决策的依据。'],
 recommendation:['具体协同建议','建议目标设备接下来怎样配合；收到建议不等于已经执行完成。'],
 recommendationType:['建议动作类型','用动作编码表示保持路线、切换路线、继续观测或共享路况等协同行为。'],
 targetDevice:['建议接收设备','这条建议发给哪个具体设备，便于与订阅投递记录核对。'],
 analyzedBy:['建议生成方','生成这条协同建议的模块或 Agent 标识。'],
 computedScore:['协同建议评分','根据当前消息证据计算的建议评分，用于比较协同方案；不是模型准确率。'],
 sourceDevices:['证据设备来源','生成本条建议时参考的设备来源。'],sourceTopics:['证据主题来源','生成本条建议时参考的消息主题。'],
 evidence:['决策依据','本条建议引用的路况、风险、排队等证据字段，原值保留在这里。'],
 mainRouteRisk:['主路风险','本条建议所参考的主路模拟风险指标，越大风险越高。'],mainRouteCongestion:['主路拥堵','本条建议所参考的主路模拟拥堵指标，范围 0–1，越大越拥堵。'],
 selectedRouteRisk:['所选路线风险','本条建议准备采用路线的模拟风险指标，用于和主路风险比较。'],selectedRouteCongestion:['所选路线拥堵','本条建议准备采用路线的模拟拥堵指标，用于和主路拥堵比较。'],
 selectedRouteMinutes:['所选路线时间','本条建议采用路线的预计通行时间，单位分钟。'],rsuRiskEvidence:['路侧风险证据','本条建议采用的路侧风险指标；应结合对应路侧消息核对来源。'],averageConfidence:['平均证据置信度','本条建议所引用证据的平均置信参数，不是实测准确率。'],
 plannerRoute:['规划器建议路线','规划器给出的候选结果，最终执行仍需经过设备证据融合和冲突消解。'],
 conflictType:['检测到的冲突','例如路线建议分歧或安全风险冲突，说明本次需要协调什么问题。'],
 replanningTriggered:['是否触发重规划评估','true 表示触发重新评估，false 表示没有；触发评估不等于一定切换路线。'],
 reason:['重规划原因','说明哪些设备建议分歧或风险触发了重新评估。'],
 decisionOwner:['决策责任设备','这条最终决策由哪个设备负责接收处理并执行。'],
 dslConstraint:['任务约束','这条建议采用的时效、安全、避堵等任务条件。'],generationMode:['建议生成方式','记录本条建议使用的生成机制，便于追溯。'],publishTopic:['建议发布主题','这条建议通过哪个 Topic 发布。'],
 destination:['目的地','本次发布任务要求到达的地点。'],target:['任务目标','任务契约规定的目标地点或目标对象。'],
 naturalLanguageTask:['原始任务','用户提交的任务原文，供设备与结构化契约进行核对。'],
 dsl:['DSL 任务契约','由用户意图生成的结构化任务描述，明确目标与约束。'],
 sceneContext:['发布时场景信息','记录本条消息的 tick、起终点、时间和数据来源；属于发布当时的快照。'],
 roadEvidence:['发布时道路证据','逐条保存本消息涉及的道路、拥堵、风险、事件及灯态；展开道路快照可与地图编号核对。']
};
export function explainPublishedPayload(event:Event):PayloadExplanation[]{
 const p=obj(event.payload),topic=text(event.topic);
 const fields:{key:string;field:string;value:unknown}[]=[];
 const visit=(record:Event,prefix='')=>Object.entries(record).forEach(([key,value])=>{
  const path=prefix?`${prefix}.${key}`:key;
  if(!['sceneContext','roadEvidence'].includes(key)&&Object.keys(obj(value)).length)visit(obj(value),path);
  else fields.push({key:path,field:key,value});
 });
 visit(p);
 return fields.map(({key:fieldKey,field:key,value})=>{
  let [label,meaning]=definitions[key]||[key,'此字段为发布载荷的附加原始信息，界面暂未配置专门释义。'];
  let readable=typeof value==='number'?String(value):displayValue(value);
  if(key==='route'){
   label=topic==='coordination/final/decision'?'最终执行路线':topic==='vehicle/status/telemetry'?'当前记录路线':'建议路线';
   meaning=topic==='coordination/final/decision'?'融合设备证据并消解冲突后，交给路线执行器的路线编号。':topic==='vehicle/status/telemetry'?'自车在这次感知或执行反馈中记录的路线编号；结合 phase 区分决策前后。':'发布者提出或引用的候选路线编号；不等于已经成为最终执行路线。';
  }
  if(key==='speedMps'&&typeof value==='number'&&Number.isFinite(value))readable=`${value} m/s（${Math.round(value*3.6*10)/10} km/h）`;
  if(['congestionLevel','riskScore','affectedRiskScore','followingRisk'].includes(key)&&typeof value==='number')readable=`${value}（指标 ${Math.round(value*100)}%）`;
  if(key==='signalSecondsRemaining'&&typeof value==='number')readable=`${value} 秒`;
  if(key==='queueLengthM'&&typeof value==='number')readable=`${value} 米`;
  if(value==='')readable='空字符串（本条未填写）';
  else if(value===null)readable='null（空值）';
  if(key==='roadEvidence'&&Array.isArray(value))readable=`${value.length} 条道路快照`;
  return {key:fieldKey,label,value:readable,meaning};
 });
}
