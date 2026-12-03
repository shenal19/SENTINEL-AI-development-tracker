package com.sentinel.service;

import com.sentinel.domain.*;
import com.sentinel.persistence.CallAuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CallAuditServiceTest {
    @Autowired CallAuditService service;
    @Autowired CallAuditRepository repository;

    @BeforeEach void cleanDatabase() { repository.deleteAll(); }

    private CallEvent event() {
        return new CallEvent("same-event", "call-1", Instant.parse("2026-12-03T10:00:00Z"), false, false,
            List.of(new TranscriptMessage("AGENT", "Your account balance is INR 85000.", Instant.parse("2026-12-03T10:00:01Z"))));
    }

    @Test void repeatedIdenticalEventIsMarkedDuplicate() {
        var first = service.evaluate(event());
        var second = service.evaluate(event());
        assertFalse(first.duplicate());
        assertTrue(second.duplicate());
        assertEquals(first.status(), second.status());
    }

    @Test void sameEventIdWithDifferentPayloadIsRejected() {
        service.evaluate(event());
        CallEvent changed = new CallEvent("same-event", "different-call", event().occurredAt(), false, false, event().messages());
        assertThrows(EventIdConflictException.class, () -> service.evaluate(changed));
    }

    @Test void concurrentDuplicateSubmissionsProduceOneOriginal() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = java.util.stream.IntStream.range(0, 40)
                .<Callable<EvaluationResult>>mapToObj(i -> () -> service.evaluate(event())).toList();
            var results = pool.invokeAll(tasks);
            long originals = results.stream().map(f -> {
                try { return f.get(); } catch (Exception e) { throw new RuntimeException(e); }
            }).filter(r -> !r.duplicate()).count();
            assertEquals(1, originals);
            assertEquals(1, repository.count());
        } finally { pool.shutdownNow(); }
    }

    @Test void replayReevaluatesPersistedImmutableInput() {
        service.evaluate(event());
        var replay = service.replay("same-event").orElseThrow();
        assertEquals("FLAGGED", replay.status());
        assertEquals("P001", replay.violations().get(0).policyId());
    }

    @Test void auditSurvivesServiceReadAfterPersistence() {
        service.evaluate(event());
        var stored = service.findEvent("same-event").orElseThrow();
        assertEquals(event(), stored.event());
        assertEquals("FLAGGED", stored.evaluation().status());
    }
}
