package com.example.librarymanagementsystem.repository;

/** Lightweight aggregate row returned directly by PostgreSQL report queries. */
public interface ReportAggregateProjection {
    String getLabel();
    Long getTotal();
}
