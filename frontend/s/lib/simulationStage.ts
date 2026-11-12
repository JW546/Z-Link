export type SceneRecord = Record<string, unknown>;
export type StageFrame = {
  tick: number;
  events: SceneRecord[];
  roadNetwork: SceneRecord;
  decision: SceneRecord;
  conflict: SceneRecord;
};
export type SimulationStage = {
  id: number;
  fromTick: number;
  toTick: number;
  requestedCount: number;
  status: 'RUNNING' | 'COMPLETED' | 'ARRIVED' | 'FAILED';
  error?: string;
  frames: StageFrame[];
};
