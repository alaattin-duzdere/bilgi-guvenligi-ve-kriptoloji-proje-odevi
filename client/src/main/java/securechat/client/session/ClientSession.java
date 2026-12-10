package securechat.client.session;

import java.util.Objects;

public record ClientSession(
        String clientId,
        String displayName
) {

    public ClientSession {
        Objects.requireNonNull(clientId);
        Objects.requireNonNull(displayName);

        if (clientId.isBlank()) {
            throw new IllegalArgumentException(
                    "İstemci kimliği boş olamaz"
            );
        }

        if (displayName.isBlank()) {
            throw new IllegalArgumentException(
                    "Görünen ad boş olamaz"
            );
        }
    }
}