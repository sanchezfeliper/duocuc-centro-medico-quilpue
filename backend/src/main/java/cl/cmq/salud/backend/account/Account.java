package cl.cmq.salud.backend.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity @Table(name = "account")
public class Account {
    @Id @Column(length = 16) private String rut;
    @Column(name = "password_hash", nullable = false, length = 100) private String passwordHash;
    @Column(name = "full_name", nullable = false, length = 160) private String fullName;
    @Column(nullable = false, length = 254) private String email;
    @Column(nullable = false, length = 8) private String profile;
    @Column(name = "assigned_center", length = 160) private String assignedCenter;
    @Column(nullable = false) private boolean active;

    protected Account() {}

    public Account(String rut, String passwordHash, String fullName, String email, String profile, String assignedCenter) {
        this.rut = rut; this.passwordHash = passwordHash; this.fullName = fullName;
        this.email = email; this.profile = profile; this.assignedCenter = assignedCenter; this.active = true;
    }

    public String getRut() { return rut; }
    public String getPasswordHash() { return passwordHash; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getProfile() { return profile; }
    public String getAssignedCenter() { return assignedCenter; }
    public boolean isActive() { return active; }
    public void setPasswordHash(String value) { passwordHash = value; }
}
