package securechat.transfer;

import java.io.IOException;

/** Dosyanın nereye saklanacağı kararı. Bugün disk; yarın bellek (test) ya da başka bir depo. */
public interface FileStore {
    FileSink open(String ownerId, String fileName) throws IOException;
}
