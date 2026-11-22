# 完整任务实例与字段映射

本交付位于“自然语言 → DSL 契约 → IDL/DDS → 设备 Agent”链路。结构化动作描述任务意图，设备仍通过现有协同、冲突消解和动态重规划模块决定执行方案；本次没有新增强化学习或声称完成真实设备认证。

运行 `powershell -ExecutionPolicy Bypass -File tools/run_golden_instance_demo.ps1`，输出 `artifacts/golden-instance-evidence.json`。其中包含一个任务、四个设备的原生报文、归一消息、完整 `urban::RuntimeAgentStatus` IDL JSON 表示以及恢复的原生报文。输入为 `test-fixtures/golden_mission_instance.json`。这是一份可复现实验实例；真实 DDS 使用现有 ROS 2 桥接流程，不能把本地兼容总线测试等同于硬件互操作认证。

## BML 5W

借鉴其思想，不照搬 BML 格式。who 为参与设备，what 为任务类别及 `deviceActions`，where 为起终点，when 为相对分钟数与 `deadlineIso8601`，why 为优先级和安全偏好。每个动作保存 actor、action、target、deadlineIso8601、sourceClause 和 requiresClarification。支持 RECONNOITER、TRANSPORT、YIELD、NAVIGATE；未知动作保留 UNRESOLVED 并标记需澄清，不能当作已理解。

相对时限从契约生成时间计算；带时区 ISO 8601 时间按绝对截止时间处理，拒绝已经过期的截止时间。未指定时限沿用既有任务默认值。契约 JSON、DSL 预览、本地契约主题及 ROS 2 RuntimeIntentContract 均携带新增信息。修改 ROS 2 消息后须重新构建接口包。

## 字段映射表

| 统一字段 / IDL 字段 | DJI 风格 | ROS 2 风格 | 私有 JSON | AEP84 子集 |
|---|---|---|---|---|
| agentId / agent_id | uavId | node | vendor_payload.agentId | vehicleId |
| role / role | UAV | role，默认 EGO_CAR | vendor_payload.role | vehicleType 归一 |
| protocol / protocol | DJI-STYLE | ROS2-DDS | GENERIC-PRIVATE-JSON | AEP84-STANAG4586 |
| route / route | activeRoute | route_id | vendor_payload.route | activeRoute |
| x,y,z / position_x_m,position_y_m,position_z_m | position.x,y,z | pose.x,y,z | vendor_payload.x,y,z | position.lat,lon,alt_m，IDL 输出投影为米 |
| speed / speed_mps | speedMps | speed_mps | vendor_payload.speed | speedMps |
| battery / battery_pct | batteryPercent | battery_percent | vendor_payload.battery | batteryPercent |
| rateHz / publish_rate_hz | sampleRateHz | rate_hz | vendor_payload.rateHz | publishRateHz |
| missionStatus / mission_status | flightMode | mission_status，默认 EXECUTING | vendor_payload.missionStatus | missionStatus |
| timestamp / header.timestamp_iso8601 | 接收时间 | stamp | vendor_payload.timestamp | 接收时间 |
| messageType / message_type | 未提供 | 未提供 | vendor_payload.messageType | messageType |
| messageInstanceId / message_instance_id | 未提供 | 未提供 | vendor_payload.messageInstanceId | messageInstanceId |
| streamId / stream_id | 未提供 | 未提供 | vendor_payload.streamId | streamId |
| ackRequired / ack_required | 未提供 | 未提供 | vendor_payload.ackRequired | ackRequired |
| validTimeMs / valid_time_ms | 未提供 | 未提供 | vendor_payload.validTimeMs | validTimeMs |
| latencyMs / latency_ms | 未提供 | 未提供 | vendor_payload.latencyMs | latencyMs |
| checksum / checksum | 未提供 | 未提供 | vendor_payload.checksum | checksum |
| linkId / link_id | 未提供 | 未提供 | vendor_payload.linkId | 未提供 |

IDL header 的 message_id 为设备 ID 加序号，source_id 为设备 ID，target_id 为 ALL，sample_sequence 为发布序号。未提供的协议元数据以 UNAVAILABLE、0、false 表示；这些是缺省值，不是设备实测值。timestamp 缺失时入口使用接收时间。旧 DJI 模型将任务状态映射为 MISSION，不能声称其 EXECUTING 状态可无损恢复。原始报文保留在证据包中。

实验坐标系为 ENU:29.56,106.55,0；DJI、ROS 2 和私有 JSON 样例使用本地米坐标。AEP84 中间态保留纬经度，IDL 输出使用地球半径 6378137 m 的局部等距近似投影，z 沿用样例高度。此近似供局部实验，真实设备部署必须显式统一坐标基准及高度基准。

## 验证

StructuredMissionContractTest 验证逐设备动作、相对/绝对截止时间、过期拒绝和 DSL 预览；GoldenIdlEvidenceTest 直接读取原生 fixture，验证四类协议核心字段往返及 IDL 全字段和 Header；原 GoldenInstanceRoundTripTest、BmlFiveWContractTest、Aep84ProtocolAdapterTest 继续保留。全量入口为 tools/test_baseline.ps1。

往返验证针对适配器支持的字段，不代表所有厂商扩展字段、校验和计算、线协议编码均无损。AEP84 校验和缺失时仍使用既有占位值，DJI 为风格模拟，真实接入需按设备协议补充认证验证。

## Windows PowerShell 中文输出

测试入口自动统一 UTF-8 控制台解码、Java 标准输出/错误输出和 PowerShell 日志写入编码。中文回归验证运行 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/test_utf8_output.ps1`。

手动查看 UTF-8 文件时使用 `Get-Content -Encoding UTF8 artifacts/completion-baseline.log`。自行重定向到文件时使用 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/test_baseline.ps1 2>&1 | Out-File -Encoding utf8 artifacts/completion-baseline.log`。旧日志若已经含有替换字符，需要重新运行测试生成，切换阅读编码无法恢复丢失字符。

补强说明：完整实例现为每个设备状态关联 missionId 与 taskAction，并标明单位及默认协议字段；IDL 校验增加类型、取值范围和字符串长度检查，缺失核心遥测字段将被拒绝。动作解析增加按设备分段与路侧广播。校园通信闭环见 campus-local-causality.md。
