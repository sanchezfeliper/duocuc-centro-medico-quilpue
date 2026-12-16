package cl.cmq.salud.backend.account;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AccountBootstrap {
    @Bean
    CommandLineRunner bootstrapSystemAccount(AccountRepository accounts, PasswordEncoder encoder,
            @Value("${cmq.bootstrap.rut:}") String rut,
            @Value("${cmq.bootstrap.password:}") String password) {
        return args -> {
            if (rut.isBlank() != password.isBlank())
                throw new IllegalStateException("Set both CMQ_BOOTSTRAP_SYS_RUT and CMQ_BOOTSTRAP_SYS_PASSWORD");
            if (!rut.isBlank() && !accounts.existsById(rut))
                accounts.save(new Account(rut, encoder.encode(password), "Administrador del sistema", "", "SYS", null));
        };
    }
}
