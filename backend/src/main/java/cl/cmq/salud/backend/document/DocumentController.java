package cl.cmq.salud.backend.document;

import cl.cmq.salud.backend.document.DocumentService.DocumentResponse;
import cl.cmq.salud.backend.storage.FileStorage.StoredFile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/v1/documents")
public class DocumentController {
    private final DocumentService service;
    public DocumentController(DocumentService service) { this.service = service; }

    @GetMapping
    public List<DocumentResponse> list(@AuthenticationPrincipal Jwt jwt) { return service.list(jwt); }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DocumentResponse upload(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String ownerRut,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String description,
            @RequestPart("file") MultipartFile file) {
        return service.upload(jwt, ownerRut, category, description, file);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        StoredFile file = service.download(jwt, id);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(file.contentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("documento", StandardCharsets.UTF_8).build().toString())
            .body(file.bytes());
    }

    @PatchMapping("/{id}/review")
    public DocumentResponse review(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestBody DocumentService.ReviewRequest request) {
        return service.review(jwt, id, request);
    }
}
