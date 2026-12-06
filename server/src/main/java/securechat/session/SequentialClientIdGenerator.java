package securechat.session;

import java.util.concurrent.atomic.AtomicInteger;

/** client-1, client-2, ... */
public final class SequentialClientIdGenerator implements ClientIdGenerator {

    private final AtomicInteger counter = new AtomicInteger();

    @Override
    public String next() {
        return "client-" + counter.incrementAndGet();
    }
}
