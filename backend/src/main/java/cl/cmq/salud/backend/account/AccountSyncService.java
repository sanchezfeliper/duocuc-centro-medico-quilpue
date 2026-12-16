package cl.cmq.salud.backend.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountSyncService {
    private final AccountRepository accounts;

    public AccountSyncService(AccountRepository accounts) { this.accounts = accounts; }

    @Transactional
    public SyncResponse synchronize(List<LocalAccount> localAccounts) {
        if (localAccounts.size() > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Máximo 500 cuentas por sincronización");
        Set<String> seen = new HashSet<>();
        int created = 0;
        int updated = 0;
        for (LocalAccount local : localAccounts) {
            String rut = local.rut().trim();
            if (!seen.add(rut)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "RUT duplicado en el lote");
            if ((local.profile().equals("ADM") || local.profile().equals("JEF")) &&
                    (local.assignedCenter() == null || local.assignedCenter().isBlank()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ADM y JEF requieren centro asignado");
            validateVerifier(local.passwordHash(), local.passwordSalt());

            Account account = accounts.findById(rut).orElse(null);
            if (account == null) {
                account = Account.fromLocalSync(rut, local.passwordHash(), local.passwordSalt(),
                    local.fullName().trim(), local.email().trim(), local.profile(), trimToNull(local.assignedCenter()),
                    local.contractType(), local.active());
                accounts.save(account);
                created++;
            } else {
                // La sincronización actualiza identidad, estado y permisos, pero preserva
                // la credencial remota existente si esa cuenta ya estaba en el servidor.
                account.applySyncedPermissions(local.fullName().trim(), local.email().trim(), local.profile(),
                    trimToNull(local.assignedCenter()), local.contractType(), local.active());
                accounts.save(account);
                updated++;
            }
        }
        return new SyncResponse(localAccounts.size(), created, updated);
    }

    private static void validateVerifier(String hash, String salt) {
        try {
            if (Base64.getDecoder().decode(hash).length != 32 || Base64.getDecoder().decode(salt).length != 16)
                throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verificador de contraseña local inválido");
        }
    }

    private static String trimToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record LocalAccount(
        @NotBlank @Pattern(regexp = "[0-9.]{7,12}-[0-9kK]") String rut,
        @NotBlank @Size(max = 160) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Pattern(regexp = "FUN|ADM|JEF|RRHH|SYS|TIC|SUP") String profile,
        @Size(max = 160) String assignedCenter,
        @NotBlank @Pattern(regexp = "Plazo fijo|Indefinido") String contractType,
        @NotBlank @Size(max = 64) String passwordHash,
        @NotBlank @Size(max = 64) String passwordSalt,
        boolean active
    ) {}

    public record SyncRequest(@NotEmpty @Size(max = 500) List<@Valid LocalAccount> accounts) {}
    public record SyncResponse(int totalReceived, int created, int updated) {}
}
