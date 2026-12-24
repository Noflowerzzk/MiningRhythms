package cn.noflowerzzk.miningrhythms;
import org.junit.platform.launcher.core.*;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;
import java.io.*;
import java.nio.file.*;
public class TestLauncher {
    public static void main(String[] args)throws Exception {
        var listener=new SummaryGeneratingListener();var launcher=LauncherFactory.create();launcher.registerTestExecutionListeners(listener);
        launcher.execute(LauncherDiscoveryRequestBuilder.request().selectors(selectPackage("cn.noflowerzzk.miningrhythms")).build());
        var summary=listener.getSummary();summary.printTo(new PrintWriter(System.out));summary.printFailuresTo(new PrintWriter(System.out));
        Files.createDirectories(Path.of("build/reports/tests"));try(var writer=new PrintWriter("build/reports/tests/core-summary.txt")){summary.printTo(writer);summary.printFailuresTo(writer);}
        if(summary.getTestsFoundCount()<35||summary.getTotalFailureCount()>0)throw new AssertionError("Core tests failed or were not discovered");
    }
}
