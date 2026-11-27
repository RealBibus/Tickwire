package tickwire.snake.server;

import tickwirecore.net.NetInfo;
import tickwire.snake.core.GameConfig;
import tickwire.snake.net.Net;

import java.util.concurrent.CountDownLatch;

/**
 * Headless dedicated snake server. Start it from the console and let clients create
 * their own lobbies; no window and no local player are created.
 *
 * <pre>
 * java -cp "TickwireSnake.jar;TickwireCore.jar" tickwire.snake.server.StandaloneServer --port=45800
 * </pre>
 */
public final class StandaloneServer {

    public static void main(String[] args) throws Exception {
        int port = 45800;
        String name = null;

        for (String arg : args) {
            if (arg.startsWith("--port=")) port = parseInt(arg.substring("--port=".length()), port);
            if (arg.startsWith("--name=")) name = arg.substring("--name=".length());
        }

        GameConfig cfg = new GameConfig();
        String serverName = name == null || name.isBlank() ? "Snake server" : name;

        GameServer server = new GameServer(port, serverName, cfg);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "dedicated-server-stop"));

        System.out.println();
        System.out.println("  " + serverName + " ready");
        System.out.println("  game     snake");
        System.out.println("  address  " + NetInfo.primaryIp() + ":" + server.port());
        System.out.println("  clients  join this address, then create a lobby");
        System.out.println("  stop     Ctrl+C");
        System.out.println();

        new CountDownLatch(1).await();
    }

    private static int parseInt(String value, int fallback) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= 0 && parsed <= 65535 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
