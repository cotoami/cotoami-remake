//! Generate a disposable Desktop WebView fixture in a new directory.
//! See docs/design/scala-js-virtual-dom/webview-checks.md for the run protocol.

use std::{fs, io::Cursor};

use anyhow::{ensure, Context, Result};
use bytes::Bytes;
use clap::Parser;
use cotoami_db::prelude::*;
use image::{ImageFormat, Rgb, RgbImage};

#[derive(Parser)]
struct Args {
    /// New output directory. Existing directories are never reused.
    output: String,
}

fn main() -> Result<()> {
    let Args { output } = Args::parse();
    fs::create_dir(&output).context("choose a new directory under an existing parent")?;
    let landscape = corners(640, 360)?;
    let portrait = corners(360, 640)?;
    fs::write(format!("{output}/landscape.png"), &landscape)?;
    fs::write(format!("{output}/portrait.png"), &portrait)?;
    fs::write(format!("{output}/not-image.txt"), "Not an image")?;

    let path = format!("{output}/baseline");
    fs::create_dir(&path)?;
    {
        let db = Database::new(&path)?;
        let mut ds = db.new_session()?;
        let _ = ds.init_as_node(Some("Desktop fixture v1"), None)?;
        let op = db.globals().local_node_as_operator()?;
        let (root, _) = ds.local_node_root()?.context("missing root")?;
        let room = |name: &str| -> Result<Cotonoma> {
            let ((room, _), _) = ds.post_cotonoma(&CotonomaInput::new(name), &root, &op)?;
            Ok(room)
        };
        let posted = room("日本語")?;
        room("日本")?;
        room("日本語入力")?;
        room("日本語入力の確認用に長い名前を付けたコトノマ Desktop WebView")?;
        for i in 1..=24 {
            room(&format!("Station {i:02}"))?;
        }
        let timeline = room("Timeline 1000")?;
        let mut links = Vec::new();
        for i in 1..=1000 {
            let text = format!("Post {i:04} — {}", body(i));
            let mut input = CotoInput::new(&text);
            if i % 20 == 19 {
                let image = if i % 40 == 19 { &portrait } else { &landscape };
                input = input.media_content(image.clone().into(), "image/png");
            }
            let (post, _) = ds.post_coto(&input, &timeline.uuid, &op)?;
            match i {
                991..=996 => links.push(post.uuid),
                997 => {
                    let _ = ds.repost(&post.uuid, &posted, &op)?;
                }
                998 => {
                    for (index, child) in links.drain(..).enumerate() {
                        let label = format!("Route {}", index + 1);
                        let _ = ds.create_ito(
                            &ItoInput::new(post.uuid, child).description(&label),
                            &op,
                        )?;
                    }
                }
                _ => {}
            }
        }
        let scope = || Scope::Cotonoma((timeline.uuid, CotonomaScope::Local));
        for index in 0..50 {
            let page = ds.recent_cotos(scope(), false, 20, index)?;
            ensure!(page.total_rows == 1000 && page.rows.len() == 20);
            for (offset, post) in page.rows.iter().enumerate() {
                let n = 1000 - index * 20 - offset as i64;
                let prefix = format!("Post {n:04} — ");
                ensure!(
                    post.content
                        .as_ref()
                        .is_some_and(|s| s.starts_with(&prefix)),
                    "unexpected post order at {n}"
                );
                ensure!(post.media_content.is_some() == (n % 20 == 19));
            }
        }
        let matches = ds.search_cotos("日本語", scope(), false, 20, 0)?;
        ensure!(
            matches.total_rows == 251,
            "Japanese search returned {} results",
            matches.total_rows
        );
    }
    // Copy only after closing SQLite so all committed pages are in the main file.
    for name in ["checks", "performance"] {
        let dest = format!("{output}/{name}");
        fs::create_dir(&dest)?;
        fs::copy(format!("{path}/cotoami.db"), format!("{dest}/cotoami.db"))?;
    }
    println!("Ready: {output}/checks and {output}/performance");
    Ok(())
}

fn body(i: usize) -> String {
    match i % 20 {
        16 if i == 996 => r#"WebView checks

```rust
fn main() { println!("日本語"); }
```

[Example](https://example.com/) and a local footnote.[^note]

```mermaid
graph LR
  A[Start] --> B[Finish]
```

```mermaid
graph LR
  A[Start] --> B[Finish]
```

[^note]: Return to the reference above."#
            .into(),
        0..=9 => format!("Field note from station {:02}.", i % 24 + 1),
        10..=14 => format!("**日本語入力**\n\n区間 {i} の観察記録。\n\n- 駅前\n- 川沿い\n- 展望台"),
        15..=16 => format!("Code\n\n```js\nconst station = {i} % 24 + 1;\n```"),
        17..=18 => format!("Quote\n\n> Route {i}\n\n[Example](https://example.com/)"),
        _ => "Corner markers".into(),
    }
}

fn corners(width: u32, height: u32) -> Result<Bytes> {
    let colors = [[210, 50, 60], [25, 145, 95], [30, 85, 200], [245, 185, 35]];
    let image = RgbImage::from_fn(width, height, |x, y| {
        let quadrant = usize::from(x >= width / 2) + 2 * usize::from(y >= height / 2);
        if x % 40 < 2 || y % 40 < 2 {
            Rgb([255, 255, 255])
        } else {
            Rgb(colors[quadrant])
        }
    });
    let mut png = Cursor::new(Vec::new());
    image.write_to(&mut png, ImageFormat::Png)?;
    Ok(png.into_inner().into())
}
