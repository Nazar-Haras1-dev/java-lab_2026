package com.example.library.service;

import com.example.library.exception.ResourceNotFoundException;
import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.BookActivityView;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.CatalogSnapshotView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogInsightServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CatalogSnapshotLookup snapshots;
    @Mock
    private BookActivityLookup activity;
    @Mock
    private BookService books;
    @InjectMocks
    private CatalogInsightService service;

    @Test
    void latestSnapshot_portAnswers_returnsPortResult() {
        CatalogSnapshotView view = new CatalogSnapshotView(DAY, 12, "scheduled");
        when(snapshots.latest()).thenReturn(view);

        assertThat(service.latestSnapshot()).isSameAs(view);
    }

    @Test
    void snapshotOn_portAnswers_passesDateToPort() {
        CatalogSnapshotView view = new CatalogSnapshotView(DAY, 3, "catch-up");
        when(snapshots.onDate(DAY)).thenReturn(view);

        assertThat(service.snapshotOn(DAY)).isSameAs(view);
    }

    @Test
    void bookActivity_bookExists_checksBookThenAsksPort() {
        BookActivityView view = new BookActivityView(7, 2, "BOOK_UPDATED", Instant.parse("2026-12-02T10:00:00Z"));
        when(activity.activityOf(7L)).thenReturn(view);

        BookActivityView result = service.bookActivity(7L);

        assertThat(result).isSameAs(view);
        InOrder order = inOrder(books, activity);
        order.verify(books).findById(7L);
        order.verify(activity).activityOf(7L);
    }

    @Test
    void bookActivity_unknownBook_failsWithoutCallingPort() {
        when(books.findById(9L)).thenThrow(new ResourceNotFoundException("Book with id 9 not found"));

        assertThatThrownBy(() -> service.bookActivity(9L)).isInstanceOf(ResourceNotFoundException.class);

        verify(activity, never()).activityOf(anyLong());
    }
}
