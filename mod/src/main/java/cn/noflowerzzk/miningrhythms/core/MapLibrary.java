package cn.noflowerzzk.miningrhythms.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipInputStream;
import static cn.noflowerzzk.miningrhythms.core.Model.*;

public final class MapLibrary {
    public static final int MAX_PACKAGE=128*1024*1024;
    private final Path maps;
    public MapLibrary(Path root) throws IOException {maps=root.resolve("maps");Files.createDirectories(maps);}
    public Path directory(){return maps;}
    public List<Beatmap> list() throws IOException {
        var result=new ArrayList<Beatmap>();
        try(var stream=Files.list(maps)){for(Path p:stream.filter(f->f.toString().endsWith(".mrmap")||f.toString().endsWith(".mrlocal")).sorted().toList()){
            try{result.add(read(p));}catch(Exception e){/* corrupt files remain intact and may be reimported */}
        }}
        var latest=new TreeMap<String,Beatmap>();
        for(Beatmap map:result)latest.merge(map.manifest().id(),map,(a,b)->a.manifest().version()>=b.manifest().version()?a:b);
        return new ArrayList<>(latest.values());
    }
    public Beatmap importFile(Path file) throws IOException {
        if(Files.size(file)>MAX_PACKAGE)throw new IOException("谱面包超过 128 MiB");
        return install(Files.readAllBytes(file),null);
    }
    public Beatmap install(byte[] bytes,String expectedHash) throws IOException {
        String hash=hash(bytes);
        if(expectedHash!=null&&!hash.equals(expectedHash))throw new IOException("谱面下载校验失败");
        var parsed=parse(bytes,null);Path dest=maps.resolve(parsed.id()+"-"+hash.substring(0,12)+(parsed.local()==null?".mrmap":".mrlocal"));
        if(!Files.exists(dest)){Path tmp=Files.createTempFile(maps,"download-",".tmp");try{Files.write(tmp,bytes);atomicMove(tmp,dest);}finally{Files.deleteIfExists(tmp);}}
        return new Beatmap(parsed.manifest(),parsed.chart(),parsed.audio(),hash,dest,parsed.local(),parsed.assets());
    }
    public static Beatmap read(Path file)throws IOException {
        if(Files.size(file)>MAX_PACKAGE)throw new IOException("谱面包超过 128 MiB");
        return parse(Files.readAllBytes(file),file);
    }
    public static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
    public static void atomicMove(Path src,Path dst)throws IOException{try{Files.move(src,dst,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(src,dst,StandardCopyOption.REPLACE_EXISTING);}}
    public static Beatmap parse(byte[] bytes,Path file)throws IOException {
        if(bytes.length>MAX_PACKAGE)throw new IOException("谱面包超过 128 MiB");
        Map<String,byte[]> entries=new HashMap<>();int total=0;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            java.util.zip.ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                String name=entry.getName();
                ClientOsu.safe(name);if(!(Set.of("manifest.json","chart.json","local.json","audio.ogg","audio.mp3","audio.wav","cover.png","cover.jpg").contains(name)||name.matches("sounds/[a-f0-9]{64}\\.(wav|ogg|mp3)"))||entries.containsKey(name)||entries.size()>1024)throw new IOException("谱面包含重复或不允许的路径");
                var out=new ByteArrayOutputStream();byte[] chunk=new byte[8192];int count;
                while((count=zip.read(chunk))!=-1){total+=count;if(total>256*1024*1024)throw new IOException("谱面解压体积超限");out.write(chunk,0,count);}
                entries.put(name,out.toByteArray());
            }
        }
        if(entries.containsKey("local.json"))return ClientOsu.parseLocal(bytes,file);
        if(bytes.length>32*1024*1024||total>64*1024*1024||entries.keySet().stream().anyMatch(n->!Set.of("manifest.json","chart.json","audio.ogg","cover.png","cover.jpg").contains(n)))throw new IOException("标准谱面包格式或大小超限");
        try {
            var manifestTree=com.google.gson.JsonParser.parseString(new String(Objects.requireNonNull(entries.get("manifest.json")),StandardCharsets.UTF_8)).getAsJsonObject();
            var chartTree=com.google.gson.JsonParser.parseString(new String(Objects.requireNonNull(entries.get("chart.json")),StandardCharsets.UTF_8)).getAsJsonObject();
            integer(manifestTree,"schemaVersion");integer(manifestTree,"version");integer(chartTree,"schemaVersion");integer(chartTree,"duration");
            for(var value:chartTree.getAsJsonArray("notes")) {
                var note=value.getAsJsonObject();for(String field:List.of("time","approach"))integer(note,field);
                for(String field:List.of("x","y","z")){
                    if(chartTree.get("schemaVersion").getAsInt()==1)integer(note,field);
                    else if(!note.has(field)||!note.get(field).isJsonPrimitive()||!note.get(field).getAsJsonPrimitive().isNumber())throw new IOException("缺少位置坐标");
                }
                if(note.has("endTime"))integer(note,"endTime");
                if(note.has("path")){var path=note.getAsJsonObject("path");integer(path,"spans");if(!path.has("spanDuration")||!path.get("spanDuration").getAsJsonPrimitive().isNumber())throw new IOException("滑条时长无效");for(var valuePoint:path.getAsJsonArray("points"))for(String key:List.of("x","z"))if(!valuePoint.getAsJsonObject().has(key)||!valuePoint.getAsJsonObject().get(key).getAsJsonPrimitive().isNumber())throw new IOException("滑条坐标无效");}
            }
            Manifest m=JSON.fromJson(manifestTree,Manifest.class);Chart c=JSON.fromJson(chartTree,Chart.class);
            byte[] audio=Objects.requireNonNull(entries.get("audio.ogg"));
            if(audio.length<4||!new String(audio,0,4,StandardCharsets.US_ASCII).equals("OggS"))throw new IOException("音频必须为 OGG");
            if(m.schemaVersion()!=1)throw new IOException("标准包清单版本无效");
            validate(m,c);return new Beatmap(m,c,audio,hash(bytes),file);
        }catch(IOException e){throw e;}catch(Exception e){throw new IOException("谱面文件无效或缺少资源",e);}
    }
    static void integer(com.google.gson.JsonObject object,String field)throws IOException {
        var value=object.get(field);
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw new IOException("缺少整数字段: "+field);
        try {value.getAsBigDecimal().intValueExact();}catch(ArithmeticException e){throw new IOException("整数格式无效: "+field);}
    }
    private static boolean text(String s,int max){return s!=null&&!s.isBlank()&&s.length()<=max;}
    public static void validate(Manifest m,Chart c)throws IOException {
        if((m.schemaVersion()!=1&&m.schemaVersion()!=2)||m.version()<1||m.id()==null||!m.id().matches("[a-z0-9-]{1,64}")||!text(m.title(),120)||!text(m.artist(),120)||!text(m.author(),120)||!text(m.difficulty(),40)||!text(m.license(),1000)||!Double.isFinite(m.bpm())||m.bpm()<=0||m.bpm()>500||!(m.schemaVersion()==1?"audio.ogg".equals(m.audio()):Set.of("audio.ogg","audio.mp3","audio.wav").contains(m.audio()))||!"chart.json".equals(m.chart())||m.source()==null||!Set.of("original","osu","community").contains(m.source().kind()))throw new IOException("谱面清单无效");
        if((c.schemaVersion()<1||c.schemaVersion()>5)||!RULESET.equals(c.ruleset())||c.duration()<2000||c.duration()>610000||c.notes()==null||c.notes().isEmpty()||c.notes().size()>10000)throw new IOException("谱面格式或规则版本无效");
        Set<String> ids=new HashSet<>();Note last=null;
        for(Note n:c.notes()){
            if(!text(n.id(),64)||!ids.add(n.id())||!("tap".equals(n.type())||"hold".equals(n.type())||"slider".equals(n.type()))||n.time()<1500||n.time()>600000||n.time()+141>c.duration()||!Double.isFinite(n.x())||!Double.isFinite(n.y())||!Double.isFinite(n.z())||n.approach()<300||n.approach()>3000)throw new IOException("音符位置或时序无效");
            if(c.schemaVersion()==1&&(n.x()!=Math.rint(n.x())||n.y()!=Math.rint(n.y())||n.z()!=Math.rint(n.z())||Math.abs(n.x())>3||Math.abs(n.y())>2||n.z()<3||n.z()>5))throw new IOException("旧版音符位置无效");
            if(c.schemaVersion()>=2&&(Math.abs(n.x())>(c.schemaVersion()>=4?8:5)||Math.abs(n.z())>(c.schemaVersion()>=4?9:5)||n.y()!=0||Math.hypot(n.x(),n.z())<1.6))throw new IOException("音符超出平台或过于靠近出生点");
            if(n.hold()&&(n.endTime()==null||n.endTime()<n.time()+200||n.endTime()>600000||n.endTime()+141>c.duration()))throw new IOException("长按时长无效");
            if(!n.hold()&&n.endTime()!=null)throw new IOException("单击不能有尾音");
            if(n.slider()){
                SliderPath path=n.path();
                if(c.schemaVersion()!=5||path==null||path.points()==null||path.points().size()<2||path.points().size()>128||path.spans()<1||path.spans()>10000||!Double.isFinite(path.spanDuration())||path.spanDuration()<=0||n.tail()-n.time()>path.spans()*path.spanDuration()+1)throw new IOException("滑条格式无效");
                for(PathPoint point:path.points())if(point==null||!Double.isFinite(point.x())||!Double.isFinite(point.z())||Math.abs(point.x())>8||Math.abs(point.z())>9||Math.hypot(point.x(),point.z())<1.6)throw new IOException("滑条超出场地");
                if(Math.hypot(path.points().getFirst().x()-n.x(),path.points().getFirst().z()-n.z())>.01)throw new IOException("滑条起点不匹配");
            }else if(n.path()!=null)throw new IOException("普通音符不能包含滑条路径");
            if(last!=null&&n.time()<last.tail()+160)throw new IOException("音符冲突");
            last=n;
        }
    }
}
