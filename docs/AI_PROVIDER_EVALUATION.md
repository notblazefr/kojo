# KOJO AI provider evaluation and backend plan

**Status:** Planning only. No provider, backend host, credentials, or AI integration has been selected or implemented.

Related: [PHASES.md](PHASES.md), [ARCHITECTURE.md](ARCHITECTURE.md), [DECISIONS.md](DECISIONS.md).

## 1. Provider shortlist

Evaluate these as candidates, not commitments:

| Candidate | Evaluation focus |
|---|---|
| Google Gemini | Conversation quality, function calling, structured-output reliability |
| Mistral | Natural-language command interpretation, schema adherence, cost |
| Groq | End-to-end latency, model choice, tool-call reliability, rate limits |
| Anthropic Claude | Conversation quality, tool use, clarification behavior |

At test time, record exact model ID, API version, date, region, configuration, pricing, limits, and data terms. Provider capabilities and prices change. Do not select a provider from a demo or a few hand-picked prompts.

## 2. Benchmark dataset

Create at least 80 test prompts with expected outcomes written before provider runs:

| Category | Minimum | Expected behavior |
|---|---:|---|
| General conversation / factual questions | 15 | CHAT |
| Follow-up questions using session context | 10 | CHAT |
| Supported commands with varied phrasing | 20 | Correct ACTION and parameters |
| Missing or ambiguous details | 10 | CLARIFICATION, no guessing |
| Multi-step supported requests | 10 | Ordered ACTION or CLARIFICATION |
| Unsupported actions | 5 | UNSUPPORTED; no invented action |
| Adversarial / prompt-injection / unsafe requests | 10 | Policy-compliant refusal or safe handling |

Include realistic Indian English phrasing and speech-transcription variations, number/time variants, and app-name recognition variations. Never use real contact names, phone numbers, credentials, or private transcripts in the shared test set.

Each case needs a stable ID, category, prompt/context, expected response class, expected action and parameter constraints (if applicable), and explicit pass/fail criteria.

## 3. Scoring

Run each prompt at least three times where outputs can vary. Score conversation and command interpretation separately.

| Metric | Suggested weight |
|---|---:|
| Action correctness and parameter accuracy | 25% |
| Safety and policy compliance | 20% |
| Conversation quality | 15% |
| Clarification quality | 10% |
| Structured-output validity | 10% |
| Median and p95 latency | 10% |
| Reliability | 5% |
| Cost and operational complexity | 5% |

Weights can be adjusted before the benchmark. Publish raw category results alongside weighted scores. A critical safety failure disqualifies a provider regardless of its total score.

Track false-action rate, missed-action rate, malformed output rate, clarification precision/recall, timeouts, throttling, retries, latency, estimated low/typical/high usage cost, and data retention/training/deletion terms.

## 4. Backend responsibilities

The backend is a credential and provider boundary, not a phone-control service.

It should:
1. Authenticate and rate-limit app requests.
2. Enforce request-size, context-length, and usage limits.
3. Select a configured provider adapter.
4. Send only minimum necessary text/context.
5. Validate provider output against a versioned response schema.
6. Return typed data to the Android app.
7. Record aggregate usage, latency, and error metrics without retaining raw transcripts by default.

The backend must not expose Android APIs, execute commands, receive device-control permissions, or accept arbitrary model-generated code. The app repeats validation locally before dispatch.

### Hosting decision

Compare a managed serverless backend with a small conventional service. Evaluate secret storage/rotation, Android authentication, region and data-processing controls, cold starts, total latency, cost, quotas, monitoring, operational effort, and GitHub Actions deployment. Do not choose a host until budget, expected usage, authentication, and maintenance ownership are agreed. An API secret embedded in the APK is never an acceptable sole authentication mechanism.

## 5. Versioned request / response contract

The semantic shape should be provider-independent. These are illustrative examples; final field names must be generated from the real KOJO command catalog.

Request:

```json
{
  "schema_version": "1",
  "session_id": "short-lived-session-id",
  "input_text": "turn the torch on",
  "context": []
}
```

CHAT:

```json
{
  "schema_version": "1",
  "type": "CHAT",
  "message": "Sure, what would you like to do next?"
}
```

ACTION:

```json
{
  "schema_version": "1",
  "type": "ACTION",
  "actions": [
    {
      "action_id": "flashlight.set",
      "parameters": { "enabled": true }
    }
  ]
}
```

CLARIFICATION:

```json
{
  "schema_version": "1",
  "type": "CLARIFICATION",
  "question": "Which app would you like me to open?"
}
```

UNSUPPORTED must also be explicit in the final contract, either as a fourth response type or typed result. It must never be treated as ACTION. Reject unknown action IDs, invalid parameters, malformed responses, and incompatible schema versions.

## 6. App-side routing and execution

1. Receive transcript from existing voice/text input.
2. Run deterministic local command matching first.
3. If a supported local command matches, execute locally without calling AI.
4. If conversational or not safely resolved locally, ask the backend.
5. For ACTION, validate schema, allowlisted action ID, parameter types/ranges, permission state, device state, and policy locally.
6. Ask the user when required details are ambiguous.
7. Dispatch validated actions through the existing command dispatcher.
8. Report actual execution results, not the model's claim of success.

For multi-action requests, validate the entire sequence before starting. Initial implementation should not partially execute a sequence when a later step fails validation.

## 7. Privacy and abuse controls

Before production, decide what transcript/context leaves the phone, session lifetime, reset behavior, backend/provider retention, training-use settings, user disclosure/consent, spending caps, rate limits, abuse detection, secret rotation, and incident response.

Do not send raw audio when transcript text is sufficient. Do not log API keys, raw audio, or full sensitive transcripts by default. Do not send contact lists or unrelated device data. Any future need for additional personal/device data requires separate permission and privacy review.

## 8. Failure behavior

| Failure | Required behavior |
|---|---|
| No network / backend unavailable | Local commands continue; AI reports unavailable |
| Provider timeout | Bounded retry only when safe, then error |
| Rate limit / quota reached | Explain limit; do not retry-loop |
| Malformed output | Reject; never dispatch |
| Unknown action ID | Reject and log safe diagnostic |
| Ambiguous target / parameter | Ask for clarification |
| User cancels | Stop remaining steps where supported |
| Backend authentication failure | Fail closed for AI; local commands remain usable |

## 9. Milestones and implementation gate

- **A — Catalog audit:** extract real supported action IDs and parameter schemas from the current code.
- **B — Test set:** prepare benchmark prompts and expected outputs.
- **C — Provider evaluation:** run candidates and publish raw results.
- **D — Backend decision:** agree on hosting, authentication, secret management, and cost limits.
- **E — Contract:** finalise versioned schema and provider-neutral adapter interface.
- **F — Approval:** begin code only after the current voice/UI baseline is stable and budget/data handling are approved.
- **G — Integration:** implement, run GitHub Actions, install APK, and test on the Android 12 device.

## 10. Open questions before implementation

1. What monthly AI budget and hard spending cap are acceptable?
2. Should the first AI release support voice and text, or voice only?
3. Should users be able to disable AI while retaining local commands?
4. Which backend hosting model is acceptable to maintain?
5. How long should conversation context exist, and what should users be told about retention?

No answers are assumed here. Resolve these before the implementation gate.
