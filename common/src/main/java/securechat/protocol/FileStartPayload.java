package securechat.protocol;

import java.io.Serializable;

public record FileStartPayload(String fileId, String fileName, int totalChunks, long totalFileSize)
        implements Serializable { }
