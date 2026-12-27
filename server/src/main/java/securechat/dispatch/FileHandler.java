package securechat.dispatch;

import securechat.codec.Codec;
import securechat.codec.CodecException;
import securechat.protocol.ErrorCode;
import securechat.protocol.FileChunk;
import securechat.protocol.FileEndPayload;
import securechat.protocol.FileStartPayload;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.message.ServerMessages;
import securechat.routing.Router;
import securechat.session.Session;
import securechat.session.SessionRegistry;
import securechat.transfer.FileSink;
import securechat.transfer.FileStore;
import securechat.transfer.IncomingTransfer;
import securechat.transfer.TransferPolicy;
import securechat.transfer.TransferRegistry;
import securechat.transfer.TransferRejectedException;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Set;

/**
 * FILE_START / FILE_CHUNK / FILE_END: doğrular, diske yazar, alıcıya iletir.
 *
 * Bu sınıfın kendisi durumsuzdur; devam eden transferler TransferRegistry'dedir.
 * Her gelen mesaj aynı bağlantı thread'inden sırayla işlenir, yani bir transferin parçaları
 * birbiriyle yarışmaz. Parçalar doğrulandıktan hemen sonra (END'i beklemeden) iletilir;
 * bu yüzden alıcı, FILE_END'deki özeti kendisi de doğrulamalıdır.
 */
public final class FileHandler implements MessageHandler {

    private static final System.Logger LOG = System.getLogger(FileHandler.class.getName());
    private static final int MAX_FILE_ID_LENGTH = 64;

    private final Codec codec;
    private final FileStore store;
    private final TransferPolicy policy;
    private final TransferRegistry transfers;
    private final SessionRegistry sessions;
    private final Router router;
    private final ServerMessages serverMessages;

    public FileHandler(Codec codec, FileStore store, TransferPolicy policy, TransferRegistry transfers,
                       SessionRegistry sessions, Router router, ServerMessages serverMessages) {
        this.codec = codec;
        this.store = store;
        this.policy = policy;
        this.transfers = transfers;
        this.sessions = sessions;
        this.router = router;
        this.serverMessages = serverMessages;
    }

    @Override
    public Set<MessageType> types() {
        return Set.of(MessageType.FILE_START, MessageType.FILE_CHUNK, MessageType.FILE_END);
    }

    @Override
    public void handle(Session from, Message message) throws IOException {
        try {
            switch (message.getType()) {
                case FILE_START -> start(from, message);
                case FILE_CHUNK -> chunk(from, message);
                case FILE_END -> end(from, message);
                default -> throw new IllegalStateException("Beklenmeyen tip: " + message.getType());
            }
        } catch (TransferRejectedException e) {
            reject(from, e);
        }
    }

    // ---------------------------------------------------------------- START

    private void start(Session from, Message message) throws IOException, TransferRejectedException {
        FileStartPayload p = decode(message, FileStartPayload.class);
        validateStartPayload(p);

        String owner = from.clientId();
        String receiverId = message.getReceiverId();
        if (receiverId == null || receiverId.isBlank() || sessions.find(receiverId).isEmpty()) {
            throw rejected(ErrorCode.RECEIVER_NOT_FOUND, "Alıcı bulunamadı", null);
        }
        if (transfers.find(owner, p.fileId()).isPresent()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Bu fileId ile devam eden bir transfer var", null);
        }
        if (transfers.activeCount(owner) >= policy.maxActivePerSession()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Eşzamanlı transfer sınırı aşıldı", null);
        }

        FileSink sink;
        try {
            sink = store.open(owner, p.fileName());
        } catch (IOException e) {
            LOG.log(System.Logger.Level.ERROR, "Dosya açılamadı", e);
            throw rejected(ErrorCode.STORAGE_FAILED, "Dosya sunucuda saklanamıyor", null);
        }

        transfers.add(new IncomingTransfer(owner, receiverId, p, sink));
        transfers.clearAborted(owner, p.fileId());
        LOG.log(System.Logger.Level.INFO, "Transfer başladı: {0} -> {1}, \"{2}\", {3} B, {4} parça",
                owner, receiverId, printable(p.fileName()), p.totalFileSize(), p.totalChunks());
        router.route(from, message);
    }

    private void validateStartPayload(FileStartPayload p) throws TransferRejectedException {
        if (p.fileId() == null || p.fileId().isBlank() || p.fileId().length() > MAX_FILE_ID_LENGTH) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Geçersiz fileId", null);
        }
        if (p.fileName() == null || p.fileName().isBlank() || !policy.allows(p.fileName())) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Geçersiz dosya adı veya izin verilmeyen dosya türü", null);
        }
        if (p.totalFileSize() <= 0) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Dosya boyutu pozitif olmalı", null);
        }
        if (p.totalFileSize() > policy.maxFileSize()) {
            throw rejected(ErrorCode.FILE_TOO_LARGE,
                    "Dosya çok büyük (sınır: " + policy.maxFileSize() + " bayt)", null);
        }
        long minChunks = Math.ceilDiv(p.totalFileSize(), policy.maxChunkSize());
        if (p.totalChunks() < minChunks || p.totalChunks() > p.totalFileSize()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Parça sayısı dosya boyutuyla uyumsuz", null);
        }
    }

    // ---------------------------------------------------------------- CHUNK

    private void chunk(Session from, Message message) throws IOException, TransferRejectedException {
        FileChunk chunk = decode(message, FileChunk.class);
        String owner = from.clientId();
        String fileId = chunk.getFileId();
        if (fileId == null) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "fileId eksik", null);
        }
        if (transfers.isAborted(owner, fileId)) {
            return;                                   // iptal edilmiş transferin yolda kalan parçası, sessizce atılır
        }

        IncomingTransfer t = find(owner, fileId);
        requireSameReceiver(t, message);
        if (sessions.find(t.receiverId()).isEmpty()) {
            throw rejected(ErrorCode.RECEIVER_NOT_FOUND, "Alıcı bağlantıyı kapattı", fileId);
        }

        int seq = chunk.getSequenceNumber();
        if (seq != t.nextSequence() || seq >= t.totalChunks()) {
            throw rejected(ErrorCode.INVALID_TRANSFER,
                    "Sıra dışı veya fazla parça: beklenen " + t.nextSequence() + ", gelen " + seq, fileId);
        }
        if (chunk.getTotalChunks() != t.totalChunks()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Parça sayısı START ile uyuşmuyor", fileId);
        }
        byte[] data = chunk.getData();
        if (data == null || data.length == 0 || data.length > policy.maxChunkSize()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Parça boyutu geçersiz", fileId);
        }
        if (t.receivedBytes() + data.length > t.totalFileSize()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Beyan edilen dosya boyutu aşıldı", fileId);
        }

        try {
            t.append(data);
        } catch (IOException e) {
            LOG.log(System.Logger.Level.ERROR, "Parça yazılamadı", e);
            throw rejected(ErrorCode.STORAGE_FAILED, "Parça sunucuda saklanamadı", fileId);
        }
        router.route(from, message);
    }

    // ---------------------------------------------------------------- END

    private void end(Session from, Message message) throws IOException, TransferRejectedException {
        FileEndPayload p = decode(message, FileEndPayload.class);
        String owner = from.clientId();
        String fileId = p.fileId();
        if (fileId == null) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "fileId eksik", null);
        }
        if (transfers.isAborted(owner, fileId)) {
            transfers.clearAborted(owner, fileId);    // iptal edilmiş transfer sonunda kapanır
            return;
        }

        IncomingTransfer t = find(owner, fileId);
        requireSameReceiver(t, message);
        if (!t.isComplete()) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Transfer eksik: " + t.nextSequence() + "/"
                    + t.totalChunks() + " parça, " + t.receivedBytes() + "/" + t.totalFileSize() + " bayt", fileId);
        }

        if (!MessageDigest.isEqual(t.sha256(), p.sha256())) {
            abort(owner, fileId, false);
            router.route(from, message);
            throw rejected(ErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 özeti uyuşmuyor, dosya reddedildi" + idSuffix(fileId), null);

        }
        String location;
        try {
            location = t.commit();
        } catch (IOException e) {
            LOG.log(System.Logger.Level.ERROR, "Dosya tamamlanamadı", e);
            abort(owner, fileId, false);
            throw rejected(ErrorCode.STORAGE_FAILED, "Dosya sunucuda saklanamadı" + idSuffix(fileId), null);
        }
        transfers.remove(owner, fileId);
        LOG.log(System.Logger.Level.INFO, "Dosya kaydedildi: {0} ({1} B) -> {2}",
                printable(t.fileName()), t.totalFileSize(), location);
        router.route(from, message);
    }

    // ---------------------------------------------------------------- yardımcılar

    private <T> T decode(Message message, Class<T> type) throws TransferRejectedException {
        if (message.getPayload() == null) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Boş " + type.getSimpleName(), null);
        }
        try {
            return codec.decode(message.getPayload(), type);
        } catch (CodecException e) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Geçersiz " + type.getSimpleName(), null);
        }
    }

    private IncomingTransfer find(String owner, String fileId) throws TransferRejectedException {
        return transfers.find(owner, fileId).orElseThrow(
                () -> rejected(ErrorCode.INVALID_TRANSFER, "Bilinmeyen transfer" + idSuffix(fileId), null));
    }

    private static void requireSameReceiver(IncomingTransfer t, Message message) throws TransferRejectedException {
        if (!t.receiverId().equals(message.getReceiverId())) {
            throw rejected(ErrorCode.INVALID_TRANSFER, "Alıcı transfer boyunca değişemez", t.fileId());
        }
    }

    /** rememberForStragglers: hata sonrası yolda kalan parçalar sessizce atılsın mı. */
    private void abort(String owner, String fileId, boolean rememberForStragglers) {
        transfers.remove(owner, fileId).ifPresent(IncomingTransfer::abort);
        if (rememberForStragglers) {
            transfers.markAborted(owner, fileId);
        }
    }

    private void reject(Session from, TransferRejectedException e) throws IOException {
        if (e.fileId() != null) {
            abort(from.clientId(), e.fileId(), true);
        }
        LOG.log(System.Logger.Level.WARNING, "Transfer reddedildi [{0}] {1}: {2}",
                from.clientId(), e.code(), e.getMessage());
        from.send(serverMessages.error(from.clientId(), e.code(), e.getMessage() + idSuffix(e.fileId())));
    }

    private static TransferRejectedException rejected(ErrorCode code, String text, String fileId) {
        return new TransferRejectedException(code, text, fileId);
    }

    private static String idSuffix(String fileId) {
        return fileId == null ? "" : " [fileId=" + printable(fileId, MAX_FILE_ID_LENGTH) + "]";
    }

    /** İstemciden gelen metni loga/yanıta koymadan önce kontrol karakterlerinden arındırır ve kısaltır. */
    private static String printable(String s) {
        return printable(s, 100);
    }

    private static String printable(String s, int max) {
        String clean = s.replaceAll("\\p{Cntrl}", " ");
        return clean.length() > max ? clean.substring(0, max) + "..." : clean;
    }
}
