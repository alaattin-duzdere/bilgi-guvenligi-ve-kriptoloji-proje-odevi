package securechat.session;

public final class LoggingSessionListener implements SessionListener {

    private static final System.Logger LOG = System.getLogger(LoggingSessionListener.class.getName());

    @Override
    public void onOpen(Session s) {
        LOG.log(System.Logger.Level.INFO, "Session açıldı: {0} ({1})", s.clientId(), s.displayName());
    }

    @Override
    public void onClose(Session s) {
        LOG.log(System.Logger.Level.INFO, "Session kapandı: {0}", s.clientId());
    }
}
