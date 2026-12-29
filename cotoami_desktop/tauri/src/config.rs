use std::{collections::BTreeMap, fs, io::Write, path::Path};

use anyhow::{ensure, Result};
use cotoami_db::{Id, Node};
use cotoami_node::prelude::NodeConfig;
use tauri::Manager;

use crate::credentials::{Failure, Store};

// Only Settings can be serialized. Extract legacy secrets before converting
// settings to the runtime config, and never serialize an authenticated config.
#[derive(serde::Serialize)]
#[serde(transparent)]
struct Settings(NodeConfig);

#[derive(Default)]
pub(crate) struct Configs {
    settings: BTreeMap<Id<Node>, Settings>,
    pending: BTreeMap<Id<Node>, String>,
}

impl Configs {
    const FILENAME: &'static str = "configs.toml";

    pub fn load(app: &tauri::AppHandle) -> Result<Self> {
        let path = app.path().app_config_dir()?.join(Self::FILENAME);
        if !path.try_exists()? {
            return Ok(Self::default());
        }
        Self::read_from_file(&path).map_err(|_| anyhow::anyhow!("Cannot read configs.toml"))
    }

    fn read_from_file(path: &Path) -> Result<Self> {
        let mut configs = Self::default();
        let legacy: BTreeMap<Id<Node>, NodeConfig> = toml::from_str(&fs::read_to_string(path)?)?;
        for (id, mut config) in legacy {
            if let Some(password) = config.owner_password.take() {
                configs.pending.insert(id, password);
            }
            configs.insert(id, config);
        }
        Ok(configs)
    }

    pub fn insert(&mut self, id: Id<Node>, mut config: NodeConfig) {
        config.owner_password = None;
        self.settings.insert(id, Settings(config));
    }

    pub fn config(&self, id: Id<Node>) -> NodeConfig {
        self.settings
            .get(&id)
            .map(|s| s.0.clone())
            .unwrap_or_else(|| NodeConfig::new_standalone(None, None))
    }

    pub fn legacy(&self, id: Id<Node>) -> Option<String> {
        self.pending.get(&id).cloned()
    }

    pub fn pending(&self) -> bool {
        !self.pending.is_empty()
    }

    // A conflicting entry can supersede a legacy password only after
    // authentication against this UUID and successful storage verification.
    pub fn migrate(&mut self, store: &impl Store, authenticated: Option<(Id<Node>, &str)>) {
        self.pending.retain(|id, password| match store.read(*id) {
            Ok(saved) => saved != *password && Some((*id, saved.as_str())) != authenticated,
            Err(Failure::Missing) if authenticated.map(|a| a.0) != Some(*id) => {
                store.save(*id, password).is_err()
            }
            Err(_) => true,
        });
    }

    pub fn save(&self, app: &tauri::AppHandle) -> Result<()> {
        let dir = app.path().app_config_dir()?;
        fs::create_dir_all(&dir)?;
        self.save_to_file(&dir.join(Self::FILENAME))
    }

    fn save_to_file(&self, path: &Path) -> Result<()> {
        ensure!(!self.pending(), "Credential migration pending");
        let mut temp = tempfile::NamedTempFile::new_in(path.parent().unwrap())?;
        temp.write_all(toml::to_string(&self.settings)?.as_bytes())?;
        temp.as_file().sync_all()?;
        temp.persist(path)?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use std::str::FromStr;

    use anyhow::Result;
    use googletest::prelude::*;
    use indoc::indoc;

    use super::*;

    #[test]
    fn serialize_to_toml() -> Result<()> {
        let mut configs = Configs::default();
        configs.insert(
            Id::from_str("00000000-0000-0000-0000-000000000001")?,
            NodeConfig::new_standalone(Some("/path/to/db1".into()), Some("Hello".into())),
        );
        configs.insert(
            Id::from_str("00000000-0000-0000-0000-000000000002")?,
            NodeConfig::new_standalone(Some("/path/to/db2".into()), Some("Bye".into())),
        );
        assert_that!(
            toml::to_string(&configs.settings).unwrap(),
            eq(indoc! {r#"
                [00000000-0000-0000-0000-000000000001]
                db_dir = "/path/to/db1"
                node_name = "Hello"
                session_minutes = 1440
                changes_chunk_size = 30
                max_message_size_as_client = 1073741824
                max_message_size_as_server = 67108864

                [00000000-0000-0000-0000-000000000002]
                db_dir = "/path/to/db2"
                node_name = "Bye"
                session_minutes = 1440
                changes_chunk_size = 30
                max_message_size_as_client = 1073741824
                max_message_size_as_server = 67108864
            "#})
        );
        Ok(())
    }

    #[derive(Default)]
    struct TestStore(
        std::cell::RefCell<BTreeMap<Id<Node>, String>>,
        std::cell::Cell<Option<Id<Node>>>,
    );

    impl Store for TestStore {
        fn read(&self, id: Id<Node>) -> Result<String, Failure> {
            if self.1.get() == Some(id) {
                return Err(Failure::Locked);
            }
            self.0.borrow().get(&id).cloned().ok_or(Failure::Missing)
        }
        fn write(&self, id: Id<Node>, password: &str) -> Result<(), Failure> {
            self.0.borrow_mut().insert(id, password.into());
            Ok(())
        }
        fn delete(&self, id: Id<Node>) -> Result<(), Failure> {
            self.0.borrow_mut().remove(&id);
            Ok(())
        }
    }

    #[test]
    fn migration_preserves_original_until_all_nodes_are_verified() -> Result<()> {
        let dir = tempfile::tempdir()?;
        let path = dir.path().join("configs.toml");
        let first = Id::from_str("00000000-0000-0000-0000-000000000001")?;
        let second = Id::from_str("00000000-0000-0000-0000-000000000002")?;
        let mut legacy = BTreeMap::new();
        for (id, password) in [(first, "first-secret"), (second, "second-secret")] {
            let mut config = NodeConfig::new_standalone(None, Some("test".into()));
            config.owner_password = Some(password.to_owned());
            legacy.insert(id, config);
        }
        let original = toml::to_string(&legacy)?;
        fs::write(&path, &original)?;
        let store = TestStore::default();
        store.1.set(Some(second));
        let mut configs = Configs::read_from_file(&path)?;
        configs.migrate(&store, None);
        assert!(configs.save_to_file(&path).is_err());
        assert_eq!(fs::read_to_string(&path)?, original);
        assert_eq!(configs.legacy(second).as_deref(), Some("second-secret"));
        assert!(configs.config(second).owner_password.is_none());
        assert_eq!(store.read(first).unwrap(), "first-secret");

        store.1.set(None);
        store.write(second, "different").unwrap();
        let mut retry = Configs::read_from_file(&path)?;
        retry.migrate(&store, None);
        assert!(retry.pending());
        assert_eq!(store.read(second).unwrap(), "different");
        retry.migrate(&store, Some((second, "different")));
        retry.insert(first, legacy[&first].clone());
        retry.save_to_file(&path)?;
        let saved = fs::read_to_string(&path)?;
        assert!(!saved.contains("owner_password") && !saved.contains("secret"));
        assert!(!Configs::read_from_file(&path)?.pending());
        assert_eq!(fs::read_dir(dir.path())?.count(), 1);
        Ok(())
    }
}
