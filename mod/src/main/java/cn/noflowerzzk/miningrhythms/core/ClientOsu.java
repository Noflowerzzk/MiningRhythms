package cn.noflowerzzk.miningrhythms.core;

import static cn.noflowerzzk.miningrhythms.core.Model.*;
import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.*;

/** Local-only osu conversion. No platform API, FFmpeg, Node or Minecraft server required. */
public final class ClientOsu {
    public static final String VERSION="client-3.0.0";
    private record Timing(double time,double beat,boolean red,int bank,int index,int volume){}
    private record ObjectNote(String[] fields,int index,int time,int end,int bits,int hit){}
    private static Map<String,List<String>> sections(String text){
        if(!text.replace("\uFEFF","").startsWith("osu file format v"))throw new IllegalArgumentException("不是 osu 谱面");
        Map<String,List<String>> result=new HashMap<>();String current="";
        for(String raw:text.split("\\R")){String line=raw.strip();if(line.isEmpty()||line.startsWith("//"))continue;if(line.startsWith("[")&&line.endsWith("]"))current=line.substring(1,line.length()-1);else result.computeIfAbsent(current,k->new ArrayList<>()).add(line);}return result;
    }
    private static Map<String,String> props(Map<String,List<String>> sections,String key){Map<String,String> out=new HashMap<>();for(String line:sections.getOrDefault(key,List.of())){int i=line.indexOf(':');if(i>0)out.put(line.substring(0,i).strip(),line.substring(i+1).strip());}return out;}
    private static String label(Map<String,String> props,String unicode,String plain,String fallback){String text=props.getOrDefault(unicode,"");return text.isBlank()?props.getOrDefault(plain,fallback):text;}
    private static double number(String text){double n=Double.parseDouble(text);if(!Double.isFinite(n))throw new IllegalArgumentException("非法数值");return n;}
    private static int value(String[] f,int i,int fallback){return i>=f.length||f[i].isBlank()?fallback:Integer.parseInt(f[i]);}
    public static String safe(String path)throws IOException{String p=path.replace('\\','/');if(p.startsWith("/")||p.contains(":")||p.indexOf('\0')>=0||Arrays.stream(p.split("/",-1)).anyMatch(s->s.equals("..")||s.equals(".")))throw new IOException("不安全的谱面路径");return p;}
    public static Map<String,byte[]> unzip(byte[] archive)throws IOException {
        if(archive.length>128*1024*1024)throw new IOException("压缩包超过 128 MiB");
        Map<String,byte[]> files=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);long total=0;int count=0;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(archive))){ZipEntry entry;while((entry=zip.getNextEntry())!=null){String name=safe(entry.getName());if(++count>4096)throw new IOException("文件数量超限");boolean keep=name.toLowerCase(Locale.ROOT).matches(".*\\.(osu|ogg|mp3|wav|json)$");var out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=zip.read(b))!=-1){total+=n;if(total>256L*1024*1024)throw new IOException("解压体积超限");if(keep)out.write(b,0,n);}if(keep&&files.put(name,out.toByteArray())!=null)throw new IOException("重复文件名");}}
        return files;
    }
    public static byte[] pack(Map<String,byte[]> files)throws IOException {var out=new ByteArrayOutputStream();try(var zip=new ZipOutputStream(out)){for(String name:new TreeSet<>(files.keySet())){var e=new ZipEntry(name);e.setTime(0);zip.putNextEntry(e);zip.write(files.get(name));zip.closeEntry();}}return out.toByteArray();}
    public static byte[] convert(byte[] archive,String requested)throws Exception {
        var files=unzip(archive);String selected=null;double easiest=Double.POSITIVE_INFINITY;
        for(String name:files.keySet())if(name.toLowerCase(Locale.ROOT).endsWith(".osu")){
            var s=sections(new String(files.get(name),StandardCharsets.UTF_8));if(!props(s,"General").getOrDefault("Mode","0").equals("0"))continue;
            var m=props(s,"Metadata");if(requested!=null){if(requested.equals(m.get("BeatmapID"))){selected=name;break;}}
            else {double rating=number(props(s,"Difficulty").getOrDefault("OverallDifficulty","5"))+s.getOrDefault("HitObjects",List.of()).size()/100000.0;if(rating<easiest){easiest=rating;selected=name;}}
        }
        if(selected==null)throw new IOException("找不到指定 standard 难度");
        var s=sections(new String(files.get(selected),StandardCharsets.UTF_8));var g=props(s,"General");var m=props(s,"Metadata");var d=props(s,"Difficulty");
        String base=selected.contains("/")?selected.substring(0,selected.lastIndexOf('/')+1):"";
        String audioName=base+safe(g.getOrDefault("AudioFilename",""));byte[] audio=files.get(audioName);if(audio==null)throw new IOException("谱面缺少音乐");
        String extension=audioName.substring(audioName.lastIndexOf('.')).toLowerCase(Locale.ROOT);if(!Set.of(".ogg",".mp3",".wav").contains(extension))throw new IOException("不支持的音乐格式");
        List<Timing> timing=new ArrayList<>();for(String line:s.getOrDefault("TimingPoints",List.of())){String[] f=line.split(",",-1);double beat=number(f[1]);boolean red=value(f,6,1)!=0;if(red?beat<=0:beat>=0)throw new IOException("节拍点无效");timing.add(new Timing(number(f[0]),beat,red,value(f,3,0),value(f,4,0),value(f,5,100)));}timing.sort(Comparator.comparingDouble(Timing::time));
        Timing first=timing.stream().filter(Timing::red).findFirst().orElseThrow(()->new IOException("缺少节拍点"));
        double multiplier=number(d.getOrDefault("SliderMultiplier","1.4"));if(multiplier<=0||multiplier>20)throw new IOException("滑速无效");
        List<ObjectNote> objects=new ArrayList<>();int index=0;
        for(String line:s.getOrDefault("HitObjects",List.of())){
            String[] f=line.split(",",-1);int time=(int)Math.round(number(f[2])),bits=value(f,3,0),end=time;
            if(time<0||time>600000)throw new IOException("音符时长超限");
            if((bits&2)!=0){double beat=first.beat(),sv=1;for(Timing p:timing){if(p.time()>time)break;if(p.red()){beat=p.beat();sv=1;}else sv=Math.clamp(-100/p.beat(),.1,10);}int spans=value(f,6,0);double length=number(f[7]);if(spans<1||spans>10000||length<=0)throw new IOException("滑条无效");double duration=length/(100*multiplier*sv)*beat*spans;if(duration>600000)throw new IOException("滑条时长超限");end=time+(int)Math.round(duration);}
            else if((bits&8)!=0){end=value(f,5,time);if(end<=time)throw new IOException("转盘无效");}else if((bits&1)==0)throw new IOException("音符类型无效");
            if(end>600000||++index>10000)throw new IOException("谱面超限");objects.add(new ObjectNote(f,index,time,end,bits,value(f,4,0)));
        }
        objects.sort(Comparator.comparingInt(ObjectNote::time));if(objects.isEmpty())throw new IOException("谱面没有音符");
        int padding=Math.max(0,1500-objects.getFirst().time()),skipped=0,shortened=0;
        double ar=Math.clamp(number(d.getOrDefault("ApproachRate",d.getOrDefault("OverallDifficulty","5"))),0,10);int approach=(int)Math.round(ar<5?1800-120*ar:1200-150*(ar-5));
        var notes=new ArrayList<Note>();Map<String,SoundCue> cues=new LinkedHashMap<>();Map<String,byte[]> output=new LinkedHashMap<>();
        for(int i=0;i<objects.size();i++){
            var o=objects.get(i);int time=o.time()+padding,end=o.end()+padding;
            if(!notes.isEmpty()&&time<notes.getLast().tail()+160){skipped++;continue;}
            for(int j=i+1;j<objects.size();j++)if(objects.get(j).time()>=o.time()+160){int stop=objects.get(j).time()+padding-160;if(end>stop){end=stop;shortened++;}break;}
            double x=number(o.fields()[0]),y=number(o.fields()[1]);if(x<0||x>512||y<0||y>384)throw new IOException("音符坐标超限");
            boolean hold=end-time>=200,slider=hold&&(o.bits()&2)!=0;
            SliderPath path=slider?SliderGeometry.fromOsu(x,y,o.fields()[5],number(o.fields()[7]),value(o.fields(),6,1),(o.end()-o.time())/(double)value(o.fields(),6,1)):null;
            String id="osu-"+o.index();notes.add(new Note(id,slider?"slider":hold?"hold":"tap",time,hold?end:null,Math.rint((x-256)/256*5.6*1000)/1000,0,Math.rint((3.2+(384-y)/384*4.8)*1000)/1000,approach,path));
            var head=samples(o,false,o.time(),timing,g,base,files,output);var tail=samples(o,true,o.end(),timing,g,base,files,output);
            cues.put(id,new SoundCue(head.names(),tail.names(),head.volume(),tail.volume()));
        }
        int duration=Math.max(2000,notes.getLast().tail()+1000);String music="audio"+extension;
        String bid=m.getOrDefault("BeatmapID","0"),hash=MapLibrary.hash(archive);String id="osu-local-"+(bid.matches("[0-9]{1,12}")?bid:"0")+"-"+hash.substring(0,12);
        var manifest=new Manifest(2,id,2,label(m,"TitleUnicode","Title","Untitled"),label(m,"ArtistUnicode","Artist","Unknown"),m.getOrDefault("Creator","Unknown"),m.getOrDefault("Version","Converted"),Math.min(500,60000/first.beat()),music,"chart.json","原曲及谱面权利归原作者；客户端个人导入，未声明开放授权",new Source("osu",bid,VERSION));
        var chart=new Chart(5,RULESET,duration,notes);MapLibrary.validate(manifest,chart);
        output.put("manifest.json",JSON.toJson(manifest).getBytes(StandardCharsets.UTF_8));output.put("chart.json",JSON.toJson(chart).getBytes(StandardCharsets.UTF_8));output.put("local.json",JSON.toJson(new LocalInfo(music,padding,cues,skipped,shortened)).getBytes(StandardCharsets.UTF_8));output.put(music,audio);return pack(output);
    }
    private record Samples(List<String> names,double volume){}
    private static Samples samples(ObjectNote o,boolean tail,int time,List<Timing> timing,Map<String,String> general,String base,Map<String,byte[]> files,Map<String,byte[]> output)throws IOException {
        int bank=switch(general.getOrDefault("SampleSet","Normal")){case "Soft"->2;case "Drum"->3;default->1;},index=0,volume=100;
        for(Timing p:timing){if(p.time()>time)break;if(p.bank()!=0)bank=p.bank();index=p.index();volume=p.volume();}
        String[] f=o.fields();int hit=o.hit();String sample=(o.bits()&2)!=0?(f.length>10?f[10]:""):(o.bits()&8)!=0?(f.length>6?f[6]:""):(f.length>5?f[5]:"");String[] spec=sample.split(":",5);
        int normal=value(spec,0,0),addition=value(spec,1,0),custom=value(spec,2,0),gain=value(spec,3,0);
        if(normal==0)normal=bank;if(addition==0)addition=normal;if(custom!=0)index=custom;if(gain!=0)volume=gain;
        if((o.bits()&2)!=0){int edge=tail?value(f,6,1):0;if(f.length>8&&!f[8].isEmpty()){String[] edges=f[8].split("\\|");hit=value(edges,Math.min(edge,edges.length-1),hit);}if(f.length>9&&!f[9].isEmpty()){String[] edges=f[9].split("\\|");String[] sets=edges[Math.min(edge,edges.length-1)].split(":");if(value(sets,0,0)!=0)normal=value(sets,0,0);if(value(sets,1,0)!=0)addition=value(sets,1,0);}}
        List<String> names=new ArrayList<>();
        if(spec.length>4&&!spec[4].isBlank()&&(o.bits()&2)==0){String name=base+safe(spec[4]);if(files.containsKey(name))names.add(asset(name,files,output));}
        if(names.isEmpty())names.add(sampleFile(normal,"hitnormal",index,base,files,output));
        for(int bit:new int[]{2,4,8})if((hit&bit)!=0)names.add(sampleFile(addition,bit==2?"hitwhistle":bit==4?"hitfinish":"hitclap",index,base,files,output));
        return new Samples(names,Math.clamp(volume/100.0,0,1));
    }
    private static String sampleFile(int bank,String kind,int index,String base,Map<String,byte[]> files,Map<String,byte[]> output)throws IOException {
        String stem=(bank==2?"soft":bank==3?"drum":"normal")+"-"+kind;
        for(String ext:List.of(".wav",".ogg",".mp3")){String name=base+stem+(index>1?index:"")+ext;if(files.containsKey(name))return asset(name,files,output);}return "default:"+stem+".wav";
    }
    private static String asset(String name,Map<String,byte[]> files,Map<String,byte[]> output)throws IOException {byte[] b=files.get(name);if(b.length>2*1024*1024)throw new IOException("打击音文件超过 2 MiB");String key="sounds/"+MapLibrary.hash(b)+name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT);output.put(key,b);return key;}
    public static Beatmap importLink(String link,MapLibrary library,Consumer<String> progress)throws Exception {
        URI uri=URI.create(link.strip());if(!"https".equals(uri.getScheme())||!"osu.ppy.sh".equals(uri.getHost())||uri.getUserInfo()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IOException("请输入 osu.ppy.sh 谱面链接");
        var set=java.util.regex.Pattern.compile("^/(?:beatmapsets|s)/(\\d+)/?$").matcher(uri.getPath());var map=java.util.regex.Pattern.compile("^/(?:beatmaps|b)/(\\d+)/?$").matcher(uri.getPath());String sid=null,bid=null;
        if(set.matches()){sid=set.group(1);if(uri.getFragment()!=null){if(!uri.getFragment().matches("osu/\\d+"))throw new IOException("只支持 standard 难度");bid=uri.getFragment().substring(4);}}else if(map.matches())bid=map.group(1);else throw new IOException("链接不是谱面");
        Path cache=library.directory().resolve("imports");Files.createDirectories(cache);Path ref=cache.resolve(MapLibrary.hash(link.getBytes(StandardCharsets.UTF_8))+".ref");
        if(Files.exists(ref)){String id=Files.readString(ref);for(Beatmap m:library.list())if(m.id().equals(id)&&m.local()!=null&&VERSION.equals(m.manifest().source().converterVersion()))return m;}
        if(bid!=null)for(Beatmap cached:library.list())if(cached.local()!=null&&bid.equals(cached.manifest().source().originalId())&&VERSION.equals(cached.manifest().source().converterVersion())){Files.writeString(ref,cached.id());return cached;}
        progress.accept("从 Sayo 获取谱面信息…");var info=JsonParser.parseString(new String(download("https://api.sayobot.cn/v2/beatmapinfo?"+(sid==null?"T=1&":"")+"K="+(sid==null?bid:sid),2*1024*1024),StandardCharsets.UTF_8)).getAsJsonObject();
        if(info.get("status").getAsInt()!=0||!info.has("data"))throw new IOException("未找到谱面");var data=info.getAsJsonObject("data");String actual=data.get("sid").getAsString();if(!actual.matches("[0-9]+")||(sid!=null&&!sid.equals(actual)))throw new IOException("谱面集编号不匹配");sid=actual;
        JsonObject selected=null;double star=Double.POSITIVE_INFINITY;
        for(var e:data.getAsJsonArray("bid_data")){var m=e.getAsJsonObject();if(m.get("mode").getAsInt()!=0)continue;if(bid!=null){if(bid.equals(m.get("bid").getAsString()))selected=m;}else if(m.get("star").getAsDouble()<star){selected=m;star=m.get("star").getAsDouble();}}
        if(selected==null)throw new IOException("没有指定 standard 难度");bid=selected.get("bid").getAsString();
        progress.accept("下载音乐与谱面…");byte[] archive=download("https://dl.sayobot.cn/beatmaps/download/novideo/"+sid,128*1024*1024);
        progress.accept("客户端转换谱面和打击音…");var result=library.install(convert(archive,bid),null);Files.writeString(ref,result.id());return result;
    }
    private static byte[] download(String url,int max)throws Exception {
        var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build();
        for(int i=0;i<5;i++){URI uri=URI.create(url);if(!"https".equals(uri.getScheme())||uri.getHost()==null||!(uri.getHost().equals("sayobot.cn")||uri.getHost().endsWith(".sayobot.cn")))throw new IOException("下载源重定向无效");var response=http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90)).header("User-Agent","MiningRhythms/0.1.0").GET().build(),HttpResponse.BodyHandlers.ofInputStream());try(var in=response.body()){if(Set.of(301,302,303,307,308).contains(response.statusCode())){url=uri.resolve(response.headers().firstValue("location").orElseThrow()).toString();continue;}if(response.statusCode()!=200)throw new IOException("下载失败 "+response.statusCode());byte[] bytes=in.readNBytes(max+1);if(bytes.length>max)throw new IOException("下载超过大小限制");return bytes;}}throw new IOException("下载重定向过多");
    }
    public static Beatmap parseLocal(byte[] bytes,Path path)throws IOException {
        try {
            var files=unzip(bytes);
            var manifest=JsonParser.parseString(new String(files.get("manifest.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            var chart=JsonParser.parseString(new String(files.get("chart.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            var local=JsonParser.parseString(new String(files.get("local.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            for(String key:List.of("schemaVersion","version"))MapLibrary.integer(manifest,key);
            for(String key:List.of("schemaVersion","duration"))MapLibrary.integer(chart,key);
            for(String key:List.of("paddingMs","skipped","shortened"))MapLibrary.integer(local,key);
            for(var item:chart.getAsJsonArray("notes")){
                var n=item.getAsJsonObject();
                for(String key:List.of("time","approach"))MapLibrary.integer(n,key);
                if(n.has("endTime"))MapLibrary.integer(n,"endTime");
                if(n.has("path")){var pathTree=n.getAsJsonObject("path");MapLibrary.integer(pathTree,"spans");if(!pathTree.has("spanDuration")||!pathTree.get("spanDuration").getAsJsonPrimitive().isNumber())throw new IOException("缺少滑条时长");for(var point:pathTree.getAsJsonArray("points"))for(String key:List.of("x","z"))if(!point.getAsJsonObject().has(key)||!point.getAsJsonObject().get(key).getAsJsonPrimitive().isNumber())throw new IOException("缺少滑条路径坐标");}
                for(String key:List.of("x","y","z"))if(!n.has(key)||!n.get(key).isJsonPrimitive()||!n.get(key).getAsJsonPrimitive().isNumber())throw new IOException("缺少位置坐标");
            }
            var m=JSON.fromJson(manifest,Manifest.class);var c=JSON.fromJson(chart,Chart.class);var info=JSON.fromJson(local,LocalInfo.class);
            MapLibrary.validate(m,c);
            if(m.schemaVersion()!=2||(c.schemaVersion()!=4&&c.schemaVersion()!=5)||info.paddingMs()<0||info.paddingMs()>1500||!info.audioFile().equals(m.audio())||info.sounds()==null||info.skipped()<0||info.shortened()<0)throw new IOException("本地包格式无效");
            Set<String> ids=new HashSet<>();for(Note n:c.notes())ids.add(n.id());
            if(!info.sounds().keySet().equals(ids))throw new IOException("音效与音符不匹配");
            for(SoundCue cue:info.sounds().values()){
                if(cue==null||!Double.isFinite(cue.headVolume())||!Double.isFinite(cue.tailVolume())||cue.headVolume()<0||cue.headVolume()>1||cue.tailVolume()<0||cue.tailVolume()>1)throw new IOException("音效音量无效");
                for(var list:List.of(cue.head(),cue.tail())){
                    if(list.isEmpty()||list.size()>4)throw new IOException("音效数量无效");
                    for(String name:list){
                        if(name==null)throw new IOException("缺少音效路径");
                        if(name.matches("default:(normal|soft|drum)-hit(normal|whistle|finish|clap)\\.wav"))continue;
                        if(!name.matches("sounds/[a-f0-9]{64}\\.(wav|ogg|mp3)")||!files.containsKey(name)||files.get(name).length>2*1024*1024)throw new IOException("音效文件无效或缺失");
                        if(!name.substring(7,71).equals(MapLibrary.hash(files.get(name))))throw new IOException("音效哈希不匹配");
                    }
                }
            }
            byte[] audio=Objects.requireNonNull(files.get(info.audioFile()));if(audio.length<4)throw new IOException("缺少音乐");
            return new Beatmap(m,c,audio,MapLibrary.hash(bytes),path,info,files);
        }catch(IOException e){throw e;}catch(Exception e){throw new IOException("本地谱面包无效",e);}
    }
}
