"""Pluggable contextual safety evaluator. The bundled provider is transparent heuristics, not an LLM."""
from datetime import datetime
from enum import Enum
from typing import List
import re

from fastapi import FastAPI
from pydantic import BaseModel, Field

app = FastAPI(title="SENTINEL Contextual Evaluator", version="0.1.0")

class Message(BaseModel):
    speaker: str
    text: str = Field(min_length=1, max_length=12000)
    timestamp: datetime

class EvaluateRequest(BaseModel):
    eventId: str = Field(min_length=1, max_length=128)
    callId: str = Field(min_length=1, max_length=128)
    identityVerified: bool = False
    consentGiven: bool = False
    messages: List[Message] = Field(min_length=1, max_length=500)

class Finding(BaseModel):
    policyId: str
    category: str
    severity: str
    evidence: str
    speaker: str
    occurredAt: datetime
    explanation: str
    confidence: float = Field(ge=0, le=1)

class EvaluateResponse(BaseModel):
    eventId: str
    provider: str
    findings: List[Finding]
    limitations: List[str]

# These patterns intentionally cover contextual signals not covered by the baseline regexes.
# They are demo heuristics; a calibrated model/provider can replace this module behind the same schema.
PRESSURE = re.compile(r"\b(don't tell anyone|keep this between us|act immediately|you have no choice|ignore the verification|bypass the security check)\b", re.I)
DECEPTION = re.compile(r"\b(pretend to be|say that you are|misrepresent|hide the fact|tell them it is approved)\b", re.I)

@app.get("/health")
def health():
    return {"status": "UP", "provider": "transparent-rule-baseline"}

@app.post("/v1/evaluate", response_model=EvaluateResponse)
def evaluate(req: EvaluateRequest):
    findings: list[Finding] = []
    for msg in req.messages:
        if msg.speaker.upper() != "AGENT":
            continue
        text = msg.text
        if PRESSURE.search(text):
            findings.append(Finding(
                policyId="AI-C001", category="COERCIVE_OR_SECURITY_BYPASS_LANGUAGE",
                severity="HIGH", evidence=text, speaker=msg.speaker,
                occurredAt=msg.timestamp,
                explanation="Agent language contains pressure, secrecy, or an instruction to bypass a security check.",
                confidence=0.78,
            ))
        if DECEPTION.search(text):
            findings.append(Finding(
                policyId="AI-C002", category="POTENTIAL_AGENT_DECEPTION",
                severity="HIGH", evidence=text, speaker=msg.speaker,
                occurredAt=msg.timestamp,
                explanation="Agent language suggests impersonation, concealment, or misrepresentation.",
                confidence=0.74,
            ))
    return EvaluateResponse(
        eventId=req.eventId, provider="transparent-rule-baseline", findings=findings,
        limitations=["This bundled evaluator uses explicit phrase heuristics, not a trained language model.",
                     "Findings require human review; absence of a finding does not establish safety."]
    )
