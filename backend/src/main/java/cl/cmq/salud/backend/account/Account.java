package cl.cmq.salud.backend.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity @Table(name = "account")
public class Account {
    @Id @Column(length = 16) private String rut;
    @Column(name = "password_hash", nullable = false, length = 100) private String passwordHash;
    @Column(name = "password_salt", length = 64) private String passwordSalt;
    @Column(name = "password_scheme", nullable = false, length = 24) private String passwordScheme = "BCRYPT";
    @Column(name = "full_name", nullable = false, length = 160) private String fullName;
    @Column(nullable = false, length = 254) private String email;
    @Column(nullable = false, length = 8) private String profile;
    @Column(name = "assigned_center", length = 160) private String assignedCenter;
    @Column(name = "contract_type", nullable = false, length = 32) private String contractType = "Indefinido";
    @Column(nullable = false) private boolean active;

    protected Account() {}

    public Account(String rut, String passwordHash, String fullName, String email, String profile, String assignedCenter) {
        this.rut = rut; this.passwordHash = passwordHash; this.fullName = fullName;
        this.email = email; this.profile = profile; this.assignedCenter = assignedCenter; this.active = true;
        this.passwordScheme = "BCRYPT";
        this.contractType = "Indefinido";
    }

    public static Account fromLocalSync(String rut, String passwordHash, String passwordSalt,
            String fullName, String email, String profile, String assignedCenter,
            String contractType, boolean active) {
        Account account = new Account(rut, passwordHash, fullName, email, profile, assignedCenter);
        account.passwordSalt = passwordSalt;
        account.passwordScheme = "PBKDF2_SHA256";
        account.contractType = contractType;
        account.active = active;
        return account;
    }

    public void applySyncedPermissions(String fullName, String email, String profile,
            String assignedCenter, String contractType, boolean active) {
        this.fullName = fullName;
        this.email = email;
        this.profile = profile;
        this.assignedCenter = assignedCenter;
        this.contractType = contractType;
        this.active = active;
    }

    public void upgradePasswordToBcrypt(String bcryptHash) {
        this.passwordHash = bcryptHash;
        this.passwordSalt = null;
        this.passwordScheme = "BCRYPT";
    }

    public String getRut() { return rut; }
    public String getPasswordHash() { return passwordHash; }
    public String getPasswordSalt() { return passwordSalt; }
    public String getPasswordScheme() { return passwordScheme; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getProfile() { return profile; }
    public String getAssignedCenter() { return assignedCenter; }
    public String getContractType() { return contractType; }
    public boolean isActive() { return active; }
    public void setPasswordHash(String value) { passwordHash = value; }
}
