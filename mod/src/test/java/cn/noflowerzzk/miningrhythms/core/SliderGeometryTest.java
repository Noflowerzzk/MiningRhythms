package cn.noflowerzzk.miningrhythms.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static cn.noflowerzzk.miningrhythms.core.Model.*;
import java.util.*;

public class SliderGeometryTest {
    @Test void curvesAndExpectedLength(){
        var line=SliderGeometry.fromOsu(256,192,"L|384:192",64,1,500);
        assertEquals(1.4,line.points().getLast().x(),.002);
        var extended=SliderGeometry.fromOsu(256,192,"L|384:192",256,1,500);assertEquals(5.6,extended.points().getLast().x(),.002);
        var bezier=SliderGeometry.fromOsu(128,192,"B|256:64|384:192",290,1,1000);
        assertTrue(bezier.points().stream().anyMatch(p->p.z()>6.3));assertTrue(bezier.points().size()>20);
        var arc=SliderGeometry.fromOsu(128,192,"P|256:64|384:192",Math.PI*128,1,1000);
        assertEquals(2.8,arc.points().getLast().x(),.02);assertTrue(arc.points().stream().anyMatch(p->p.z()>7));
        var cat=SliderGeometry.fromOsu(128,192,"C|200:64|300:250|384:192",300,2,500);assertTrue(cat.points().size()>20);
        var segments=SliderGeometry.fromOsu(128,192,"B|256:64|256:64|384:192",300,1,500);assertTrue(segments.points().stream().anyMatch(p->p.z()>6.8));
    }
    @Test void repeatPositionAndTruncatedTail(){
        var path=new SliderPath(List.of(new PathPoint(-3,6),new PathPoint(0,4),new PathPoint(3,6)),2,1000);
        var n=new Note("s","slider",1500,3500,-3,0,6,1200,path);
        assertEquals(new PathPoint(3,6),SliderGeometry.position(n,2500));assertEquals(new PathPoint(0,4),SliderGeometry.position(n,3000));assertEquals(new PathPoint(-3,6),SliderGeometry.position(n,5000));
        var cut=new Note("s","slider",1500,2700,-3,0,6,1200,path);assertEquals(1.8,SliderGeometry.position(cut,5000).x(),1e-9);
        assertThrows(Exception.class,()->SliderGeometry.fromOsu(0,0,"B|NaN:42",300,1,100));
    }
    @Test void returnMarkersSwitchEndsAndCountRemainingTurns(){
        var path=new SliderPath(List.of(new PathPoint(-3,6),new PathPoint(3,6)),3,1000);
        var n=new Note("s","slider",1500,4500,-3,0,6,1200,path);
        assertEquals(new SliderGeometry.TurnCue(1,2500,2),SliderGeometry.nextTurn(n,500));
        assertEquals(new SliderGeometry.TurnCue(1,2500,2),SliderGeometry.nextTurn(n,2499));
        assertEquals(new SliderGeometry.TurnCue(0,3500,1),SliderGeometry.nextTurn(n,2500));
        assertNull(SliderGeometry.nextTurn(n,3500));
    }
    @Test void shortenedSlidesNeverAnnounceAnUnreachableReturn(){
        var path=new SliderPath(List.of(new PathPoint(-3,6),new PathPoint(3,6)),3,1000);
        assertNull(SliderGeometry.nextTurn(new Note("s","slider",1500,2400,-3,0,6,1200,path),1600));
        assertNull(SliderGeometry.nextTurn(new Note("s","slider",1500,2500,-3,0,6,1200,path),1600));
        var cut=new Note("s","slider",1500,3100,-3,0,6,1200,path);
        assertEquals(new SliderGeometry.TurnCue(1,2500,1),SliderGeometry.nextTurn(cut,2400));
        assertNull(SliderGeometry.nextTurn(cut,2500));
    }
}
