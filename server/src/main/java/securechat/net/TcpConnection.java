package securechat.net;

import securechat.core.Connection;
import securechat.framing.FrameProtocol;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketAddress;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

final class TcpConnection implements Connection {

    private final String id = UUID.randomUUID().toString();
    private final Socket socket;
    private final FrameProtocol frameProtocol;
    private final InputStream in;
    private final OutputStream out;
    private final Object writeLock = new Object();

    TcpConnection(Socket socket, FrameProtocol frameProtocol) throws IOException {
        this.socket = socket;
        this.frameProtocol = frameProtocol;
        this.in = new BufferedInputStream(socket.getInputStream());
        this.out = new BufferedOutputStream(socket.getOutputStream());
    }

    @Override public String id() { return id; }

    @Override public SocketAddress remoteAddress() { return socket.getRemoteSocketAddress(); }

    @Override
    public void setReadTimeout(Duration timeout) throws IOException {
        socket.setSoTimeout(Math.toIntExact(timeout.toMillis())); // 0 = sınırsız
    }

    @Override
    public Optional<byte[]> receive() throws IOException {
        return frameProtocol.read(in);
    }

    @Override
    public void send(byte[] payload) throws IOException {
        synchronized (writeLock) {
            frameProtocol.write(out, payload);
        }
    }

    @Override public boolean isOpen() { return !socket.isClosed(); }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {}
    }
}
