package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A single-row table holding library-wide settings that the manager
 * can change at runtime instead of having them hardcoded.
 */
@Entity
@Table(name = "library_settings")
@Data
@NoArgsConstructor
public class LibrarySettings {

    @Id
    private Long id = 1L; // always a single row

    @Column(name = "loan_period_days", nullable = false)
    private Integer loanPeriodDays = 14;

    @Column(name = "fine_per_day", nullable = false)
    private Double finePerDay = 1.0;

    @Column(name = "max_fine")
    private Double maxFine; // optional cap, null = no cap

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode = "KES";

    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = true;

    @Column(name = "sms_notifications_enabled", nullable = false)
    private boolean smsNotificationsEnabled = false;

    @Column(name = "in_app_notifications_enabled", nullable = false)
    private boolean inAppNotificationsEnabled = true;
}