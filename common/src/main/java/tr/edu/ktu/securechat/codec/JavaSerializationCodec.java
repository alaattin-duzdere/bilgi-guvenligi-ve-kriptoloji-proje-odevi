package tr.edu.ktu.securechat.codec;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;

public final class JavaSerializationCodec implements Codec {

    public static final List<String> DEFAULT_ALLOWED = List.of(
            "tr.edu.ktu.securechat.protocol.*",
            "tr.edu.ktu.securechat.crypto.*",
            "java.lang.Enum",
            "java.lang.String");

    private static final String LIMITS =
            "maxdepth=10;maxrefs=1000;maxarray=16777216;maxbytes=16777216";

    private final ObjectInputFilter filter;

    public JavaSerializationCodec() {
        this(DEFAULT_ALLOWED);
    }

    public JavaSerializationCodec(List<String> allowedPatterns) {
        String pattern = LIMITS + ";" + String.join(";", allowedPatterns) + ";!*";
        this.filter = ObjectInputFilter.Config.createFilter(pattern);
    }

    @Override
    public String name() {
        return "java-serialization";
    }

    @Override
    public byte[] encode(Object value) throws CodecException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(bos)) {
            oos.writeObject(value);
        } catch (IOException e) {
            throw new CodecException("Serileştirme hatası", e);
        }
        return bos.toByteArray();
    }

    @Override
    public <T> T decode(byte[] data, Class<T> type) throws CodecException {
        try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(data))) {
            ois.setObjectInputFilter(filter);
            Object value = ois.readObject();
            if (!type.isInstance(value)) {
                throw new CodecException("Beklenen tür " + type.getSimpleName()
                        + ", gelen " + (value == null ? "null" : value.getClass().getName()));
            }
            return type.cast(value);
        } catch (CodecException e) {
            throw e;
        } catch (IOException | ClassNotFoundException e) {
            throw new CodecException("Çözme hatası (bozuk veya izin verilmeyen içerik)", e);
        }
    }
}