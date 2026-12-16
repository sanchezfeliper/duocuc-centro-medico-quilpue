package cl.cmq.salud.backend.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController @RequestMapping("/v1/accounts")
public class AccountController {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final AccountSyncService accountSync;

    public AccountController(AccountRepository accounts, PasswordEncoder passwords, AccountSyncService accountSync) {
        this.accounts = accounts; this.passwords = passwords; this.accountSync = accountSync;
    }

    @GetMapping
    public List<AccountResponse> list(@AuthenticationPrincipal Jwt jwt) {
        requireSys(jwt);
        return accounts.findAll().stream().map(AccountResponse::from).toList();
    }

    @PostMapping
    public AccountResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateAccountRequest request) {
        requireSys(jwt);
        if (accounts.existsById(request.rut().trim())) throw new ResponseStatusException(HttpStatus.CONFLICT, "La cuenta ya existe");
        Account account = accounts.save(new Account(request.rut().trim(), passwords.encode(request.password()),
            request.fullName().trim(), request.email().trim(), request.profile(), request.assignedCenter()));
        return AccountResponse.from(account);
    }

    @PutMapping("/sync")
    public AccountSyncService.SyncResponse sync(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AccountSyncService.SyncRequest request) {
        requireSys(jwt);
        return accountSync.synchronize(request.accounts());
    }

    private static void requireSys(Jwt jwt) {
        if (!"SYS".equals(jwt.getClaimAsString("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public record CreateAccountRequest(
        @NotBlank @Pattern(regexp = "[0-9.]{7,12}-[0-9kK]") String rut,
        @NotBlank @Size(min = 12, max = 128) String password,
        @NotBlank String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Pattern(regexp = "FUN|ADM|JEF|RRHH|SYS|TIC|SUP") String profile,
        String assignedCenter
    ) {}
    public record AccountResponse(String rut, String fullName, String email, String profile,
            String assignedCenter, String contractType, boolean active) {
        static AccountResponse from(Account a) {
            return new AccountResponse(a.getRut(), a.getFullName(), a.getEmail(), a.getProfile(),
                a.getAssignedCenter(), a.getContractType(), a.isActive());
        }
    }
}
