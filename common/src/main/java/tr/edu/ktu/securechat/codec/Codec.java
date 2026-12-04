package tr.edu.ktu.securechat.codec;

public interface Codec {

    String name();

    byte[] encode(Object value) throws CodecException;

    <T> T decode(byte[] data, Class<T> type) throws CodecException;
}
