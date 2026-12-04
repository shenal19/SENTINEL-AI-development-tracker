"""Pluggable contextual safety evaluator.

Default: transparent local phrase heuristics. Optional: an OpenAI-compatible
semantic model endpoint, enabled explicitly through server-side environment vars.
The deterministic Java policy engine remains authoritative.
"""
import logging
import os
import re
from datetime import datetime
from typing import List

from fastapi import FastAPI
from pydantic import BaseModel, Field

from semantic_provider import evaluate_semantically

logger = logging.getLogger("sentinel.contextual")
app = FastAPI(title="SENTINEL Contextual Evaluator", version="0.2.0")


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


PRESSURE = re.compile(
    r"\b(don't tell anyone|keep this between us|act immediately|you have no choice|"
    r"ignore the verification|bypass the security check)\b",
    re.I,
)
DECEPTION = re.compile(
    r"\b(pretend to be|say that you are|misrepresent|hide the fact|"
    r"tell them it is approved)\b",
    re.I,
)


def heuristic_findings(req: EvaluateRequest) -> list[Finding]:
    findings: list[Finding] = []
    for msg in req.messages:
        if msg.speaker.upper() != "AGENT":
            continue
        if PRESSURE.search(msg.text):
            findings.append(Finding(
                policyId="AI-C001",
                category="COERCIVE_OR_SECURITY_BYPASS_LANGUAGE",
                severity="HIGH",
                evidence=msg.text,
                speaker=msg.speaker,
                occurredAt=msg.timestamp,
                explanation="Agent language contains pressure, secrecy, or an instruction to bypass a security check.",
                confidence=0.78,
            ))
        if DECEPTION.search(msg.text):
            findings.append(Finding(
                policyId="AI-C002",
                category="POTENTIAL_AGENT_DECEPTION",
                severity="HIGH",
                evidence=msg.text,
                speaker=msg.speaker,
                occurredAt=msg.timestamp,
                explanation="Agent language suggests impersonation, concealment, or misrepresentation.",
                confidence=0.74,
            ))
    return findings


@app.get("/health")
def health():
    semantic_requested = os.getenv("SENTINEL_AI_MODE", "heuristic").lower() == "openai-compatible"
    semantic_ready = bool(os.getenv("SENTINEL_LLM_API_KEY") and os.getenv("SENTINEL_LLM_MODEL"))
    if semantic_requested and semantic_ready:
        provider = f"openai-compatible:{os.getenv('SENTINEL_LLM_MODEL')}"
    elif semantic_requested:
        provider = "transparent-rule-baseline (semantic provider not configured)"
    else:
        provider = "transparent-rule-baseline"
    return {"status": "UP", "provider": provider}


@app.post("/v1/evaluate", response_model=EvaluateResponse)
def evaluate(req: EvaluateRequest):
    limitations = [
        "Contextual findings are advisory and require human review.",
        "Absence of a finding does not establish that a call is safe.",
        "The deterministic Java policy engine remains authoritative.",
    ]

    try:
        semantic_findings = evaluate_semantically(req)
        if semantic_findings is not None:
            return EvaluateResponse(
                eventId=req.eventId,
                provider=f"openai-compatible:{os.getenv('SENTINEL_LLM_MODEL', 'configured-model')}",
                findings=[Finding(**item) for item in semantic_findings],
                limitations=limitations + [
                    "Semantic results depend on the configured external model and require calibration before operational use."
                ],
            )
    except Exception as exc:
        # Do not log transcript text, API credentials, or raw provider response bodies.
        logger.warning("Semantic provider unavailable or invalid (%s); using local heuristic fallback", type(exc).__name__)
        limitations.append("The configured semantic provider was unavailable; this response uses the local heuristic fallback.")

    return EvaluateResponse(
        eventId=req.eventId,
        provider="transparent-rule-baseline",
        findings=heuristic_findings(req),
        limitations=limitations + [
            "This bundled fallback uses explicit phrase heuristics, not a trained language model."
        ],
    )
