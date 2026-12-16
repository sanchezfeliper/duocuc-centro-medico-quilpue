package cl.cmq.salud.backend.document;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    List<Document> findByOwnerRutOrderByUploadedAtDesc(String rut);
    List<Document> findByAssignedCenterOrderByUploadedAtDesc(String center);
}
