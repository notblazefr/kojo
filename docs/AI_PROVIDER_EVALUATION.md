# KOJO AI provider evaluation and BYOK integration plan

**Status:** Planning only. KOJO does not provide AI credentials or credits. No provider adapter or AI integration has been implemented; users will supply their own provider credentials. See [BYOK_CONFIGURATION_SPEC.md](BYOK_CONFIGURATION_SPEC.md) for the agreed configuration design.

Related: [PHASES.md](PHASES.md), [ARCHITECTURE.md](ARCHITECTURE.md), [DECISIONS.md](DECISIONS.md).

## 1. Provider presets and compatibility

KOJO is BYOK-first: the user chooses and supplies the API configuration. Built-in presets should make common services easy to configure, while a custom endpoint option keeps the system extensible.

| Provider / service | Planned integration path | Notes to verify |
|---|---|---|
| NVIDIA NIM | OpenAI-compatible adapter where the selected NIM endpoint supports it | Endpoint URL, model ID, auth header, structured-output behavior |
| OpenRouter | OpenAI-compatible adapter | Model routing, provider selection, quotas, pricing and privacy settings |
| Groq | OpenAI-compatible adapter where supported | Model availability, rate limits and tool/schema support |
| Mistral | OpenAI-compatible adapter where supported; native adapter if needed | Exact API mode, structured output and terms |
| Google Gemini | Native Gemini adapter; compatibility path only if officially supported for selected endpoint | API version, auth method, model and structured output |
| Anthropic Claude | Native Anthropic adapter; compatibility path only if officially supported for selected endpoint | API version, headers, model and structured output |
| Custom endpoint | Generic OpenAI-compatible adapter initially | User supplies HTTPS base URL, API key, and model ID; non-compatible protocols require a dedicated adapter |

This is a compatibility roadmap, not a guarantee that every model or endpoint from a listed service supports the same features. Verify each model/endpoint at implementation time. Users should be able to add multiple configurations and switch between them without losing their saved settings.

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
| Conversation quality | 10% |
| Clarification quality | 10% |
| Structured-output validity | 10% |
| Median and p95 latency | 10% |
| Reliability | 5% |
| Cost and operational complexity | 10% |

Weights can be adjusted before the benchmark. Publish raw category results alongside weighted scores. A critical safety failure disqualifies a provider regardless of its total score.

Track false-action rate, missed-action rate, malformed output rate, clarification precision/recall, timeouts, throttling, retries, latency, estimated low/typical/high usage cost, and data retention/training/deletion terms.

## 4. Low-cost and concise-response policy

KOJO should be designed for the lowest practical ongoing cost, with free-tier availability as the default target for ordinary users. Free tiers are not guaranteed: quotas, model access, regional availability, and provider terms can change. The app must never promise unlimited free AI access.

Required controls:
1. **Local-first, AI only when needed:** resolve known commands locally and never spend an AI request on a command the local engine already understands.
2. **Free-tier-first provider selection:** benchmark providers and eligible models with usable free quotas. Prefer a provider/model that meets safety and quality thresholds at zero or very low cost; do not select on free-tier claims alone.
3. **Small model / short prompt:** use the least expensive model that passes the task-specific benchmark. Keep system instructions compact and send only the current request plus the minimum recent context required.
4. **Short answers by default:** answer directly, without greetings, filler, repeated explanations, or unnecessary follow-up offers. Use one or two concise sentences for ordinary questions; expand only when the user asks or the task requires detail. Spoken responses should be especially brief.
5. **Bounded context:** cap conversation history and trim older turns. Do not resend the full conversation when a short summary or recent turns are sufficient.
6. **No wasteful retries:** use strict timeouts and at most a small bounded retry for transient failures. Never retry quota or authentication failures in a loop.
7. **Local usage guardrails:** offer optional request/token limits, request-size caps, and clear usage feedback. Provider-side quotas and billing belong to the user's provider account; KOJO cannot promise a provider-side spending ceiling. Never silently switch to another or paid route.
8. **Graceful free-tier exhaustion:** show a short message such as “AI limit reached for now. Local commands still work.” Do not silently switch to a paid provider or charge users.
9. **No unnecessary model calls:** do not use AI to generate confirmations for deterministic actions, classify known command patterns, or produce long conversational greetings.
10. **Cost visibility:** measure input/output tokens, requests, provider/model, latency, and estimated cost using aggregate metrics without retaining raw transcripts by default.

The initial product target is **free-tier-first with no surprise charges**. A numeric budget and exact quota policy should be set before production; this preference does not authorise paid fallback.

## 5. BYOK credential and provider boundary

The default request path is Android app → selected provider endpoint → Android app. KOJO does not require users to create a KOJO account or use a KOJO-operated proxy merely to connect their own API.

Required app behavior:
1. Allow multiple saved provider configurations, each with a display name, protocol/adapter, HTTPS base URL or provider preset, model ID, and user-supplied API key.
2. Provide Add, Edit, Test connection, Set active, and Delete actions. Never display a full saved key after entry; mask it and allow replacement.
3. Encrypt keys using Android Keystore-backed protection and exclude secrets from logs, analytics, crash reports, plaintext preferences, and ordinary backup/export paths.
4. Keep endpoint, model, and protocol explicit. Do not silently substitute a model or route a request to another provider.
5. Apply client-side request/token/context limits and clear usage/error feedback. Provider-side account billing and quotas remain controlled by the user's provider account.
6. Require HTTPS for remote custom endpoints. If local/private-network endpoints are ever supported, treat them as a separately reviewed opt-in capability with clear warnings; never silently downgrade remote requests to HTTP.
7. Validate endpoint URLs and redirect behavior; do not forward API keys to a different host after redirects. Restrict custom headers to documented adapter needs rather than arbitrary user-defined headers in the first release.
8. Do not send more context than required. Provider terms govern processing/retention after data leaves the phone.
9. Disclose the limits of on-device secret protection: a rooted/compromised device or runtime instrumentation may expose a key.

### Optional proxy / relay

A proxy is optional and may be configured by users who trust and operate it, or later offered as a separately reviewed KOJO service. It must not be required for BYOK. If enabled, disclose what it can see, how credentials are stored, its logging/retention behavior, and who pays for provider usage. Never embed a shared KOJO proxy secret in the APK. The app still validates every AI action locally; the proxy never executes phone commands.

## 6. Versioned request / response contract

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

## 7. App-side routing and execution

1. Receive transcript from existing voice/text input.
2. Run deterministic local command matching first.
3. If a supported local command matches, execute locally without calling AI.
4. If conversational or not safely resolved locally, send the minimum required text/context directly to the active provider adapter (or to the user's explicitly configured proxy).
5. For ACTION, validate schema, allowlisted action ID, parameter types/ranges, permission state, device state, and policy locally.
6. Ask the user when required details are ambiguous.
7. Dispatch validated actions through the existing command dispatcher.
8. Report actual execution results, not the model's claim of success.

For multi-action requests, validate the entire sequence before starting. Initial implementation should not partially execute a sequence when a later step fails validation.

## 8. Privacy and abuse controls

**Session policy:** keep conversation context on-device only, capped at the latest 10 turns and expired after 30 minutes of inactivity. Clear it on explicit New conversation, AI disable, or app session/process reset. Do not persist chat transcripts in usage analytics or a KOJO-operated backend. The configured provider still processes the request/context sent to it. Send only the current request and minimum recent context needed. Raw audio is not sent when transcript text is sufficient.

Before production, disclose what transcript/context leaves the phone, evaluate provider retention and training-use settings, obtain appropriate user consent, and define local request/token guardrails. Provider-side billing, quotas, retention, and account controls remain the responsibility of the provider and the user. On-device expiry does not guarantee provider-side deletion; provider terms and any available retention controls must be checked.

Do not send raw audio when transcript text is sufficient. Do not log API keys, raw audio, or full sensitive transcripts by default. Do not send contact lists or unrelated device data. Any future need for additional personal/device data requires separate permission and privacy review.

## 9. Failure behavior

| Failure | Required behavior |
|---|---|
| No network / provider or configured proxy unavailable | Local commands continue; AI reports unavailable |
| Provider timeout | Bounded retry only when safe, then error |
| Rate limit / quota reached | Explain limit; do not retry-loop |
| Malformed output | Reject; never dispatch |
| Unknown action ID | Reject and log safe diagnostic |
| Ambiguous target / parameter | Ask for clarification |
| User cancels | Stop remaining steps where supported |
| Provider authentication failure | Fail closed for AI; show a concise credential/configuration error; local commands remain usable |

## 10. Milestones and implementation gate

- **A — Catalog audit:** extract real supported action IDs and parameter schemas from the current code.
- **B — Test set:** prepare benchmark prompts and expected outputs.
- **C — Provider evaluation:** run candidates and publish raw results.
- **D — Optional proxy decision:** evaluate whether a user-configured or separately operated relay is needed; direct BYOK must remain functional.
- **E — Contract:** finalise versioned schema and provider-neutral adapter interface.
- **F — Approval:** begin code only after the current voice/UI baseline is stable and BYOK credential/data handling are approved.
- **G — Integration:** implement, run GitHub Actions, install APK, and test on the Android 12 device.

## 11. Open questions before implementation

1. What optional app-level request/token caps should KOJO expose? Provider account billing remains controlled by the user and their provider.
2. Which native provider protocols should be prioritised after the OpenAI-compatible adapter?
3. What optional proxy/relay deployment should be supported, if any? BYOK direct mode must remain available.
4. What exact provider-side retention/training terms are acceptable? Compare them before provider selection.

The response style, free-tier-first direction, user-disableable AI setting, BYOK-first provider configuration, and on-device-only 10-turn / 30-minute session policy are agreed. Provider protocol coverage and any optional proxy remain subject to compatibility, privacy, security, and device testing.
