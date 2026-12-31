#![cfg_attr(
    all(not(debug_assertions), target_os = "windows"),
    windows_subsystem = "windows"
)]

use cotoami_desktop::commands;
use log::LevelFilter;
#[cfg(target_os = "macos")]
use tauri::Emitter;
use tauri::Manager;
use tauri_plugin_log::{Target, TargetKind};
use tauri_plugin_window_state::StateFlags;

#[cfg(target_os = "macos")]
const MAIN_WINDOW_CLOSE_REQUESTED_EVENT: &str = "main-window-close-requested";
#[cfg(target_os = "macos")]
const MAIN_WINDOW_REOPENED_EVENT: &str = "main-window-reopened";

fn main() {
    #[allow(unused_variables)]
    tauri::Builder::default()
        .manage(commands::browser::BrowserRegistry::default())
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_os::init())
        .plugin(tauri_plugin_process::init())
        .plugin(
            tauri_plugin_window_state::Builder::default()
                // https://github.com/tauri-apps/tauri/issues/1564#issuecomment-2642142824
                .with_state_flags(StateFlags::all() & !StateFlags::VISIBLE)
                .build(),
        )
        .plugin(
            tauri_plugin_log::Builder::new()
                .targets([Target::new(TargetKind::Stdout)])
                .level(LevelFilter::Info)
                .build(),
        )
        .setup(|app| {
            #[cfg(feature = "render-metrics")]
            if matches!(
                app.config().identifier.as_str(),
                "app.cotoami.webviewmetrics"
                    | "app.cotoami.webviewreplay"
                    | "app.cotoami.webviewwrites"
                    | "app.cotoami.webviewchecks"
            ) {
                use std::{fs, io::Write};
                use tauri::Listener;

                let dir = app.path().app_log_dir()?.join("render-metrics");
                fs::create_dir_all(&dir)?;
                app.listen("render-metrics", move |event| {
                    let save = || -> std::io::Result<()> {
                        let mut file = tempfile::Builder::new()
                            .prefix("run-")
                            .suffix(".json")
                            .tempfile_in(&dir)?;
                        file.write_all(event.payload().as_bytes())?;
                        file.keep()?;
                        Ok(())
                    };
                    if let Err(error) = save() {
                        log::error!("Cannot save metrics: {error}");
                    }
                });
            }
            commands::db::migrate_settings(app.handle());
            #[cfg(desktop)]
            app.handle()
                .plugin(tauri_plugin_updater::Builder::new().build())?;
            Ok(())
        })
        .on_window_event(|window, event| match event {
            // On macOS, do not quit the app when the window is closed;
            // keep it running in the background
            #[cfg(target_os = "macos")]
            tauri::WindowEvent::CloseRequested { api, .. } if window.label() == "main" => {
                let _ = window.emit(MAIN_WINDOW_CLOSE_REQUESTED_EVENT, ());
                window.hide().unwrap();
                api.prevent_close();
            }
            _ => {}
        })
        .invoke_handler(tauri::generate_handler![
            commands::show_window,
            commands::save_diagram,
            commands::browser::open_browser_window,
            commands::browser::browser_attach,
            commands::browser::browser_resize,
            commands::browser::browser_close,
            commands::browser::browser_navigate,
            commands::browser::browser_set_blank_theme,
            commands::browser::browser_selection_state,
            commands::browser::browser_selection_capture,
            commands::browser::browser_scroll_state,
            commands::browser::browser_download_intent,
            commands::browser::browser_history_state,
            commands::browser::browser_request_selection_capture,
            commands::browser::browser_set_selection_clip_overlay,
            commands::browser::browser_restore_scroll,
            commands::browser::browser_reveal_downloaded_file,
            commands::browser::browser_reload,
            commands::browser::browser_go_back,
            commands::browser::browser_go_forward,
            commands::node_command,
            commands::operate_as,
            commands::system::system_info,
            commands::db::validate_new_database_folder,
            commands::db::validate_database_folder,
            commands::db::create_database,
            commands::db::open_database,
            commands::db::set_owner_password,
            commands::conn::connect_to_servers
        ])
        .build(tauri::generate_context!())
        .expect("error while running tauri application")
        .run(|app, event| match event {
            tauri::RunEvent::Exit => {
                if let Some(state) = app.try_state::<cotoami_node::prelude::NodeState>() {
                    state.config().write().owner_password = None;
                }
            }
            // Handle clicking on the dock icon on macOS.
            // https://github.com/tauri-apps/tauri/issues/3084#issuecomment-2938951372
            #[cfg(target_os = "macos")]
            tauri::RunEvent::Reopen { .. } => {
                if let Some(window) = app.get_webview_window("main") {
                    window.show().unwrap();
                    let _ = window.emit(MAIN_WINDOW_REOPENED_EVENT, ());
                }
            }
            _ => {}
        });
}
