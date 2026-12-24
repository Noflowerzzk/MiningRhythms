package cn.noflowerzzk.miningrhythms.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import cn.noflowerzzk.miningrhythms.audio.AudioClock;

public class ClientOsuTest {
    @TempDir Path temp;
    private byte[] sample()throws Exception{try(var in=getClass().getResourceAsStream("/assets/miningrhythms/hitsounds/normal-hitnormal.wav")){return in.readAllBytes();}}
    private byte[] archive()throws Exception{
        String text="""
osu file format v14
[General]
AudioFilename:music.wav
Mode:0
SampleSet:Soft
[Metadata]
Title:Client fixture
Artist:Tests
Creator:Tests
Version:Easy
BeatmapID:123
[Difficulty]
SliderMultiplier:1.4
ApproachRate:5
[TimingPoints]
0,500,4,2,2,80,1,0
1000,-50,4,2,2,60,0,0
[HitObjects]
128,192,500,9,0,1000,0:0:0:0:
384,192,2000,2,8,L|256:192,2,140,8|0|8,2:2|2:2|2:2,0:0:0:0:
256,192,3000,1,0,0:0:0:50:custom.wav
""";
        return ClientOsu.pack(Map.of("map.osu",text.getBytes(StandardCharsets.UTF_8),"music.wav",sample(),"soft-hitclap2.wav",sample(),"custom.wav",sample()));
    }
    @Test void localConversionPreservesMusicSoundsAndExpandedPositions()throws Exception{
        var library=new MapLibrary(temp);var map=library.install(ClientOsu.convert(archive(),"123"),null);
        assertEquals(5,map.chart().schemaVersion());assertEquals(2,map.manifest().schemaVersion());assertTrue(map.file().toString().endsWith(".mrlocal"));
        assertArrayEquals(sample(),map.audio());assertEquals(1000,map.local().paddingMs());assertEquals(3,map.chart().notes().size());
        assertEquals(5.6,map.chart().notes().getFirst().z(),.001);assertEquals(3500,map.chart().notes().get(1).endTime());assertTrue(map.chart().notes().get(1).slider());assertEquals(2,map.chart().notes().get(1).path().spans());
        var cue=map.local().sounds().get("osu-2");assertEquals(2,cue.head().size());assertTrue(cue.head().get(1).startsWith("sounds/"));assertEquals(.6,cue.headVolume());
        assertEquals(1,library.list().size());assertEquals(map.hash(),MapLibrary.read(map.file()).hash());
        assertEquals(1,map.local().sounds().get("osu-3").head().size());assertEquals(.5,map.local().sounds().get("osu-3").headVolume());
    }
    @Test void wavDecodesWithoutServerOrExternalProcess()throws Exception{var pcm=AudioClock.decodePcm(sample());assertEquals(44100,pcm.rate());assertEquals(2,pcm.channels());assertTrue(pcm.bytes().length>1000);}
    @Test void mp3DecodesInsideClient()throws Exception{
        try(var in=getClass().getResourceAsStream("/original-tone.mp3")){var pcm=AudioClock.decodePcm(in.readAllBytes());assertEquals(44100,pcm.rate());assertEquals(2,pcm.channels());assertTrue(pcm.bytes().length>=35280);}
    }
    @Test void cachedLinkNeedsNoNetwork()throws Exception{
        var library=new MapLibrary(temp);var map=library.install(ClientOsu.convert(archive(),"123"),null);
        String link="https://osu.ppy.sh/beatmaps/123";var cache=library.directory().resolve("imports");Files.createDirectories(cache);
        Files.writeString(cache.resolve(MapLibrary.hash(link.getBytes(StandardCharsets.UTF_8))+".ref"),map.id());
        assertEquals(map.hash(),ClientOsu.importLink(link,library,message->{fail("Cache attempted network: "+message);}).hash());
    }
    @Test void malformedLocalTimingAndMissingSoundsAreRejected()throws Exception{
        var files=ClientOsu.unzip(ClientOsu.convert(archive(),"123"));
        String chart=new String(files.get("chart.json"),StandardCharsets.UTF_8);files.put("chart.json",chart.replace("1500","1500.5").getBytes(StandardCharsets.UTF_8));
        assertThrows(Exception.class,()->MapLibrary.parse(ClientOsu.pack(files),null));
        files.put("chart.json",chart.getBytes(StandardCharsets.UTF_8));files.keySet().removeIf(k->k.startsWith("sounds/"));
        assertThrows(Exception.class,()->MapLibrary.parse(ClientOsu.pack(files),null));
    }
    @Test void unsafePathsAndMissingDifficultyAreRejected()throws Exception{
        assertThrows(Exception.class,()->ClientOsu.convert(ClientOsu.pack(Map.of("../escape.osu",new byte[0])),null));
        assertThrows(Exception.class,()->ClientOsu.convert(archive(),"999"));
        assertThrows(Exception.class,()->ClientOsu.safe("C:\\private.wav"));
    }
}
