package securechat.core;

@FunctionalInterface
public interface ChannelFactory {
    MessageChannel create(Connection connection);
}
