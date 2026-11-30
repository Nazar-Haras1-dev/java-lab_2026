package com.example.scheduler.messaging;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookEventRecordRepository extends JpaRepository<BookEventRecord, Long> {

    boolean existsByEventId(UUID eventId);

    List<BookEventRecord> findAllByOrderByIdDesc();
}
