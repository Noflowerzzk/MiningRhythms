package cn.noflowerzzk.miningrhythms.core;

import java.nio.file.*;

/** Developer fixture preparation only; players use the import screen. */
public final class LocalConversionTool {
    public static void main(String[] args)throws Exception{
        var library=new MapLibrary(Path.of(args[1]));var map=library.install(ClientOsu.convert(Files.readAllBytes(Path.of(args[0])),args.length>2?args[2]:null),null);
        System.out.println(map.file()+"; "+map.chart().notes().size()+" notes; "+map.chart().notes().stream().filter(Model.Note::slider).count()+" sliders");
    }
}
