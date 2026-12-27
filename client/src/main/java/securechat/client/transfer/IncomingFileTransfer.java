package securechat.client.transfer;

import securechat.protocol.FileChunk;
import securechat.protocol.FileStartPayload;
import static securechat.constant.NetworkConstants.MAX_CHUNK_SIZE_BYTES;
import static securechat.constant.NetworkConstants.MAX_FILE_SIZE_BYTES;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

final class IncomingFileTransfer implements AutoCloseable {

    private final FileStartPayload metadata;
    private final Path temporaryFile;
    private final OutputStream output;
    private final MessageDigest digest;

    private int receivedChunks;
    private long receivedBytes;
    private boolean completed;

    IncomingFileTransfer(
            FileStartPayload metadata,
            Path downloadDirectory
    ) throws IOException {

        this.metadata = Objects.requireNonNull(metadata);

        validateMetadata();

        this.digest = createDigest();

        Files.createDirectories(downloadDirectory);

        this.temporaryFile = Files.createTempFile(
                downloadDirectory,
                "transfer-",
                ".part"
        );

        try {
            this.output = Files.newOutputStream(temporaryFile);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException cleanupException) {
                e.addSuppressed(cleanupException);
            }

            throw e;
        }
    }

    void append(FileChunk chunk) throws IOException {

        if (completed) {
            throw new IOException("Transfer zaten tamamlandı");
        }

        validateChunk(chunk);

        byte[] data = chunk.getData();

        output.write(data);
        digest.update(data);

        receivedChunks++;
        receivedBytes += data.length;
    }

    Path complete(byte[] expectedHash) throws IOException {

        if (completed) {
            throw new IOException("Transfer zaten tamamlandı");
        }

        if (receivedChunks != metadata.totalChunks()
                || receivedBytes != metadata.totalFileSize()) {

            throw new IOException("Dosya transferi eksik");
        }

        if (expectedHash == null
                || !MessageDigest.isEqual(
                digest.digest(), expectedHash
        )) {

            throw new IOException("Dosya bütünlüğü doğrulanamadı");
        }

        output.close();

        completed = true;

        return temporaryFile;
    }

    private void validateMetadata() throws IOException {

        long fileSize = metadata.totalFileSize();
        int totalChunks = metadata.totalChunks();

        if (fileSize <= 0 || fileSize > MAX_FILE_SIZE_BYTES) {
            throw new IOException("Geçersiz dosya boyutu");
        }

        long minimumChunks =
                (fileSize + MAX_CHUNK_SIZE_BYTES - 1)
                        / MAX_CHUNK_SIZE_BYTES;

        if (totalChunks < minimumChunks || totalChunks > fileSize) {
            throw new IOException("Geçersiz toplam parça sayısı");
        }
    }

    private void validateChunk(FileChunk chunk) throws IOException {

        if (!Objects.equals(metadata.fileId(), chunk.getFileId())
                || !Objects.equals(metadata.fileName(), chunk.getFileName())
                || metadata.totalChunks() != chunk.getTotalChunks()
                || metadata.totalFileSize() != chunk.getTotalFileSize()) {

            throw new IOException("Transfer bilgileri eşleşmiyor");
        }

        if (receivedChunks >= metadata.totalChunks()
                || chunk.getSequenceNumber() != receivedChunks) {

            throw new IOException("Geçersiz parça sıra numarası");
        }

        byte[] data = chunk.getData();

        if (data == null
                || data.length == 0
                || data.length > MAX_CHUNK_SIZE_BYTES) {

            throw new IOException("Geçersiz parça boyutu");
        }

        if (receivedBytes + data.length > metadata.totalFileSize()) {
            throw new IOException("Dosya boyutu sınırı aşıldı");
        }
    }

    private MessageDigest createDigest() {

        try {
            return MessageDigest.getInstance("SHA-256");

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256 algoritması bulunamadı", e
            );
        }
    }

    FileStartPayload getMetadata() {
        return metadata;
    }

    @Override
    public void close() throws IOException {

        IOException failure = null;

        try {
            output.close();
        } catch (IOException e) {
            failure = e;
        }

        if (!completed) {
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException e) {

                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }

        if (failure != null) {
            throw failure;
        }
    }
}