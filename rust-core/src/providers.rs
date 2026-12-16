//! AI provider layer. The user only picks a provider and pastes a key. Base URL, protocol quirks and
//! model choice are handled here. To add a provider: add one `Spec` row to `SPECS`.
//!
//! Model choice is automatic: after the key is pasted we list the provider's models, drop non-chat
//! models, rank by `prefer`, and keep a chain of up to 3. If one model is rate limited or removed,
//! the next one in the chain is used.
//!
//! IMPORTANT: free-tier limits, model names and prices change often. The `fallback` model names and
//! `limits` strings below were taken from web research in Dec 2026 and are NOT verified against the
//! providers' official docs. Check them before release.

use crate::db;
use crate::engine::{Core, Session};
use crate::error::{CoreError, Res};
use crate::models::ChatMsg;
use crate::util;
use serde_json::{json, Value};
use std::time::Duration;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Tier {
    Free,
    FreeTrial,
    Paid,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Proto {
    OpenAi,
    Anthropic,
}

pub struct Spec {
    pub id: &'static str,
    pub name: &'static str,
    pub tier: Tier,
    pub proto: Proto,
    /// May contain `{account_id}` (Cloudflare).
    pub base_url: &'static str,
    /// Provider exposes GET {base}/models.
    pub list_models: bool,
    /// Only keep model ids ending in ":free" (OpenRouter).
    pub free_suffix_only: bool,
    /// Newer OpenAI-style params: `max_completion_tokens`, no temperature.
    pub modern_params: bool,
    pub needs_account_id: bool,
    /// Used when listing fails or yields nothing.
    pub fallback: &'static [&'static str],
    /// Substrings in order of preference.
    pub prefer: &'static [&'static str],
    pub key_url: &'static str,
    pub limits: &'static str,
    pub voice: &'static str,
}

pub const SPECS: &[Spec] = &[
    Spec {
        id: "groq", name: "Groq Cloud", tier: Tier::Free, proto: Proto::OpenAi,
        base_url: "https://api.groq.com/openai/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["openai/gpt-oss-120b", "llama-3.3-70b-versatile"],
        prefer: &["gpt-oss-120b", "llama-3.3-70b", "gpt-oss-20b", "qwen"],
        key_url: "https://console.groq.com/keys",
        limits: "Free, no card. Roughly 1,000 requests and 200,000 tokens a day per model (check console).",
        voice: "Whisper speech-to-text available (not wired in v1).",
    },
    Spec {
        id: "gemini", name: "Google Gemini", tier: Tier::Free, proto: Proto::OpenAi,
        base_url: "https://generativelanguage.googleapis.com/v1beta/openai", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["gemini-flash-latest", "gemini-2.5-flash"],
        prefer: &["gemini-flash-latest", "flash"],
        key_url: "https://aistudio.google.com/apikey",
        limits: "Free tier on Flash models; limits are shown in AI Studio.",
        voice: "Live API supports native voice (not wired in v1).",
    },
    Spec {
        id: "openrouter", name: "OpenRouter (free models)", tier: Tier::Free, proto: Proto::OpenAi,
        base_url: "https://openrouter.ai/api/v1", list_models: true, free_suffix_only: true,
        modern_params: false, needs_account_id: false,
        fallback: &["openai/gpt-oss-20b:free"],
        prefer: &["gpt-oss", "llama-3.3", "gemma", "qwen", "deepseek", "mistral"],
        key_url: "https://openrouter.ai/keys",
        limits: "Free models: 20 requests/min and 50/day (1,000/day after buying $10 of credits).",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "nvidia", name: "NVIDIA NIM", tier: Tier::Free, proto: Proto::OpenAi,
        base_url: "https://integrate.api.nvidia.com/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["meta/llama-3.3-70b-instruct"],
        prefer: &["llama-3.3-70b", "gpt-oss", "llama-3.1-70b", "qwen", "mistral"],
        key_url: "https://build.nvidia.com/settings/api-keys",
        limits: "Free for prototyping, about 40 requests/min (community-reported, not published).",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "cloudflare", name: "Cloudflare Workers AI", tier: Tier::Free, proto: Proto::OpenAi,
        base_url: "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1", list_models: false, free_suffix_only: false,
        modern_params: false, needs_account_id: true,
        fallback: &["@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/openai/gpt-oss-120b"],
        prefer: &[],
        key_url: "https://dash.cloudflare.com/profile/api-tokens",
        limits: "10,000 Neurons a day free, shared across models. Token needs Workers AI access and Account read, or paste ACCOUNT_ID:TOKEN.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "cerebras", name: "Cerebras", tier: Tier::FreeTrial, proto: Proto::OpenAi,
        base_url: "https://api.cerebras.ai/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["gpt-oss-120b", "llama-3.3-70b"],
        prefer: &["gpt-oss-120b", "llama-3.3", "llama"],
        key_url: "https://cloud.cerebras.ai",
        limits: "Trial credit rather than a permanent free tier. Check current terms.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "sambanova", name: "SambaNova", tier: Tier::FreeTrial, proto: Proto::OpenAi,
        base_url: "https://api.sambanova.ai/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["Meta-Llama-3.3-70B-Instruct"],
        prefer: &["Llama-3.3-70B", "gpt-oss", "Llama"],
        key_url: "https://cloud.sambanova.ai/apis",
        limits: "No-card trial. Check current terms.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "cohere", name: "Cohere (trial key)", tier: Tier::FreeTrial, proto: Proto::OpenAi,
        base_url: "https://api.cohere.ai/compatibility/v1", list_models: false, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["command-a-03-2025", "command-r-plus-08-2024"],
        prefer: &[],
        key_url: "https://dashboard.cohere.com/api-keys",
        limits: "Trial key, about 1,000 calls a month, non-commercial use only.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "mistral", name: "Mistral", tier: Tier::Paid, proto: Proto::OpenAi,
        base_url: "https://api.mistral.ai/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["mistral-small-latest"],
        prefer: &["mistral-small-latest", "small"],
        key_url: "https://console.mistral.ai/api-keys",
        limits: "Sources disagree on whether a free tier still exists. Treat as paid.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "deepseek", name: "DeepSeek", tier: Tier::Paid, proto: Proto::OpenAi,
        base_url: "https://api.deepseek.com", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["deepseek-chat"],
        prefer: &["deepseek-chat", "flash"],
        key_url: "https://platform.deepseek.com/api_keys",
        limits: "Very low cost per token. Text only.",
        voice: "Text only. The app uses Android speech for voice.",
    },
    Spec {
        id: "openai", name: "OpenAI", tier: Tier::Paid, proto: Proto::OpenAi,
        base_url: "https://api.openai.com/v1", list_models: true, free_suffix_only: false,
        modern_params: true, needs_account_id: false,
        fallback: &["gpt-4.1-mini"],
        prefer: &["gpt-5-mini", "gpt-4.1-mini", "mini"],
        key_url: "https://platform.openai.com/api-keys",
        limits: "Paid. Voice sessions are billed per minute.",
        voice: "Realtime voice available (not wired in v1).",
    },
    Spec {
        id: "anthropic", name: "Anthropic Claude", tier: Tier::Paid, proto: Proto::Anthropic,
        base_url: "https://api.anthropic.com/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["claude-haiku-4-5"],
        prefer: &["haiku", "sonnet"],
        key_url: "https://console.anthropic.com/settings/keys",
        limits: "Paid. Haiku models are the cheapest.",
        voice: "No native voice. The app uses Android speech.",
    },
    Spec {
        id: "xai", name: "xAI Grok", tier: Tier::Paid, proto: Proto::OpenAi,
        base_url: "https://api.x.ai/v1", list_models: true, free_suffix_only: false,
        modern_params: false, needs_account_id: false,
        fallback: &["grok-4-fast"],
        prefer: &["fast", "mini", "grok"],
        key_url: "https://console.x.ai",
        limits: "Paid. Voice agent is billed per minute.",
        voice: "Grok Voice available (not wired in v1).",
    },
];

/// Model ids containing any of these are not chat models for our purposes.
const AVOID: &[&str] = &[
    "embed", "whisper", "tts", "audio", "image", "moderation", "rerank", "guard", "realtime",
    "transcribe", "dall-e", "imagine", "video", "speech", "orpheus", "playai", "safeguard", "live",
    "ocr", "search", "codex", "instruct-preview",
];

pub fn find(id: &str) -> Option<&'static Spec> {
    SPECS.iter().find(|s| s.id == id)
}

fn tier_str(t: Tier) -> &'static str {
    match t {
        Tier::Free => "free",
        Tier::FreeTrial => "trial",
        Tier::Paid => "paid",
    }
}

pub fn list_json(core: &Core) -> Value {
    let current = core.session.read().map(|s| s.provider_id.clone()).unwrap_or_default();
    let items: Vec<Value> = SPECS
        .iter()
        .map(|s| {
            json!({
                "id": s.id, "name": s.name, "tier": tier_str(s.tier), "key_url": s.key_url,
                "limits": s.limits, "voice": s.voice, "connected": s.id == current,
            })
        })
        .collect();
    json!(items)
}

fn base_url(spec: &Spec, account: &Option<String>) -> String {
    spec.base_url.replace("{account_id}", account.as_deref().unwrap_or(""))
}

pub fn pick_models(spec: &Spec, avail: &[String]) -> Vec<String> {
    let mut pool: Vec<String> = avail
        .iter()
        .map(|m| m.trim_start_matches("models/").to_string())
        .filter(|m| {
            let l = m.to_lowercase();
            !AVOID.iter().any(|a| l.contains(a)) && (!spec.free_suffix_only || l.ends_with(":free"))
        })
        .collect();
    pool.sort();
    pool.reverse(); // higher version numbers tend to sort last, so reverse puts them first
    let mut out: Vec<String> = Vec::new();
    for pref in spec.prefer {
        if out.len() >= 3 {
            break;
        }
        let p = pref.to_lowercase();
        if let Some(m) = pool.iter().find(|m| m.to_lowercase().contains(&p) && !out.contains(*m)) {
            out.push(m.clone());
        }
    }
    for m in &pool {
        if out.len() >= 3 {
            break;
        }
        if !out.contains(m) {
            out.push(m.clone());
        }
    }
    out
}

fn auth(spec: &Spec, rb: reqwest::RequestBuilder, key: &str) -> reqwest::RequestBuilder {
    match spec.proto {
        Proto::OpenAi => {
            let rb = rb.bearer_auth(key);
            if spec.id == "openrouter" {
                rb.header("HTTP-Referer", "https://healthcoach.app").header("X-Title", "Health Coach")
            } else {
                rb
            }
        }
        Proto::Anthropic => rb.header("x-api-key", key).header("anthropic-version", "2023-06-01"),
    }
}

async fn discover_cloudflare_account(core: &Core, token: &str) -> Res<String> {
    let resp = core
        .http
        .get("https://api.cloudflare.com/client/v4/accounts")
        .bearer_auth(token)
        .send()
        .await?;
    if resp.status().as_u16() == 401 || resp.status().as_u16() == 403 {
        return Err(CoreError::BadKey);
    }
    let v: Value = resp.json().await?;
    v["result"][0]["id"]
        .as_str()
        .map(|s| s.to_string())
        .ok_or_else(|| CoreError::msg("Could not find your Cloudflare account id. Paste the key as ACCOUNT_ID:TOKEN."))
}

async fn fetch_models(core: &Core, spec: &Spec, key: &str, account: &Option<String>) -> Res<Vec<String>> {
    let url = format!("{}/models", base_url(spec, account));
    let resp = auth(spec, core.http.get(url), key).send().await?;
    let status = resp.status().as_u16();
    if status == 401 || status == 403 {
        return Err(CoreError::BadKey);
    }
    if !resp.status().is_success() {
        return Ok(vec![]);
    }
    let v: Value = resp.json().await?;
    Ok(v["data"]
        .as_array()
        .map(|a| a.iter().filter_map(|m| m["id"].as_str().map(|s| s.to_string())).collect())
        .unwrap_or_default())
}

/// Validates the key with a tiny request, picks the models and remembers the provider.
pub async fn connect(core: &Core, id: &str, key: &str) -> Res<Value> {
    let spec = find(id).ok_or_else(|| CoreError::msg("Unknown provider."))?;
    let key = key.trim();
    if key.is_empty() {
        return Err(CoreError::msg("Please paste your API key."));
    }
    let (key, account) = if spec.needs_account_id {
        match key.split_once(':') {
            Some((a, t)) => (t.trim().to_string(), Some(a.trim().to_string())),
            None => (key.to_string(), Some(discover_cloudflare_account(core, key).await?)),
        }
    } else {
        (key.to_string(), None)
    };

    let avail = if spec.list_models { fetch_models(core, spec, &key, &account).await? } else { vec![] };
    let mut models = pick_models(spec, &avail);
    if models.is_empty() {
        models = spec.fallback.iter().map(|s| s.to_string()).collect();
    }

    set_session(core, Session { provider_id: id.to_string(), api_key: key.clone(), models: models.clone(), account_id: account.clone() });

    let probe = complete(core, &[ChatMsg::new("user", "Reply with the single word: ok")], 24).await;
    match probe {
        Ok(_) | Err(CoreError::RateLimited(_)) => {}
        Err(e) => {
            set_session(core, Session::default());
            return Err(e);
        }
    }

    core.with_db(|c| {
        db::set_setting(c, "provider_id", id)?;
        db::set_setting(c, "provider_models", &serde_json::to_string(&models)?)?;
        db::set_setting(c, "provider_account", account.as_deref().unwrap_or(""))?;
        Ok(())
    })?;
    Ok(json!({ "provider_id": id, "name": spec.name, "models": models }))
}

/// App start: Kotlin passes the key from encrypted storage. No network call.
pub fn restore(core: &Core, key: &str) -> Res<Value> {
    let (id, models, account) = core.with_db(|c| {
        Ok((
            db::get_setting(c, "provider_id")?.unwrap_or_default(),
            db::get_setting(c, "provider_models")?.unwrap_or_default(),
            db::get_setting(c, "provider_account")?.unwrap_or_default(),
        ))
    })?;
    let Some(spec) = find(&id) else { return Ok(json!({ "connected": false })) };
    if id.is_empty() || key.is_empty() {
        return Ok(json!({ "connected": false }));
    }
    // Cloudflare keys may be pasted as ACCOUNT_ID:TOKEN; the account id is already stored, so keep the token only.
    let key = if spec.needs_account_id { key.split_once(':').map(|(_, t)| t.trim()).unwrap_or(key) } else { key };
    let models: Vec<String> = serde_json::from_str(&models).unwrap_or_default();
    let account = if account.is_empty() { None } else { Some(account) };
    set_session(core, Session { provider_id: id.clone(), api_key: key.to_string(), models, account_id: account });
    Ok(json!({ "connected": true, "provider_id": id }))
}

pub fn status(core: &Core) -> Value {
    let s = core.session.read().map(|s| s.clone()).unwrap_or_default();
    let stored = core.with_db(|c| Ok(db::get_setting(c, "provider_id")?.unwrap_or_default())).unwrap_or_default();
    json!({ "connected": !s.api_key.is_empty(), "provider_id": s.provider_id, "stored_provider_id": stored, "models": s.models })
}

fn set_session(core: &Core, s: Session) {
    if let Ok(mut w) = core.session.write() {
        *w = s;
    }
}

// ---------- chat completion with model chain, retries and friendly errors ----------

enum CallErr {
    Auth,
    BadModel,
    Retry(u64),
    Net,
    Other(String),
}

pub async fn complete(core: &Core, msgs: &[ChatMsg], max_tokens: u32) -> Res<String> {
    let s = core.session.read().map(|s| s.clone()).unwrap_or_default();
    let spec = find(&s.provider_id).ok_or_else(|| CoreError::msg("No AI provider is connected yet. Pick one and paste your key."))?;
    if s.api_key.is_empty() || s.models.is_empty() {
        return Err(CoreError::msg("No AI provider is connected yet. Pick one and paste your key."));
    }
    let mut last: Option<String> = None;
    for model in &s.models {
        for attempt in 0..2 {
            match call_once(core, spec, &s, model, msgs, max_tokens).await {
                Ok(text) => return Ok(util::strip_think(&text).trim().to_string()),
                Err(CallErr::Auth) => return Err(CoreError::BadKey),
                Err(CallErr::Net) => return Err(CoreError::Network),
                Err(CallErr::Retry(wait)) => {
                    last = Some("rate limited".into());
                    if attempt == 0 && wait <= 6 {
                        tokio::time::sleep(Duration::from_secs(wait.max(1))).await;
                        continue;
                    }
                    break;
                }
                Err(CallErr::BadModel) => {
                    last = Some("model unavailable".into());
                    break;
                }
                Err(CallErr::Other(m)) => {
                    last = Some(m);
                    break;
                }
            }
        }
    }
    match last.as_deref() {
        Some("rate limited") | Some("model unavailable") => Err(CoreError::RateLimited(
            "This provider's free limit looks used up for now. Please try again in a few minutes, or switch provider in Settings.".into(),
        )),
        Some(other) => Err(CoreError::msg(format!("The AI provider returned an error: {}", util::truncate(other, 160)))),
        None => Err(CoreError::msg("The AI provider did not answer.")),
    }
}

async fn call_once(core: &Core, spec: &Spec, s: &Session, model: &str, msgs: &[ChatMsg], max_tokens: u32) -> Result<String, CallErr> {
    let base = base_url(spec, &s.account_id);
    let (url, body) = match spec.proto {
        Proto::OpenAi => {
            let messages: Vec<Value> = msgs.iter().map(|m| json!({"role": m.role, "content": m.content})).collect();
            let mut b = json!({ "model": model, "messages": messages });
            if spec.modern_params {
                b["max_completion_tokens"] = json!(max_tokens);
            } else {
                b["max_tokens"] = json!(max_tokens);
                b["temperature"] = json!(0.3);
            }
            (format!("{base}/chat/completions"), b)
        }
        Proto::Anthropic => {
            let system = msgs.iter().filter(|m| m.role == "system").map(|m| m.content.clone()).collect::<Vec<_>>().join("\n\n");
            let mut turns: Vec<(String, String)> = Vec::new();
            for m in msgs.iter().filter(|m| m.role != "system") {
                match turns.last_mut() {
                    Some(last) if last.0 == m.role => {
                        last.1.push_str("\n\n");
                        last.1.push_str(&m.content);
                    }
                    _ => turns.push((m.role.clone(), m.content.clone())),
                }
            }
            if turns.first().map(|t| t.0 != "user").unwrap_or(true) {
                turns.insert(0, ("user".into(), "Hello".into()));
            }
            let messages: Vec<Value> = turns.iter().map(|(r, c)| json!({"role": r, "content": c})).collect();
            (
                format!("{base}/messages"),
                json!({ "model": model, "max_tokens": max_tokens, "system": system, "messages": messages, "temperature": 0.3 }),
            )
        }
    };

    let resp = auth(spec, core.http.post(url), &s.api_key)
        .json(&body)
        .send()
        .await
        .map_err(|e| if e.is_connect() || e.is_timeout() { CallErr::Net } else { CallErr::Other(e.to_string()) })?;

    let status = resp.status().as_u16();
    let retry_after = resp
        .headers()
        .get("retry-after")
        .and_then(|h| h.to_str().ok())
        .and_then(|s| s.parse::<u64>().ok())
        .unwrap_or(10);
    let text = resp.text().await.map_err(|e| CallErr::Other(e.to_string()))?;

    match status {
        200..=299 => {
            let v: Value = serde_json::from_str(&text).map_err(|e| CallErr::Other(e.to_string()))?;
            let out = match spec.proto {
                Proto::OpenAi => v["choices"][0]["message"]["content"].as_str().map(|s| s.to_string()),
                Proto::Anthropic => v["content"]
                    .as_array()
                    .map(|a| a.iter().filter_map(|b| b["text"].as_str()).collect::<Vec<_>>().join("")),
            };
            out.filter(|s| !s.trim().is_empty()).ok_or_else(|| CallErr::Other("empty answer".into()))
        }
        401 => Err(CallErr::Auth),
        403 => {
            if text.to_lowercase().contains("model") { Err(CallErr::BadModel) } else { Err(CallErr::Auth) }
        }
        429 => Err(CallErr::Retry(retry_after)),
        404 => Err(CallErr::BadModel),
        400 if text.to_lowercase().contains("model") => Err(CallErr::BadModel),
        500..=599 => Err(CallErr::Retry(2)),
        _ => Err(CallErr::Other(format!("HTTP {status}: {}", util::truncate(&text, 200)))),
    }
}
