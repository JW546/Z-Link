package server;
import com.sun.net.httpserver.HttpExchange;
import java.net.http.HttpRequest;
import org.apache.skywalking.apm.toolkit.trace.*;

/** Explicit entry/exit instrumentation for the JDK HTTP server and inter-service calls. */
public final class RequestTracing implements AutoCloseable {
 private final SpanRef span;
 private RequestTracing(SpanRef span){this.span=span;}
 public static RequestTracing entry(HttpExchange exchange){
  ContextCarrierRef carrier=new ContextCarrierRef();CarrierItemRef item=carrier.items();
  while(item.hasNext()){item=item.next();String value=exchange.getRequestHeaders().getFirst(item.getHeadKey());if(value!=null)item.setHeadValue(value);}
  RequestTracing scope=new RequestTracing(Tracer.createEntrySpan(exchange.getRequestMethod()+" "+exchange.getRequestURI().getPath(),carrier));
  String id=TraceContext.traceId();if(id!=null&&!id.equals("N/A")&&!id.equals("Ignored_Trace"))exchange.getResponseHeaders().set("X-Trace-Id",id);
  return scope;
 }
 public static RequestTracing exit(HttpRequest.Builder request,String path,String peer){
  ContextCarrierRef carrier=new ContextCarrierRef();RequestTracing scope=new RequestTracing(Tracer.createExitSpan("HTTP "+path,carrier,peer));
  CarrierItemRef item=carrier.items();while(item.hasNext()){item=item.next();if(item.getHeadValue()!=null&&!item.getHeadValue().isEmpty())request.header(item.getHeadKey(),item.getHeadValue());}
  return scope;
 }
 public void error(Throwable error){span.log(error);ActiveSpan.error(error);}
 public void status(int status){span.tag("http.status_code",String.valueOf(status));if(status>=500)ActiveSpan.error("HTTP "+status);}
 @Override public void close(){Tracer.stopSpan();}
}
