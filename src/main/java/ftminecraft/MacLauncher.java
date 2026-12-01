package ftminecraft;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Sur macOS, GLFW doit tourner sur le premier thread du processus
 */
final class MacLauncher {

    private static final String RELAUNCHED = "ftminecraft.relaunched";

    private MacLauncher() {}

    static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().startsWith("mac");
    }

    /** Vrai sur un Mac lancé sans -XstartOnFirstThread. */
    static boolean needsRelaunch() {
        return isMac() && !"1".equals(System.getenv("JAVA_STARTED_ON_FIRST_THREAD_" + ProcessHandle.current().pid()))
                && System.getProperty(RELAUNCHED) == null;
    }

    /** Relance la même commande avec -XstartOnFirstThread, attend la fin du jeu et renvoie son code de sortie. */
    static int relaunch(String[] args) throws IOException, InterruptedException {
        String java = ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        List<String> command = new ArrayList<>();
        command.add(java);
        command.add("-XstartOnFirstThread");
        command.add("-D" + RELAUNCHED + "=true");
        command.addAll(ManagementFactory.getRuntimeMXBean().getInputArguments());
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Main.class.getName());
        command.addAll(List.of(args));
        return new ProcessBuilder(command).inheritIO().start().waitFor();
    }
}
