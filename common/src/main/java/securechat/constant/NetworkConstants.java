package securechat.constant;

public final class NetworkConstants {

    private NetworkConstants() {
    }

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 5000;

    public static final int AES_KEY_SIZE_BYTES = 16; // 128-bit
    public static final int AES_IV_SIZE_BYTES = 12;  // 96-bit IV
    public static final int AES_TAG_SIZE_BYTES = 16; // 128-bit GCM tag
    public static final int DEFAULT_CHUNK_SIZE_BYTES = 16 * 1024;
    public static final int MAX_CHUNK_SIZE_BYTES = 1024 * 1024;
    public static final long MAX_FILE_SIZE_BYTES = 50L * 1024 * 1024;
    public static final int MAX_INCOMING_TRANSFERS = 16;
    public static final int MAX_PENDING_FILES = 4;
}
