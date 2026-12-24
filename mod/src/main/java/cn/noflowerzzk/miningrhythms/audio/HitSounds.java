package cn.noflowerzzk.miningrhythms.audio;

import cn.noflowerzzk.miningrhythms.core.Model.*;
import javax.sound.sampled.*;
import java.util.*;

/** Preloaded sample voices; no decoding or file access on the input/render thread. */
public final class HitSounds implements AutoCloseable {
    private final Map<String,List<Clip>> voices=new HashMap<>();
    private final Map<String,SoundCue> cues;
    private final double volume;
    private int played;
    public HitSounds(Beatmap map,double volume)throws Exception {
        this.volume=volume;cues=map.local()==null?Map.of():map.local().sounds();
        var keys=new HashSet<String>();keys.add("default:normal-hitnormal.wav");
        if(cues!=null)for(var cue:cues.values()){keys.addAll(cue.head());keys.addAll(cue.tail());}
        if(keys.size()>256)throw new IllegalArgumentException("打击音种类超过 256");
        try{for(String key:keys){byte[] bytes;
            if(key.startsWith("default:")){String name=key.substring(8);if(!name.matches("(normal|soft|drum)-hit(normal|whistle|finish|clap)\\.wav"))throw new IllegalArgumentException("无效默认音效");try(var in=HitSounds.class.getResourceAsStream("/assets/miningrhythms/hitsounds/"+name)){if(in==null)throw new IllegalArgumentException("默认打击音缺失");bytes=in.readAllBytes();}}
            else{bytes=map.assets().get(key);if(bytes==null)throw new IllegalArgumentException("谱面打击音缺失");}
            var pcm=AudioClock.decodePcm(bytes);if(pcm.bytes().length/(double)(pcm.rate()*pcm.channels()*2)>10)throw new IllegalArgumentException("打击音时长超过十秒");
            var clips=new ArrayList<Clip>();voices.put(key,clips);for(int i=0;i<2;i++){Clip clip=AudioSystem.getClip();clips.add(clip);clip.open(new AudioFormat(pcm.rate(),16,pcm.channels(),true,false),pcm.bytes(),0,pcm.bytes().length);}
        }}catch(Exception e){close();throw e;}
    }
    public void play(String id,boolean tail){
        played++;
        var cue=cues==null?null:cues.get(id);var keys=cue==null?List.of("default:normal-hitnormal.wav"):tail?cue.tail():cue.head();double gain=volume*(cue==null?1:tail?cue.tailVolume():cue.headVolume());
        if(gain<=0)return;
        for(String key:keys){var pool=voices.get(key);if(pool==null)continue;Clip clip=pool.stream().filter(c->!c.isRunning()).findFirst().orElse(pool.getFirst());clip.stop();clip.setFramePosition(0);if(clip.isControlSupported(FloatControl.Type.MASTER_GAIN)){var control=(FloatControl)clip.getControl(FloatControl.Type.MASTER_GAIN);control.setValue((float)Math.clamp(20*Math.log10(Math.max(.0001,gain)),control.getMinimum(),control.getMaximum()));}clip.start();}
    }
    @Override public void close(){if(!voices.isEmpty())cn.noflowerzzk.miningrhythms.MiningRhythms.LOG.info("Hit sounds: {} successful judgment cues, {} preloaded samples",played,voices.size());for(var pool:voices.values())for(var clip:pool){clip.stop();clip.close();}voices.clear();}
}
