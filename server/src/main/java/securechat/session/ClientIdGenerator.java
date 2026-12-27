package securechat.session;

/** Kimlik üretme politikası. Thread-safe olmalı. */
public interface ClientIdGenerator {
    String next();
}
