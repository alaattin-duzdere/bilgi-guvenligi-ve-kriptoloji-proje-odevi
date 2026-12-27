package securechat.transfer;

import securechat.session.Session;
import securechat.session.SessionListener;

import java.util.List;

/** İstemci ayrılınca yarım kalan transferlerin kısmi dosyalarını siler. */
public final class TransferCleanupListener implements SessionListener {

    private static final System.Logger LOG = System.getLogger(TransferCleanupListener.class.getName());

    private final TransferRegistry transfers;

    public TransferCleanupListener(TransferRegistry transfers) {
        this.transfers = transfers;
    }

    @Override
    public void onClose(Session session) {
        List<IncomingTransfer> unfinished = transfers.removeAll(session.clientId());
        unfinished.forEach(IncomingTransfer::abort);
        if (!unfinished.isEmpty()) {
            LOG.log(System.Logger.Level.WARNING, "{0} ayrıldı, {1} yarım transfer silindi",
                    session.clientId(), unfinished.size());
        }
    }
}
