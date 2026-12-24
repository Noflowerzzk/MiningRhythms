package cn.noflowerzzk.miningrhythms;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.slf4j.LoggerFactory;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.*;
import cn.noflowerzzk.miningrhythms.core.MapLibrary;
import cn.noflowerzzk.miningrhythms.ui.LibraryScreen;

public final class MiningRhythms implements ClientModInitializer {
    public static final org.slf4j.Logger LOG=LoggerFactory.getLogger("MiningRhythms");
    public static final ExecutorService IO=Executors.newFixedThreadPool(2,Thread.ofPlatform().daemon().name("MiningRhythms IO ",0).factory());
    public static final ScheduledExecutorService CLOCK=Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("MiningRhythms clock").factory());
    public static Path root;
    public static Config config;
    public static Api api;
    public static MapLibrary library;
    public static Outbox outbox;
    public static volatile String status="本地练习";
    public static final boolean SMOKE=Boolean.getBoolean("miningrhythms.smoke");
    @Override public void onInitializeClient(){
        try{
            root=FabricLoader.getInstance().getGameDir().resolve("miningrhythms");config=Config.load(root);api=new Api(config.server);library=new MapLibrary(root);outbox=new Outbox(root);
            CLOCK.scheduleWithFixedDelay(()->IO.submit(()->{try{outbox.flush(api);}catch(Exception e){LOG.debug("Deferred upload retry: {}",Outbox.safeMessage(e));}}),10,30,TimeUnit.SECONDS);
            Runtime.getRuntime().addShutdownHook(new Thread(()->{CLOCK.shutdownNow();IO.shutdownNow();}));
        }catch(Exception e){throw new IllegalStateException("Cannot initialize MiningRhythms local storage",e);}
    }
    @FunctionalInterface public interface Task<T>{T run()throws Exception;}
    public static <T> void task(Task<T> work,Consumer<T> done,Consumer<String> fail){
        IO.submit(()->{try{T value=work.run();MinecraftClient.getInstance().execute(()->done.accept(value));}catch(Exception e){String message=Outbox.safeMessage(e);MinecraftClient.getInstance().execute(()->fail.accept(message));}});
    }
    public static void authenticate(){task(()->{api.authenticate();outbox.flush(api);return api.name;},name->status=name+" · 已登录",error->status="离线练习");}
    public static void open(Screen parent){MinecraftClient.getInstance().setScreen(new LibraryScreen(parent));}
}
