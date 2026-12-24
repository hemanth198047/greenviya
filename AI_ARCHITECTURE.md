# AI architecture
Implemented (`com.greenviya.ai`), not yet verified against a real provider: a provider-independent gateway for Anthropic and OpenAI-compatible servers; disabled unless configured; consent; per-user daily quotas; token usage
records; structured output validation. Identification is always shown as a suggestion with confidence, never as
confirmed. The companion may propose tasks but creates them only after the user confirms.

Configure with AI_PROVIDER, AI_MODEL, AI_API_KEY, AI_BASE_URL, AI_DAILY_LIMIT. Still missing: retrieval with citations,
response caching, provider fallback, cost reporting, evaluation sets.
