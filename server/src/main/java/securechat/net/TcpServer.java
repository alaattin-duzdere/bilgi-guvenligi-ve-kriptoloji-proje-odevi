package securechat.net;

import securechat.core.Connection;
import securechat.core.ConnectionHandler;
import securechat.core.Server;
import securechat.framing.FrameProtocol;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class TcpServer implements Server {

    private static final System.Logger LOG = System.getLogger(TcpServer.class.getName());

    private final ServerConfig config;
    private final FrameProtocol frameProtocol;
    private final ConnectionHandler handler;

    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Connection> activeConnections = ConcurrentHashMap.newKeySet();

    private volatile ServerSocket serverSocket;
    private volatile boolean running;
    private Thread acceptThread;

    public TcpServer(ServerConfig config, FrameProtocol frameProtocol, ConnectionHandler handler) {
        this.config = config;
        this.frameProtocol = frameProtocol;
        this.handler = handler;
    }

    @Override
    public synchronized void start() throws IOException {
        if (running) throw new IllegalStateException("Sunucu zaten çalışıyor");

        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(config.port()));
        serverSocket = ss;
        running = true;

        acceptThread = Thread.ofPlatform().name("accept-loop").start(this::acceptLoop);
        LOG.log(System.Logger.Level.INFO, "Sunucu dinliyor: port {0}", ss.getLocalPort());
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                workers.submit(() -> serve(socket));
            } catch (IOException e) {
                if (running) {
                    LOG.log(System.Logger.Level.ERROR, "accept hatası", e);
                }
            }
        }
    }

    private void serve(Socket socket) {
        TcpConnection connection = null;
        try {
            socket.setTcpNoDelay(true);
            connection = new TcpConnection(socket, frameProtocol);
            activeConnections.add(connection);
            LOG.log(System.Logger.Level.INFO, "Bağlandı: {0} ({1})",
                    connection.id(), connection.remoteAddress());

            handler.handle(connection);
        } catch (Exception e) {
            if (running) {
                LOG.log(System.Logger.Level.WARNING, "Bağlantı hatası: " + e, e);
            }
        } finally {
            if (connection != null) {
                activeConnections.remove(connection);
                connection.close();
                LOG.log(System.Logger.Level.INFO, "Ayrıldı: {0}", connection.id());
            } else {
                try { socket.close(); } catch (IOException ignored) { }
            }
        }
    }

    @Override
    public synchronized void stop() {
        if (!running) return;
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) { }

        activeConnections.forEach(Connection::close);
        workers.shutdown();
        try {
            if (!workers.awaitTermination(5, TimeUnit.SECONDS)) {
                workers.shutdownNow();
            }
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
        LOG.log(System.Logger.Level.INFO, "Sunucu durduruldu");
    }

    @Override
    public int localPort() {
        return serverSocket.getLocalPort();
    }
}
