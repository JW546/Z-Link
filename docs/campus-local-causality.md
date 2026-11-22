# 校园道路上的消息因果验证

本次将局部认知机制接入现有 beibei-district 校园场景，不再以独立三路线示意图代替校园验证。自然语言契约、消息总线、路线评估、冲突消解、设备运动和执行回执复用校园仿真服务。历史非地理独立示例仍保留各自原模型。

## 启动和演示

项目根目录的两个 PowerShell 窗口分别运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/run_causality_preview.ps1 -Service api
powershell -NoProfile -ExecutionPolicy Bypass -File tools/run_causality_preview.ps1 -Service frontend
```

访问 http://127.0.0.1:5174/simulation ，点击“运行三组校园对照”。默认任务为从西南大学到吾悦广场，延迟3步，观察12步。

默认结果：正常组 Tick 1 从 route_A_main_road 改为 route_C_elevated_detour；阻断组 Tick 1 保持原路线，在观察窗口内未改道；延迟组 Tick 1 保持原路线，Tick 4 收到 Tick 1 的观测后改道。改变任务可能产生不同结果或提示没有适合对照的分支，不会替换成预存结果。

三组共享任务、静态路网、种子20260703、封路边、先验、传感器规则、观察窗口和交通灯时序，conditionsHash 用于核对同条件。为隔离因果，对照中的背景道路风险固定为0.15、拥堵固定为0.20，只在选定远端道路注入封闭，关闭原场景的定时事故与道路负荷波动。车辆前6步在起点等待，第7步开始按校园道路长度、速度、信号灯和安全条件实际移动。12步窗口不等于完整到达，不用于证明真实行驶效率提升。校园自由运行保留动态交通变化。

## 数据隔离

CampusKnowledge 深拷贝静态拓扑，清除动态风险、拥堵、事件和信号相位，使用明确先验。规划器和策略对照只读取该认知网络；融合建议不能绕过本地候选安全约束。稳定执行门槛、选择理由和协同建议也使用本地估计。

设备观测范围：自车只观测当前道路，位于路口时观测相邻道路；路侧单元只提供受控道路；邻车只提供所在道路；无人机在此实验中被建模为覆盖当前候选走廊，提供这些道路的模拟观测。无人机覆盖范围是仿真假设，不是实体传感器实测能力。

只有自车实际订阅回调收到的有效道路观测可以更新其认知。低于0.70的置信度、未来观测或超过8个虚拟tick的观测不能作为道路知识。冲突处理使用自车已接收的证据及其自身生成的建议，不再从协调器其他收件箱借用消息。道路信息的有效期使用虚拟时间，不因演示暂停而改变结果。

阻断和延迟共同作用于无人机、路侧和邻车的远端感知通道，防止其他远端通道泄漏同一事件；自身传感器不受影响。因此这是远端信息投递条件的干预，不代表已经分别量化每一台设备的边际贡献。

## 消息和执行证据

延迟消息发布时即分配真实消息ID并进入总线历史，释放前没有接收回执；到虚拟释放时刻才执行订阅回调，ID保持不变。重复释放不会产生重复接收。发布和接收的tick可以不同，前端按消息ID、Topic和发布者关联。

finalDecision.decisionTrace 保存 knowledgeBefore、knowledgeAfter、evidenceIds、candidateScores、previousRoute、route、decisionId、最终消息ID和execution。右侧可核查认知来源对应的实际自车接收记录，查看候选评分与排除原因。执行器安装明确的候选道路序列后移动，不以全局风险另选路线；物理运动模型仍依据世界状态决定红灯等待和道路安全停车，这属于环境约束而非规划器读取全局路况。

自由运行和对照使用同一校园决策实现。自由运行可切换正常、阻断和延迟3步，逐tick观察实际轨迹。按Topic的解释仍保留在右侧可展开区。

## 接口、导出与测试

- POST /api/simulation/campus-causality：task、delayTicks、ticks；返回三组完整校园帧和条件哈希。
- POST /api/simulation/communication：对已启动校园场景设置mode、delayTicks，可选closureEdgeId、eventTick、holdUntilTick。
- 页面“导出校园完整证据”保存当前报告。修改参数后重新运行才会生成新报告，失败时不保留替代结果。
- tools/test_campus_causality_api.ps1 验证实际HTTP接口并输出 artifacts/campus-causality-api-report.json。

CampusKnowledgeTest 覆盖世界状态隔离、有效期、低置信度拒绝、延迟释放和重复释放。CampusCausalityTest 覆盖实际校园三组差异、首次改道时刻、相同条件、证据先接收再使用、决策与执行回执一致。SceneRouteStabilityTest 验证六组起终点完整到达、无中途换路和立即掉头。相关检查均纳入或通过现有回归流程验证。

## 老师要求的实例补强

RuntimeStatusIdl 现在校验字段集合、Header、ISO时间、IDL字符串长度、uint32整数范围、布尔类型、有限数值、电量和速度范围；核心观测字段缺失不再自动补零。AEP84纬经度检查范围及投影参考系。Golden实例为每台设备附上missionId、对应taskAction、单位和默认协议元数据列表。该验证针对IDL JSON表示，不等于真实DDS线协议认证。

动作解析按设备片段分别提取，支持同一句中不同设备执行不同动作、具名与未具名设备混用、路侧广播，以及否定或不明确动作的澄清标记。它仍是受支持语法范围内的原型，不代表任意自然语言都能正确理解。
