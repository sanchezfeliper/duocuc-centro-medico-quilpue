package cl.cmq.salud.backend.document;

import cl.cmq.salud.backend.account.Account;
import cl.cmq.salud.backend.account.AccountRepository;
import cl.cmq.salud.backend.storage.FileStorage;
import cl.cmq.salud.backend.storage.FileStorage.StoredFile;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.time.ZoneOffset;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class DocumentService {
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private final DocumentRepository documents;
    private final AccountRepository accounts;
    private final FileStorage files;

    public DocumentService(DocumentRepository documents, AccountRepository accounts, FileStorage files) {
        this.documents = documents; this.accounts = accounts; this.files = files;
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> list(Jwt caller) {
        String role = role(caller);
        List<Document> visible = switch (role) {
            case "FUN" -> documents.findByOwnerRutOrderByUploadedAtDesc(caller.getSubject());
            case "ADM", "JEF" -> {
                String center = caller.getClaimAsString("center");
                if (center == null || center.isBlank()) throw new ResponseStatusException(FORBIDDEN);
                yield documents.findByAssignedCenterOrderByUploadedAtDesc(center);
            }
            case "RRHH" -> documents.findAll();
            default -> throw new ResponseStatusException(FORBIDDEN);
        };
        return visible.stream()
            .filter(document -> !isSensitive(document.getCategory()) || role.equals("RRHH"))
            .map(DocumentResponse::from).toList();
    }

    @Transactional
    public DocumentResponse upload(Jwt caller, String ownerRut, String category, String description, MultipartFile file) {
        String role = role(caller);
        if (!List.of("FUN", "ADM", "RRHH").contains(role)) throw new ResponseStatusException(FORBIDDEN);
        String normalizedOwner = ownerRut == null || ownerRut.isBlank() ? caller.getSubject() : ownerRut.trim();
        if (role.equals("FUN") && !normalizedOwner.equals(caller.getSubject())) throw new ResponseStatusException(FORBIDDEN);

        Account owner = accounts.findById(normalizedOwner).orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Funcionario no encontrado"));
        String center = caller.getClaimAsString("center");
        if (role.equals("ADM") && (center == null || !center.equals(owner.getAssignedCenter()))) throw new ResponseStatusException(FORBIDDEN);
        if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_BYTES) throw new ResponseStatusException(BAD_REQUEST, "Archivo vacío o supera 20 MB");

        String name = file.getOriginalFilename() == null ? "documento" : file.getOriginalFilename();
        String format = formatFromName(name);
        String contentType = switch (format) {
            case "PDF" -> "application/pdf";
            case "JPG" -> "image/jpeg";
            case "PNG" -> "image/png";
            default -> throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
        };
        byte[] bytes;
        try { bytes = file.getBytes(); }
        catch (IOException ex) { throw new ResponseStatusException(BAD_REQUEST, "No se pudo leer el archivo"); }
        validateSignature(format, bytes);

        String objectKey = UUID.randomUUID() + "." + format.toLowerCase();
        files.put(objectKey, contentType, bytes);
        Document saved = documents.save(new Document(normalizedOwner, caller.getSubject(), owner.getAssignedCenter(),
            safeName(name), contentType, format, "PENDIENTE", category, trimToNull(description), objectKey));
        return DocumentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public StoredFile download(Jwt caller, long id) {
        Document document = findAuthorized(caller, id);
        try { return files.get(document.getObjectKey()); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(NOT_FOUND, "Archivo no encontrado"); }
    }

    @Transactional
    public DocumentResponse review(Jwt caller, long id, ReviewRequest request) {
        String role = role(caller);
        if (!role.equals("JEF") && !role.equals("RRHH")) throw new ResponseStatusException(FORBIDDEN);
        Document document = documents.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (role.equals("JEF") && (!sameCenter(caller, document) || isSensitive(document.getCategory())))
            throw new ResponseStatusException(FORBIDDEN);
        if (!List.of("PENDIENTE", "PENDIENTE_CORRECCION").contains(document.getStatus()))
            throw new ResponseStatusException(CONFLICT, "El documento ya fue revisado");
        if (!List.of("APROBADO", "RECHAZADO", "PENDIENTE_CORRECCION").contains(request.status()))
            throw new ResponseStatusException(BAD_REQUEST, "Estado de revisión inválido");
        if (request.comment() == null || request.comment().isBlank()) throw new ResponseStatusException(BAD_REQUEST, "El comentario es obligatorio");
        document.review(request.status(), request.comment().trim(), caller.getSubject());
        return DocumentResponse.from(documents.save(document));
    }

    private Document findAuthorized(Jwt caller, long id) {
        Document document = documents.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (!canRead(caller, document)) throw new ResponseStatusException(FORBIDDEN);
        return document;
    }

    private boolean canRead(Jwt caller, Document document) {
        String role = role(caller);
        if (isSensitive(document.getCategory()) && !role.equals("RRHH")) return false;
        return switch (role) {
            case "FUN" -> caller.getSubject().equals(document.getOwnerRut());
            case "ADM", "JEF" -> sameCenter(caller, document);
            case "RRHH" -> true;
            default -> false;
        };
    }

    private boolean sameCenter(Jwt caller, Document document) {
        String center = caller.getClaimAsString("center");
        return center != null && !center.isBlank() && center.equals(document.getAssignedCenter());
    }

    private static String role(Jwt jwt) { return jwt.getClaimAsString("role"); }
    private static boolean isSensitive(String category) {
        String value = category == null ? "" : category.toLowerCase();
        return value.contains("licencia") || value.contains("médic") || value.contains("medic") || value.contains("diagnóstico") || value.contains("diagnostico") || value.contains("sensible");
    }
    private static String formatFromName(String name) {
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toUpperCase();
        if (extension.equals("JPEG")) extension = "JPG";
        if (!List.of("PDF", "JPG", "PNG").contains(extension)) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Solo se aceptan PDF, JPG y PNG");
        return extension;
    }
    private static void validateSignature(String format, byte[] bytes) {
        boolean valid = switch (format) {
            case "PDF" -> bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
            case "JPG" -> bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            case "PNG" -> bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
            default -> false;
        };
        if (!valid) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "El contenido no coincide con la extensión del archivo");
    }
    private static String safeName(String name) {
        String cleaned = name.replace('\\', '/');
        cleaned = cleaned.substring(cleaned.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.isBlank()) return "documento";
        return cleaned.substring(0, Math.min(cleaned.length(), 255));
    }
    private static String trimToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record DocumentResponse(long id, String ownerRut, String uploadedByRut, String fileName, String fileType, String status,
            String uploadedAt, String description, String category, String assignedCenter, String contentType,
            String reviewComment) {
        static DocumentResponse from(Document d) {
            return new DocumentResponse(d.getId(), d.getOwnerRut(), d.getUploadedByRut(), d.getFileName(), d.getFormat(), d.getStatus(),
                d.getUploadedAt().atZone(ZoneOffset.UTC).toLocalDate().toString(), d.getDescription(), d.getCategory(), d.getAssignedCenter(),
                d.getContentType(), d.getReviewComment());
        }
    }
    public record ReviewRequest(String status, String comment) {}
}
