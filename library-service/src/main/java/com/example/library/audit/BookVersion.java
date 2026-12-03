package com.example.library.audit;

public record BookVersion(Long id, String title, String author, String isbn, Integer publishedYear,
                          Long categoryId, Long publisherId) {
}
