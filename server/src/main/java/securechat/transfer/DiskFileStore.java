package securechat.transfer;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

public final class DiskFileStore implements FileStore {

    private static final int MAX_NAME_LENGTH = 100;

    private final Path root;

    public DiskFileStore(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public FileSink open(String ownerId, String fileName) throws IOException {
        Path dir = root.resolve(ownerId).normalize();
        if (!dir.startsWith(root)) {
            throw new IOException("Geçersiz sahip kimliği");
        }
        Files.createDirectories(dir);
        String name = UUID.randomUUID().toString().substring(0, 8) + "-" + sanitize(fileName);
        Path target = dir.resolve(name);
        Path part = dir.resolve(name + ".part");
        OutputStream out = new BufferedOutputStream(
                Files.newOutputStream(part, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE));
        return new DiskSink(part, target, out);
    }

    static String sanitize(String requested) {
        if (requested == null) return "file";                           // null kontrolü: null ise varsayılan "file" adını döndür
        String name = requested.replace('\\', '/');     // path traversal saldırılarını önlemek için backslash'leri forward slash'a çevir
        name = name.substring(name.lastIndexOf('/') + 1);  // sadece dizinin sonundaki isim parçasını al (örn: /foo/bar -> bar)
        name = name.replaceAll("[^\\p{L}\\p{N}._ -]", "_");// Türkçe karakterler (\p{L}), rakamlar (\p{N}), nokta, alt çizgi, boşluk ve tire dışındaki tüm karakterleri tireye çevir
        name = name.strip().replaceFirst("^\\.+", "");     // baştaki/sonraki boşlukları temizle ve baştaki noktaları (hidden dosyalar) kaldır
        if (name.isEmpty()) return "file";                               // isim boşsa varsayılan "file" adını döndür
        return name.length() > MAX_NAME_LENGTH ? name.substring(name.length() - MAX_NAME_LENGTH) : name;// maksimum uzunluğu aşan ismin sonundan MAX_NAME_LENGTH kadar karakter alarak kısalt
    }

    private static final class DiskSink implements FileSink {
        private final Path part;
        private final Path target;
        private final OutputStream out;
        private boolean committed;

        DiskSink(Path part, Path target, OutputStream out) {
            this.part = part;
            this.target = target;
            this.out = out;
        }

        @Override
        public void write(byte[] data) throws IOException {
            out.write(data);
        }

        @Override
        public String commit() throws IOException {
            out.close();
            Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
            committed = true;
            return target.toString();
        }

        @Override
        public void abort() {
            if (committed) return;
            try { out.close(); } catch (IOException ignored) { }
            try { Files.deleteIfExists(part); } catch (IOException ignored) { }
        }
    }
}
