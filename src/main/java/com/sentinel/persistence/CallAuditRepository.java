package com.sentinel.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CallAuditRepository extends JpaRepository<CallAuditEntity, String> {
    List<CallAuditEntity> findAllByCallIdOrderByOccurredAtAsc(String callId);
}
