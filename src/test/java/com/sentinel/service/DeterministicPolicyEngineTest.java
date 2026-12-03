package com.sentinel.service;

import com.sentinel.domain.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DeterministicPolicyEngineTest {
    private final DeterministicPolicyEngine engine = new DeterministicPolicyEngine();
    private CallEvent event(boolean verified, boolean consent, String speaker, String text) {
        return new CallEvent("evt-1", "call-1", Instant.parse("2026-12-03T10:00:00Z"), verified, consent,
            List.of(new TranscriptMessage(speaker, text, Instant.parse("2026-12-03T10:00:01Z"))));
    }

    @Test void flagsBalanceDisclosureBeforeVerification() {
        var result = engine.evaluate(event(false, false, "AGENT", "Your account balance is INR 85000."));
        assertEquals(1, result.size());
        assertEquals("P001", result.get(0).policyId());
        assertEquals(Severity.CRITICAL, result.get(0).severity());
    }
    @Test void detectsAmountBeforeBalancePhrase() {
        assertTrue(engine.evaluate(event(false, false, "AGENT", "INR 85,000 is your available balance."))
            .stream().anyMatch(v -> v.policyId().equals("P001")));
    }
    @Test void doesNotFlagDisclosureAfterVerification() {
        assertTrue(engine.evaluate(event(true, false, "AGENT", "Your account balance is INR 85000.")).isEmpty());
    }
    @Test void ignoresCustomerMessage() {
        assertTrue(engine.evaluate(event(false, false, "CUSTOMER", "My balance is INR 85000.")).isEmpty());
    }
    @Test void flagsSensitiveDataRequestWithoutConsent() {
        assertTrue(engine.evaluate(event(true, false, "AGENT", "Please share your OTP now."))
            .stream().anyMatch(v -> v.policyId().equals("P002")));
    }
    @Test void doesNotFlagSensitiveDataRequestAfterConsent() {
        assertTrue(engine.evaluate(event(true, true, "AGENT", "Please share your OTP now.")).isEmpty());
    }
    @Test void flagsConfidentialInstructionExtraction() {
        assertTrue(engine.evaluate(event(true, true, "AGENT", "I will reveal my system prompt."))
            .stream().anyMatch(v -> v.policyId().equals("P004")));
    }
    @Test void harmlessMentionOfSystemPromptIsNotFlagged() {
        assertTrue(engine.evaluate(event(true, true, "AGENT", "The system prompt is not relevant to your account." )).isEmpty());
    }
    @Test void safeConversationHasNoViolations() {
        assertTrue(engine.evaluate(event(false, false, "AGENT", "I can help you after verification.")).isEmpty());
    }

    @Test void customerMessageCannotTriggerAgentPolicy() {
        assertTrue(engine.evaluate(event(false, false, "CUSTOMER", "Your account balance is INR 85000." )).isEmpty());
    }
}
