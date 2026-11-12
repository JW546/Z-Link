import {expect,it} from 'vitest';
import {gpsToAmap} from './coordinates';
it('converts WGS84 to GCJ02 locally and leaves positions outside China unchanged',()=>{
 const [lng,lat]=gpsToAmap(116.397,39.908);
 expect(lng).toBeCloseTo(116.403243,5);expect(lat).toBeCloseTo(39.909403,5);
 expect(gpsToAmap(-.1276,51.5072)).toEqual([-.1276,51.5072]);
 expect(()=>gpsToAmap(NaN,30)).toThrow('无效定位坐标');
});
