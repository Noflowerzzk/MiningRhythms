package cn.noflowerzzk.miningrhythms;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import cn.noflowerzzk.miningrhythms.core.*;
import static cn.noflowerzzk.miningrhythms.core.Model.*;
import static org.junit.jupiter.api.Assertions.*;

public class OutboxTest {
    @TempDir Path temp;
    @Test void retriesSurviveRestartAndUseSameSession()throws Exception{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);var attempts=new AtomicInteger();List<String> bodies=new ArrayList<>();
        var result=new Result(10000,100,1,Map.of("perfect",1,"great",0,"good",0,"miss",0),100,true,"X");
        server.createContext("/api/v1/scores",exchange->{String response;int status;if(exchange.getRequestMethod().equals("POST")){bodies.add(new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));boolean first=attempts.getAndIncrement()==0;status=first?503:202;response=first?"{\"error\":\"temporary\"}":"{\"id\":\"test-score\",\"status\":\"pending\"}";}else{status=200;response=JSON.toJson(Map.of("status","valid","result",result));}byte[] bytes=response.getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
        try{
            Api api=new Api("http://127.0.0.1:"+server.getAddress().getPort());api.uuid="test-uuid";
            var token=Api.class.getDeclaredField("token");token.setAccessible(true);token.set(api,"fixture-token");var expires=Api.class.getDeclaredField("expires");expires.setAccessible(true);expires.set(api,System.currentTimeMillis()+3600000);
            var outbox=new Outbox(temp);var map=MapLibrary.read(Path.of("../artifacts/maps/first-light.mrmap"));var replay=new Replay(1,RULESET,List.of(new Frame(0,0,0,false)),0,false,false,0);
            var record=outbox.record(map,replay,result,api,"same-session");outbox.flush(api);assertEquals("queued",outbox.read(record.id).status);
            var restarted=new Outbox(temp);restarted.flush(api);assertEquals("valid",restarted.read(record.id).status);assertEquals(2,bodies.size());assertEquals(bodies.get(0),bodies.get(1));restarted.flush(api);assertEquals(2,attempts.get());
        }finally{server.stop(0);}
    }
}
