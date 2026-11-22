# 智通无阻（Z-Link）

面向无人设备的自然语言意图驱动协同系统。

本项目不是普通 Web App，也不是中心化远程调度平台。前端只用于演示和实验可视化，核心在后端协同链路：

```text
自然语言意图
-> DSL 任务契约
-> IDL/DDS 或 ROS2 发布订阅
-> 多设备 Agent 自主协同
-> 冲突检测与消解
-> 动态重规划
-> 可解释路线决策
-> 策略评估
```

## 已完成能力

- 自然语言意图解析与 DSL 任务契约生成；
- 本地 DDS-compatible 发布订阅运行时；
- ROS2 outbound、inbound 和双向闭环；
- `urban_runtime_msgs` ROS2 自定义消息包；
- UAV、自车、peer car、Coordinator 四类运行时 Agent；
- DJI 风格、ROS2-DDS 风格、第三方私有 JSON 风格协议 Adapter；
- 外部设备原生报文到统一 `RuntimeAgentStatus` 的归一化；
- 路线占用冲突检测、动态重规划、最终路线决策；
- Dijkstra / Greedy baseline 与协同策略对比；
- 场景库、策略评估、启发式策略优化；
- 小规模表格 Q-learning 原型和 RL/MARL 接口预留；
- 后端 API、最小前端演示、完整测试基线。

## 重要边界

当前系统已经适合在电脑上验证“无人机、车辆、peer car 的协同通信和决策闭环”。但它还不是可以直接上真实车辆或无人机的安全控制系统。

真实部署前仍需要：

- 真实无人机 SDK；
- 真实车辆 CAN/V2X/车控接口；
- 真实 DDS 域或 ROS2 网络环境压力测试；
- 认证、授权、签名、审计；
- 安全冗余、急停、人工接管；
- 真实传感器和硬件在环验证。

## 常用命令

日常启动只需双击根目录的 `run.bat`，它会启动前后端、Nacos、Sentinel 和 SkyWalking。内部启动逻辑位于 `tools/start_platform.ps1`。单项检查、DSL 实验及单独重启入口统一收在 `tools/manual/`，日常无需逐个运行。

双击 `run.bat` 启动网页及后端服务。默认网页地址为 `http://127.0.0.1:5173`，端口占用时以启动窗口和 `artifacts/frontend-logs/deployment.json` 为准。

六个核心模块为意图契约、通信适配、设备态势、冲突规划、解释观测和评估优化；另有入口、导航和仿真服务。服务治理与观测控制台：

- Nacos：`http://127.0.0.1:8848/nacos/`。
- Sentinel：`http://127.0.0.1:8070/`。
- SkyWalking：`http://127.0.0.1:8088/`。

运行时使用 `runtime/jdk`、`runtime/node`、`lib` 和前端依赖；Nacos 默认安装在同级 `nacos-local`，观测组件默认安装在同级 `zlink-observability`。保留这些依赖及本地配置，才能继续免安装启动。地图配置位于 `frontend/amap.config.json`，不要提交密钥。

`data/scenes`、`frontend/public/beibei-osm.json` 是仿真所需道路数据，`test-fixtures` 和前端测试夹具是测试数据。`artifacts` 内的服务日志、部署信息和解释归档由运行过程生成，不属于项目源代码；服务运行时应保留。

运行完整本地闭环：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\run_full_closed_loop_demo.ps1 -TimeoutMs 5000
```

运行 ROS2 双向 dry-run：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\run_ros2_bidirectional_closed_loop.ps1 -TimeoutMs 5000 -DryRun
```

运行外部 ROS2 双终端 Demo：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\run_ros2_external_bidirectional_runtime.ps1 -TimeoutMs 120000
```

另一个终端发布外部设备状态：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\ros2_publish_external_fleet_status.ps1
```

运行完整测试：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\test_baseline.ps1
```

## 文档入口

- `docs/full-closed-loop-demo.md`
- `docs/ros2-bidirectional-closed-loop.md`
- `docs/ros2-custom-inbound.md`
- `docs/ros2-external-two-terminal-demo.md`
- `docs/local-runtime-collaboration.md`

## 完整实例与协议映射

参见 [完整任务实例与字段映射](docs/golden-instance-and-field-mapping.md)，运行 `tools/run_golden_instance_demo.ps1` 生成可核验的四协议 IDL 实例证据。

## 通信因果对照实验

参见 [消息如何改变自车决策](docs/communication-causality-experiment.md)。支持正常、阻断和延迟投递的同条件对照，追溯实际消息、设备局部认知、候选评分与执行回执。

## 校园局部认知与通信因果验证

校园场景现已使用实际接收观测和本地感知规划路线。参见 [校园道路消息因果验证](docs/campus-local-causality.md)：同一张校园地图比较正常、阻断和延迟投递，核查认知、候选路线和执行回执。

## 老师要求的独立交付材料

运行 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/prepare_teacher_delivery.ps1`，在 `artifacts/teacher-delivery` 生成完整任务和四台设备的统一IDL消息、四协议映射表、5W与动作说明及六组测试日志。本入口不启动仿真或网页。
