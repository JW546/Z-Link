import { describe, expect, it } from "vitest";
import { applyTripOrigin, buildRoutePath } from "./MissionMap";
import type { MapOverlay } from "../types";

const overlay = {
  origin: { id: "sample-origin", label: "示例起点", type: "origin", x: 0, y: 0, lat: 29.5, lng: 106.5 },
  destination: { id: "destination", label: "目的地", type: "target", x: 0, y: 0, lat: 29.8, lng: 106.4 },
  routeCoordinates: [
    { lat: 29.5, lng: 106.5 },
    { lat: 29.6, lng: 106.45 },
    { lat: 29.8, lng: 106.4 }
  ],
  points: [],
  routes: [],
  layers: [],
  distanceKm: 12,
  durationMin: 30,
  centerLabel: "测试地图",
  provider: "test",
  areaName: "测试路线"
} as MapOverlay;

describe("buildRoutePath", () => {
  it("uses the actual location and destination instead of sample-origin geometry", () => {
    expect(buildRoutePath(overlay, {
      id: "user-location", label: "当前位置", type: "user", x: 0, y: 0, lat: 30, lng: 107
    })).toEqual([]);
  });

  it("keeps the planned path when no current location is available", () => {
    expect(buildRoutePath(overlay, null)).toEqual([
      { lat: 29.5, lng: 106.5 },
      { lat: 29.6, lng: 106.45 },
      { lat: 29.8, lng: 106.4 }
    ]);
  });

  it("replaces the sample start and recalculates trip distance from the real location", () => {
    const actual = applyTripOrigin(overlay, { lat: 29.7, lng: 106.6, accuracy: 18 });
    expect(actual.origin.lat).toBe(29.7);
    expect(actual.origin.lng).toBe(106.6);
    expect(actual.origin.status).toBe("18m");
    expect(actual.routeCoordinates).toEqual([]);
    expect(actual.distanceKm).not.toBe(overlay.distanceKm);
  });
});
