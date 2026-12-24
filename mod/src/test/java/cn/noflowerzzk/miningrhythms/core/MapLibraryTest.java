package cn.noflowerzzk.miningrhythms.core;

import cn.noflowerzzk.miningrhythms.Config;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

public class MapLibraryTest {
    @TempDir Path temp;
    @Test void traversalIsRejected()throws Exception{var bytes=new ByteArrayOutputStream();try(var zip=new ZipOutputStream(bytes)){zip.putNextEntry(new ZipEntry("../danger"));zip.write(1);zip.closeEntry();}assertThrows(IOException.class,()->MapLibrary.parse(bytes.toByteArray(),null));assertFalse(Files.exists(temp.resolve("danger")));}
    @Test void samplesImportIdempotently()throws Exception{var library=new MapLibrary(temp);Path source=Path.of("../artifacts/maps/first-light.mrmap");var map=library.importFile(source);assertEquals("first-light-v3",map.id());assertEquals(3,map.chart().schemaVersion());assertEquals(map.hash(),library.importFile(source).hash());assertEquals(1,library.list().size());assertThrows(IOException.class,()->library.install(Files.readAllBytes(source),"bad-hash"));}
    @Test void configDoesNotSendTokensToRemoteHttp(){assertEquals("http://127.0.0.1:18340",Config.validateServer("http://127.0.0.1:18340/"));assertThrows(IllegalArgumentException.class,()->Config.validateServer("http://example.com"));assertThrows(IllegalArgumentException.class,()->Config.validateServer("https://user:password@example.com"));assertThrows(IllegalArgumentException.class,()->Config.validateServer("https://example.com/?token=bad"));}
    @Test void fractionalTimeCannotBeSilentlyTruncated()throws Exception{assertBadChart(false);}
    @Test void missingCoordinateCannotDefaultToZero()throws Exception{assertBadChart(true);}
    private void assertBadChart(boolean missing)throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var source=new ZipInputStream(Files.newInputStream(Path.of("../artifacts/maps/first-light.mrmap")));var output=new ZipOutputStream(bytes)){
            ZipEntry entry;while((entry=source.getNextEntry())!=null){byte[] content=source.readAllBytes();if(entry.getName().equals("chart.json")){
                var tree=com.google.gson.JsonParser.parseString(new String(content,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();var note=tree.getAsJsonArray("notes").get(0).getAsJsonObject();if(missing)note.remove("y");else note.addProperty("time",1500.5);content=tree.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            }output.putNextEntry(new ZipEntry(entry.getName()));output.write(content);output.closeEntry();}
        }assertThrows(IOException.class,()->MapLibrary.parse(bytes.toByteArray(),null));
    }
}
