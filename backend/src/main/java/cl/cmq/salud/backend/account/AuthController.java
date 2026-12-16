package cl.cmq.salud.backend.account;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController @RequestMapping("/v1/auth")
public class AuthController {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String issuer;
    private final long lifetimeMinutes;

    public AuthController(AccountRepository accounts, PasswordEncoder passwords, JwtEncoder encoder,
            @Value("${cmq.jwt.issuer}") String issuer,
            @Value("${cmq.jwt.lifetime-minutes}") long lifetimeMinutes) {
        this.accounts = accounts; this.passwords = passwords; this.encoder = encoder;
        this.issuer = issuer; this.lifetimeMinutes = lifetimeMinutes;
    }

    @PostMapping("/login")
    @Transactional
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        Account account = accounts.findById(request.rut().trim()).orElse(null);
        if (account == null || !account.isActive() || !passwordMatches(account, request.password())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }
        if ("PBKDF2_SHA256".equals(account.getPasswordScheme())) {
            account.upgradePasswordToBcrypt(passwords.encode(request.password()));
            accounts.save(account);
        }
        Instant now = Instant.now();
        Instant expires = now.plus(lifetimeMinutes, ChronoUnit.MINUTES);
        var claimsBuilder = JwtClaimsSet.builder().issuer(issuer).subject(account.getRut())
            .issuedAt(now).expiresAt(expires).claim("role", account.getProfile());
        if (account.getAssignedCenter() != null)
            claimsBuilder.claim("center", account.getAssignedCenter());
        JwtClaimsSet claims = claimsBuilder.build();
        String token = encoder.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new LoginResponse(token, lifetimeMinutes * 60, account.getRut(), account.getFullName(),
            account.getEmail(), account.getProfile(), account.getAssignedCenter());
    }

    private boolean passwordMatches(Account account, String rawPassword) {
        if ("BCRYPT".equals(account.getPasswordScheme()))
            return passwords.matches(rawPassword, account.getPasswordHash());
        if (!"PBKDF2_SHA256".equals(account.getPasswordScheme()) || account.getPasswordSalt() == null)
            return false;
        char[] chars = rawPassword.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, Base64.getDecoder().decode(account.getPasswordSalt()), 120_000, 256);
        try {
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            byte[] expected = Base64.getDecoder().decode(account.getPasswordHash());
            return MessageDigest.isEqual(actual, expected);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return false;
        } finally {
            spec.clearPassword();
            java.util.Arrays.fill(chars, '\0');
        }
    }

    public record LoginRequest(@NotBlank String rut, @NotBlank String password) {}
    public record LoginResponse(String accessToken, long expiresIn, String rut, String fullName,
            String email, String profile, String assignedCenter) {}
}
