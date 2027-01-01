# Main Timeline の Desktop 計測

macOS 26.7.1 arm64、WKWebView 21624.5.1.11.3。通常利用のデータは使用しない。
UI ディレクトリで既存の desktop-webview-v1 の合成 baseline を使い、
試行ごとに未使用の数値 id と新しい DB コピーを用意する。
React は TIMELINE 未設定、候補は COTOAMI_VDOM_TIMELINE=1 のみ指定する。

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_TIMELINE=commits sh src/test/js/readiness-release.sh "$id" check
```

* 108001 React、108002 候補。commits.csv は selectionCommits.value の各組の
  samples[20:] を操作別に集計。all は各組を結合。p95 は昇順 ceil(n×0.95) 番目。
  commitMs は操作に対応する既存の計測値。開始後の frame 待ちは含めない。
* commits を memory に変更。108003 と 108004 は React と候補の初回で、
  クラス別記録と負荷対照を追加する前。108006 と 108007 が追加後。
  instrumented は既存の render metrics の有無。memory では別に変換を入れる。
  total は観測フック設置から終了まで（冒頭の12秒の待機を含む）。
  classes.csv は2回目の byClass の和集合で未出現を0とした。
  runs はクリックから表示確認と約100 ms の待機を含む区間の差分。
  natural 等の配列は登録数、生存数、finalizer 実行数。indices は登録順で0始まり。
* clang -Wall -Wextra src/test/native/timeline-footprint.c -o target/sample
  で専用サンプラーを作り、起動直後に target/sample HOST_PID WEB_CONTENT_PID で採取。
  検証アプリに帰属する唯一の WebContent を使う。macOS 固有の帰属 API がない環境は対象外。
  foot*.csv は started から ended まで。時刻は epoch ms、後の2列は bytes。
  集計には footprint を使い、プロセス開始以来の lifetimePeak は使わない。
* WKWebView は sh src/test/js/timeline-webkit.sh で実行。
  COTOAMI_CHECK_OWNERSHIP で paths、closures、clear を選べる。
  normal、normal2、paths、closures は配送変更前。final は変更後、
  paths-final と closures-final は各3回の対照。clear-final と baseline-final は
  変数を消去する分岐の追加後。各 JSON は events の配列で、rounds の hold が保持対象。
  first の後で強参照を外し、later で残存した場合だけ再訪して revisited を採る。
  GC は強制していない。
* 108005 候補、108008 React は inspect を指定し、検証ビルドだけ devtools を使用。
  Start P5 を右クリックして Inspect Element を選び、Timelines の JavaScript & Events、
  Memory、JavaScript Allocations の3項目で記録。Start P5 から P5 complete までを含めて
  Export し、python3 src/test/js/timeline-inspector.py FILE で抽出した。
  生のヒープや通信記録は含めない。gc は開始相対秒、種類、区間 ms。
  gcWithAnimationFrame は区間内に animation-frame-fired が開始した件数（GC 単位）。
  js は相対秒と JavaScript bytes。snapshots は相対秒、ノード数、shallow bytes 合計、
  直前に存在しなかった ID の shallow bytes 合計。両端の標本は操作時間外を含む。
  試験用の配送変更は 5d3dd966、Inspector 集計は ac8998f8。
