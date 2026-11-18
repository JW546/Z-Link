# 消息是否影响自车决策：通信因果对照

这是独立路口验证场景，位于“自然语言契约 → 虚拟 DDS → 设备局部认知 → 风险感知规划 → 决策消息 → 执行器回执”链路。不是实体设备实验，也不是 MARL 训练。原校园运行仍使用全局路况模型，已在页面和 finalDecision.knowledgeScope 中明确标注，不能用原校园动画证明消息的因果作用。

## 运行

在项目根目录打开两个 PowerShell 窗口，分别运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/run_causality_preview.ps1 -Service api
powershell -NoProfile -ExecutionPolicy Bypass -File tools/run_causality_preview.ps1 -Service frontend
```

浏览器访问 http://127.0.0.1:5174/simulation 。点击“运行三组对照”，保持默认参数，比较三张卡片并切换时间步。上方参数仅在点击运行后生效，当前回放条件可从导出报告的 conditions 核对。

## 实验控制与结果

三组共享任务、路网候选、随机种子、封路事件、传感器可见范围、置信度、有效期及策略。conditionsHash 为不含投递模式的完整条件 SHA-256。消息 ID 和墙钟时间每次运行可不同，不作为结果复现标准。

默认道路 A 最优，无人机在 Tick 1 发现 A 封闭，自车自身在 Tick 7 才能感知。结果为：正常投递 Tick 1 改为 B；阻断在 Tick 1 保持 A，Tick 7 自身观测后才改道；延迟组在 Tick 1 保持 A，Tick 3 实际收到后改为 B。封闭 B 或 C 不应强迫自车改为 B；降低置信度或令延迟消息过期，可验证拒绝消息不改变认知。

为隔离消息到达与道路中途转向的干扰，所有设备在 Tick 0–6 的观察窗口等待于路口 J。Tick 7 根据当时决策驶入所选分支中点，Tick 8 到达目标。位置是后端执行器在最终决策 Topic 回调中生成的离散状态，前端不自行插值或选择路线。此实验不提供连续车辆动力学或实际行程效率结论。

## 隔离与证据

VehicleKnowledge 只接收初始候选、实际订阅回调中的消息及显式本地传感器观测，不持有世界、通信模式或全局道路对象。无人机封路信息以 DDS 消息输入，阻断由总线丢包概率 1 实现。延迟为虚拟时间队列，达到 releaseTick 后交给总线，不使用墙钟延迟。过期采用 observedTick 和 ttlTicks 判断，置信度门槛为 0.70。

风险感知规划器复用 RiskAwareRoutePlanner；已确认封路的路线风险设为 1.0，超过 0.70 的硬安全约束，其余候选根据时间、风险、拥堵与证据评分计算。最终路线没有按投递模式硬编码。

报告包含 conditions、契约、三组 steps 和 events。每步保存 knowledgeBefore、knowledgeAfter、candidateScores、decisionId、evidenceIds 与 execution。通过 messageId 查找 ACCEPTED 接收事件，再通过 decisionId 核对执行器回执。PUBLISH/DROPPED 不产生接收记录；DELIVERED 但 REJECTED_EXPIRED 或 REJECTED_LOW_CONFIDENCE 也不能更新认知。每次决策与回执共享 ID。

POST /api/simulation/causality 接收 seed、closedRoute、confidence、releaseTick、ttlTicks。接口无前端假数据降级；失败直接显示错误。点击“导出完整证据”下载当前报告。

## 验证

CommunicationCausalityTest 覆盖三组决策差异、低置信度拒绝、过期拒绝、非固定改道、条件复现、证据必须先实际接收以及执行决策关联。测试输出 artifacts/communication-causality-report.json。已纳入 tools/test_baseline.ps1。

CausalityPanel.test.tsx 覆盖后端数据展示、正常/阻断切换及服务失败不伪造报告。答辩时推荐先选 Tick 1 比较正常和阻断，再选延迟组 Tick 3，展开候选计算和原始消息；最后改置信度与封闭路线重新运行，证明行为取决于消息内容和接收条件。

可用 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/test_causality_api.ps1` 验证正在运行的 API，并生成 artifacts/communication-causality-api-report.json。契约时钟固定在 2026-01-01，以便重现实验；不是当前真实任务的截止时间。
