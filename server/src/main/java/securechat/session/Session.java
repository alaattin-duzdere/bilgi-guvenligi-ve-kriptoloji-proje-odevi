package securechat.session;

import securechat.protocol.Message;
import securechat.core.MessageChannel;

import java.io.IOException;
import java.time.Instant;

/**
 * Bir istemcinin sunucudaki durumu: kim olduğu ve hangi kanaldan konuştuğu.
 * Kimlik alanları değişmezdir. Kanal ise güvenli moda geçişte değiştirilebilir (volatile).
 * Mesaj gönderme (send) her thread'den çağrılabilir; kanalın kendisi thread-safe'tir.
 */
public final class Session {

    private final String clientId;
    private final String displayName;
    private final String connectionId;
    private final Instant connectedAt = Instant.now();
    private volatile MessageChannel channel;

    public Session(String clientId, String displayName, String connectionId, MessageChannel channel) {
        this.clientId = clientId;
        this.displayName = displayName;
        this.connectionId = connectionId;
        this.channel = channel;
    }

    public String clientId() { return clientId; }
    public String displayName() { return displayName; }
    public String connectionId() { return connectionId; }
    public Instant connectedAt() { return connectedAt; }

    public MessageChannel channel() { return channel; }

    /** Aşama 5-6: el sıkışma bitince düz kanal, SecureMessageChannel ile değiştirilir. */
    public void replaceChannel(MessageChannel newChannel) { this.channel = newChannel; }

    public void send(Message message) throws IOException {
        channel.send(message);
    }
}
