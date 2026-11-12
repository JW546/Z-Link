import { describe, expect, it } from "vitest";
import { routeOnOsm } from "./osmRoute";

describe("routeOnOsm", () => {
  const roads = [
    {id:"a",class:"primary",coordinates:[[106.4,29.8],[106.41,29.8],[106.42,29.8]] as [number,number][]},
    {id:"b",class:"residential",coordinates:[[106.4,29.8],[106.4,29.81],[106.42,29.8]] as [number,number][]}
  ];
  it("follows connected OSM way segments and returns a geographic path", () => {
    const route=routeOnOsm(roads,[106.4,29.8],[106.42,29.8]);
    expect(route?.length).toBeGreaterThan(2);
    expect(route?.[0]).toEqual([106.4,29.8]);
    expect(route?.[route.length - 1]).toEqual([106.42,29.8]);
  });
  it("returns no route for unmatched or disconnected endpoints", () => {
    expect(routeOnOsm(roads,[107,30],[106.42,29.8])).toBeNull();
    expect(routeOnOsm([{coordinates:[[106.4,29.8],[106.41,29.8]]}], [106.4,29.8],[106.43,29.8])).toBeNull();
  });
});
