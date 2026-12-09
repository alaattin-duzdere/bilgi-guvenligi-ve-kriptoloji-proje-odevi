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

    private final FrameProtocol frameProtocol;
    private final Object writeLock = new Object();

    private Socket socket;
    private InputStream in;
    private OutputStream out;

    public TcpClient(FrameProtocol frameProtocol) {
        this.frameProtocol = Objects.requireNonNull(frameProtocol);
    }

    public void connect(String host, int port) throws IOException {
        if (isConnected()) {
            throw new IllegalStateException("İstemci zaten bağlı");
        }

        Socket newSocket = new Socket();

        try {
            newSocket.connect(new InetSocketAddress(host, port), 5000);
            newSocket.setTcpNoDelay(true);

            in = new BufferedInputStream(newSocket.getInputStream());
            out = new BufferedOutputStream(newSocket.getOutputStream());

            socket = newSocket;

        } catch (IOException | RuntimeException e) {
            try {
                newSocket.close();
            } catch (IOException closeException) {
                e.addSuppressed(closeException);
            }

            throw e;
        }
    }

    public void send(byte[] payload) throws IOException {
        ensureConnected();

        synchronized (writeLock) {
            frameProtocol.write(out, payload);
        }
    }

    public Optional<byte[]> receive() throws IOException {
        ensureConnected();
        return frameProtocol.read(in);
    }

    public boolean isConnected() {
        return socket != null
                && socket.isConnected()
                && !socket.isClosed();
    }

    private void ensureConnected() {
        if (!isConnected()) {
            throw new IllegalStateException("Sunucuya bağlı değil");
        }
    }

    @Override
    public void close() throws IOException {
        if (socket != null) {
            socket.close();
        }
    }
}