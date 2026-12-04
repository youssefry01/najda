# Najda AI service

Python (FastAPI) service that the Spring backend calls. Currently one capability:

**Emergency report triage**: a free-text report (English or Egyptian Arabic) goes in; per-service urgency
(ambulance / fire / police), the caller's own words as evidence, the rules that fired, and up to two follow-up
questions come out. Advisory only: a human dispatcher decides.

Ported from the `emergency-LLM` research prototype (MIT, see `LICENSE.emergency-llm`). Rules are DRAFT and
have not been clinically or operationally validated.

## How it works

1. **Understand** (LLM call 1): split the report into phrases, resolve who/what/denials.
2. **Extract** (LLM call 2): constrained JSON of ~70 yes/no/unknown facts, each with an exact quote. Quotes that are
   not verbatim in the report are discarded (`verify_evidence`), with one retry.
3. **Score** (plain Python, `config/rules.yaml`): deterministic rules turn facts into levels. The model never picks a level.

```
app/main.py                 HTTP layer, auth, error mapping
app/emergency/service.py    analyze_report()
app/emergency/extract.py    the two LLM passes + evidence checks   (prompt_v11.md)
app/emergency/rules.py      scoring engine                          (../config/rules.yaml, recommendations.yaml)
app/emergency/schema.py     the fact definitions
app/emergency/llm.py        LLM transport: Ollama or any OpenAI-compatible API
```

## API  (header `X-Api-Key: $AI_API_KEY` on everything except /health)

| | |
|---|---|
| `GET /health` | config check, no LLM call. **503** if rules/LLM config is invalid (blocks a bad rollout on Render) |
| `GET /v1/emergency/status` | rules version, and whether the LLM is reachable |
| `POST /v1/emergency/analyze` | analyse one report |

```json
POST /v1/emergency/analyze
{"report": "الماكينة قطعتلي صباعي وإيدي لسه محشورة", "language": "ar-EG", "request_id": "optional-id"}
```
Response: `services.{ambulance|fire|police}.{level, recommendation, rules_fired, evidence}`, `overall_level`,
`ambulance_send_recommended`, `questions_to_ask`, `needs_human_review`, `review_reasons`, `flags`, `notes`,
`model.{name, provider, prompt_version, rules_version}`, `latency_ms`. The report text is **not** echoed back.
Levels: `NONE LOW MEDIUM HIGH CRITICAL`. **NONE means no rule matched, not that it is safe.**

Errors are `{"detail": {"error_code": ..., "error": ...}}`: `429 busy`, `503 extraction_failed | model_unavailable |
misconfigured | validation_failed`, `504 model_timeout`. On any error no recommendation exists: treat it as
"no triage", never as "not urgent".

## Run it

```bash
cd ai
pip install -r requirements-dev.txt
pytest -q                                   # unit tests, no model needed

# local model (needs Ollama + `ollama pull qwen3.5:4b`, GPU recommended)
AI_API_KEY=dev LLM_PROVIDER=ollama uvicorn app.main:app --reload --port 8000

# or an OpenAI-compatible API
AI_API_KEY=dev LLM_PROVIDER=openai LLM_BASE_URL=https://openrouter.ai/api/v1 \
  LLM_API_KEY=<provider key> LLM_MODEL=<model id> uvicorn app.main:app --port 8000

curl -s localhost:8000/v1/emergency/analyze -H 'X-Api-Key: dev' -H 'Content-Type: application/json' \
  -d '{"report":"The machine severed the worker finger and his hand is still trapped inside.","language":"en"}'
```
All settings are in `.env.example`.

## Changing rules or the prompt

Edit `config/rules.yaml` / `recommendations.yaml` (validated at startup, duplicate keys rejected) or
`app/emergency/prompt_v11.md`, then run `pytest`. A new prompt must be re-evaluated on a labelled set before it ships;
the extractor was tuned on Qwen3.5 4B.
