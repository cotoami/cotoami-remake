use cotoami_db::{Id, Node};
use keyring::v1::{Entry, Error};

const SERVICE: &str = "app.cotoami.desktop.owner-password";

#[derive(Debug, PartialEq)]
pub enum Failure {
    Missing,
    Locked,
    Denied,
    Unavailable,
    Verification,
}

impl From<Error> for Failure {
    fn from(error: Error) -> Self {
        match error {
            Error::NoEntry => Self::Missing,
            Error::NoStorageAccess(e) | Error::PlatformFailure(e) => {
                // Some providers expose only a platform message. Never log it.
                let reason = e.to_string().to_lowercase();
                if reason.contains("locked") || reason.contains("-25308") {
                    Self::Locked
                } else if reason.contains("denied")
                    || reason.contains("permission")
                    || reason.contains("-25293")
                {
                    Self::Denied
                } else {
                    Self::Unavailable
                }
            }
            _ => Self::Unavailable,
        }
    }
}

// Synchronous interface. Call only from blocking workers.
pub trait Store {
    fn read(&self, id: Id<Node>) -> Result<String, Failure>;
    fn write(&self, id: Id<Node>, password: &str) -> Result<(), Failure>;
    #[allow(dead_code)]
    fn delete(&self, id: Id<Node>) -> Result<(), Failure>;

    fn save(&self, id: Id<Node>, password: &str) -> Result<(), Failure> {
        self.write(id, password)?;
        if self.read(id)? == password {
            Ok(())
        } else {
            Err(Failure::Verification)
        }
    }
}

pub struct SystemStore;

impl Store for SystemStore {
    fn read(&self, id: Id<Node>) -> Result<String, Failure> {
        Ok(Entry::new(SERVICE, &id.to_string())?.get_password()?)
    }

    fn write(&self, id: Id<Node>, password: &str) -> Result<(), Failure> {
        Ok(Entry::new(SERVICE, &id.to_string())?.set_password(password)?)
    }

    fn delete(&self, id: Id<Node>) -> Result<(), Failure> {
        Ok(Entry::new(SERVICE, &id.to_string())?.delete_credential()?)
    }
}

// Never derive Debug for credentials. Only authenticated input and pending
// legacy values need writing. A valid stored password needs no rewrite.
pub enum Candidate {
    Unprotected,
    Stored(String),
    Legacy(String),
    Entered(String),
}

impl Candidate {
    pub fn password(&self) -> Option<String> {
        match self {
            Self::Unprotected => None,
            Self::Stored(p) | Self::Legacy(p) | Self::Entered(p) => Some(p.clone()),
        }
    }
}

pub fn candidates(
    protected: bool,
    entered: Option<String>,
    legacy: Option<String>,
    read: impl FnOnce() -> Result<String, Failure>,
) -> Vec<Candidate> {
    if !protected {
        return vec![Candidate::Unprotected];
    }
    if let Some(password) = entered {
        return vec![Candidate::Entered(password)];
    }
    let mut result = Vec::new();
    match read() {
        Ok(saved) => result.push(Candidate::Stored(saved)),
        Err(reason) => tracing::debug!("Credential lookup: {reason:?}"),
    }
    if let Some(password) = legacy {
        if !matches!(result.first(), Some(Candidate::Stored(saved)) if *saved == password) {
            result.push(Candidate::Legacy(password));
        }
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bypass_store_for_unprotected_and_manual_open() {
        let unused = || panic!("unnecessary credential lookup");
        assert!(matches!(
            candidates(false, None, Some("old".into()), unused).as_slice(),
            [Candidate::Unprotected]
        ));
        assert!(matches!(
            candidates(true, Some("new".into()), None, unused).as_slice(),
            [Candidate::Entered(_)]
        ));
    }

    #[test]
    fn try_legacy_after_missing_unavailable_or_stale_entry() {
        for failure in [
            Failure::Missing,
            Failure::Locked,
            Failure::Denied,
            Failure::Unavailable,
        ] {
            let choices = candidates(true, None, Some("pending".into()), || Err(failure));
            assert!(matches!(choices.as_slice(), [Candidate::Legacy(_)]));
        }
        let choices = candidates(true, None, Some("pending".into()), || Ok("old".into()));
        assert!(matches!(
            choices.as_slice(),
            [Candidate::Stored(_), Candidate::Legacy(_)]
        ));
        assert!(candidates(true, None, None, || Err(Failure::Missing)).is_empty());
    }
}
