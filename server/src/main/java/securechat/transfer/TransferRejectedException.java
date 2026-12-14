package securechat.transfer;

import securechat.protocol.ErrorCode;
import securechat.protocol.ErrorCode;

/**
 * Transfer kuralı ihlali. fileId doluysa o transfer iptal edilir; null ise yalnızca
 * istenen işlem reddedilir (örneğin başlamamış bir transferin START'ı).
 */
public final class TransferRejectedException extends Exception {

    private final ErrorCode code;
    private final String fileId;

    public TransferRejectedException(ErrorCode code, String message, String fileId) {
        super(message);
        this.code = code;
        this.fileId = fileId;
    }

    public ErrorCode code() { return code; }
    public String fileId() { return fileId; }
}