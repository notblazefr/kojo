# KOJO BYOK API configuration specification

**Status:** API connection UI, encrypted local storage, backup exclusions, and the OpenAI-compatible connection tester are implemented. The first shared text/voice conversation pipeline is implemented on `feat/kojo-ai-chat-pipeline` and awaiting CI/device validation. Natural-language phone-action proposals and native provider protocols remain later steps.

KOJO is an AI client, not an AI provider. KOJO does not supply models, API credits, subscriptions, provider accounts, or a shared default API. Each user connects an API they obtain and pay for (if applicable) from a provider they choose. KOJO supplies the configuration UI, secure local storage, protocol adapters, request routing, and local safety validation.

## 1. User experience

Add an **AI Providers / API Connections** section under Settings. AI remains independently switchable from the main KOJO enable toggle.

The screen should support multiple saved configurations. The user can:
- Add a provider using a preset or Custom API.
- Enter or edit all required connection details.
- Test a connection before activation.
- Choose which saved configuration is active.
- See a masked API key and replace it without revealing the saved secret.
- Rename, duplicate, or delete a configuration.
- See a clear error for invalid credentials, unsupported API format, unavailable model, quota/rate limit, or network failure.

No configuration is silently created using KOJO-owned credentials. If no valid configuration is active, conversational AI is unavailable and local/offline KOJO commands continue normally.

## 2. Configuration fields

The configuration model should support the following fields. Only show fields relevant to the selected protocol/provider; place less common values under Advanced.

| Field | Required? | Purpose |
|---|---|---|
| Display name | Yes | User-friendly label, e.g. "My OpenRouter" |
| Provider preset | Optional | Select a known provider integration or Custom |
| API protocol / adapter | Yes | OpenAI-compatible, native provider adapter, or another explicitly supported protocol |
| API URL / base URL | Yes for custom; preset may fill it | User-supplied endpoint; preserve the exact configured host |
| Endpoint path / API version | When required | Path or version required by that API |
| API key / credential | When required | User's own credential |
| Model name / model ID | Yes when API requires model selection | Exact identifier accepted by the endpoint |
| Authentication mode | When required | For example Bearer token or provider-specific key header |
| Extra provider parameters | Optional | Only documented fields required by the selected adapter |
| Custom headers | Optional advanced field, only where supported | User-supplied endpoint-specific headers; sensitive values encrypted and never logged |
| Request timeout | Optional | User-adjustable within safe app-defined bounds |

The UI must distinguish a **base URL** from a full request URL where the adapter appends a path. Do not blindly append paths to a URL that the user has already supplied as a complete endpoint. Show the final resolved request URL before saving/testing, with secrets omitted.

The selected adapter owns protocol-specific request formatting, authentication placement, response parsing, and supported capabilities. Do not assume every HTTP API is OpenAI-compatible.

## 3. Presets and custom APIs

Initial preset candidates:
- NVIDIA NIM
- OpenRouter
- Google Gemini
- Groq
- Mistral
- Anthropic Claude
- Additional providers can be added without changing the core configuration model.

A preset is a convenience template, not a KOJO-provided API account. It may prefill a documented endpoint and protocol, but the user must provide their own credential and model identifier where required. Presets must be checked against current provider documentation before release; endpoint formats and model identifiers can change.

**Custom API** should support an OpenAI-compatible adapter first, with fields for API URL/base URL, API key, model ID, and any explicitly supported auth/endpoint options. Add native adapters for other protocols as demand and testing justify. Clearly list supported protocol features and limitations. Do not advertise universal compatibility.

## 4. Security and privacy

- Encrypt user credentials at rest using Android Keystore-backed encryption.
- Do not put credentials in source code, APK resources, ordinary preferences, logs, analytics, crash reports, screenshots, or normal backup/export files.
- Mask secrets after entry; allow replacement and deletion.
- Avoid arbitrary redirect forwarding. Never forward credentials to a different host after a redirect.
- Require HTTPS for remote endpoints. Any future local/private-network HTTP support must be a separate explicit opt-in with warnings.
- Restrict custom headers to a deliberate advanced feature; validate names/values, protect sensitive values, and never log them.
- Explain that direct API calls send the user's prompt and minimum required context to the configured provider. Provider processing, retention, training, rate limits, and billing are governed by that provider.
- Explain that Android Keystore-backed storage reduces exposure at rest but cannot guarantee a key is safe on a rooted/compromised device or against runtime instrumentation.
- Do not require a KOJO account or KOJO backend for direct BYOK use. An optional user-trusted proxy/relay may be supported separately and must clearly disclose what it can see.

## 5. Usage and failure behavior

KOJO should minimise calls by routing known local commands locally, using concise prompts/responses, bounded context, and limited retries. Show provider errors in plain language. Never silently switch provider, model, endpoint, account, or paid route when a quota or error occurs. The user's provider account controls actual API billing and provider-side limits; KOJO can expose local request/token guardrails but cannot promise a provider-side spending cap unless that provider offers one.

If a provider is not configured, disabled, offline, rate-limited, or rejects credentials:
- Keep local/offline commands working.
- Do not attempt a fallback using KOJO-owned AI credentials.
- Do not repeatedly retry authentication or quota errors.
- Explain how the user can fix the configuration without exposing the key.

## 6. Test connection acceptance checks

A connection test should:
1. Validate the URL scheme, host, endpoint construction, and required fields.
2. Confirm the selected adapter supports the requested protocol.
3. Send a minimal, non-sensitive test request to the selected endpoint using the configured model where possible.
4. Parse the response and report success, authentication failure, model-not-found, unsupported endpoint/protocol, rate limit/quota, timeout, or network error distinctly.
5. Never save a configuration as active solely because fields are non-empty; activation requires explicit user choice.
6. Avoid displaying or logging credentials or the full test payload.

The test must not trigger phone actions. A provider may not offer a harmless model-list or low-cost test endpoint; where a generation request is needed, warn the user that the provider may bill it.

## 7. Initial implementation order

1. Define the provider-neutral configuration model and adapter interface.
2. Implement encrypted credential storage and backup/log exclusion.
3. Build Add/Edit/Test/Activate/Delete settings UI.
4. Implement the generic OpenAI-compatible adapter.
5. Verify one custom endpoint and one preset end-to-end with user-supplied credentials.
6. Add native provider adapters one at a time, each with protocol-specific tests.
7. Connect AI responses to the shared text/voice conversation path; provider output never executes phone actions directly.
8. Add a separate, validated natural-language action-proposal path that routes only approved typed actions through the existing Android command executor.

## 8. Acceptance criteria

- A user can configure an API without a KOJO account or KOJO-issued key.
- API URL, key, model ID, and protocol-specific required fields can be entered and saved.
- Multiple configurations can be stored and switched.
- Test connection reports useful, non-secret error states.
- Keys are encrypted at rest and never exposed in logs/backups.
- Unsupported protocols fail clearly rather than pretending to work.
- No default/shared KOJO API is called.
- AI can be disabled independently; local commands remain functional.
- No silent provider/model/paid fallback occurs.

## 9. First chat-pipeline implementation

The first integrated conversation path uses the active connection through a provider adapter:
- Recognised commands continue through the deterministic local parser and Android executor first.
- Only unrecognised/free-form messages are sent to the configured AI provider, when the independent AI toggle is enabled.
- Typed messages and Android/Vosk voice transcripts enter the same handler and share the same temporary conversation context.
- Conversation context is in memory only, bounded to the latest six messages; it is not restored after the session ends.
- Requests are kept small: each message is capped, response budget is limited, and the default reply style is concise.
- The initial adapter supports OpenAI-compatible chat-completions only. The provider-neutral adapter interface is the extension point for native protocols.
- AI chat cannot execute phone actions in this first slice. The model is explicitly told not to claim it performed actions. A later action-understanding slice must return typed proposals and pass local validation before dispatch.
- AI is off by default and can be disabled without affecting local/offline commands.
- Conversational prompts are sent to the user's selected provider but are not copied into KOJO command history; history records only a generic AI-conversation entry.

### Device test checklist

1. With AI disabled, verify flashlight, alarm, volume, app launch, and call commands still use the local parser.
2. With AI enabled and a valid active compatible endpoint, send a free-form typed question and confirm a short answer appears.
3. Ask a follow-up question and confirm temporary context is used.
4. Repeat with Android speech input; the transcript should use the same AI conversation path.
5. Disable AI and confirm no new provider request is made.
6. Test an invalid key or exhausted quota; KOJO should show a clear error and must not switch providers.
7. Reopen KOJO and confirm the AI toggle and API connection persist, while the conversation context does not.
