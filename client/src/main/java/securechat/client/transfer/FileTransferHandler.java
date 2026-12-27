package securechat.client.transfer;

import securechat.client.dispatch.MessageHandler;
import securechat.codec.Codec;
import securechat.protocol.FileChunk;
import securechat.protocol.FileEndPayload;
import securechat.protocol.FileStartPayload;
import securechat.protocol.Message;
import static securechat.constant.NetworkConstants.MAX_INCOMING_TRANSFERS;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

public final class  FileTransferHandler implements MessageHandler, AutoCloseable {

    private static final System.Logger LOG = System.getLogger(FileTransferHandler.class.getName());

    private final Codec codec;
    private final Path downloadDirectory;
    private final Consumer<ReceivedFile> onFileReceived;
    private final Consumer<Exception> errorHandler;

    private final Map<TransferKey, IncomingFileTransfer> transfers = new HashMap<>();

    private record TransferKey(String senderId, String fileId) {}

    public FileTransferHandler(
            Codec codec,
            Path downloadDirectory,
            Consumer<ReceivedFile> onFileReceived,
            Consumer<Exception> errorHandler
    ) {
        this.codec = Objects.requireNonNull(codec);
        this.downloadDirectory = Objects.requireNonNull(downloadDirectory)
                .toAbsolutePath()
                .normalize();

        this.onFileReceived = Objects.requireNonNull(onFileReceived);
        this.errorHandler = Objects.requireNonNull(errorHandler);
    }

    @Override
    public synchronized void handle(Message message) {

        try {
            switch (message.getType()) {
                case FILE_START -> handleStart(message);
                case FILE_CHUNK -> handleChunk(message);
                case FILE_END -> handleEnd(message);

                default -> throw new IllegalArgumentException("Desteklenmeyen dosya mesajı");
            }

        } catch (IOException | RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "Gelen dosya işlenemedi", e);
            errorHandler.accept(e);
        }
    }

    private void handleStart(Message message) throws IOException {

        FileStartPayload payload = codec.decode(
                message.getPayload(),
                FileStartPayload.class
        );

        validateFileName(payload.fileName());

        TransferKey key = createKey(message, payload.fileId());

        if (transfers.containsKey(key)) {
            throw new IOException("Transfer zaten mevcut");
        }

        if (transfers.size() >= MAX_INCOMING_TRANSFERS) {
            throw new IOException("Aktif dosya transferi sınırına ulaşıldı");
        }

        IncomingFileTransfer transfer = new IncomingFileTransfer(
                payload,
                downloadDirectory
        );

        transfers.put(key, transfer);
        LOG.log(System.Logger.Level.INFO, "Dosya alımı başladı: {0}, {1} B", message.getSenderId(), payload.totalFileSize());
    }

    private void handleChunk(Message message) throws IOException {

        FileChunk chunk = codec.decode(
                message.getPayload(),
                FileChunk.class
        );

        TransferKey key = createKey(message, chunk.getFileId());

        IncomingFileTransfer transfer = getTransfer(key);

        try {
            transfer.append(chunk);

        } catch (IOException | RuntimeException e) {
            abortTransfer(key, e);
            throw e;
        }
    }

    private void handleEnd(Message message) throws IOException {

        FileEndPayload payload = codec.decode(
                message.getPayload(),
                FileEndPayload.class
        );

        TransferKey key = createKey(message, payload.fileId());

        IncomingFileTransfer transfer = getTransfer(key);

        transfers.remove(key);

        Path temporaryFile = null;
        ReceivedFile receivedFile;

        try (transfer) {

            temporaryFile = transfer.complete(payload.sha256());

            FileStartPayload metadata = transfer.getMetadata();

            Path savedFile = saveFile(
                    temporaryFile,
                    metadata.fileName()
            );

            receivedFile = new ReceivedFile(
                    message.getSenderId(),
                    message.getSenderName(),
                    metadata.fileId(),
                    metadata.fileName(),
                    savedFile,
                    metadata.totalFileSize(),
                    message.getTimestamp()
            );

        } catch (IOException | RuntimeException e) {

            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (IOException cleanupException) {
                    e.addSuppressed(cleanupException);
                }
            }

            throw e;
        }

        LOG.log(System.Logger.Level.INFO, "Dosya doğrulandı ve kaydedildi: {0}, {1} B", receivedFile.senderId(), receivedFile.fileSize());
        onFileReceived.accept(receivedFile);
    }

    private TransferKey createKey(Message message, String fileId)
            throws IOException {

        String senderId = message.getSenderId();

        if (senderId == null || senderId.isBlank()
                || fileId == null || fileId.isBlank()
                || fileId.length() > 64) {

            throw new IOException("Geçersiz transfer kimliği");
        }

        return new TransferKey(senderId, fileId);
    }

    private IncomingFileTransfer getTransfer(TransferKey key)
            throws IOException {

        IncomingFileTransfer transfer = transfers.get(key);

        if (transfer == null) {
            throw new IOException("Dosya transferi bulunamadı");
        }

        return transfer;
    }

    private void validateFileName(String fileName) throws IOException {

        if (fileName == null
                || fileName.isBlank()
                || fileName.length() > 200
                || !fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || fileName.chars().anyMatch(
                c -> Character.isISOControl(c)
                        || "\\/:*?\"<>|".indexOf(c) >= 0
        )) {

            throw new IOException("Geçersiz dosya adı");
        }

        String baseName = fileName.substring(
                0, fileName.length() - 4
        );

        if (baseName.isBlank()) {
            throw new IOException("Geçersiz dosya adı");
        }

        String deviceName = baseName.split("\\.", 2)[0]
                .stripTrailing()
                .toUpperCase(Locale.ROOT);

        if (deviceName.matches(
                "CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³]"
        )) {
            throw new IOException("Ayrılmış dosya adı kullanılamaz");
        }
    }

    private Path saveFile(Path temporaryFile, String fileName)
            throws IOException {

        String baseName = fileName.substring(
                0, fileName.length() - 4
        );

        String extension = fileName.substring(
                fileName.length() - 4
        );

        int index = 0;

        while (true) {

            String candidateName = index == 0
                    ? fileName
                    : baseName + "-" + index + extension;

            Path target = downloadDirectory.resolve(candidateName);

            try {
                return Files.move(temporaryFile, target);

            } catch (FileAlreadyExistsException e) {
                index++;
            }
        }
    }

    private void abortTransfer(TransferKey key, Exception cause) {

        IncomingFileTransfer transfer = transfers.remove(key);

        if (transfer != null) {
            try {
                transfer.close();
            } catch (IOException e) {
                cause.addSuppressed(e);
            }
        }
    }

    @Override
    public synchronized void close() throws IOException {

        IOException failure = null;

        for (IncomingFileTransfer transfer : transfers.values()) {

            try {
                transfer.close();

            } catch (IOException e) {

                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }

        transfers.clear();

        if (failure != null) {
            throw failure;
        }
    }
}