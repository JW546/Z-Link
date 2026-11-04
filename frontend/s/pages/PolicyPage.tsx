import { useAppStore } from "../store/useAppStore";
import { asList, asMap, asText, type PageMap } from "./pageData";

export function PolicyPage() {
  const planResult = useAppStore((state) => state.planResult);
  const trace = asMap(planResult?.dashboardTrace);
  const plannerComparison = asMap(trace.plannerComparison);
  const policyComparison = asMap(trace.policyComparison);
  const optimization = asMap(trace.policyOptimization);
  const algorithms: PageMap[] = asList(plannerComparison.algorithms);
  const policyResults = asList(policyComparison.policyResults);

  if (!planResult) return <section className="cardPanel emptyPanel"><h3>尚无当前任务评估</h3><p>先在协同任务页生成方案，再查看当前响应提供的 baseline 对比和策略优化证据。下方实验工具仍可独立使用。</p></section>;

  return (
    <div className="stackPage routePage">
      <section className="cardPanel">
        <div className="panelHeader">
          <div>
            <span className="eyebrow">Policy Evaluation</span>
            <h3>策略评估</h3>
          </div>
          <span className="softBadge success">当前任务响应</span>
        </div>
        {!algorithms.length && <p>本次响应未提供规划器对比数据。</p>}
        <div className="plannerRows">
          {algorithms.map((item) => {
            const itemMap = asMap(item);
            const algorithm = asText(itemMap.algorithm ?? itemMap.policyName);
            const baseline = Boolean(itemMap.baseline) || asText(itemMap.role).toLowerCase() === "baseline" || /^(Dijkstra|Greedy)/.test(algorithm);
            return (
              <article key={algorithm} className={baseline ? "baseline" : "selected"}>
                <strong>{algorithm} <small>{baseline ? "baseline 对照" : "候选策略"}</small></strong>
                <span>{asText(itemMap.routeId ?? itemMap.route)}</span>
                <div>
                  <small>time {asText(itemMap.averageTravelTime)}</small>
                  <small>risk {asText(itemMap.averageSafetyRisk ?? itemMap.riskScore)}</small>
                  <small>score {asText(itemMap.score ?? itemMap.reward)}</small>
                </div>
                <p>{asText(itemMap.explanation, baseline ? "baseline 对照策略" : "候选智能策略")}</p>
              </article>
            );
          })}
        </div>
      </section>

      <section className="comparisonPanel cardPanel">
        <div className="panelHeader">
          <div>
            <span className="eyebrow">Agent Policy</span>
            <h3>Agent 策略对比与优化状态</h3>
          </div>
        </div>
        {!policyResults.length && <p>本次响应未提供策略评估数据。</p>}
        <div className="policyRows">
          {policyResults.map((item) => {
            const metrics = asMap(item.metrics);
            return (
              <article key={asText(item.policyName)}>
                <strong>{asText(item.policyName)}</strong>
                <span>reward {asText(metrics.averageReward)} / risk {asText(metrics.averageSafetyRisk)}</span>
                <small>conflict {asText(metrics.conflictResolutionAccuracy)} / replan {asText(metrics.replanningCount)}</small>
              </article>
            );
          })}
        </div>
        <p className="dashboardNote">
          {asText(policyComparison.whyBestPolicy, "本次响应未提供策略优选解释；Dijkstra 和 Greedy 仅为 baseline。")}
        </p>
        <div className="detailGridPanel">
          <article>
            <span>训练状态</span>
            <strong>{asText(trace.trainingStatus, "本次未提供训练记录，不代表完成 RL/MARL")}</strong>
          </article>
          <article>
            <span>优化前</span>
            <strong>{asText(asMap(asMap(optimization.before).metrics).averageReward, "-")}</strong>
          </article>
          <article>
            <span>优化后</span>
            <strong>{asText(asMap(asMap(optimization.after).metrics).averageReward, "-")}</strong>
          </article>
        </div>
      </section>
    </div>
  );
}
