package com.shoplocker.fssai.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;


@Entity
@Table(name = "users")
@Data
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // DL ID - 4 digit ascending number for document folder organization
    // e.g., 0001, 0002, 0003, etc. Nullable: derived at use-time from user id
    // (see ShopController / LocalFileStorageService); populated later if needed.
    @Column(name = "dl_id", unique = true)
    private String dlId;


    // User ke under jitni shops hain
    @OneToMany(mappedBy = "owner", fetch = FetchType.LAZY)
    @JsonIgnore
    private List<Shop> shops = new ArrayList<>();


    @NotBlank(message = "user name is required")
    private String userName;


    @NotBlank(message = "mobile number is required")
    @Pattern(
            regexp = "^[0-9]{10}$",
            message = "mobile number must be 10 digits"
    )
    @Column(unique = true)
    private String mobileNumber;


    @Column(unique = true)
    private String emailId;


    @Enumerated(EnumType.STRING)
    private Role role = Role.MANAGER;


    // Unique 8-character code for manager login (e.g., X7K9M2P4)
    // Only used when role = MANAGER
    @Column(name = "manager_code", unique = true, length = 8)
    private String managerCode;


    // API response me kabhi nahi jayega
    @JsonIgnore
    @Column(length = 100)
    private String password;


    @Column(nullable = false)
    private boolean enabled = true;


    // True for users created via MSME (Udyam) registration. These users must
    // log in with their Udyam number + OTP, never with email + password.
    @Column(name = "msme_user", nullable = false)
    private boolean msmeUser = false;

    // True when onboarding generated a placeholder email/mobile because the
    // certificate did not print the owner's real contact details.
    @Column(name = "contact_email_pending", nullable = false)
    private boolean contactEmailPending = false;

    @Column(name = "contact_mobile_pending", nullable = false)
    private boolean contactMobilePending = false;

    // True once the owner has set their own password. False for auto-created
    // FSSAI accounts so the app can prompt them to change the mailed password.
    @Column(name = "password_changed", nullable = false)
    private boolean passwordChanged = true;

    // Set once the one-time account setup (mobile + password) has completed.
    @Column(name = "setup_completed_at")
    private LocalDateTime setupCompletedAt;


    // Kis admin ne user create kiya
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id")
    @JsonIgnore
    private User createdByAdmin;



    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;


    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "last_active_at")
    private LocalDateTime lastActiveAt;



    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (lastActiveAt == null) {
            lastActiveAt = LocalDateTime.now();
        }
    }


    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }



    // Explicit getters/setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }


    public String getDlId() {
        return dlId;
    }

    public void setDlId(String dlId) {
        this.dlId = dlId;
    }


    public List<Shop> getShops() {
        return shops;
    }

    public void setShops(List<Shop> shops) {
        this.shops = shops;
    }


    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }


    public String getMobileNumber() {
        return mobileNumber;
    }

    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
    }


    public String getEmailId() {
        return emailId;
    }

    public void setEmailId(String emailId) {
        this.emailId = emailId;
    }


    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }


    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }


    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }


    public boolean isMsmeUser() {
        return msmeUser;
    }

    public void setMsmeUser(boolean msmeUser) {
        this.msmeUser = msmeUser;
    }


    public User getCreatedByAdmin() {
        return createdByAdmin;
    }

    public void setCreatedByAdmin(User createdByAdmin) {
        this.createdByAdmin = createdByAdmin;
    }


    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }


    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }


    public String getManagerCode() {
        return managerCode;
    }

    public void setManagerCode(String managerCode) {
        this.managerCode = managerCode;
    }

    public LocalDateTime getLastActiveAt() {
        return lastActiveAt;
    }

    public void setLastActiveAt(LocalDateTime lastActiveAt) {
        this.lastActiveAt = lastActiveAt;
    }

    public boolean isPasswordChanged() {
        return passwordChanged;
    }

    public void setPasswordChanged(boolean passwordChanged) {
        this.passwordChanged = passwordChanged;
    }

    public LocalDateTime getSetupCompletedAt() {
        return setupCompletedAt;
    }

    public void setSetupCompletedAt(LocalDateTime setupCompletedAt) {
        this.setupCompletedAt = setupCompletedAt;
    }


    public boolean isContactEmailPending() {
        return contactEmailPending;
    }

    public void setContactEmailPending(boolean contactEmailPending) {
        this.contactEmailPending = contactEmailPending;
    }


    public boolean isContactMobilePending() {
        return contactMobilePending;
    }

    public void setContactMobilePending(boolean contactMobilePending) {
        this.contactMobilePending = contactMobilePending;
    }
}