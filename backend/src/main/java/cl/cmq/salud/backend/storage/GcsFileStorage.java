package cl.cmq.salud.backend.storage;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("gcs")
public class GcsFileStorage implements FileStorage {
    private final Storage storage;
    private final String bucket;

    public GcsFileStorage(Storage storage, @Value("${cmq.storage.bucket}") String bucket) {
        if (bucket.isBlank()) throw new IllegalStateException("CMQ_GCS_BUCKET must be set for the gcs profile");
        this.storage = storage; this.bucket = bucket;
    }

    @Override public void put(String key, String contentType, byte[] bytes) {
        storage.create(BlobInfo.newBuilder(bucket, key).setContentType(contentType).build(), bytes);
    }

    @Override public StoredFile get(String key) {
        Blob blob = storage.get(bucket, key);
        if (blob == null) throw new IllegalArgumentException("File not found");
        return new StoredFile(blob.getContentType(), blob.getContent());
    }
}
