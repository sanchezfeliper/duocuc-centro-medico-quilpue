package cl.cmq.salud.backend.storage;

public interface FileStorage {
    void put(String key, String contentType, byte[] bytes);
    StoredFile get(String key);
    record StoredFile(String contentType, byte[] bytes) {}
}
