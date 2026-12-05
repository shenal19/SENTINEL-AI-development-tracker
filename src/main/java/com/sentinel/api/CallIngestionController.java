package com.sentinel.api;

import com.sentinel.domain.*;
import com.sentinel.service.CallAuditService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/calls")
public class CallIngestionController {
    private final CallAuditService auditService;

    public CallIngestionController(CallAuditService auditService) { this.auditService = auditService; }

    @PostMapping("/evaluate")
    public ResponseEntity<EvaluationResult> evaluate(@Valid @RequestBody CallEvent event) {
        EvaluationResult result = auditService.evaluate(event);
        return ResponseEntity.status(result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED).body(result);
    }

    @GetMapping("/events/{eventId}")
    public ResponseEntity<AuditRecord> event(@PathVariable String eventId) {
        return auditService.findEvent(eventId).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{callId}/timeline")
    public List<AuditRecord> timeline(@PathVariable String callId) {
        return auditService.findCall(callId);
    }

    @PostMapping("/events/{eventId}/replay")
    public ResponseEntity<EvaluationResult> replay(@PathVariable String eventId) {
        return auditService.replay(eventId).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "sentinel-ai-ingestion");
    }
}
