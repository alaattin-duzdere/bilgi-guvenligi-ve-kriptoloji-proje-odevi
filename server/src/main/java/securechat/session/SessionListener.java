package securechat.session;

/**
 * Session yaşam döngüsünü izleyenler (gözlemci). Bugün sadece loglama; ileride
 * PeerListPublisher, "kullanıcı bağlandı/ayrıldı" bildirimi gibi şeyler buraya takılır.
 * Handler değişmez, yeni dinleyici eklenir.
 */
public interface SessionListener {
    default void onOpen(Session session) { }
    default void onClose(Session session) { }
}