package cn.noflowerzzk.miningrhythms;

import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import cn.noflowerzzk.miningrhythms.core.Model.Beatmap;
import static cn.noflowerzzk.miningrhythms.core.Model.JSON;

public final class Api {
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
    public final String server;
    private volatile String token;
    private volatile long expires;
    public volatile String uuid="",name="";
    public Api(String server){this.server=Config.validateServer(server);}
    public boolean authenticated(){return token!=null&&expires>System.currentTimeMillis()+30000;}
    public static final class ApiException extends IOException {
        public final int status;
        public ApiException(int status,String text){super(text);this.status=status;}
    }
    public JsonObject get(String path)throws IOException,InterruptedException{return JSON.fromJson(new String(request("GET",path,null,false,2*1024*1024),java.nio.charset.StandardCharsets.UTF_8),JsonObject.class);}
    public JsonObject post(String path,Object body,boolean auth)throws IOException,InterruptedException{return JSON.fromJson(new String(request("POST",path,JSON.toJson(body),auth,2*1024*1024),java.nio.charset.StandardCharsets.UTF_8),JsonObject.class);}
    private byte[] request(String method,String path,String body,boolean auth,int limit)throws IOException,InterruptedException{
        if(!path.startsWith("/api/v1/"))throw new IOException("Invalid API path");
        var b=HttpRequest.newBuilder(URI.create(server+path)).timeout(Duration.ofSeconds(15)).header("Accept","application/json").header("User-Agent","MiningRhythms/0.1.0");
        if(auth){if(!authenticated())throw new ApiException(401,"需要重新登录");b.header("Authorization","Bearer "+token);}
        if(body!=null)b.header("Content-Type","application/json").method(method,HttpRequest.BodyPublishers.ofString(body));else b.GET();
        var response=http.send(b.build(),HttpResponse.BodyHandlers.ofInputStream());
        try(InputStream in=response.body()){
            byte[] bytes=in.readNBytes(limit+1);if(bytes.length>limit)throw new IOException("响应体积超限");
            if(response.statusCode()<200||response.statusCode()>=300){String message="请求失败 ("+response.statusCode()+")";try{var json=JSON.fromJson(new String(bytes,java.nio.charset.StandardCharsets.UTF_8),JsonObject.class);if(json.has("error"))message=json.get("error").getAsString();}catch(Exception ignored){}if(response.statusCode()==401)token=null;throw new ApiException(response.statusCode(),message);}
            return bytes;
        }
    }
    public synchronized void authenticate()throws Exception{
        if(authenticated())return;
        MinecraftClient client=MinecraftClient.getInstance();var session=client.getSession();
        if(session.getUuidOrNull()==null||session.getAccessToken()==null||session.getAccessToken().length()<20)throw new IOException("离线练习：请用正版启动器登录以提交成绩");
        var challenge=post("/api/v1/auth/challenges",Map.of("username",session.getUsername()),false);
        // Minecraft's own session service sends the access token only to Mojang.
        client.getApiServices().sessionService().joinServer(session.getUuidOrNull(),session.getAccessToken(),challenge.get("serverId").getAsString());
        var login=post("/api/v1/auth/exchange",Map.of("challengeId",challenge.get("id").getAsString()),false);
        var player=login.getAsJsonObject("player");String verified=player.get("uuid").getAsString();
        if(!verified.equals(session.getUuidOrNull().toString().replace("-","")))throw new IOException("正版身份与服务器响应不匹配");
        uuid=verified;name=player.get("name").getAsString();token=login.get("token").getAsString();expires=login.get("expiresAt").getAsLong();
    }
    public List<JsonObject> catalog()throws Exception {var array=get("/api/v1/beatmaps").getAsJsonArray("items");var out=new ArrayList<JsonObject>();for(JsonElement e:array)out.add(e.getAsJsonObject());return out;}
    public byte[] download(String id)throws Exception{if(!id.matches("[a-z0-9-]+"))throw new IOException("无效谱面 ID");return request("GET","/api/v1/beatmaps/"+id+"/download",null,false,32*1024*1024);}
    public String session(Beatmap map)throws Exception{authenticate();return post("/api/v1/sessions",Map.of("mapId",map.id(),"hash",map.hash(),"ruleset",map.chart().ruleset()),true).get("id").getAsString();}
}
