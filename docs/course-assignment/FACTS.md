# 事实核对与证据
核对对象为本地工作区快照，包含用户已有未提交改动；日期 2026-11-04。证据为静态阅读，不等于运行通过。
| 事实 | 文件:行号 | 原文锚点 |
|---|---|---|
|HTTP 注册与内存任务存储|[source/server/FrontendApiServer.java:53](../../source/server/FrontendApiServer.java#L53)|`private static final List`|
|契约生成|[source/intent/IntentContractService.java:24](../../source/intent/IntentContractService.java#L24)|`public IntentContract createContract`|
|IDL 类型|[idl/urban_intent_collaboration.idl:136](../../idl/urban_intent_collaboration.idl#L136)|`struct RuntimeIntentContract`|
|真实 RTI 实现依赖|[source/dds/DDSManager.java:21](../../source/dds/DDSManager.java#L21)|`import com.rti.dds.domain`|
|内存消息总线|[source/dds/VirtualDDSMessageBus.java:20](../../source/dds/VirtualDDSMessageBus.java#L20)|`class VirtualDDSMessageBus`|
|TCP broker 与主题|[source/collaboration/runtime/LocalDDSBroker.java:27](../../source/collaboration/runtime/LocalDDSBroker.java#L27)|`class LocalDDSBroker`|
|runtime 固定任务与评估值|[source/collaboration/runtime/CoordinatorAgent.java:92](../../source/collaboration/runtime/CoordinatorAgent.java#L92)|`private void evaluate`|
|演示证据中固定风险参数|[source/collaboration/runtime/RuntimeCoordinationPolicy.java:31](../../source/collaboration/runtime/RuntimeCoordinationPolicy.java#L31)|`boolean occupancyConflict`|
|可配置冲突消解|[source/decision/ConflictResolver.java:52](../../source/decision/ConflictResolver.java#L52)|`resolveEvidence(List`|
|内存设备|[source/agent/DeviceRegistry.java:19](../../source/agent/DeviceRegistry.java#L19)|`ConcurrentHashMap<String, DeviceRecord> devices`|
|内存历史上限|[source/agent/MissionHistoryService.java:12](../../source/agent/MissionHistoryService.java#L12)|`maxRecords = 50`|
|文件输出|[source/nlu/NLToDSLToJavaPipeline.java:22](../../source/nlu/NLToDSLToJavaPipeline.java#L22)|`DSL_OUTPUT_DIR`|
|小规模 Q-learning 仿真训练代码|[source/policy/RouteTrainingService.java:8](../../source/policy/RouteTrainingService.java#L8)|`public Map<String, Object> runExperiment`|
|路线解释与 LLM 辅助边界|[source/agent/CollaborationDecisionEngine.java:219](../../source/agent/CollaborationDecisionEngine.java#L219)|`llmRole`|
|ROS2 适配|[source/collaboration/ros2/Ros2DdsAdapter.java:16](../../source/collaboration/ros2/Ros2DdsAdapter.java#L16)|`class Ros2DdsAdapter`|

未发现 JDBC / CREATE TABLE 的代码；因此不提供虚构物理 ER。概念实体来自 IDL 定义，关系为业务推导，不表示实际外键。
README 与 DEVELOPMENT 对 RL 描述存在版本差异：以 RouteTrainingService 代码为准，可确认仿真训练原型存在；本次未运行训练，不能声称获得训练效果，更不能声称实机 MARL。
/api/nlu/parse 是展示性摘要，confidence 使用文本长度规则；不能将该接口标注为完整 NLU 模型推理。/api/agent/plan 才调用规划门面及原流水线，并可能回退。
CoordinatorAgent 的 baseline 风险值为常量；作业不将这些值作为真实测量结果。runtime 当前最终决策一次性锁定，不能据此声称持续实机自主重规划已验证。