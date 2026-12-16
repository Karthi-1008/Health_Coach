//! Best-effort web search used to ground the daily targets in real guideline text.
//! It scrapes DuckDuckGo's HTML endpoint, which is not an official API and may change or block.
//! Every failure is swallowed: the baseline targets still work without it.
//! To make it sturdier, swap `search` for a keyed search API (Brave, Tavily, Serper, ...).

use crate::engine::Core;
use crate::models::Profile;
use crate::util;
use regex::Regex;
use std::time::Duration;

#[derive(Clone, Debug)]
pub struct Snippet {
    pub title: String,
    pub snippet: String,
    pub url: String,
}

fn clean(s: &str) -> String {
    let tag = Regex::new(r"<[^>]+>").unwrap();
    let t = tag.replace_all(s, "");
    t.replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()
        .to_string()
}

pub async fn search(core: &Core, query: &str, n: usize) -> Vec<Snippet> {
    let url = format!("https://html.duckduckgo.com/html/?q={}", urlencoding::encode(query));
    let resp = match core.http.get(url).timeout(Duration::from_secs(10)).send().await {
        Ok(r) if r.status().is_success() => r,
        _ => return vec![],
    };
    let html = match resp.text().await {
        Ok(t) => t,
        Err(_) => return vec![],
    };
    let re = Regex::new(
        r#"(?s)<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>.*?<a[^>]*class="result__snippet"[^>]*>(.*?)</a>"#,
    )
    .unwrap();
    let mut out = Vec::new();
    for cap in re.captures_iter(&html) {
        let mut href = cap[1].to_string();
        if let Some(pos) = href.find("uddg=") {
            let rest = &href[pos + 5..];
            let end = rest.find('&').unwrap_or(rest.len());
            href = urlencoding::decode(&rest[..end]).map(|c| c.into_owned()).unwrap_or(href.clone());
        }
        out.push(Snippet { title: clean(&cap[2]), snippet: clean(&cap[3]), url: href });
        if out.len() >= n {
            break;
        }
    }
    out
}

/// A few searches about the user's country guidelines, WHO advice and their conditions.
pub async fn guideline_snippets(core: &Core, p: &Profile) -> Vec<Snippet> {
    let mut queries = vec![
        format!("{} official dietary guidelines recommended daily allowance {} age {}", p.country, p.gender, p.age),
        format!("WHO healthy diet daily recommendations {} year old {}", p.age, p.gender),
    ];
    if let Some(c) = p.conditions.first() {
        queries.push(format!("WHO dietary recommendations for {c}"));
    }
    let mut all = Vec::new();
    for q in queries {
        all.extend(search(core, &q, 3).await);
    }
    for s in all.iter_mut() {
        s.snippet = util::truncate(&s.snippet, 300);
    }
    all
}
