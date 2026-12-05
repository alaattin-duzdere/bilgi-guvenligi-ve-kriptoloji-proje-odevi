package securechat.core;

import java.io.IOException;

public interface Server {
    void start() throws IOException;
    void stop();
    int localPort();
}
