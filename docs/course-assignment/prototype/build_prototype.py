from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import xml.etree.ElementTree as ET
import html, math

OUT=Path(__file__).resolve().parent
W,H=2400,2900
im=Image.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
font='C:/Windows/Fonts/msyh.ttc'
svg=[]; cells=[]; counter=1
def text(x,y,t,size=24,color='#253142'):
 for i,line in enumerate(t.split('\n')):
  yy=y+i*(size+10);d.text((x,yy),line,font=ImageFont.truetype(font,size),fill=color)
  svg.append(f'<text x="{x}" y="{yy+size}" font-size="{size}" fill="{color}">{html.escape(line)}</text>')
def box(x,y,w,h,t='',pink=False,red=False,size=23):
 global counter
 fill='#fce4e6' if pink else '#ffffff';stroke='#be5660' if red else '#7f8b98'
 d.rounded_rectangle((x,y,x+w,y+h),14,fill=fill,outline=None if red else stroke,width=2)
 if red:
  for xx in range(x+10,x+w-10,16):
   for yy in [y,y+h]:d.line((xx,yy,min(xx+9,x+w-10),yy),fill=stroke,width=2)
  for yy in range(y+10,y+h-10,16):
   for xx in [x,x+w]:d.line((xx,yy,xx,min(yy+9,y+h-10)),fill=stroke,width=2)
 svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="14" fill="{fill}" stroke="{stroke}" stroke-width="2" '+('stroke-dasharray="9 7"' if red else '')+'/>')
 if t:text(x+16,y+13,t,size,stroke if red else '#253142')
 cells.append({'id':str(counter),'value':t,'style':f'rounded=1;whiteSpace=wrap;html=0;align=left;verticalAlign=top;spacing=14;fontFamily=Microsoft YaHei;fontSize={size};fillColor={fill};strokeColor={stroke};'+('dashed=1;dashPattern=9 7;fontColor=#be5660;' if red else ''),'x':x,'y':y,'w':w,'h':h});counter+=1
 return counter-1
def arrow(x,y,x2,y2,label=''):
 global counter
 d.line((x,y,x2,y2),fill='#768291',width=2);a=math.atan2(y2-y,x2-x)
 d.polygon([(x2,y2),(x2-12*math.cos(a-.5),y2-12*math.sin(a-.5)),(x2-12*math.cos(a+.5),y2-12*math.sin(a+.5))],fill='#768291')
 svg.append(f'<path d="M{x} {y}L{x2} {y2}" fill="none" stroke="#768291" stroke-width="2" marker-end="url(#a)"/>')
 cells.append({'id':str(counter),'value':label,'edge':True,'x':x,'y':y,'x2':x2,'y2':y2});counter+=1
 if label:text((x+x2)//2+6,(y+y2)//2-28,label,18)
def section(y,h,num,name):
 box(45,y,210,h,num+'\n'+name,pink=True,size=27);box(280,y,1390,h)

text(45,28,'智通无阻 Z-Link｜系统设计总图 · 临摹原型',38)
text(45,85,'参照老师示例：分层 · 嵌套圆角框 · 连线 · 一致编号 · 红色虚线注释',23,'#7a8590')
box(1740,35,610,110,'画法：先画灰色大框，再放粉色层名，\n最后填白色模块、箭头与红色注释。',red=True,size=22)

section(150,640,'01','功能架构图')
for y,label,items in [(175,'用户层',['乘客 / 出行用户','开发与实验人员']),(265,'使用端',['车载交互界面','工程验证入口'])]:
 box(305,y,160,65,label,pink=True)
 for i,t in enumerate(items):box(495+i*565,y,535,65,t)
box(305,355,160,65,'模块层',pink=True)
for i,t in enumerate(['行程导航','协同感知','行程记录','设置与工具']):box(495+i*285,355,265,65,t,size=23)
box(305,445,160,80,'功能层',pink=True)
funcs=[('F01','意图 / DSL'),('F02','IDL / DDS'),('F03','设备建议'),('F04','冲突 / 重规划'),('F05','路线解释'),('F06','评估 / 优化')]
for i,(f,t) in enumerate(funcs):box(495+i*190,445,174,80,f+'\n'+t,size=19)
box(305,550,1335,110,'核心操作：①说出出行需求 → ②生成 DSL 契约 → ③映射 IDL / 发布订阅\n④设备 Agent 提供建议 → ⑤冲突消解与重规划 → ⑥解释路线并评估',size=24)
box(305,685,740,75,'特点：自然语言交互 · 协同证据 · 可解释路线',size=22)
box(1075,685,565,75,'前端服务于出行；通信和决策在后端。',red=True,size=21)

section(820,420,'02','技术架构图')
layers=[('展示层','React 18 · TypeScript · Vite · Zustand · Axios'),('接口层','JDK HttpServer · Gson · PlatformApiFacade'),('契约 / 决策层','NLU / DSL · Agent · WorldModel · ConflictResolver · Planner'),('通信层','内存消息总线 / TCP broker；RTI DDS；ROS2 Adapter'),('存储 / 评估层','内存 Map / List · JSON / DSL 文件 · 策略仿真与评估')]
for i,(a,b) in enumerate(layers):
 y=840+i*76;box(305,y,225,58,a,pink=True,size=21);box(560,y,1080,58,b,size=22)
 if i<4:arrow(1090,y+58,1090,y+76)

section(1270,380,'03','服务 / 模块清单')
text(310,1285,'模块编号     功能编号      职责                         涉及实际 HTTP 接口',23)
rows=[('M01','F01','意图与契约','POST /api/agent/plan'),('M02','F02','通信与协议适配','GET /api/runtime/topics'),('M03','F03','设备建议与态势','GET /api/agent/devices'),('M04','F04','消解与路线规划','POST /api/agent/plan；/api/runtime/run'),('M05','F05','解释与执行观察','POST /api/agent/execute'),('M06','F06','策略评估与优化','POST /api/capability/action')]
for i,(m,f,r,p) in enumerate(rows):
 y=1330+i*43
 box(305,y,130,37,m,size=18);box(450,y,130,37,f,size=18);box(595,y,320,37,r,size=18);box(930,y,710,37,p,size=18)
text(310,1605,'以上是单体后端中的职责模块，不是六个独立微服务。',22,'#be5660')

section(1680,350,'04','业务调用关系图')
text(305,1695,'业务 A：用户规划路线（HTTP 请求，内部为 Java 方法调用）',23)
for i,t in enumerate(['车载界面\n输入出行意图','HTTP Server\n/api/agent/plan','API 门面\ngeneratePlan','协同 / 决策模块\nevaluate / buildFullPlan']):
 x=305+i*337;box(x,1740,310,85,t,size=21)
 if i<3:arrow(x+310,1782,x+337,1782)
box(305,1850,1335,60,'返回：DSL 契约 · 发布订阅映射 · 设备建议 · 冲突依据 · 最终路线 → 车载界面展示',size=21)
text(305,1930,'业务 B：/api/runtime/run → 内置任务 → TCP 发布订阅 → 设备状态 → 冲突 / 重规划 → 决策',21)
text(305,1975,'业务 A 与 B 分开画；HTTP 生成方案不等于真实设备已经执行。',21,'#be5660')

section(2060,300,'05','API 文档')
box(305,2080,780,250,'示例：路线规划接口\n地址：/api/agent/plan\n输入：{ "text": "去医院，优先安全" }\n输出：missionId / structuredDsl / collaboration / platformPlan\n方式：POST；请求类型：application/json',size=22)
box(1110,2080,530,250,'每个接口按同一格式补齐：\n① 地址\n② 输入（必填 / 可选、类型）\n③ 输出（字段 / 含义）\n④ 方法与请求类型\n完整清单见项目 API.md',red=True,size=21)

section(2390,430,'06','数据设计')
box(305,2410,1335,75,'物理数据库：未发现关系数据库表；当前为内存集合与文件存储。物理 ER 不适用。',red=True,size=22)
for x,y,t in [(315,2520,'任务契约\nmission_id / dsl_contract'),(800,2520,'设备状态\nagent_id / role / route'),(315,2680,'冲突事件\nconflict_id / involved_agents'),(800,2680,'路线决策\nfinal_route / fusion_reason')]:box(x,y,410,100,t,size=22)
arrow(725,2570,800,2570);arrow(520,2620,520,2680);arrow(1000,2620,1000,2680);arrow(725,2730,800,2730)
box(1245,2520,395,260,'概念实体关系图\n\n箭头表示业务联系，\n不表示已有外键或表。\n\n字段以 IDL 与实际\nJava / JSON 对象为准。',red=True,size=21)

box(1740,180,610,520,'07  项目工程结构',pink=True,size=27)
text(1760,250,'frontend/\n  行程导航 / 协同感知 / 行程记录\nsource/intent + nlu/\n  自然语言与 DSL 契约\nsource/agent + worldmodel/\n  设备建议与态势\nsource/decision + planner/\n  冲突消解与路线规划\nsource/dds + collaboration/\n  DDS / TCP / ROS2\nsource/policy + evaluation/\n  策略与实验评估',22)
box(1740,740,610,370,'08  编码规范',pink=True,size=27)
text(1760,810,'① 按模块职责组织代码\n② 接口输入输出保持一致\n③ 功能变更补核心行为测试\n④ Dijkstra / Greedy 仅为 baseline\n⑤ 决策须提供证据与解释\n⑥ 仿真与真实接入分别标注\n⑦ 不声称完成实机 RL / MARL',23)
box(1740,1150,610,440,'09  验收清单',pink=True,size=27)
text(1760,1220,'□ 意图可生成 DSL 契约\n□ IDL / 主题对应可核对\n□ 多设备建议可观察\n□ 冲突、拒绝原因可追溯\n□ 重规划触发有证据\n□ 路线说明与方案一致\n□ baseline / 策略评估可比较\n□ 前端测试与构建通过\n□ 真实设备接入另行验证',23)
box(1740,1640,610,335,'红色虚线注释的重点\n\n本地 runtime = TCP 兼容发布订阅。\nRTI DDS / ROS2 是另行验证的路径。\n地图不可用时为路线示意。\n行程预览目前是后端执行仿真。\n数据库表缺失，不虚构物理 ER。',red=True,size=22)
box(1740,2030,610,300,'临摹时保持这些规则\n\n层名用粉色，内容用白色。\n同层方框等高、等距、对齐。\n同一功能始终用相同 F 编号。\n同一模块始终用相同 M 编号。\n总图看结构，分图看文字细节。',red=True,size=22)
text(1745,2410,'总标题建议\n\n智通无阻（Z-Link）\n面向无人设备的自然语言\n意图驱动协同系统\n\n系统设计与实现总图',27)
text(45,2850,'原型用于临摹布局；具体接口字段与实现证据请同时参考 API.md 和 FACTS.md。',22,'#7a8590')

im.save(OUT/'zlink-teacher-style-prototype.png',dpi=(200,200))
(OUT/'zlink-teacher-style-prototype.svg').write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><defs><marker id="a" markerWidth="10" markerHeight="10" refX="9" refY="3" orient="auto"><path d="M0,0 L0,6 L9,3z" fill="#768291"/></marker></defs><rect width="100%" height="100%" fill="white"/><g font-family="Microsoft YaHei,sans-serif">'+''.join(svg)+'</g></svg>',encoding='utf-8')
mx=ET.Element('mxfile',host='app.diagrams.net');dia=ET.SubElement(mx,'diagram',name='系统设计总图');model=ET.SubElement(dia,'mxGraphModel',page='1',pageWidth=str(W),pageHeight=str(H));root=ET.SubElement(model,'root');ET.SubElement(root,'mxCell',id='0');ET.SubElement(root,'mxCell',id='root',parent='0')
for item in cells:
 if item.get('edge'):
  cell=ET.SubElement(root,'mxCell',id='n'+item['id'],value=item['value'],edge='1',parent='root',style='endArrow=classic;html=0;strokeColor=#768291;');geo=ET.SubElement(cell,'mxGeometry',relative='1',attrib={'as':'geometry'});ET.SubElement(geo,'mxPoint',x=str(item['x']),y=str(item['y']),attrib={'as':'sourcePoint'});ET.SubElement(geo,'mxPoint',x=str(item['x2']),y=str(item['y2']),attrib={'as':'targetPoint'})
 else:
  cell=ET.SubElement(root,'mxCell',id='n'+item['id'],value=item['value'],style=item['style'],vertex='1',parent='root');ET.SubElement(cell,'mxGeometry',x=str(item['x']),y=str(item['y']),width=str(item['w']),height=str(item['h']),attrib={'as':'geometry'})
# Add standalone text as editable labels, including section content and headings.
for i,line in enumerate(svg):
 if line.startswith('<text '):
  e=ET.fromstring(line);size=int(e.attrib['font-size']);cell=ET.SubElement(root,'mxCell',id='t'+str(i),value=e.text or '',style=f'text;html=0;align=left;verticalAlign=top;fontFamily=Microsoft YaHei;fontSize={size};fontColor={e.attrib["fill"]};',vertex='1',parent='root');ET.SubElement(cell,'mxGeometry',x=e.attrib['x'],y=str(int(e.attrib['y'])-size),width=str(W-int(e.attrib['x'])-15),height=str(size+10),attrib={'as':'geometry'})
# Shape labels are represented by standalone text; avoid duplicate labels.
for cell in root.findall('mxCell'):
 if cell.get('id','').startswith('n') and cell.get('vertex')=='1':cell.set('value','')
ET.ElementTree(mx).write(OUT/'zlink-teacher-style-prototype.drawio',encoding='utf-8',xml_declaration=True)
ET.parse(OUT/'zlink-teacher-style-prototype.drawio');ET.parse(OUT/'zlink-teacher-style-prototype.svg')
print('Created PNG, SVG and native editable draw.io prototype.')
