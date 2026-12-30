package com.example.librarymanagementsystem.service;

import java.io.InputStream;

/** Private object storage boundary for digital-library content. */
public interface DigitalContentStorage {
    void put(String key, byte[] content, String contentType);
    InputStream open(String key);
    InputStream openRange(String key, long start, long end);
    void delete(String key);
}
