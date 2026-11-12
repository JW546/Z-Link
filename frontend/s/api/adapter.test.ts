import { afterEach, expect, it, vi } from "vitest";
const post = vi.hoisted(() => vi.fn());
vi.mock("axios", () => ({ default: { create: () => ({ post, interceptors: { request: { use: vi.fn() } } }) } }));
afterEach(() => { vi.unstubAllEnvs(); vi.resetModules(); post.mockReset(); });
it("后端方案记录本次请求来源和原始意图", async () => {
 vi.stubEnv("VITE_USE_MOCK", "false");
 post.mockResolvedValue({ data: { missionId: "LIVE", responseSource: "mock-forced" } });
 const { backend } = await import("./adapter");
 const plan = await backend.generatePlan("去医院");
 expect(plan.responseSource).toBe("remote"); expect(plan.originalInput).toBe("去医院");
 expect(post).toHaveBeenCalledWith("/agent/plan", { text: "去医院" });
});
it("仅规划请求失败时也标记模拟回退，不依赖健康检查状态", async () => {
 vi.stubEnv("VITE_USE_MOCK", "false"); vi.stubEnv("VITE_ALLOW_API_FALLBACK_MOCK", "true");
 post.mockRejectedValue(new Error("offline"));
 const { backend } = await import("./adapter");
 const plan = await backend.generatePlan("安全去医院");
 expect(plan.responseSource).toBe("mock-fallback"); expect(plan.originalInput).toBe("安全去医院");
});
it("禁止模拟回退时保留失败，不伪造方案", async () => {
 vi.stubEnv("VITE_USE_MOCK", "false"); vi.stubEnv("VITE_ALLOW_API_FALLBACK_MOCK", "false");
 post.mockRejectedValue(new Error("offline"));
 const { backend } = await import("./adapter");
 await expect(backend.generatePlan("去医院")).rejects.toThrow("offline");
});

it("场景任务绑定失败时显示后端原因，不退回固定模拟场景",async()=>{
 vi.stubEnv('VITE_ALLOW_API_FALLBACK_MOCK','true');
 post.mockRejectedValue({response:{data:{message:'终点不在场景文件中'}}});
 const {backend}=await import('./adapter');
 await expect(backend.startSimulation('beibei-district','从天生丽街到北京')).rejects.toThrow('终点不在场景文件中');
});
