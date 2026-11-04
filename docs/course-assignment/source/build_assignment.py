from pathlib import Path
import re, json, html, math
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'docs/course-assignment'; EXP=OUT/'exports'
FONT='C:/Windows/Fonts/msyh.ttc'
W,H=1600,1100
INK='#263449'; BLUE='#eaf2fb'; RED='#b74752'; PINK='#fce9eb'
panels=[]
class Canvas:
 def __init__(self,title,sub):
  self.svg=[]; self.im=Image.new('RGB',(W,H),'white'); self.d=ImageDraw.Draw(self.im)
  self.text(50,30,title,36); self.text(50,85,sub,20,'#63748a'); self.box(30,130,1540,920,'',fill='white')
 def text(self,x,y,t,size=24,color=INK):
  for i,line in enumerate(t.split('\n')):
   yy=y+i*(size+12); self.d.text((x,yy),line,font=ImageFont.truetype(FONT,size),fill=color)
   self.svg.append(f'<text x="{x}" y="{yy+size}" font-size="{size}" fill="{color}">{html.escape(line)}</text>')
 def box(self,x,y,w,h,t,fill=BLUE,dash=False,size=24):
  color=RED if dash else '#8897a8'
  self.d.rounded_rectangle((x,y,x+w,y+h),16,fill=fill,outline=None if dash else color,width=2)
  if dash:
   for xx in range(x+16,x+w-16,14):
    self.d.line((xx,y,min(xx+8,x+w-16),y),fill=color,width=2); self.d.line((xx,y+h,min(xx+8,x+w-16),y+h),fill=color,width=2)
   for yy in range(y+16,y+h-16,14):
    self.d.line((x,yy,x,min(yy+8,y+h-16)),fill=color,width=2);self.d.line((x+w,yy,x+w,min(yy+8,y+h-16)),fill=color,width=2)
  self.svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="16" fill="{fill}" stroke="{color}" stroke-width="2" '+('stroke-dasharray="8 6"' if dash else '')+'/>')
  if t:self.text(x+18,y+15,t,size,RED if dash else INK)
 def arrow(self,x,y,x2,y2,label=''):
  self.d.line((x,y,x2,y2),fill='#738296',width=3)
  a=math.atan2(y2-y,x2-x); pts=[(x2,y2),(x2-13*math.cos(a-.5),y2-13*math.sin(a-.5)),(x2-13*math.cos(a+.5),y2-13*math.sin(a+.5))];self.d.polygon(pts,fill='#738296')
  self.svg.append(f'<path d="M{x} {y} L{x2} {y2}" stroke="#738296" stroke-width="2" fill="none" marker-end="url(#a)"/>')
  if label:
   lw=self.d.textlength(label,font=ImageFont.truetype(FONT,18))
   self.text(int((x+x2-lw)/2) if y==y2 else x+12,(y+y2)//2-34,label,18)
 def save(self,name):
  head=f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><defs><marker id="a" markerWidth="10" markerHeight="10" refX="9" refY="3" orient="auto"><path d="M0,0 L0,6 L9,3z" fill="#738296"/></marker></defs><rect width="100%" height="100%" fill="white"/><g font-family="Microsoft YaHei, sans-serif">'
  (EXP/(name+'.svg')).write_text(head+''.join(self.svg)+'</g></svg>',encoding='utf-8');self.im.save(EXP/(name+'.png'),dpi=(200,200)); panels.append((name,self))

features=[('F01','自然语言与 DSL 契约','M01','意图契约模块'),('F02','IDL / 发布订阅通信','M02','通信与协议 Adapter'),('F03','多设备建议与态势','M03','设备 Agent 与世界模型'),('F04','冲突消解与动态重规划','M04','决策与规划模块'),('F05','可解释路线与回放','M05','解释与观察模块'),('F06','策略评估与优化','M06','评估与策略模块')]
c=Canvas('01  功能架构图｜智通无阻 Z-Link','用户 → 使用端 → 模块 → 功能 → 特点；编号在服务清单、调用图和接口中复用')
for y,label,txt in [(160,'用户层','乘客 / 意图输入者     ·     实验操作者     ·     开发与验收人员'),(250,'使用端','React 演示控制台     |     HTTP API     |     PowerShell / Java 命令行')]:
 c.box(60,y,180,70,label,fill=PINK);c.box(270,y,1250,70,txt)
for i,(f,ft,m,mt) in enumerate(features):
 x=60+i*250;c.box(x,360,230,100,m+'\n'+mt,size=20);c.box(x,490,230,120,f+'\n'+ft,size=20);c.arrow(x+115,460,x+115,490)
c.box(60,650,1460,100,'核心操作展开：①输入意图 → ②生成契约 / 解析校验 → ③映射 IDL 与主题订阅\n④设备发布建议 → ⑤检测冲突并重规划 → ⑥输出路线、证据和评估',size=24)
c.box(60,790,1460,80,'特点：契约驱动订阅 · 多设备证据融合 · 风险 / 置信度解释 · baseline 对照 · 策略可优化')
c.box(60,900,1460,100,'边界：前端用于观察；runtime 演示包含 Coordinator 汇聚与固定数据。\n自主协同是核心设计方向，当前实现不能等同于已验证的去中心化实机自治。',fill='white',dash=True,size=23);c.save('01-function')
c=Canvas('02  技术架构图','按实际代码分层；单体 HTTP 入口 + 可独立运行的 Agent / 通信适配路径')
layers=[('T01 展示','React 18 / TypeScript / Vite 5 / Zustand / Axios','frontend/package.json'),('T02 接口','JDK HttpServer + Gson；FrontendApiServer → PlatformApiFacade','source/server · source/api'),('T03 契约','NLUProcessor / DSLGenerator / MissionDslModel；ANTLR 4.13.2','source/intent · source/nlu · Tailor.g4'),('T04 协同决策','AgentRuntime / WorldModel / ConflictResolver / RouteFeatureExtractor','source/agent · worldmodel · decision · planner'),('T05 通信','内存 VirtualDDSMessageBus | 本地 TCP LocalDDSBroker','source/dds · collaboration/runtime'),('T06 外部适配','RTI Connext DDS / IDL；ROS2 CLI / 自定义 msg；异构协议 Adapter','DDSManager · collaboration/ros2 · ros2_ws'),('T07 存储评估','内存 Map / List；JSON 配置；DSL / Java 输出文件；策略仿真','config · source/evaluation · source/policy')]
for i,(a,b,d) in enumerate(layers):
 y=155+i*105;c.box(60,y,220,85,a,fill=PINK,size=22);c.box(310,y,1210,85,b+'\n'+d,size=21)
 if i<6:c.arrow(900,y+85,900,y+105)
c.box(60,925,1460,90,'未验证：跨机器 DDS / ROS2 网络性能、真实无人机 / 车辆 SDK、硬件闭环。\n本地 TCP 兼容路径不代表 DDS 标准 QoS 的完整实现；桥接计划不等同于已发布。',fill='white',dash=True,size=22);c.save('02-technology')

api=ROOT/'source/server/FrontendApiServer.java'; src=api.read_text(encoding='utf-8'); routes=re.findall(r'createContext\("([^"]+)", withCors\(FrontendApiServer::(\w+)\)\)',src)
ids={p:f'A{i:02}' for i,(p,_) in enumerate(routes,1)}
groups=[['/api/nlu/parse','/api/agent/plan'],['/api/runtime/topics','/api/runtime/ros2/bridge-plan'],['/api/agent/devices','/api/agent/topics'],['/api/runtime/run','/api/agent/simulate'],['/api/agent/execute','/api/agent/report'],['/api/capability/action']]
c=Canvas('03  服务清单｜实际为模块清单','M 编号表示职责模块，不表示已拆分微服务；HTTP 入口统一为 FrontendApiServer')
for i,((f,ft,m,mt),ps) in enumerate(zip(features,groups)):
 y=165+i*125;c.box(60,y,210,105,m+' / '+f,fill=PINK);c.box(290,y,570,105,mt+'\n'+ft,size=23);c.box(880,y,640,105,'\n'.join(ids[p]+' '+p for p in ps),size=20)
c.box(60,940,1460,65,'内部接口：M01 createContract；M04 resolveEvidence / decide；M06 runExperiment。',fill='white',dash=True,size=22);c.save('03-modules')
c=Canvas('04  业务调用关系图','分开表示 HTTP 规划业务和本地 runtime 业务；两条路径不能画成同一次真实网络调用')
steps=[('浏览器 / CLI',ids['/api/agent/plan']+' POST /api/agent/plan'),('M01 / API 门面','generatePlan(text, missionId)'),('M03 / M04','evaluate + buildFullPlan'),('M05 返回观察','DSL / 路线 / 解释 / topicTopology')]
for i,(a,b) in enumerate(steps):
 y=170+i*105;c.box(60,y,400,80,a,size=24);c.box(510,y,1010,80,b,size=23)
 if i<3:c.arrow(260,y+80,260,y+105)
c.box(60,605,1460,80,ids['/api/runtime/run']+' POST /api/runtime/run → LocalRuntimeScenario.run(intervalMs, ticks)',fill=PINK,size=24)
for i,(a,b) in enumerate([('① Coordinator','runtime/intent/contract → 设备按契约解析订阅'),('② UAV / 自车 / peer','runtime/agent/status → Coordinator.handle → policy.decide'),('③ M04 冲突消解','ConflictResolver.resolveMessages → conflict/event → replanning/request'),('④ M05 / M06','decision/final + policy/evaluation → 返回 history / finalDecision')]):
 y=710+i*70;c.box(60,y,400,60,a,size=21);c.box(490,y,1030,60,b,size=21)
c.text(65,1000,'注意：此 runtime 使用内置任务文本；/api/runtime/run 不接收用户 text。',21,RED);c.save('04-calls')
c=Canvas('05  API 文档｜核心接口摘要','完整的 40 个注册接口、输入 / 输出字段与处理器源码摘录见 API.md；请求 / 响应为 JSON')
rows=[('/api/nlu/parse','POST','text:string 必填','intentSummary, confidence, entities（展示性摘要）'),('/api/agent/plan','POST','text:string 必填','missionId, structuredDsl, collaboration, platformPlan'),('/api/agent/execute','POST','missionId 必填；text 可选','执行仿真结果；含 runId 等，以实际响应为准'),('/api/runtime/run','POST','intervalMs=500 [50,5000]；ticks=6 [1,40]','history, agentStatuses, conflictEvents, finalDecision'),('/api/runtime/topics','GET','无','topics, idlFile, ok'),('/api/runtime/ros2/bridge-plan','POST','intervalMs=500；ticks=4','桥接计划与 finalDecision；不保证真实发布'),('/api/capability/action','POST','capabilityId；action / input / episodes 可选','mode, data；policy.rlTraining 为仿真训练'),('/api/agent/report','GET / POST','missionId 查询或 JSON（有条件分支）','ok, missionId, markdown')]
for i,(p,m,inp,res) in enumerate(rows):
 y=155+i*100;c.box(60,y,650,90,ids[p]+' '+m+' '+p+'\n输入：'+inp,size=19);c.box(735,y,785,90,'输出：'+res,size=20)
c.text(60,990,'公共错误：IllegalArgumentException → 400；其他异常 → 500；OPTIONS → 204。',21,RED);c.save('05-api')
c=Canvas('06  数据设计｜存储事实与概念实体关系','物理 ER：不适用。未发现关系数据库连接 / CREATE TABLE / 迁移脚本；下图不是物理表设计。')
c.box(60,160,1460,110,'D01 实际存储：MISSIONS / PLATFORM_PLANS（内存）；DeviceRegistry（ConcurrentHashMap）；\nMissionHistoryService（内存，最多 50 条）；broker history（内存）；config/*.json；DSL / Java 文件。',size=24)
for x,y,w,t in [(60,330,420,'E01 任务契约（概念）\nmission_id / task_type\ndsl_contract / time_limit_minutes'),(620,330,420,'E02 设备状态（概念）\nagent_id / role / route\nposition / speed / battery'),(60,590,420,'E03 冲突事件（概念）\nconflict_id / involved_agents\nroute / severity / explanation'),(620,590,420,'E04 路线决策（概念）\nheader / decision_owner\nfinal_route / fusion_reason')]:c.box(x,y,w,165,t,size=22)
c.arrow(480,405,620,405,'1 : N 协同');c.arrow(270,495,270,590,'0 : N 触发');c.arrow(830,495,830,590,'N : 1 证据');c.arrow(480,670,620,670,'0 : N 消解')
c.box(1120,330,400,425,'E05 消息头 / 包络\n\nIDL Header：\nmessage_id / source_id\nsample_sequence\n\nTCP RuntimeMessage：\ntype / topic / sourceId\ntimestamp / payload',size=22)
c.box(60,815,1460,170,'关系为业务语义推导，不是外键约束；各实体可携带 IDL Header。\nIDL 与 TCP JSON 包络有字段与命名差异，不能声明为同一物理 schema。\n若课程要求关系数据库：当前缺失，需另行设计并实施迁移，本次不虚构表。',fill='white',dash=True,size=24);c.save('06-data')
c=Canvas('07  项目工程结构','以职责说明目录；实现证据和源码行号见 FACTS.md')
tree=['root / 智通无阻 Z-Link','├─ frontend/        React 演示与实验观察','├─ source/server + api/        HTTP 入口与模块门面','├─ source/intent + nlu/        意图抽取、DSL 契约与转换','├─ source/dds + interfaces/        DDS 抽象、RTI 与生成类型','├─ source/collaboration/runtime + ros2/        本地 Agent / 桥接','├─ source/agent + worldmodel/        设备建议与态势','├─ source/decision + planner/        冲突消解与路线选择','├─ source/evaluation + policy + simulation/        实验与优化','├─ source/integration/        Java 测试与端到端验证','├─ idl/ + ros2_ws/src/urban_runtime_msgs/        消息模式','├─ config/ + test-fixtures/        配置与测试输入','└─ tools/ + docs/        PowerShell 验证脚本与文档']
c.box(60,165,1460,760,'\n'.join(tree),size=28);c.text(65,975,'交付目录仅 docs/course-assignment；已有业务代码改动未纳入本次制作。',23,RED);c.save('07-structure')
c=Canvas('08  编码规范与实现边界','依据 AGENTS.md；补充为课程建议的内容单独标注，避免把建议写成既有强制工具配置')
items=[('已有约束','自然语言 → DSL → IDL/DDS → Agent → 冲突消解 → 可解释路线。'),('决策约束','Dijkstra / Greedy 仅 baseline；不可用固定 if-else 冒充智能 Agent。'),('证据约束','标明实现、模拟、baseline、未验证；不可声称完成实机 RL/MARL。'),('测试约束','每次功能变更补核心行为测试；优先接口与闭环行为。'),('模块事实','Java package 按职责分层；Gson JSON；React / TypeScript。'),('课程建议','新增 Java 类用 PascalCase、方法 camelCase；沿用所在文件风格。'),('课程建议','异常给出可解释原因；避免硬编码评估结论；配置不得提交密钥。')]
for i,(a,b) in enumerate(items):
 y=165+i*108;c.box(60,y,240,85,a,fill=PINK);c.box(330,y,1190,85,b,size=23)
c.text(65,970,'未发现统一 formatter / lint 配置的证据；本作业不声称已有统一自动化规范。',22,RED);c.save('08-conventions')
c=Canvas('09  验收清单与能力状态','本次验证图文与证据一致性；业务基线列为后续复验命令，不把未运行测试写成通过')
items=['① 编号：F01–F06 ↔ M01–M06；A 编号按代码注册顺序唯一。','② 接口：所有图中 HTTP 地址均存在注册；方法、输入和返回字段可回查处理器。','③ 链路：区分 HTTP 规划 / 本地 TCP runtime / RTI DDS / ROS2 适配。','④ 数据：物理 ER 明确不适用；概念关系不冒充表、外键和持久化。','⑤ 决策：保留冲突证据、拒绝原因、重规划标志与路线解释。','⑥ 优化：启发式优化与表格 Q-learning 仿真原型；实机 MARL 未验证。','⑦ 导出：9 个分图 SVG + PNG；总图 SVG + PNG；源脚本可重新生成。','⑧ 业务复验：tools/test_baseline.ps1；frontend 下 npm run build。','⑨ 硬件验收：跨机网络、真实 SDK、传感器、急停与接管需补充验证。']
for i,t in enumerate(items):c.box(60,160+i*87,1460,70,t,fill='white' if i%2 else BLUE,size=23)
c.save('09-acceptance')

# Overview preserves teacher's vertical sequence; engineering notes occupy the right column.
overview=Image.new('RGB',(3200,6600),'#edf1f6'); parts=[]
for i,(name,can) in enumerate(panels):
 x=0 if i<6 else 1600; y=i*1100 if i<6 else (i-6)*1100
 overview.paste(can.im,(x,y)); inner=''.join(can.svg);parts.append(f'<g transform="translate({x},{y})">{inner}</g>')
overview.save(EXP/'00-overview.png',dpi=(200,200))
(EXP/'00-overview.svg').write_text('<svg xmlns="http://www.w3.org/2000/svg" width="3200" height="6600" viewBox="0 0 3200 6600"><defs><marker id="a" markerWidth="10" markerHeight="10" refX="9" refY="3" orient="auto"><path d="M0,0 L0,6 L9,3z" fill="#738296"/></marker></defs><rect width="100%" height="100%" fill="white"/><g font-family="Microsoft YaHei, sans-serif">'+''.join(parts)+'</g></svg>',encoding='utf-8')

# Full API evidence: retain exact handler snippets so conditional contracts stay reviewable.
doc=['# API 文档（源码核对版）','默认地址 `http://localhost:8080`；端口可由启动参数修改。请求与响应为 `application/json`，GET 参数在查询串中。','以下字段由处理器静态提取，属于可见字段索引，嵌套 Map 的完整结构以附带处理器及被调用类为准。未对运行时作在线验证。','公共包装：OPTIONS 204；参数异常 400；其他异常 500。鉴权为本地演示逻辑，不能视为生产安全鉴权。']
records=[]
for p,handler in routes:
 match=re.search(r'private static void '+handler+r'\(HttpExchange exchange\).*?\{',src); start=match.start(); end=src.find('\n    private static ',match.end()); chunk=src[start:end if end!=-1 else len(src)]; line=src[:start].count('\n')+1
 methods=re.findall(r'requireMethod\(exchange, "(\w+)"\)',chunk)
 if handler=='agentReport':methods=['GET','POST（missionId 分支限制）']
 inputs=list(dict.fromkeys(re.findall(r'(?:requiredString\(body, |body\.(?:has|get)\()"([^"]+)"',chunk)))
 if 'requestText(exchange)' in chunk:inputs.insert(0,'text（requestText 必填；simulate 有默认回退）')
 queries=re.findall(r'(?:getOrDefault|get)\("([^"]+)"',chunk) if 'queryParams' in chunk else []
 outputs=list(dict.fromkeys(re.findall(r'response\.put\("([^"]+)"',chunk)))
 doc += [f'\n## {ids[p]} {p}',f'- 请求方式：{", ".join(methods) or "未见显式 requireMethod；见源码"}。请求类型：'+('JSON body' if 'POST' in methods else '查询参数 / 无请求体')+'；响应类型：JSON。',f'- 输入字段：{", ".join(inputs+queries) or "无直接字段；详见源码调用"}。',f'- 输出字段：{", ".join(outputs) or "委托模块返回或 actionResult；见处理器"}。',f'- 证据：`source/server/FrontendApiServer.java:{line}`。', '```java',chunk.rstrip(),'```']
 records.append({'id':ids[p],'path':p,'handler':handler,'line':line,'methods':methods,'inputs':inputs,'outputs':outputs})
(OUT/'API.md').write_text('\n\n'.join(doc),encoding='utf-8')
(OUT/'source/api-index.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')

facts=[('HTTP 注册与内存任务存储','source/server/FrontendApiServer.java','private static final List'),('契约生成','source/intent/IntentContractService.java','public IntentContract createContract'),('IDL 类型','idl/urban_intent_collaboration.idl','struct RuntimeIntentContract'),('真实 RTI 实现依赖','source/dds/DDSManager.java','import com.rti.dds.domain'),('内存消息总线','source/dds/VirtualDDSMessageBus.java','class VirtualDDSMessageBus'),('TCP broker 与主题','source/collaboration/runtime/LocalDDSBroker.java','class LocalDDSBroker'),('runtime 固定任务与评估值','source/collaboration/runtime/CoordinatorAgent.java','private void evaluate'),('演示证据中固定风险参数','source/collaboration/runtime/RuntimeCoordinationPolicy.java','boolean occupancyConflict'),('可配置冲突消解','source/decision/ConflictResolver.java','resolveEvidence(List'),('内存设备','source/agent/DeviceRegistry.java','ConcurrentHashMap<String, DeviceRecord> devices'),('内存历史上限','source/agent/MissionHistoryService.java','maxRecords = 50'),('文件输出','source/nlu/NLToDSLToJavaPipeline.java','DSL_OUTPUT_DIR'),('小规模 Q-learning 仿真训练代码','source/policy/RouteTrainingService.java','public Map<String, Object> runExperiment'),('路线解释与 LLM 辅助边界','source/agent/CollaborationDecisionEngine.java','llmRole'),('ROS2 适配','source/collaboration/ros2/Ros2DdsAdapter.java','class Ros2DdsAdapter')]
fd=['# 事实核对与证据','核对对象为本地工作区快照，包含用户已有未提交改动；日期 2026-11-04。证据为静态阅读，不等于运行通过。','| 事实 | 文件:行号 | 原文锚点 |','|---|---|---|']
for label,path,needle in facts:
 lines=(ROOT/path).read_text(encoding='utf-8').splitlines(); n=next(i+1 for i,t in enumerate(lines) if needle in t);fd.append(f'|{label}|[{path}:{n}](../../{path}#L{n})|`{needle}`|')
fd+=['\n未发现 JDBC / CREATE TABLE 的代码；因此不提供虚构物理 ER。概念实体来自 IDL 定义，关系为业务推导，不表示实际外键。','README 与 DEVELOPMENT 对 RL 描述存在版本差异：以 RouteTrainingService 代码为准，可确认仿真训练原型存在；本次未运行训练，不能声称获得训练效果，更不能声称实机 MARL。','/api/nlu/parse 是展示性摘要，confidence 使用文本长度规则；不能将该接口标注为完整 NLU 模型推理。/api/agent/plan 才调用规划门面及原流水线，并可能回退。','CoordinatorAgent 的 baseline 风险值为常量；作业不将这些值作为真实测量结果。runtime 当前最终决策一次性锁定，不能据此声称持续实机自主重规划已验证。']
(OUT/'FACTS.md').write_text('\n'.join(fd),encoding='utf-8')
import csv
with (OUT/'MODULES.csv').open('w',encoding='utf-8-sig',newline='') as stream:
 writer=csv.writer(stream);writer.writerow(['服务/模块编号','功能编号','模块名称','功能描述','涉及HTTP接口','内部接口/说明'])
 for (f,ft,m,mt),ps in zip(features,groups):
  writer.writerow([m,f,mt,ft,'; '.join(ids[p]+' '+p for p in ps),'职责映射；不是独立微服务；部分行为经门面/编排器间接调用'])
schema=(ROOT/'idl/urban_intent_collaboration.idl').read_text(encoding='utf-8')
(OUT/'DATA.md').write_text('# 数据设计补充\n\n## 物理存储\n\n没有实际关系数据库表，物理 ER 不适用。内存实体重启不保证保留，任务历史仅保留最多 50 条。config JSON 与 DSL/Java 产物是文件，不是关系表。代码证据见 FACTS.md。\n\n## 概念关系\n\n任务契约与参与设备为 1:N 业务关系；设备状态产生冲突事件，冲突消解形成路线决策。图中基数是概念建模，不代表代码中有外键或强制约束。IDL Header、TCP RuntimeMessage 与 JSON 计划对象分别建模，不混为物理 schema。\n\n## 实际 IDL 字段快照\n\n以下保留源码的字段名、类型和长度上限，便于追溯实体属性；不是 SQL 建表语句。来源：idl/urban_intent_collaboration.idl。\n\n```idl\n'+schema+'\n```\n',encoding='utf-8')
readme=['# 智通无阻 Z-Link｜课程作业','按老师示例组织为功能 → 技术 → 服务（模块）→ 调用 → 接口 → 数据；右侧补充工程结构、编码规范和验收清单。','## 阅读入口','- [高清总图](exports/00-overview.png) / [可编辑总图 SVG](exports/00-overview.svg)','- [事实与代码行号](FACTS.md)','- [完整 API 文档](API.md)','SVG 可用 Inkscape / Illustrator 或浏览器打开；各框、文本、箭头均可编辑。PNG 分图 1600×1100，总图 3200×6600。总图适合定位，阅读细节请打开分图。','## 分图']
for name,_ in panels:readme.append(f'- [{name} PNG](exports/{name}.png) / [SVG](exports/{name}.svg)')
readme+=['## 重建与验收','在项目根目录执行 `python docs/course-assignment/source/build_assignment.py`。依赖 Python + Pillow 和 Windows 微软雅黑字体。','文档制作没有修改业务功能，因此未新增或运行业务测试。生成器校验全部注册接口、模块映射与 XML 完整性；业务复验命令：`powershell -NoProfile -ExecutionPolicy Bypass -File tools/test_baseline.ps1`，前端在 frontend 下执行 `npm run build`。','物理数据库缺失、实机验证缺失均已显式标注。图中 API 摘要不是完整的 OpenAPI schema，完整源码合同在 API.md 中。']
(OUT/'README.md').write_text('\n\n'.join(readme),encoding='utf-8')

# Artifact checks do not execute or modify business code.
import xml.etree.ElementTree as ET
assert len(routes)==40, len(routes)
assert len(set(ids.values()))==len(routes)
assert all(p in ids for ps in groups for p in ps)
assert len(features)==6
for f in EXP.glob('*.svg'):ET.parse(f)
for f in EXP.glob('*.png'):
 with Image.open(f) as im:im.verify()
(OUT/'VALIDATION.md').write_text('# 交付检查\n\n通过：40 个 HTTP 注册接口已收录；A 编号唯一；6 对功能/模块编号；图中接口均已注册；10 个 SVG 可解析；10 个 PNG 可解码。\n\n未执行：业务测试、在线接口调用、真实 DDS / ROS2 / 硬件验证。\n',encoding='utf-8')
print('Generated 9 panels + overview; 40 API entries; checks passed.')
