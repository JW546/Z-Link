package utils;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Bounded, real AMap navigation queries. No default destination or synthetic route. */
public final class NavigationService {
 @FunctionalInterface public interface Transport { JsonObject get(String path) throws Exception; }
 private final String key;
 private final Transport transport;
 public NavigationService(){this(System.getenv("AMAP_API_KEY"),null);}
 public NavigationService(String key,Transport transport){
  this.key=key;
  this.transport=transport==null?path->{
   HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
   HttpRequest req=HttpRequest.newBuilder(URI.create("https://restapi.amap.com"+path+"&key="+enc(this.key))).timeout(Duration.ofSeconds(8)).GET().build();
   HttpResponse<String> response=client.send(req,HttpResponse.BodyHandlers.ofString());
   if(response.statusCode()!=200)throw new Exception("高德 HTTP "+response.statusCode());
   JsonObject json=JsonParser.parseString(response.body()).getAsJsonObject();
   if(!"1".equals(str(json,"status")))throw new Exception("高德接口返回："+str(json,"info"));
   return json;
  }:transport;
 }
 public Map<String,Object> route(double lng,double lat,String target){
  Map<String,Object> out=new LinkedHashMap<>();out.put("ok",false);out.put("source","amap_rest");out.put("coordinateSystem","GCJ02");
  if(!Double.isFinite(lng)||!Double.isFinite(lat)||Math.abs(lng)>180||Math.abs(lat)>90){out.put("reason","本次起点坐标无效");return out;}
  if(target==null||target.isBlank()){out.put("reason","未识别出终点，请在右侧任务中填写目的地");return out;}
  if(key==null||key.isBlank()){out.put("reason","未配置高德 Web 服务 Key");return out;}
  String stage="终点搜索";
  try {
   String city="";
   try {JsonObject reverse=transport.get("/v3/geocode/regeo?location="+lng+","+lat+"&extensions=base");city=str(reverse.getAsJsonObject("regeocode").getAsJsonObject("addressComponent"),"citycode");} catch(Exception ignored) { /* City is a search bias only, never an origin substitute. */ }
   JsonObject search=transport.get("/v3/place/text?keywords="+enc(target)+"&city="+enc(city)+"&citylimit=false&offset=20&page=1&extensions=base");
   JsonObject selected=null;double best=Double.POSITIVE_INFINITY;
   JsonArray pois=search.has("pois")?search.getAsJsonArray("pois"):new JsonArray();
   for(JsonElement item:pois){
    JsonObject p=item.getAsJsonObject();String name=str(p,"name");
    String base=name.split("[（(]",2)[0].trim();
    // A shop/hotel/parking lot mentioning the mall is not the mall itself.
    if(!base.endsWith(target)||((name.contains("地铁站")||name.contains("公交站"))&&!target.contains("站")))continue;
    if((name.contains("停车场")&&!target.contains("停车"))||(name.contains("酒店")&&!target.contains("酒店")))continue;
    double[] xy=point(str(p,"location"));double distance=distance(lng,lat,xy[0],xy[1]);
    if(selected==null||distance<best){selected=p;best=distance;}
   }
   double[] end;String name=target,address="";
   if(selected!=null){end=point(str(selected,"location"));name=str(selected,"name");address=str(selected,"pname")+str(selected,"cityname")+str(selected,"adname")+str(selected,"address");}
   else {
    JsonObject geo=transport.get("/v3/geocode/geo?address="+enc(target)+"&city="+enc(city));
    JsonArray geos=geo.has("geocodes")?geo.getAsJsonArray("geocodes"):new JsonArray();
    JsonObject match=null;
    for(JsonElement item:geos){JsonObject g=item.getAsJsonObject();String a=str(g,"formatted_address");if(a.contains(target)&&!((a.contains("地铁站")||a.contains("公交站"))&&!target.contains("站"))){if(match!=null)throw new Exception("存在多个同名终点，请补充城市或门址");match=g;}}
    if(match==null)throw new Exception("没有找到“"+target+"”，请补充城市、商场分店或完整地址");
    end=point(str(match,"location"));address=str(match,"formatted_address");
   }
   Map<String,Object> dest=new LinkedHashMap<>();dest.put("lng",end[0]);dest.put("lat",end[1]);dest.put("name",name);dest.put("address",address);dest.put("selection",selected==null?"address_match":"nearest_matching_poi_with_origin_city_bias");out.put("destination",dest);
   stage="驾车路线";
   JsonObject json=transport.get("/v3/direction/driving?origin="+lng+","+lat+"&destination="+end[0]+","+end[1]+"&strategy=0&extensions=all");
   JsonArray paths=json.getAsJsonObject("route").getAsJsonArray("paths");
   if(paths==null||paths.isEmpty())throw new Exception("高德未返回可通行路线");
   JsonObject route=paths.get(0).getAsJsonObject();JsonArray steps=route.getAsJsonArray("steps");
   List<double[]> geometry=new ArrayList<>();String instruction="";
   if(steps!=null)for(JsonElement step:steps){JsonObject s=step.getAsJsonObject();if(instruction.isEmpty())instruction=str(s,"instruction");for(String pair:str(s,"polyline").split(";")){if(!pair.isBlank()){double[] xy=point(pair);if(geometry.isEmpty()||!Arrays.equals(geometry.get(geometry.size()-1),xy))geometry.add(xy);}}}
   if(geometry.size()<2)throw new Exception("高德路线缺少有效道路折线");
   double[] first=geometry.get(0),last=geometry.get(geometry.size()-1);
   if(distance(lng,lat,first[0],first[1])>500||distance(end[0],end[1],last[0],last[1])>500)throw new Exception("路线起终点与本次任务不匹配");
   double meters=route.get("distance").getAsDouble(),seconds=route.get("duration").getAsDouble();
   if(!Double.isFinite(meters)||!Double.isFinite(seconds)||meters<0||seconds<0)throw new Exception("路线距离或用时无效");
   out.put("routeCoordinates",geometry);out.put("distanceMeters",meters);out.put("durationSeconds",seconds);out.put("instruction",instruction);out.put("ok",true);
  } catch(Exception e){out.put("stage",stage);out.put("reason",stage+"失败："+(e instanceof java.net.http.HttpTimeoutException?"高德请求超时，请重试":e.getMessage()));}
  return out;
 }
 private static String str(JsonObject object,String key){return object==null||!object.has(key)||!object.get(key).isJsonPrimitive()?"":object.get(key).getAsString();}
 private static String enc(String value){return URLEncoder.encode(value==null?"":value,java.nio.charset.StandardCharsets.UTF_8);}
 private static double[] point(String value){String[] v=value.split(",");if(v.length!=2)throw new IllegalArgumentException("地理坐标缺失");double x=Double.parseDouble(v[0]),y=Double.parseDouble(v[1]);if(!Double.isFinite(x)||!Double.isFinite(y)||Math.abs(x)>180||Math.abs(y)>90)throw new IllegalArgumentException("地理坐标无效");return new double[]{x,y};}
 private static double distance(double x,double y,double a,double b){double rad=Math.PI/180;double h=Math.pow(Math.sin((b-y)*rad/2),2)+Math.cos(y*rad)*Math.cos(b*rad)*Math.pow(Math.sin((a-x)*rad/2),2);return 12742000*Math.asin(Math.sqrt(Math.min(1,h)));}
}
