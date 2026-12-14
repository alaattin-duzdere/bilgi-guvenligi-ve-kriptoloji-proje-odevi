package securechat.transfer;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Kimin hangi transferi sürüyor" bilgisinin tek sahibi. İstemci başına ayrı bir bölme tutulur;
 * bölme metotları senkronizedir, yani ileride farklı thread'ler erişse de güvenlidir.
 */
public final class TransferRegistry {

    /** Yolda kalan parçaları sessizce atmak için hatırlanan iptal edilmiş fileId sayısı (en eskisi düşer). */
    private static final int MAX_REMEMBERED_ABORTS = 16;

    private final Map<String, ClientTransfers> byClient = new ConcurrentHashMap<>();

    public void add(IncomingTransfer transfer) {
        ClientTransfers clientTransfers = of(transfer.ownerId());
        clientTransfers.add(transfer);
    }

    public Optional<IncomingTransfer> find(String ownerId, String fileId) {
        ClientTransfers c = byClient.get(ownerId);
        return c == null ? Optional.empty() : c.find(fileId);
    }

    /** Kayıttan çıkarır; kısmi dosyayı silmek çağıranın işidir. */
    public Optional<IncomingTransfer> remove(String ownerId, String fileId) {
        ClientTransfers c = byClient.get(ownerId);
        return c == null ? Optional.empty() : c.remove(fileId);
    }

    public int activeCount(String ownerId) {
        ClientTransfers c = byClient.get(ownerId);
        return c == null ? 0 : c.activeCount();
    }

    public void markAborted(String ownerId, String fileId) { of(ownerId).markAborted(fileId); }

    public boolean isAborted(String ownerId, String fileId) {
        ClientTransfers c = byClient.get(ownerId);
        return c != null && c.isAborted(fileId);
    }

    public void clearAborted(String ownerId, String fileId) {
        ClientTransfers c = byClient.get(ownerId);
        if (c != null) c.clearAborted(fileId);
    }

    /** Oturum kapanırken: bu istemcinin tüm kayıtlarını siler ve devam edenleri döner. */
    public List<IncomingTransfer> removeAll(String ownerId) {
        ClientTransfers c = byClient.remove(ownerId);
        return c == null ? List.of() : c.drain();
    }

    private ClientTransfers of(String ownerId) {
        ClientTransfers transfers = byClient.get(ownerId);

        if (transfers == null) {
            transfers = new ClientTransfers();
            byClient.put(ownerId, transfers);
        }

        return transfers;
    }

    private static final class ClientTransfers {
        private final Map<String, IncomingTransfer> active = new HashMap<>();
        private final SequencedSet<String> aborted = new LinkedHashSet<>(); // aborted fileId's

        synchronized void add(IncomingTransfer transfer) {
            if (active.containsKey(transfer.fileId())) {
                throw new IllegalStateException(
                        "fileId zaten kayıtlı: " + transfer.fileId()
                );
            }

            active.put(transfer.fileId(), transfer);
        }

        synchronized Optional<IncomingTransfer> find(String fileId) {
            return Optional.ofNullable(active.get(fileId));
        }

        synchronized Optional<IncomingTransfer> remove(String fileId) {
            return Optional.ofNullable(active.remove(fileId));
        }

        synchronized int activeCount() { return active.size(); }
        synchronized void markAborted(String fileId) {
            if (aborted.size() >= MAX_REMEMBERED_ABORTS) {
                aborted.removeFirst();
            }
            aborted.add(fileId);
        }
        synchronized boolean isAborted(String fileId) { return aborted.contains(fileId); }
        synchronized void clearAborted(String fileId) { aborted.remove(fileId); }

        synchronized List<IncomingTransfer> drain() {
            List<IncomingTransfer> all = new ArrayList<>(active.values());
            active.clear();
            aborted.clear();
            return all;
        }
    }
}
