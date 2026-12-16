package cl.cmq.salud.backend.storage;

import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class StorageConfig {
    @Bean @Profile("gcs")
    Storage googleCloudStorage() { return StorageOptions.getDefaultInstance().getService(); }
}
