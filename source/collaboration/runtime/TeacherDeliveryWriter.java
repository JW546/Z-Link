package collaboration.runtime;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A reviewable package focused solely on the teacher's IDL and 5W requirements. */
public final class TeacherDeliveryWriter {
    @SuppressWarnings("unchecked") public static void write(Map<String,Object> bundle)throws Exception {
        Path root=Path.of("artifacts/teacher-delivery");Files.createDirectories(root);
        Gson gson=new GsonBuilder().setPrettyPrinting().create();
        Map<String,Object> contract=(Map<String,Object>)bundle.get("contract");
        List<Map<String,Object>> devices=(List<Map<String,Object>>)bundle.get("devices");
        write(root.resolve("01-complete-instance.json"),gson.toJson(bundle));
        write(root.resolve("02-unified-idl-messages.json"),gson.toJson(Map.of("task",bundle.get("unifiedTask"),"deviceStatuses",devices.stream().map(device->Map.of("missionId",device.get("missionId"),"idlType",device.get("idlType"),"taskAction",device.get("taskAction"),"idlMessage",device.get("idlMessage"))).toList())));
        String table="""
            # 四类协议字段映射

            统一中间态通过适配器转换为现有 urban::RuntimeAgentStatus 的完整 IDL JSON 表示。

            | 含义 | DJI风格 | ROS 2风格 | 私有JSON | AEP84字段子集 | 统一IDL字段 |
            |---|---|---|---|---|---|
            | 设备编号 | uavId | node | vendor_payload.agentId | vehicleId | agent_id |
            | 设备角色 | UAV类型约定 | role，缺失时EGO_CAR | vendor_payload.role | vehicleType归一 | role |
            | 路线 | activeRoute | route_id | vendor_payload.route | activeRoute | route |
            | 位置 | position.x/y/z（实验局部米） | pose.x/y/z（局部米） | vendor_payload.x/y/z（局部米） | position.lat/lon/alt_m（度/度/米） | position_x_m/y_m/z_m |
            | 速度 | speedMps | speed_mps | vendor_payload.speed | speedMps | speed_mps（米/秒） |
            | 电量 | batteryPercent | battery_percent | vendor_payload.battery | batteryPercent | battery_pct（百分比） |
            | 频率 | sampleRateHz | rate_hz | vendor_payload.rateHz | publishRateHz | publish_rate_hz（Hz） |
            | 状态 | flightMode | mission_status，缺失时EXECUTING | vendor_payload.missionStatus | missionStatus | mission_status |
            | 时间 | 接收时间 | stamp | vendor_payload.timestamp | 接收时间 | header.timestamp_iso8601 |
            | 消息类型 | 未提供 | 未提供 | 扩展字段（若提供） | messageType | message_type |
            | 实例/流编号 | 未提供 | 未提供 | 扩展字段（若提供） | messageInstanceId/streamId | message_instance_id/stream_id |
            | 确认标志 | 未提供 | 未提供 | 扩展字段（若提供） | ackRequired | ack_required |
            | 有效期/延迟 | 未提供 | 未提供 | 扩展字段（若提供） | validTimeMs/latencyMs | valid_time_ms/latency_ms |
            | 校验和 | 未提供 | 未提供 | 扩展字段（若提供） | checksum | checksum |
            | 链路标识 | 未提供 | 未提供 | linkId（若提供） | 未提供 | link_id |

            Header 中 source_id 来自设备编号，target_id 为 ALL，message_id 来自设备编号与样本序号，frame_id 明确坐标系，sample_sequence 为样本序号。

            AEP84经纬度按已声明的 ENU:29.56,106.55,0 参考原点作局部近似投影，不能直接把经纬度标成米。该原点及所有数值均是软件实例配置，不是设备实测记录。

            未提供的协议元数据使用 UNAVAILABLE、0、false，并在完整实例的 defaultedProtocolFields 中列出；不是实测值。任务的 origin_latitude/longitude 使用明确声明的WGS84实验起点。

            往返验证针对身份、角色、路线、位置、速度、电量、频率和状态语义。DJI的EXECUTING映射为MISSION；接收时间、厂商扩展和校验和不宣称逐字节无损。状态往返实际经过IDL编码及逆映射，数值比较容差为1e-9；这是浮点误差检查，不代表定位精度。DJI为风格示例，ROS 2为消息模型示例，AEP84为字段子集适配，不宣称完整厂商协议认证或真实DDS线协议往返。
            """;
        write(root.resolve("03-field-mapping.md"),table);
        StringBuilder guide=new StringBuilder("# 老师要求交付：完整消息实例与BML 5W\n\n本材料只对应老师的两项要求，不需要启动仿真平台。\n\n## 1. 一个具体任务\n\n");
        guide.append(contract.get("originalText")).append("\n\n");
        guide.append("采用自己的DSL及现有IDL消息结构，借鉴BML的5W思想，不照搬BML数据格式。\n\n| 要素 | 本实例 |\n|---|---|\n");
        Map<String,Object> fiveW=(Map<String,Object>)contract.get("fiveW");
        for(String key:List.of("who","what","where","when","why"))guide.append("| ").append(key).append(" | ").append(gson.toJson(fiveW.get(key)).replace("\n"," ")).append(" |\n");
        guide.append("\n任务允许用时：").append(contract.get("timeLimitMinutes")).append("分钟；契约生成时刻：").append(contract.get("issuedAtIso8601")).append("；明确截止时间：").append(contract.get("deadlineIso8601")).append("。时间固定用于复现，不是当前真实任务。\n\n| 具体设备 | 结构化动作 | 目标 |\n|---|---|---|\n");
        for(Map<String,Object> device:devices){var action=(Map<String,Object>)device.get("taskAction");guide.append("| ").append(action.get("actor")).append(" | ").append(action.get("action")).append(" | ").append(action.get("target")).append(" |\n");}
        guide.append("\n## 2. 完整统一消息\n\n打开02-unified-idl-messages.json：先看 urban::RuntimeIntentContract 的具体任务消息，再看四个 urban::RuntimeAgentStatus 的完整设备状态。任务与状态通过missionId和设备actor关联。IDL定义位于项目idl/urban_intent_collaboration.idl；这里交付的是填入具体数值的消息，不仅是类型定义。状态样本固定在任务开始后1分钟；DJI和AEP84原生样例没有时间字段，使用声明的样例接收时间，并通过timestampSource注明，不冒充实测时间。\n\n01-complete-instance.json同时保留四类native、unified、idlMessage和nativeRestored，可核对原始字段及恢复结果。03-field-mapping.md解释字段来源、单位和缺省信息。\n\n## 3. 测试证据\n\n使用tools/prepare_teacher_delivery.ps1重新生成并验证本包。test-summary.txt逐项记录实际执行结果；logs目录保留原始输出。重点展示原生报文→统一状态→恢复报文的核心字段往返，以及5W、逐设备动作、截止时间和IDL类型/范围检查。没有提供的字段不宣称已经无损验证。\n");
        write(root.resolve("00-read-first.md"),guide.toString());
    }
    private static void write(Path path,String value)throws Exception{Files.writeString(path,value,StandardCharsets.UTF_8);}
}
