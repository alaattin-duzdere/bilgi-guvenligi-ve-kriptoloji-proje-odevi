package securechat.client.transfer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import securechat.codec.JavaSerializationCodec;
import securechat.codec.Codec;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.protocol.FileChunk;
import securechat.protocol.FileStartPayload;
import securechat.protocol.FileEndPayload;

import java.io.IOException;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class FileTransferHandlerTest {

    private static final String SENDER_ID = "client-1";
    private static final String RECEIVER_ID = "client-2";
    private static final String FILE_ID = "test-transfer";
    private static final String FILE_NAME = "document.pdf";

    private static final byte[] FILE_DATA = {1, 2, 3, 4};

    @TempDir
    Path downloadDirectory;

    private Codec codec;
    private FileTransferHandler handler;

    private List<ReceivedFile> receivedFiles;
    private List<Exception> errors;

    @BeforeEach
    void setUp() {
        codec = new JavaSerializationCodec();

        receivedFiles = new ArrayList<>();
        errors = new ArrayList<>();

        handler = new FileTransferHandler(
                codec,
                downloadDirectory,
                receivedFiles::add,
                errors::add
        );
    }

    @AfterEach
    void tearDown() throws IOException {
        handler.close();
    }

    @Test
    void shouldRejectInvalidChunkSequence() throws IOException {
        startTransfer(2, FILE_DATA.length);

        sendChunk(1, 2, FILE_DATA.length, new byte[]{1, 2});

        assertEquals(1, errors.size());
        assertTrue(receivedFiles.isEmpty());
        assertDownloadDirectoryEmpty();
    }

    @Test
    void shouldRejectIncompleteTransfer() throws Exception {
        startTransfer(2, FILE_DATA.length);

        sendChunk(0, 2, FILE_DATA.length, new byte[]{1, 2});

        endTransfer(calculateHash(FILE_DATA));

        assertEquals(1, errors.size());
        assertTrue(receivedFiles.isEmpty());
        assertDownloadDirectoryEmpty();
    }

    @Test
    void shouldRejectInvalidChecksum() throws Exception {
        startTransfer(1, FILE_DATA.length);

        sendChunk(0, 1, FILE_DATA.length, FILE_DATA);

        byte[] invalidHash = calculateHash(FILE_DATA);
        invalidHash[0] ^= 1;

        endTransfer(invalidHash);

        assertEquals(1, errors.size());
        assertTrue(receivedFiles.isEmpty());
        assertDownloadDirectoryEmpty();
    }

    @Test
    void shouldCleanUpIncompleteTransferOnClose() throws IOException {
        startTransfer(2, FILE_DATA.length);

        sendChunk(0, 2, FILE_DATA.length, new byte[]{1, 2});

        try (Stream<Path> files = Files.list(downloadDirectory)) {
            assertEquals(1, files.count());
        }

        handler.close();

        assertTrue(errors.isEmpty());
        assertTrue(receivedFiles.isEmpty());
        assertDownloadDirectoryEmpty();
    }

    private void startTransfer(int totalChunks, long totalFileSize)
            throws IOException {

        FileStartPayload payload = new FileStartPayload(
                FILE_ID,
                FILE_NAME,
                totalChunks,
                totalFileSize
        );

        handler.handle(createMessage(MessageType.FILE_START, payload));
    }

    private void sendChunk(
            int sequenceNumber,
            int totalChunks,
            long totalFileSize,
            byte[] data
    ) throws IOException {

        FileChunk chunk = new FileChunk(
                FILE_ID,
                FILE_NAME,
                sequenceNumber,
                totalChunks,
                totalFileSize,
                data
        );

        handler.handle(createMessage(MessageType.FILE_CHUNK, chunk));
    }

    private void endTransfer(byte[] checksum) throws IOException {
        FileEndPayload payload = new FileEndPayload(FILE_ID, checksum);

        handler.handle(createMessage(MessageType.FILE_END, payload));
    }

    private Message createMessage(
            MessageType type,
            Serializable payload
    ) throws IOException {

        return new Message(
                type,
                null,
                SENDER_ID,
                RECEIVER_ID,
                codec.encode(payload)
        );
    }

    private byte[] calculateHash(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private void assertDownloadDirectoryEmpty() throws IOException {
        try (Stream<Path> files = Files.list(downloadDirectory)) {
            assertEquals(0, files.count());
        }
    }
}