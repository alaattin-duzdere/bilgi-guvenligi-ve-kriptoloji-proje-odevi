package securechat.net;

public record ServerConfig(int port) {
    public static final int DEFAULT_PORT = 5000;

    public ServerConfig {
        if (port < 0 || port > 65535) throw new IllegalArgumentException("Geçersiz port: " + port);
    }

    public static ServerConfig defaults() {
        return new ServerConfig(DEFAULT_PORT);
    }
}
