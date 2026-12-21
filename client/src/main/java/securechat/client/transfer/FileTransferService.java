package securechat.client.transfer;

import securechat.client.channel.MessageSender;
import securechat.codec.Codec;
import securechat.protocol.FileChunk;
import securechat.protocol.FileEndPayload;
import securechat.protocol.FileStartPayload;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import java.util.function.IntConsumer;
import static securechat.constant.NetworkConstants.DEFAULT_CHUNK_SIZE_BYTES;
import static securechat.constant.NetworkConstants.MAX_FILE_SIZE_BYTES;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public final class FileTransferService {

    private static final System.Logger LOG = System.getLogger(FileTransferService.class.getName());

    private final MessageSender sender;
    private final Codec codec;

    public FileTransferService(MessageSender sender, Codec codec) {
        this.sender = Objects.requireNonNull(sender);
        this.codec = Objects.requireNonNull(codec);
    }

    public void sendFile(String receiverId, Path file) throws IOException {

        sendFile(receiverId, file, percentage -> {});
    }

    public void sendFile(
            String receiverId,
            Path file,
            IntConsumer progressListener
    ) throws IOException {

        Objects.requireNonNull(receiverId);
        Objects.requireNonNull(file);
        Objects.requireNonNull(progressListener);

        if (receiverId.isBlank()) {
            throw new IllegalArgumentException("Alıcı kimliği boş olamaz");
        }

        long fileSize = validateFile(file);

        String fileName = file.getFileName().toString();
        String fileId = UUID.randomUUID().toString();

        int totalChunks = (int) (
                (fileSize + DEFAULT_CHUNK_SIZE_BYTES - 1) / DEFAULT_CHUNK_SIZE_BYTES
        );

        MessageDigest digest = createDigest();

        try (InputStream input = Files.newInputStream(file)) {

            send(
                    MessageType.FILE_START,
                    receiverId,
                    new FileStartPayload(
                            fileId,
                            fileName,
                            totalChunks,
                            fileSize
                    )
            );

            LOG.log(System.Logger.Level.INFO, "Dosya gönderimi başladı: {0}, {1} B, {2} parça", receiverId, fileSize, totalChunks);
            long remainingBytes = fileSize;
            int lastPercentage = 0;

            for (int sequence = 0; sequence < totalChunks; sequence++) {

                int expectedSize = (int) Math.min(
                        DEFAULT_CHUNK_SIZE_BYTES, remainingBytes
                );

                byte[] data = input.readNBytes(expectedSize);

                if (data.length != expectedSize) {
                    throw new IOException("Dosya boyutu transfer sırasında değişti");
                }

                digest.update(data);

                send(
                        MessageType.FILE_CHUNK,
                        receiverId,
                        new FileChunk(
                                fileId,
                                fileName,
                                sequence,
                                totalChunks,
                                fileSize,
                                data
                        )
                );

                remainingBytes -= data.length;

                long sentBytes = fileSize - remainingBytes;

                int percentage = (int) Math.min(99, sentBytes * 100 / fileSize);

                if (percentage > lastPercentage) {
                    lastPercentage = percentage;
                    progressListener.accept(percentage);
                }
            }

            if (input.read() != -1) {
                throw new IOException("Dosya boyutu transfer sırasında değişti");
            }

            send(
                    MessageType.FILE_END,
                    receiverId,
                    new FileEndPayload(fileId, digest.digest())
            );
        }catch (IOException | IllegalStateException e) {
            LOG.log(System.Logger.Level.WARNING, "Dosya gönderilemedi", e);
            throw e;
        }
        progressListener.accept(100);
        LOG.log(System.Logger.Level.INFO, "Dosya gönderimi tamamlandı: {0}", receiverId);
    }

    private long validateFile(Path file) throws IOException {

        if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
            throw new IllegalArgumentException("Dosya bulunamadı veya okunamıyor");
        }

        String fileName = file.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        if (!fileName.endsWith(".pdf")) {
            throw new IllegalArgumentException("Yalnızca PDF dosyaları gönderilebilir");
        }

        long fileSize = Files.size(file);

        if (fileSize <= 0 || fileSize > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("Dosya boyutu 0 ile 50 MiB arasında olmalıdır");
        }

        return fileSize;
    }

    private void send(
            MessageType type,
            String receiverId,
            Serializable payload
    ) throws IOException {

        Message message = new Message(
                type,
                null,
                null,
                receiverId,
                codec.encode(payload)
        );

        sender.send(message);
    }

    private MessageDigest createDigest() {

        try {
            return MessageDigest.getInstance("SHA-256");

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algoritması bulunamadı", e);
        }
    }
}