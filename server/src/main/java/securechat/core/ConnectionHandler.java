package securechat.core;

@FunctionalInterface
public interface ConnectionHandler {
    void handle(Connection connection) throws Exception;
}
