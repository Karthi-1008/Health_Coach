use thiserror::Error;

#[derive(Error, Debug)]
pub enum CoreError {
    #[error("{0}")]
    Msg(String),
    #[error("The API key was rejected by the provider. Please check it and paste it again.")]
    BadKey,
    #[error("{0}")]
    RateLimited(String),
    #[error("No internet connection, or the provider could not be reached.")]
    Network,
    #[error("Database error: {0}")]
    Db(#[from] rusqlite::Error),
    #[error("JSON error: {0}")]
    Json(#[from] serde_json::Error),
}

pub type Res<T> = Result<T, CoreError>;

impl CoreError {
    pub fn msg(s: impl Into<String>) -> Self {
        CoreError::Msg(s.into())
    }

    /// Short machine-readable kind that the Kotlin side switches on.
    pub fn kind(&self) -> &'static str {
        match self {
            CoreError::BadKey => "bad_key",
            CoreError::RateLimited(_) => "rate_limited",
            CoreError::Network => "network",
            _ => "error",
        }
    }
}

impl From<reqwest::Error> for CoreError {
    fn from(e: reqwest::Error) -> Self {
        if e.is_connect() || e.is_timeout() || e.is_request() {
            CoreError::Network
        } else {
            CoreError::Msg(format!("Network error: {e}"))
        }
    }
}
