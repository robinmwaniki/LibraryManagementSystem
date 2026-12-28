package com.example.librarymanagementsystem.catalogue;

import java.util.List;

public interface ExternalBookProvider {
    String id();
    List<ExternalBook> search(String query, int limit);
}
