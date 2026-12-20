package securechat.client.net;

import securechat.framing.FrameProtocol;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Objects;
import java.util.Optional;

public final class TcpClient implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(TcpClient.class.getName());

    private final FrameProtocol frameProtocol;
    private final Object writeLock = new Object();

    private volatile Connection connection;

    private record Connection(Socket socket, InputStream in, OutputStream out) {}

    public TcpClient(FrameProtocol frameProtocol) {
        this.frameProtocol = Objects.requireNonNull(frameProtocol);
    }

    public synchronized void connect(String host, int port) throws IOException {

        if (isConnected()) {
            throw new IllegalStateException("İstemci zaten bağlı");
        }

        Socket newSocket = new Socket();

        try {
            newSocket.connect(new InetSocketAddress(host, port), 5000);

            newSocket.setTcpNoDelay(true);

            InputStream in = new BufferedInputStream(newSocket.getInputStream());

            OutputStream out = new BufferedOutputStream(newSocket.getOutputStream());

            connection = new Connection(newSocket, in, out);

            LOG.log(System.Logger.Level.INFO, "TCP bağlantısı kuruldu: {0}:{1}", host, Integer.toString(port));
        } catch (IOException | RuntimeException e) {

            try {
                newSocket.close();
            } catch (IOException closeException) {
                e.addSuppressed(closeException);
            }

            LOG.log(System.Logger.Level.WARNING, "TCP bağlantısı kurulamadı", e);
            throw e;
        }
    }

    public void send(byte[] payload) throws IOException {

        Connection active = requireConnection();

        synchronized (writeLock) {
            frameProtocol.write(active.out(), payload);
        }
    }

    public Optional<byte[]> receive() throws IOException {

        Connection active = requireConnection();

        return frameProtocol.read(active.in());
    }

    public boolean isConnected() {

        Connection active = connection;

        return active != null
                && active.socket().isConnected()
                && !active.socket().isClosed();
    }

    private Connection requireConnection() {

        Connection active = connection;

        if (active == null
                || !active.socket().isConnected()
                || active.socket().isClosed()) {

            throw new IllegalStateException("Sunucuya bağlı değil");
        }

        return active;
    }

    @Override
    public synchronized void close() throws IOException {

        Connection active = connection;

        connection = null;

        if (active != null) {
            try {
                active.socket().close();
                LOG.log(System.Logger.Level.INFO, "TCP bağlantısı kapandı");
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "TCP bağlantısı kapatılamadı", e);
                throw e;
            }
        }
    }
}