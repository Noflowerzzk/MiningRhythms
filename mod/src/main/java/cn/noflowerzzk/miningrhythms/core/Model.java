package cn.noflowerzzk.miningrhythms.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.List;
import java.util.Map;

public final class Model {
    private Model() {}
    public static final String RULESET = "mining-v1";
    public static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    public record Source(String kind, String originalId, String converterVersion) {}
    public record Manifest(int schemaVersion, String id, int version, String title, String artist,
                           String author, String difficulty, double bpm, String audio, String chart,
                           String license, Source source) {}
    public record Note(String id, String type, int time, Integer endTime, double x, double y,
                       double z, int approach, SliderPath path) {
        public Note(String id,String type,int time,Integer endTime,double x,double y,double z,int approach){this(id,type,time,endTime,x,y,z,approach,null);}
        public boolean slider() { return "slider".equals(type); }
        public boolean hold() { return "hold".equals(type)||slider(); }
        public int tail() { return hold() ? endTime : time; }
    }
    public record PathPoint(double x,double z) {}
    public record SliderPath(List<PathPoint> points,int spans,double spanDuration) {}
    public record Chart(int schemaVersion, String ruleset, int duration, List<Note> notes) {}
    public record Frame(int t, double x, double y, boolean down, Double z, Double ox, Double oy, Double oz) {
        public Frame(int t,double x,double y,boolean down){this(t,x,y,down,null,null,null,null);}
        public Frame(int t,double x,double y,boolean down,Double z){this(t,x,y,down,z,null,null,null);}
    }
    public record Replay(int schemaVersion, String ruleset, List<Frame> frames, int endTime,
                         boolean paused, boolean assisted, int offset) {}
    public record Result(int score, double accuracy, int maxCombo, Map<String,Integer> counts,
                         int hp, boolean passed, String rank) {}
    public record SoundCue(List<String> head,List<String> tail,double headVolume,double tailVolume) {}
    public record LocalInfo(String audioFile,int paddingMs,Map<String,SoundCue> sounds,int skipped,int shortened) {}
    public record Beatmap(Manifest manifest, Chart chart, byte[] audio, String hash, java.nio.file.Path file, LocalInfo local,Map<String,byte[]> assets) {
        public Beatmap(Manifest m,Chart c,byte[] a,String h,java.nio.file.Path f){this(m,c,a,h,f,null,Map.of());}
        public String id() { return manifest.id() + "-v" + manifest.version(); }
    }
}
