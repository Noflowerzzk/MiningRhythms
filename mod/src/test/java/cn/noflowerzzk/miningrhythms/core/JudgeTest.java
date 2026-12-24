package cn.noflowerzzk.miningrhythms.core;

import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.noflowerzzk.miningrhythms.core.Model.*;

public class JudgeTest {
    record Fixture(String name,Chart chart,Replay replay,Result expected){}
    @TestFactory Collection<DynamicTest> matchesTypeScript()throws Exception{
        List<Fixture> fixtures;
        try(var input=getClass().getResourceAsStream("/judge-fixtures.json")){fixtures=JSON.fromJson(new String(Objects.requireNonNull(input).readAllBytes(),StandardCharsets.UTF_8),new TypeToken<List<Fixture>>(){}.getType());}
        return fixtures.stream().map(f->DynamicTest.dynamicTest(f.name(),()->{Result actual=Judge.evaluate(f.chart(),f.replay()).result();assertEquals(f.expected().score(),actual.score());assertEquals(f.expected().accuracy(),actual.accuracy(),1e-9);assertEquals(f.expected().counts(),actual.counts());assertEquals(f.expected().maxCombo(),actual.maxCombo());assertEquals(f.expected().hp(),actual.hp());assertEquals(f.expected().passed(),actual.passed());assertEquals(f.expected().rank(),actual.rank());})).toList();
    }
    @Test void exactWindows(){assertEquals("perfect",Judge.grade(-35));assertEquals("great",Judge.grade(36));assertEquals("good",Judge.grade(140));assertEquals("miss",Judge.grade(-141));}
}
