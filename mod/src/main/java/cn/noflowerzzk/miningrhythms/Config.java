package cn.noflowerzzk.miningrhythms;

import java.io.IOException;
import java.net.URI;
import java.nio.file.*;
import static cn.noflowerzzk.miningrhythms.core.Model.JSON;
import cn.noflowerzzk.miningrhythms.core.MapLibrary;

public final class Config {
    public String server="http://127.0.0.1:18340";
    public int offset=0;
    public double volume=.6;
    public double hitsoundVolume=.8;
    public boolean noteGlow=true;
    public static Config load(Path root)throws IOException {
        Files.createDirectories(root);Path file=root.resolve("config.json");
        Config c=Files.exists(file)?JSON.fromJson(Files.readString(file),Config.class):new Config();
        if(c==null)c=new Config();c.server=validateServer(c.server);c.offset=Math.clamp(c.offset,-500,500);c.volume=Double.isFinite(c.volume)?Math.clamp(c.volume,0,1):.6;c.hitsoundVolume=Double.isFinite(c.hitsoundVolume)?Math.clamp(c.hitsoundVolume,0,1):.8;return c;
    }
    public static String validateServer(String input){
        URI uri=URI.create(input.strip());String host=uri.getHost();
        boolean loopback="127.0.0.1".equals(host)||"localhost".equals(host)||"[::1]".equals(host);
        if(host==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||!(uri.getPath().isEmpty()||"/".equals(uri.getPath()))||!("https".equals(uri.getScheme())||("http".equals(uri.getScheme())&&loopback)))throw new IllegalArgumentException("服务器须为 HTTPS；仅本机允许 HTTP");
        return input.strip().replaceAll("/+$","");
    }
    public void save(Path root)throws IOException{server=validateServer(server);Path tmp=root.resolve("config.tmp");Files.writeString(tmp,JSON.toJson(this));MapLibrary.atomicMove(tmp,root.resolve("config.json"));}
}
