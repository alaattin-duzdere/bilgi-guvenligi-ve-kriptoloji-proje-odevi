package securechat.transfer;

import securechat.protocol.FileStartPayload;
import securechat.protocol.FileStartPayload;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Sunucuya gelmekte olan tek bir dosyanın durumu. Parçalar sırayla (0'dan başlayarak) eklenir.
 */
public final class IncomingTransfer {

    private final String ownerId;
    private final String receiverId;
    private final FileStartPayload start;
    private final FileSink sink;
    private final MessageDigest digest;
    private int nextSequence;
    private long receivedBytes;

    public IncomingTransfer(String ownerId, String receiverId, FileStartPayload start, FileSink sink) {
        this.ownerId = ownerId;
        this.receiverId = receiverId;
        this.start = start;
        this.sink = sink;
        try {
            this.digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 her JVM'de bulunmak zorunda", e);
        }
    }

    public String ownerId() { return ownerId; }
    public String receiverId() { return receiverId; }
    public String fileId() { return start.fileId(); }
    public String fileName() { return start.fileName(); }
    public int totalChunks() { return start.totalChunks(); }
    public long totalFileSize() { return start.totalFileSize(); }
    public int nextSequence() { return nextSequence; }
    public long receivedBytes() { return receivedBytes; }

    public void append(byte[] data) throws IOException {
        sink.write(data);
        digest.update(data);
        nextSequence++;
        receivedBytes += data.length;
    }

    public boolean isComplete() {
        return nextSequence == start.totalChunks() && receivedBytes == start.totalFileSize();
    }

    /** Tek seferlik: çağrıdan sonra özet sıfırlanır. */
    public byte[] sha256() { return digest.digest(); }

    public String commit() throws IOException { return sink.commit(); }

    public void abort() { sink.abort(); }
}
