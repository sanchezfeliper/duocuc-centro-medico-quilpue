package cl.cmq.salud.backend.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class LocalFileStorage implements FileStorage {
    private final Path root;

    public LocalFileStorage(@Value("${cmq.storage.local-directory}") String directory) throws IOException {
        root = Path.of(directory).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    @Override public void put(String key, String contentType, byte[] bytes) {
        try { Files.write(path(key), bytes); }
        catch (IOException ex) { throw new IllegalStateException("File storage write failed", ex); }
    }

    @Override public StoredFile get(String key) {
        try { return new StoredFile(Files.probeContentType(path(key)), Files.readAllBytes(path(key))); }
        catch (IOException ex) { throw new IllegalArgumentException("File not found", ex); }
    }

    private Path path(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw new IllegalArgumentException("Invalid object key");
        return target;
    }
}
