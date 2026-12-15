package securechat.client.transfer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import securechat.codec.JavaSerializationCodec;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static securechat.constant.NetworkConstants.MAX_FILE_SIZE_BYTES;

class FileTransferServiceTest {

    @TempDir
    Path tempDir;

    private FileTransferService service;

    @BeforeEach
    void setUp() {
        service = new FileTransferService(
                message -> fail("Geçersiz dosya için mesaj gönderilmemeli"),
                new JavaSerializationCodec()
        );
    }

    @Test
    void shouldRejectNonPdfFile() throws IOException {
        Path file = tempDir.resolve("document.txt");
        Files.writeString(file, "Test content");

        assertThrows(IllegalArgumentException.class,
                () -> service.sendFile("client-2", file));
    }

    @Test
    void shouldRejectEmptyFile() throws IOException {
        Path file = tempDir.resolve("empty.pdf");
        Files.createFile(file);

        assertThrows(IllegalArgumentException.class,
                () -> service.sendFile("client-2", file));
    }

    @Test
    void shouldRejectFileExceedingMaximumSize() throws IOException {
        Path file = tempDir.resolve("large.pdf");

        try (RandomAccessFile randomAccessFile =
                     new RandomAccessFile(file.toFile(), "rw")) {
            randomAccessFile.setLength(MAX_FILE_SIZE_BYTES + 1);
        }

        assertThrows(IllegalArgumentException.class,
                () -> service.sendFile("client-2", file));
    }
}