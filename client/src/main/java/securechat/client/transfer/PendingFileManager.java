package securechat.client.transfer;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static securechat.constant.NetworkConstants.MAX_PENDING_FILES;

public final class PendingFileManager {

    private final Map<String, LinkedHashSet<Path>> pendingFiles = new HashMap<>();

    public void addFiles(String receiverId, Collection<Path> files) {
        validateReceiverId(receiverId);
        Objects.requireNonNull(files, "Dosya listesi null olamaz");

        if (files.isEmpty()) {
            return;
        }

        LinkedHashSet<Path> selectedFiles =
                new LinkedHashSet<>(getFiles(receiverId));

        for (Path file : files) {
            selectedFiles.add(normalize(file));

            if (selectedFiles.size() > MAX_PENDING_FILES) {
                throw new IllegalArgumentException("En fazla " + MAX_PENDING_FILES + " PDF seçebilirsiniz.");
            }
        }

        pendingFiles.put(receiverId, selectedFiles);
    }

    public void removeFile(String receiverId, Path file) {
        validateReceiverId(receiverId);

        LinkedHashSet<Path> files = pendingFiles.get(receiverId);

        if (files == null) {
            return;
        }

        files.remove(normalize(file));

        if (files.isEmpty()) {
            pendingFiles.remove(receiverId);
        }
    }

    public List<Path> getFiles(String receiverId) {
        validateReceiverId(receiverId);

        LinkedHashSet<Path> files = pendingFiles.get(receiverId);

        return files == null ? List.of() : List.copyOf(files);
    }

    public boolean hasFiles(String receiverId) {
        validateReceiverId(receiverId);

        LinkedHashSet<Path> files = pendingFiles.get(receiverId);

        return files != null && !files.isEmpty();
    }

    public void clearFiles(String receiverId) {
        validateReceiverId(receiverId);
        pendingFiles.remove(receiverId);
    }

    public void clear() {
        pendingFiles.clear();
    }

    private Path normalize(Path file) {
        return Objects.requireNonNull(file, "Dosya null olamaz")
                .toAbsolutePath()
                .normalize();
    }

    private void validateReceiverId(String receiverId) {
        Objects.requireNonNull(receiverId, "Alıcı kimliği null olamaz");

        if (receiverId.isBlank()) {
            throw new IllegalArgumentException("Alıcı kimliği boş olamaz");
        }
    }
}