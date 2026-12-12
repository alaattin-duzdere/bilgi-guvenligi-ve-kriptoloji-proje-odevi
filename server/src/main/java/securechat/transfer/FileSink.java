package securechat.transfer;

import java.io.IOException;

/** Tek bir transferin yazma ucu. */
public interface FileSink {

    void write(byte[] data) throws IOException;

    /** Dosyayı kalıcı hale getirir; saklama yerinin okunabilir tanımını döner (log için). */
    String commit() throws IOException;

    /** Kısmi veriyi siler. commit()'ten sonra etkisizdir. Birden çok kez çağrılabilir. */
    void abort();
}
