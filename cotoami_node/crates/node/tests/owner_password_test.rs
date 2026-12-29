use anyhow::Result;
use cotoami_node::prelude::*;
use std::sync::Arc;

pub mod common;

#[tokio::test]
async fn owner_password_lifecycle() -> Result<()> {
    let config = common::new_node_config("client")?;
    let state = NodeState::new(config.clone()).await?;
    let copy_database = || -> Result<NodeConfig> {
        let copy = common::new_node_config("copy")?;
        std::fs::create_dir_all(copy.db_dir())?;
        for file in ["cotoami.db", "cotoami.db-wal"] {
            let src = config.db_dir().join(file);
            if src.exists() {
                std::fs::copy(src, copy.db_dir().join(file))?;
            }
        }
        Ok(copy)
    };
    let copy = NodeState::new(copy_database()?).await?;
    assert!(copy.read_config().owner_password.is_none());
    copy.shutdown().await;
    let operator = Arc::new(state.local_node_as_operator()?);
    let listener = std::net::TcpListener::bind("127.0.0.1:0")?;
    listener.set_nonblocking(true)?;
    let request = LogIntoServer {
        url_prefix: Some(format!("http://{}", listener.local_addr()?)),
        password: Some("initial".into()),
        new_password: None,
        client_role: Some(NodeRole::Child),
    };
    let err = state
        .add_server(request, operator.clone())
        .await
        .unwrap_err();
    assert!(matches!(err, ServiceError::Request(e) if e.code == "missing-owner-password"));
    assert_eq!(
        listener.accept().unwrap_err().kind(),
        std::io::ErrorKind::WouldBlock
    );
    assert!(state.all_servers(operator).await.unwrap().is_empty());
    assert!(state.set_owner_password(String::new(), None).await.is_err());
    state.set_owner_password("first".into(), None).await?;
    assert!(!format!("{:?}", state.read_config()).contains("first"));
    assert!(state
        .set_owner_password("next".into(), Some("wrong".into()))
        .await
        .is_err());
    assert_eq!(state.read_config().try_get_owner_password()?, "first");
    state
        .set_owner_password("next".into(), Some("first".into()))
        .await?;
    state.shutdown().await;
    let mut config = copy_database()?;
    for password in [None, Some("first".to_string())] {
        config.owner_password = password;
        assert!(
            matches!(NodeState::new(config.clone()).await, Err(e) if matches!(e.downcast_ref::<NodeError>(), Some(NodeError::OwnerAuthenticationFailed)))
        );
    }
    config.owner_password = Some("next".into());
    NodeState::new(config).await?;
    Ok(())
}

#[tokio::test]
async fn anonymous_registration_and_edit_guard() -> Result<()> {
    let client = NodeState::new(common::new_node_config("client")?).await?;
    let op = Arc::new(client.local_node_as_operator()?);
    let (server, shutdown) = common::launch_server_node(
        "server",
        5198,
        true,
        AddClient::new(
            client.try_get_local_node_id()?,
            Some("initial"),
            Some(Default::default()),
        ),
    )
    .await?;
    server
        .enable_anonymous_read(true, Arc::new(server.local_node_as_operator()?))
        .await
        .unwrap();
    let id = server.try_get_local_node_id()?;
    let before = client
        .add_server(
            LogIntoServer {
                url_prefix: Some("http://localhost:5198".into()),
                password: None,
                new_password: None,
                client_role: Some(NodeRole::Child),
            },
            op.clone(),
        )
        .await
        .unwrap();
    let edit = EditServer {
        disabled: Some(true),
        password: Some("initial".into()),
        url_prefix: None,
    };
    let err = client
        .edit_server(id, edit.clone(), op.clone())
        .await
        .unwrap_err();
    assert!(matches!(err, ServiceError::Request(e) if e.code == "missing-owner-password"));
    assert_eq!(
        client.server_node(id, op.clone()).await.unwrap(),
        before.server
    );
    assert!(client
        .server_conns()
        .try_get(&id)?
        .not_connected()
        .is_none());
    client
        .edit_server(
            id,
            EditServer {
                password: None,
                ..edit.clone()
            },
            op.clone(),
        )
        .await
        .unwrap();
    client
        .edit_server(
            id,
            EditServer {
                password: None,
                disabled: Some(false),
                url_prefix: None,
            },
            op.clone(),
        )
        .await
        .unwrap();
    assert!(client
        .server_conns()
        .try_get(&id)?
        .not_connected()
        .is_none());
    client.set_owner_password("first".into(), None).await?;
    client
        .edit_server(
            id,
            EditServer {
                disabled: None,
                ..edit
            },
            op,
        )
        .await
        .unwrap();
    let conn = client.server_conns().try_get(&id)?;
    assert!(conn.not_connected().is_none());
    client
        .set_owner_password("next".into(), Some("first".into()))
        .await?;
    conn.disconnect(None).await;
    conn.connect().await;
    assert!(conn.not_connected().is_none());
    let _ = shutdown.send(());
    Ok(())
}

#[tokio::test]
async fn remote_registration_checks_the_parent_before_rotating_the_initial_password() -> Result<()>
{
    let child = common::new_client_node_state("child").await?;
    let (parent, stop_parent) = common::launch_server_node(
        "parent",
        5196,
        true,
        AddClient::new(
            child.try_get_local_node_id()?,
            Some("parent-login"),
            Some(cotoami_db::ChildNodeInput::as_owner()),
        ),
    )
    .await?;
    let parent_id = parent.try_get_local_node_id()?;
    common::connect_to_server(
        &child,
        "http://localhost:5196",
        "parent-login",
        NodeRole::Child,
    )
    .await?;
    let service = common::wait_get(
        async {
            loop {
                if let Some(service) = child.parent_services().get(&parent_id) {
                    break service;
                }
                tokio::task::yield_now().await;
            }
        },
        "parent service",
    )
    .await;
    let (server, stop_server) = common::launch_server_node(
        "server",
        5197,
        true,
        AddClient::new(parent_id, Some("server-login"), Some(Default::default())),
    )
    .await?;
    // Anonymous registration is allowed even before the parent sets a password.
    let (anonymous, stop_anonymous) = common::launch_server_node(
        "anonymous",
        5195,
        true,
        AddClient::new(parent_id, Some("upgrade"), Some(Default::default())),
    )
    .await?;
    anonymous
        .enable_anonymous_read(true, Arc::new(anonymous.local_node_as_operator()?))
        .await
        .map_err(BackendServiceError)?;
    let mut add = Command::AddServer(LogIntoServer {
        url_prefix: Some("http://localhost:5195".into()),
        password: None,
        new_password: None,
        client_role: Some(NodeRole::Child),
    })
    .into_request();
    add.operate_as_owner();
    let before = service.call(add).await?.content::<Server>()?;
    let id = anonymous.try_get_local_node_id()?;
    assert_eq!(before.server.node_id, id);
    let edit = |disabled| {
        let mut request = Command::EditServer {
            id,
            values: EditServer {
                disabled,
                password: Some("upgrade".into()),
                url_prefix: None,
            },
        }
        .into_request();
        request.operate_as_owner();
        request
    };
    let error = service
        .call(edit(Some(true)))
        .await?
        .content::<cotoami_db::ServerNode>()
        .unwrap_err();
    assert!(matches!(error.downcast_ref::<BackendServiceError>(),
        Some(BackendServiceError(ServiceError::Request(e))) if e.code == "missing-owner-password"));
    let op = Arc::new(parent.local_node_as_operator()?);
    let unchanged = parent
        .server_node(id, op.clone())
        .await
        .map_err(BackendServiceError)?;
    assert!(!unchanged.disabled && unchanged.encrypted_password.is_none());
    assert!(parent
        .server_conns()
        .try_get(&id)?
        .not_connected()
        .is_none());

    let register = || {
        let mut request = Command::AddServer(LogIntoServer {
            url_prefix: Some("http://localhost:5197".into()),
            password: Some("server-login".into()),
            new_password: None,
            client_role: Some(NodeRole::Child),
        })
        .into_request();
        request.operate_as_owner();
        request
    };
    let error = service
        .call(register())
        .await?
        .content::<Server>()
        .unwrap_err();
    assert!(matches!(error.downcast_ref::<BackendServiceError>(),
        Some(BackendServiceError(ServiceError::Request(e))) if e.code == "missing-owner-password"));
    parent
        .set_owner_password("parent-owner".into(), None)
        .await?;
    service
        .call(edit(None))
        .await?
        .content::<cotoami_db::ServerNode>()?;
    assert!(parent
        .server_node(id, op)
        .await
        .map_err(BackendServiceError)?
        .encrypted_password
        .is_some());
    assert!(parent
        .server_conns()
        .try_get(&id)?
        .not_connected()
        .is_none());
    let _ = stop_anonymous.send(());
    let added = service.call(register()).await?.content::<Server>()?;
    assert_eq!(added.server.node_id, server.try_get_local_node_id()?);
    let _ = stop_server.send(());
    let _ = stop_parent.send(());
    Ok(())
}

#[tokio::test]
async fn configured_parent_can_register_for_an_unprotected_child() -> Result<()> {
    let parent = common::new_client_node_state("parent").await?;
    let parent_id = parent.try_get_local_node_id()?;
    let (child, stop_child) = common::launch_server_node(
        "child",
        5193,
        true,
        AddClient::new(parent_id, Some("login"), None),
    )
    .await?;
    let child_id = child.try_get_local_node_id()?;
    let http = reqwest::Client::new();
    let login = |body: &'static str| {
        http.put("http://localhost:5193/api/session/owner")
            .header("accept", "application/json")
            .header("x-requested-with", "Cotoami")
            .header("content-type", "application/x-www-form-urlencoded")
            .body(body)
            .send()
    };
    for body in ["", "password=", "password=login"] {
        let response = login(body).await?;
        assert!(!response.status().is_success());
        assert!(!response.headers().contains_key("set-cookie"));
        assert!(child
            .db()
            .globals()
            .try_get_local_node()?
            .owner_session_token
            .is_none());
    }
    common::connect_to_server(&parent, "http://localhost:5193", "login", NodeRole::Parent).await?;
    parent
        .edit_child(
            child_id,
            cotoami_db::ChildNodeInput::as_owner(),
            Arc::new(parent.local_node_as_operator()?),
        )
        .await
        .map_err(BackendServiceError)?;
    parent.server_conns().try_get(&child_id)?.reboot().await;
    let service = common::wait_get(
        async {
            loop {
                if let Some(service) = child.parent_services().get(&parent_id) {
                    break service;
                }
                tokio::task::yield_now().await;
            }
        },
        "parent service",
    )
    .await;
    let (target, stop_target) = common::launch_server_node(
        "target",
        5194,
        true,
        AddClient::new(parent_id, Some("target-login"), Some(Default::default())),
    )
    .await?;
    let mut request = Command::AddServer(LogIntoServer {
        url_prefix: Some("http://localhost:5194".into()),
        password: Some("target-login".into()),
        new_password: None,
        client_role: Some(NodeRole::Child),
    })
    .into_request();
    request.operate_as_owner();
    let added = service.call(request).await?.content::<Server>()?;
    assert_eq!(added.server.node_id, target.try_get_local_node_id()?);
    assert!(child.read_config().owner_password.is_none());
    assert!(!child.server_conns().contains(&added.server.node_id));
    child.set_owner_password("chosen".into(), None).await?;
    assert_eq!(login("password=chosen").await?.status().as_u16(), 201);
    let _ = stop_target.send(());
    let _ = stop_child.send(());
    Ok(())
}
