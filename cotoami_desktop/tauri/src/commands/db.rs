use std::{
    path::{self, Path, PathBuf},
    string::ToString,
    sync::Arc,
};

use cotoami_db::prelude::*;
use cotoami_node::prelude::*;
use tauri::Manager;
use tauri_plugin_dialog::DialogExt;

use self::recent::RecentDatabases;
use crate::{
    commands::{error::Error, OperatingAs},
    config::Configs,
    credentials::{candidates, Candidate, Store, SystemStore},
    message::MessageSink,
};

pub(super) static PASSWORD_LOCK: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

pub fn migrate_settings(app: &tauri::AppHandle) {
    let handle = app.clone();
    let result = std::thread::spawn(move || -> anyhow::Result<()> {
        let mut configs = Configs::load(&handle)?;
        if configs.pending() {
            configs.migrate(&SystemStore, None);
            configs.save(&handle)?;
        }
        Ok(())
    })
    .join();
    if !matches!(result, Ok(Ok(()))) {
        let message = if sys_locale::get_locale().is_some_and(|locale| locale.starts_with("ja")) {
            "キーチェーンへの移行が完了していません。configs.toml にパスワードが平文で残っている可能性があります。次回起動時に再試行します。"
        } else {
            "Credential migration is incomplete. Plaintext passwords may remain in configs.toml. Migration will retry on the next launch."
        };
        app.dialog().message(message).show(|_| {});
    }
}

fn save_settings(app: &tauri::AppHandle, configs: &Configs) {
    if !configs.pending() {
        if configs.save(app).is_err() {
            app.error("Cannot save configs.toml.", None::<String>);
        } else {
            app.info("Configuration updated.", None::<String>);
        }
    }
}

async fn persist_authenticated(
    app: tauri::AppHandle,
    id: Id<Node>,
    password: String,
    write: bool,
) -> bool {
    tokio::task::spawn_blocking(move || {
        if write && SystemStore.save(id, &password).is_err() {
            return false;
        }
        if let Ok(mut configs) = Configs::load(&app) {
            if configs.pending() {
                configs.migrate(&SystemStore, Some((id, &password)));
                save_settings(&app, &configs);
            }
        }
        true
    })
    .await
    .unwrap_or(false)
}

pub(crate) mod recent;

#[derive(serde::Serialize)]
pub struct DatabaseInfo {
    folder: String,
    local_node_id: Id<Node>,
    initial_dataset: InitialDataset, // could be from a remote node
    has_owner_password: bool,
    credential_warning: bool,
}

impl DatabaseInfo {
    pub async fn new(
        folder: String,
        node_state: &NodeState,
        operating_as: &OperatingAs,
        credential_warning: bool,
    ) -> Result<Self, Error> {
        Ok(Self {
            folder,
            local_node_id: node_state.try_get_local_node_id()?,
            initial_dataset: initial_dataset(node_state, operating_as).await?,
            has_owner_password: node_state
                .db()
                .globals()
                .try_get_local_node()?
                .as_principal()
                .has_password(),
            credential_warning,
        })
    }

    pub fn local_node(&self) -> &Node {
        self.initial_dataset
            .node(&self.local_node_id)
            .unwrap_or_else(|| unreachable!("The local node must exist in the dataset."))
    }
}

pub(crate) async fn initial_dataset(
    node_state: &NodeState,
    operating_as: &OperatingAs,
) -> Result<InitialDataset, Error> {
    if let Some(parent_id) = operating_as.parent_id() {
        let parent_service = node_state.parent_services().try_get(&parent_id)?;
        parent_service.initial_dataset().await.map_err(Error::from)
    } else {
        let opr = node_state.local_node_as_operator()?;
        node_state
            .initial_dataset(Arc::new(opr))
            .await
            .map_err(Error::from)
    }
}

#[tauri::command]
pub fn validate_new_database_folder(
    base_folder: String,
    folder_name: String,
) -> Result<String, Error> {
    let mut path = PathBuf::from(base_folder);
    if !path.is_dir() {
        return Err(Error::new(
            "non-existent-base-folder",
            "The base folder doesn't exist.",
        ));
    }
    path.push(folder_name);
    match path.try_exists() {
        Ok(true) => Err(Error::new(
            "folder-already-exists",
            "The folder already exists.",
        )),
        Ok(false) => Ok(path.to_string_lossy().to_string()),
        Err(e) => Err(Error::new("file-system-error", e.to_string())),
    }
}

#[tauri::command]
pub fn validate_database_folder(folder: &str) -> Result<(), Error> {
    let path = PathBuf::from(folder);
    if let Ok(Some((node, _))) = Database::try_read_node_info(path) {
        if node.has_root_cotonoma() {
            Ok(())
        } else {
            Err(Error::new(
                "invalid-node",
                "The database node must have a root cotonoma.",
            ))
        }
    } else {
        Err(Error::new(
            "invalid-database-folder",
            "Unable to find a database in the given folder.",
        ))
    }
}

#[tauri::command]
pub async fn create_database(
    app_handle: tauri::AppHandle,
    database_name: String,
    base_folder: String,
    folder_name: String,
) -> Result<DatabaseInfo, Error> {
    let path: PathBuf = [base_folder, folder_name].iter().collect();
    let folder = normalize_path(path)?;

    // Create a new config.
    let _guard = PASSWORD_LOCK.lock().await;
    if app_handle.try_state::<NodeState>().is_some() {
        return Err(Error::system_error("Another database is already open."));
    }
    let mut configs = Configs::load(&app_handle)?;
    let node_config = NodeConfig::new_standalone(Some(folder.clone()), Some(database_name));

    // Create a node state with the config.
    let node_state = NodeState::new(node_config.clone()).await?;

    // Save the config.
    configs.insert(node_state.try_get_local_node_id()?, node_config);
    save_settings(&app_handle, &configs);

    // Operating as the local node.
    let operating_as = OperatingAs::default();
    operating_as.operate_as_local(node_state.clone(), app_handle.clone())?;

    // DatabaseInfo
    let db_info = DatabaseInfo::new(folder.clone(), &node_state, &operating_as, false).await?;
    RecentDatabases::update(&app_handle, folder, db_info.local_node());

    // Store the states.
    app_handle.manage(node_state);
    app_handle.manage(operating_as);

    Ok(db_info)
}

#[tauri::command]
pub async fn open_database(
    app_handle: tauri::AppHandle,
    database_folder: String,
    owner_password: Option<String>,
) -> Result<DatabaseInfo, Error> {
    // Read node info from the given folder.
    let folder = normalize_path(&database_folder)?;
    let _guard = PASSWORD_LOCK.lock().await;
    let (node, require_password) = Database::try_read_node_info(&folder)?
        .filter(|(node, _)| node.has_root_cotonoma())
        .ok_or_else(|| {
            Error::new(
                "invalid-database-folder",
                "No valid database in this folder.",
            )
        })?;
    let mut credential_warning = false;
    let node_state = if let Some(state) = app_handle.try_state::<NodeState>() {
        if state.try_get_local_node_id()? != node.uuid
            || state.read_config().db_dir.as_deref() != Some(&folder)
        {
            return Err(Error::system_error("Another database is already open."));
        }
        state.inner().clone()
    } else {
        let mut configs = Configs::load(&app_handle)?;
        let mut config = configs.config(node.uuid);
        config.db_dir = Some(folder.clone());
        config.node_name = Some(node.name.clone());
        configs.insert(node.uuid, config.clone());

        let id = node.uuid;
        let legacy = configs.legacy(id);
        let choices = tokio::task::spawn_blocking(move || {
            candidates(require_password, owner_password, legacy, || {
                SystemStore.read(id)
            })
        })
        .await
        .map_err(|_| Error::system_error("Credential worker unavailable."))?;

        let mut authenticated = None;
        for candidate in choices {
            config.owner_password = candidate.password();
            match NodeState::new(config.clone()).await {
                Ok(state) => {
                    save_settings(&app_handle, &configs);
                    let write = matches!(candidate, Candidate::Entered(_) | Candidate::Legacy(_));
                    if let Some(password) =
                        config.owner_password.filter(|_| write || configs.pending())
                    {
                        let stored =
                            persist_authenticated(app_handle.clone(), id, password, write).await;
                        // Pending generated passwords remain recoverable from the legacy file.
                        credential_warning = !stored && matches!(candidate, Candidate::Entered(_));
                    }
                    authenticated = Some(state);
                    break;
                }
                Err(e)
                    if matches!(
                        e.downcast_ref::<NodeError>(),
                        Some(NodeError::OwnerAuthenticationFailed)
                    ) =>
                {
                    tracing::debug!("Owner password rejected");
                }
                Err(e) => return Err(e.into()),
            }
        }
        let state = authenticated.ok_or_else(|| Error::invalid_owner_password(node))?;
        let local_node = state.local_node().await?;
        RecentDatabases::update(&app_handle, folder.clone(), &local_node);
        app_handle.manage(state.clone());
        state
    };

    // Init OperatingAs
    if app_handle.try_state::<OperatingAs>().is_none() {
        let operating_as = OperatingAs::default();
        operating_as.operate_as_local(node_state.clone(), app_handle.clone())?;
        app_handle.manage(operating_as);
    };

    // DatabaseInfo
    let db_info = DatabaseInfo::new(
        folder.clone(),
        &node_state,
        &app_handle.state::<OperatingAs>(),
        credential_warning,
    )
    .await?;

    Ok(db_info)
}

fn normalize_path<P: AsRef<Path>>(path: P) -> Result<String, Error> {
    let path = path::absolute(path).map_err(|e| Error::new("invalid-path", e.to_string()))?;
    path.to_str().map(str::to_string).ok_or(Error::new(
        "invalid-path",
        "The path contains invalid unicodes.",
    ))
}

#[tauri::command]
pub async fn set_owner_password(
    app_handle: tauri::AppHandle,
    state: tauri::State<'_, NodeState>,
    operating_as: tauri::State<'_, OperatingAs>,
    password: String,
    changing: bool,
) -> Result<bool, Error> {
    let _guard = PASSWORD_LOCK.lock().await;
    if operating_as.operating_remote() {
        return Err(Error::new(
            "operating-remote",
            "Cannot set a parent node's owner password.",
        ));
    }
    let id = state.try_get_local_node_id()?;
    let current = if changing {
        Some(state.read_config().try_get_owner_password()?.to_owned())
    } else {
        None
    };
    state.set_owner_password(password.clone(), current).await?;
    Ok(persist_authenticated(app_handle, id, password, true).await)
}
