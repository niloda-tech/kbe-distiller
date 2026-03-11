"""
KBE-Distiller – Logic Engine
A FastAPI service that receives a FuzzyRuleSet and executes it via Simpful.
"""

from __future__ import annotations

import logging
from typing import Any

import simpful as sf
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = FastAPI(
    title="KBE-Distiller Logic Engine",
    description="Fuzzy inference service powered by Simpful.",
    version="0.1.0",
)


# ---------------------------------------------------------------------------
# Pydantic models (mirror of shared/fuzzy_rule_set.json)
# ---------------------------------------------------------------------------

class MembershipFunction(BaseModel):
    name: str = Field(..., description="Linguistic label, e.g. 'hot'")
    type: str = Field(..., description="Shape: triangular | trapezoidal | gaussian | sigmoid")
    params: list[float] = Field(..., description="Shape parameters")


class LinguisticVariable(BaseModel):
    name: str = Field(..., description="Variable name, e.g. 'temperature'")
    min_val: float = Field(..., description="Universe of discourse minimum")
    max_val: float = Field(..., description="Universe of discourse maximum")
    terms: list[MembershipFunction] = Field(..., description="Membership function terms")


class FuzzyRuleSet(BaseModel):
    linguistic_variables: list[LinguisticVariable] = Field(
        ..., description="Variables and their membership functions"
    )
    rules: list[str] = Field(
        ..., description="Natural-language Simpful rules, e.g. 'IF temp IS hot THEN fan IS fast'"
    )
    inputs: dict[str, float] = Field(
        ..., description="Crisp input values keyed by variable name"
    )


class InferenceResult(BaseModel):
    outputs: dict[str, float] = Field(..., description="Crisp defuzzified output values")


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def _build_mf(mf: MembershipFunction) -> sf.MF_object:
    """Convert a MembershipFunction pydantic model to a Simpful MF object."""
    t = mf.type.lower()
    p = mf.params
    if t == "triangular":
        return sf.Triangular_MF(a=p[0], b=p[1], c=p[2])
    elif t == "trapezoidal":
        return sf.Trapezoidal_MF(a=p[0], b=p[1], c=p[2], d=p[3])
    elif t == "gaussian":
        return sf.Gaussian_MF(mu=p[0], sigma=p[1])
    elif t == "sigmoid":
        return sf.Sigmoid_MF(c=p[0], a=p[1])
    else:
        raise ValueError(f"Unsupported membership function type: '{t}'")


def execute_fuzzy_inference(rule_set: FuzzyRuleSet) -> dict[str, float]:
    """Build a Simpful FuzzySystem from the rule set and compute outputs."""
    fs = sf.FuzzySystem()

    for lv in rule_set.linguistic_variables:
        terms = [sf.FuzzySet(function=_build_mf(t), term=t.name) for t in lv.terms]
        fs.add_linguistic_variable(
            lv.name,
            sf.LinguisticVariable(
                FS_list=terms,
                universe_of_discourse=[lv.min_val, lv.max_val],
            ),
        )

    for rule_str in rule_set.rules:
        fs.add_rules([rule_str])

    for var_name, crisp_value in rule_set.inputs.items():
        fs.set_variable(var_name, crisp_value)

    return fs.Mamdani_inference()


# ---------------------------------------------------------------------------
# Routes
# ---------------------------------------------------------------------------

@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/infer", response_model=InferenceResult)
async def infer(rule_set: FuzzyRuleSet) -> InferenceResult:
    """
    Execute a Simpful Mamdani fuzzy inference from the provided rule set.
    Returns the defuzzified crisp output values.
    """
    try:
        outputs = execute_fuzzy_inference(rule_set)
        logger.info("Inference complete: %s", outputs)
        return InferenceResult(outputs=outputs)
    except Exception as exc:
        logger.exception("Inference failed")
        raise HTTPException(status_code=422, detail=str(exc)) from exc


# ---------------------------------------------------------------------------
# Hello Fuzzy – sample demonstration endpoint
# ---------------------------------------------------------------------------

@app.get("/hello-fuzzy", response_model=InferenceResult)
async def hello_fuzzy() -> InferenceResult:
    """
    Built-in 'Hello Fuzzy' demo: a simple fan-speed controller.

    Inputs:  temperature (0–100 °C)
    Outputs: fan_speed   (0–100 %)
    Rules:
      IF temperature IS cold THEN fan_speed IS slow
      IF temperature IS warm THEN fan_speed IS medium
      IF temperature IS hot  THEN fan_speed IS fast
    """
    sample: FuzzyRuleSet = FuzzyRuleSet(
        linguistic_variables=[
            LinguisticVariable(
                name="temperature",
                min_val=0.0,
                max_val=100.0,
                terms=[
                    MembershipFunction(name="cold", type="triangular", params=[0.0, 0.0, 50.0]),
                    MembershipFunction(name="warm", type="triangular", params=[0.0, 50.0, 100.0]),
                    MembershipFunction(name="hot",  type="triangular", params=[50.0, 100.0, 100.0]),
                ],
            ),
            LinguisticVariable(
                name="fan_speed",
                min_val=0.0,
                max_val=100.0,
                terms=[
                    MembershipFunction(name="slow",   type="triangular", params=[0.0, 0.0, 50.0]),
                    MembershipFunction(name="medium",  type="triangular", params=[0.0, 50.0, 100.0]),
                    MembershipFunction(name="fast",   type="triangular", params=[50.0, 100.0, 100.0]),
                ],
            ),
        ],
        rules=[
            "IF (temperature IS cold) THEN (fan_speed IS slow)",
            "IF (temperature IS warm) THEN (fan_speed IS medium)",
            "IF (temperature IS hot) THEN (fan_speed IS fast)",
        ],
        inputs={"temperature": 70.0},
    )
    try:
        outputs = execute_fuzzy_inference(sample)
        return InferenceResult(outputs=outputs)
    except Exception as exc:
        logger.exception("Hello-fuzzy demo failed")
        raise HTTPException(status_code=500, detail=str(exc)) from exc


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=False)
