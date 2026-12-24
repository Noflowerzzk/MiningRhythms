package cn.noflowerzzk.miningrhythms;

import cn.noflowerzzk.miningrhythms.core.MapLibrary;
import static cn.noflowerzzk.miningrhythms.core.Model.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Disk-backed submissions retain their session id across retries and process restarts. */
public final class Outbox {
    public static final class PlayRecord {
        public String id,server,uuid,mapId,title,sessionId,scoreId,status,message;
        public long createdAt;
        public Replay replay;
        public Result result;
    }
    private final Path directory;
    public Outbox(Path root)throws IOException{directory=root.resolve("records");Files.createDirectories(directory);}
    private Path path(String id){if(!id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException("Invalid record id");return directory.resolve(id+".json");}
    public synchronized void save(PlayRecord r)throws IOException{
        Path temp=directory.resolve(r.id+".tmp");Files.writeString(temp,JSON.toJson(r));MapLibrary.atomicMove(temp,path(r.id));
    }
    public synchronized PlayRecord read(String id)throws IOException{return JSON.fromJson(Files.readString(path(id)),PlayRecord.class);}
    public synchronized PlayRecord record(Beatmap map,Replay replay,Result result,Api api,String session)throws IOException{
        PlayRecord r=new PlayRecord();r.id=UUID.randomUUID().toString();r.createdAt=System.currentTimeMillis();r.server=api.server;r.uuid=api.uuid;r.mapId=map.id();r.title=map.manifest().title();r.sessionId=session;r.replay=replay;r.result=result;r.status=session==null?"local":"queued";r.message=session==null?"本地记录":"等待上传";save(r);return r;
    }
    public synchronized List<PlayRecord> list()throws IOException {
        var records=new ArrayList<PlayRecord>();try(var paths=Files.list(directory)){for(Path p:paths.filter(x->x.toString().endsWith(".json")).toList()){try{records.add(JSON.fromJson(Files.readString(p),PlayRecord.class));}catch(Exception ignored){}}}records.sort(Comparator.comparingLong((PlayRecord r)->r.createdAt).reversed());return records;
    }
    private final java.util.concurrent.locks.ReentrantLock flushLock=new java.util.concurrent.locks.ReentrantLock();
    public void flush(Api api)throws IOException{
        if(!flushLock.tryLock())return;
        try {
        for(PlayRecord r:list()){
            if(!Set.of("queued","pending").contains(r.status)||!api.server.equals(r.server))continue;
            try{
                if(r.scoreId==null){if(!api.authenticated()||!api.uuid.equals(r.uuid))continue;var res=api.post("/api/v1/scores",Map.of("sessionId",r.sessionId,"replay",r.replay),true);r.scoreId=res.get("id").getAsString();r.status=res.get("status").getAsString();r.message="服务端验证中";save(r);}
                var score=api.get("/api/v1/scores/"+r.scoreId);r.status=score.get("status").getAsString();
                r.message=switch(r.status){case "valid"->"已上传 · 排名成绩";case "unranked"->"已上传 · 非排名成绩";case "rejected"->score.has("reason")&&!score.get("reason").isJsonNull()?score.get("reason").getAsString():"未通过验证";default->"服务端验证中";};
                if(score.has("result")&&!score.get("result").isJsonNull())r.result=JSON.fromJson(score.get("result"),Result.class);save(r);
            }catch(Exception e){
                if(e instanceof Api.ApiException ae && Set.of(400,404,409,410,413).contains(ae.status)){r.status="rejected";r.message=ae.getMessage();}else r.message="上传待重试 · "+safeMessage(e);
                save(r);
                if(!"rejected".equals(r.status))break;
            }
        }
        } finally { flushLock.unlock(); }
    }
    public static String safeMessage(Throwable e){String s=e.getMessage();return s==null?e.getClass().getSimpleName():s.substring(0,Math.min(s.length(),140));}
}
