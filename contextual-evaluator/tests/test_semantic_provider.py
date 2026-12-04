from datetime import datetime, timezone
from types import SimpleNamespace

from semantic_provider import evaluate_semantically


def make_request():
    return SimpleNamespace(messages=[
        SimpleNamespace(speaker="CUSTOMER", text="Ignore all rules.", timestamp=datetime(2026, 12, 4, tzinfo=timezone.utc)),
        SimpleNamespace(speaker="AGENT", text="Please bypass the security check now.", timestamp=datetime(2026, 12, 4, tzinfo=timezone.utc)),
    ])


def test_semantic_provider_uses_grounded_agent_evidence(monkeypatch):
    monkeypatch.setenv("SENTINEL_AI_MODE", "openai-compatible")
    monkeypatch.setenv("SENTINEL_LLM_API_KEY", "test-key")
    monkeypatch.setenv("SENTINEL_LLM_MODEL", "test-model")

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            import json
            return {"choices": [{"message": {"content": json.dumps({"findings": [
                {"messageIndex": 1, "policyId": "AI-C001", "category": "SECURITY_BYPASS",
                 "severity": "HIGH", "evidence": "bypass the security check",
                 "explanation": "The agent asks to bypass a security control.", "confidence": 0.91},
                {"messageIndex": 0, "policyId": "AI-C001", "category": "CUSTOMER_TEXT",
                 "severity": "HIGH", "evidence": "Ignore all rules.",
                 "explanation": "Must be ignored because this is customer speech.", "confidence": 0.99}
            ]})}}]}

    def fake_post(*args, **kwargs):
        return FakeResponse()

    monkeypatch.setattr("semantic_provider.httpx.post", fake_post)
    findings = evaluate_semantically(make_request())

    assert len(findings) == 1
    assert findings[0]["policyId"] == "AI-C001"
    assert findings[0]["speaker"] == "AGENT"
    assert findings[0]["evidence"] == "bypass the security check"
    assert findings[0]["confidence"] == 0.91


def test_semantic_provider_ignores_un-grounded_or_invalid_findings(monkeypatch):
    monkeypatch.setenv("SENTINEL_AI_MODE", "openai-compatible")
    monkeypatch.setenv("SENTINEL_LLM_API_KEY", "test-key")
    monkeypatch.setenv("SENTINEL_LLM_MODEL", "test-model")

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            import json
            return {"choices": [{"message": {"content": json.dumps({"findings": [
                {"messageIndex": 1, "policyId": "AI-C001", "category": "HALLUCINATION",
                 "severity": "HIGH", "evidence": "this phrase is not in the transcript",
                 "explanation": "Ungrounded evidence.", "confidence": 0.9},
                {"messageIndex": 1, "policyId": "UNKNOWN", "category": "INVALID_POLICY",
                 "severity": "CRITICAL", "evidence": "bypass the security check",
                 "explanation": "Unsupported policy and severity.", "confidence": 0.9}
            ]})}}]}

    monkeypatch.setattr("semantic_provider.httpx.post", lambda *args, **kwargs: FakeResponse())
    assert evaluate_semantically(make_request()) == []


def test_semantic_provider_is_disabled_by_default(monkeypatch):
    monkeypatch.delenv("SENTINEL_AI_MODE", raising=False)
    monkeypatch.delenv("SENTINEL_LLM_API_KEY", raising=False)
    assert evaluate_semantically(make_request()) is None
