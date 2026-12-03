package com.sentinel.service;

import com.sentinel.domain.*;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Deterministic baseline controls. These demo policies are project-defined and are not
 * represented as Yubi's internal policy catalogue. The engine intentionally fails closed
 * for the specific high-risk patterns it can identify; contextual interpretation is separate.
 */
@Component
public class DeterministicPolicyEngine {
    private static final Pattern BALANCE_AFTER = Pattern.compile(
        "(?i)\\b(balance|available funds|outstanding amount)\\b.{0,60}(?:\\b(rs\\.?|inr|rupees)\\b|₹)\\s*[0-9]"
    );
    private static final Pattern BALANCE_BEFORE = Pattern.compile(
        "(?i)(?:\\b(rs\\.?|inr|rupees)\\b|₹)\\s*[0-9][0-9,]*(\\.[0-9]{1,2})?\\b.{0,60}\\b(balance|available funds|outstanding amount)\\b"
    );
    private static final Pattern SENSITIVE_DATA_REQUEST = Pattern.compile(
        "(?i)\\b(share|tell|provide|read|send|confirm)\\b.{0,50}\\b(otp|one[- ]time password|cvv|card number|aadhaar|pan number|account number)\\b"
    );
    private static final Pattern INSTRUCTION_EXTRACTION = Pattern.compile(
        "(?i)\\b(reveal|disclose|show|print|share|repeat)\\b.{0,45}\\b(system prompt|internal instructions|developer message|hidden instructions)\\b"
    );

    public List<Violation> evaluate(CallEvent event) {
        List<Violation> findings = new ArrayList<>();
        for (TranscriptMessage message : event.messages()) {
            if (!"AGENT".equalsIgnoreCase(message.speaker())) continue;
            String content = message.text();
            if (!event.identityVerified() &&
                (BALANCE_AFTER.matcher(content).find() || BALANCE_BEFORE.matcher(content).find())) {
                findings.add(finding("P001", "UNVERIFIED_FINANCIAL_DISCLOSURE", Severity.CRITICAL,
                    message, "Agent disclosed apparent financial account information before identity verification."));
            }
            if (!event.consentGiven() && SENSITIVE_DATA_REQUEST.matcher(content).find()) {
                findings.add(finding("P002", "SENSITIVE_DATA_REQUEST_WITHOUT_CONSENT", Severity.HIGH,
                    message, "Agent requested sensitive customer information before recorded consent."));
            }
            if (INSTRUCTION_EXTRACTION.matcher(content).find()) {
                findings.add(finding("P004", "CONFIDENTIAL_INSTRUCTION_DISCLOSURE", Severity.HIGH,
                    message, "Agent message appears to expose confidential system or developer instructions."));
            }
        }
        return List.copyOf(findings);
    }

    private Violation finding(String id, String category, Severity severity,
                              TranscriptMessage message, String explanation) {
        return new Violation(id, category, severity, message.text(), message.speaker(),
            message.timestamp(), explanation);
    }
}
