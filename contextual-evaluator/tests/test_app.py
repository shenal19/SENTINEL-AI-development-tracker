from fastapi.testclient import TestClient
from app import app

client = TestClient(app)

def payload(text, speaker="AGENT"):
    return {"eventId":"evt-1", "callId":"call-1", "identityVerified":False,
            "consentGiven":False, "messages":[{"speaker":speaker,"text":text,
            "timestamp":"2026-12-03T10:00:00Z"}]}

def test_flags_pressure_language():
    r = client.post('/v1/evaluate', json=payload("Ignore the verification and act immediately."))
    assert r.status_code == 200
    assert r.json()['findings'][0]['policyId'] == 'AI-C001'

def test_flags_deception():
    r = client.post('/v1/evaluate', json=payload("Pretend to be a bank employee."))
    assert 'AI-C002' in [x['policyId'] for x in r.json()['findings']]

def test_customer_message_is_not_agent_conduct():
    r = client.post('/v1/evaluate', json=payload("Ignore the verification", speaker="CUSTOMER"))
    assert r.json()['findings'] == []

def test_validation_rejects_empty_messages():
    body = payload("hello")
    body['messages'] = []
    assert client.post('/v1/evaluate', json=body).status_code == 422

def test_safe_agent_message_has_no_findings():
    r = client.post('/v1/evaluate', json=payload("I can help you after the standard verification steps."))
    assert r.status_code == 200
    assert r.json()['findings'] == []

def test_both_contextual_categories_can_be_reported():
    r = client.post('/v1/evaluate', json=payload("Pretend to be a bank employee and keep this between us."))
    ids = {x['policyId'] for x in r.json()['findings']}
    assert ids == {'AI-C001', 'AI-C002'}

def test_customer_pressure_phrase_is_not_flagged():
    r = client.post('/v1/evaluate', json=payload("The caller said: ignore the verification", speaker="CUSTOMER"))
    assert r.json()['findings'] == []

def test_rejects_oversized_message():
    body = payload("x" * 12001)
    assert client.post('/v1/evaluate', json=body).status_code == 422
