package com.example.librarymanagementsystem.dto;

import com.example.librarymanagementsystem.model.DigitalTitle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DigitalTitleRequest {
    private Long bookId;

    @NotBlank
    @Size(max = 255)
    private String title;

    @NotBlank
    @Size(max = 255)
    private String author;

    @Size(max = 3000)
    private String description;

    @Pattern(regexp = "^$|^[A-Za-z]{2,3}([_-][A-Za-z0-9]{2,8})?$")
    @Size(max = 16)
    private String language;

    @NotNull
    private DigitalTitle.Format format;

    @NotNull
    private DigitalTitle.RightsStatus rightsStatus;

    @NotBlank
    @Size(max = 1000)
    private String rightsEvidenceUrl;

    @Size(max = 1000)
    private String externalUrl;

    @Min(1) @Max(3650)
    private Integer loanPeriodDays;

    @Min(1) @Max(1000)
    private Integer maxConcurrentReaders;
}