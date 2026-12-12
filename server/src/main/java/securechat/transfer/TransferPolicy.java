package securechat.transfer;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Transfer sınırları. İstemci beyanları bu sınırlara göre doğrulanır.
 * allowedExtensions boşsa uzantı kontrolü yapılmaz.
 */
public record TransferPolicy(long maxFileSize, int maxChunkSize, int maxActivePerSession,
                             Set<String> allowedExtensions) {

    public TransferPolicy {
        if (maxFileSize <= 0 || maxChunkSize <= 0 || maxActivePerSession <= 0) {
            throw new IllegalArgumentException("Sınırlar pozitif olmalı");
        }
        allowedExtensions = allowedExtensions.stream()
                .map(e -> e.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** 50 MB dosya, 1 MB parça, oturum başına 4 eşzamanlı transfer, yalnızca .pdf. */
    public static TransferPolicy defaults() {
        return new TransferPolicy(50L * 1024 * 1024, 1024 * 1024, 4, Set.of("pdf"));
    }

    public boolean allows(String fileName) {
        if (allowedExtensions.isEmpty()) return true;
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 && allowedExtensions.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
