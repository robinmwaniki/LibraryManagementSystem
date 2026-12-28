package com.example.librarymanagementsystem.service;

public interface DigitalContentScanner {
    ScanResult scan(byte[] content);

    record ScanResult(boolean clean, String signature) {}
}
