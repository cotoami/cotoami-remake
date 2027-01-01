# Timeline の反復比較と生存期間

macOS 26.7.1 arm64、システム WKWebView（WebKit 21624.5.1.11.3）。cotoami_desktop/ui で実行。
10A は既定、10B・10C は無効。React は COTOAMI_VDOM_TIMELINE 未設定、
候補は同変数を 1 に設定する。各 id は未使用の数値に置き換える。
隔離アプリごとに合成 baseline の新しいコピーを作った。

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_NO_OPEN=1 COTOAMI_CHECK_TIMELINE="$mode" \
  sh src/test/js/readiness-release.sh "$id" check
```

各 ID.json.gz は batch が check-$id に一致した render-metrics の JSON。
session.json は results.session.value のみ。DB、バンドル、ローカルパスは除外。

## plain80

製品 96b0e11c で 112001 React → 112002 候補 → 112003 React → 112004 候補。
製品 ac1eb032 で 112008 候補 → 112009 候補。各組を先に全てビルドし、
単独で順次起動、出力を確認して終了。比較中に他の検証アプリ、ビルド、
Inspector は起動しない。順序を無作為化した試験ではない。
同一の [前回の手順](../../../6ee0c838/10D/desktop/README.md) で、
各回 80 訪問、560 操作。外部で WebContent を約10 Hzで観測し、
started から settled までを -foot.csv に保存。-plain.json は下記の結果。

```sh
python3 src/test/js/timeline-soak.py session.json ID-foot.csv --plain80
```

blocks は退出後600 ms待ってから1秒間の物理メモリ中央値を
10訪問ずつ再度中央値にしたもの。idle15、idle75 は操作終了から15秒、
75秒の直前1秒の中央値。サイズは bytes、時刻は epoch ms。

## lifetime

112005 は変更前（7d3999d9）、112006 は投稿と親参照、編集状態を差分化した
中間版、112007 は部屋情報の更新にも対応した最終版。112010 は最終版で
追跡終了後の再訪に15秒の待機も追加（badeb70a）。操作中の温度や
メモリ負荷を揃えるための試験ではなく、plain80 とは別に実行する。

20行の準備後、200行で選択・解除と20編集を3巡。各 rounds の loaded は
選択試験終了後、first は初回保存後、edited は20回保存後、mounted は表示中に
割当負荷をかけた後、detached は退出し再度負荷をかけた後。
各値は弱参照登録累計、生存数、finalizer 実行累計の順。
Model、Repository、Batch は全件。Article、Body、Element、Boundary、
Mounted は200行と周期が重ならないよう先頭から197件に1件。
viewport、list、article、button は退出前の代表各1件で、表示中の DOM は
その訪問を退出するまで標本に含まれない。大文字 Article は Scala.js の入力、
小文字 article は DOM。負荷は180フレームで毎回9万個の一時オブジェクトを生成。
強制 GC ではない。標本からヒープ全体の容量は推計できない。

indices は生存標本の0始まりの番号。自然観測後に生成追跡を止め、5秒待機、
20行を再訪して退出、負荷をかける。最後の再訪でも DOM は追跡する。
したがって番号4はこの再訪で、番号1〜3が200行の3巡。pressure の Model 等は
停止前に登録した個体のみ。afterIdle は最後の負荷から15秒後。

## memory と commits

112013 は memory。counts.csv の比較対象は同じ手順の既存の React 108006、
変更前 111003。lifetime の各試行も別行に併記した。各 session の runs を
行数と操作で分類。app、ui、library、Article、Body、passes は中央値。
all は操作ごとに3種類のコンストラクタ数を加算。DOM は seen − time。
20行の編集1件は予備データ。p95 は最近順位法。生成数はバイト数ではない。

112012 は commits。selectionCommits.value の各系列から最初の20操作を除外し、
revision と committedRevision が一致することを確認。各サイズ、各操作で
先頭2記事 × 3セット × 100回の commitMs を集計したものが p5.csv。

## display

112011 は display でビルド時に COTOAMI_DISPLAY_REPEAT=1 を追加。
画面記録は専用アプリのウィンドウのみ。測定・列の定義は
[既存手順](../../../b1af1d5e/10D/desktop/README.md) に従う。

```sh
sh src/test/js/timeline-display.sh "$id"
python3 src/test/js/timeline-paint.py "$id" session.json --onset --check-front
```

-capture.txt は幅、高さ、取得数、較正マーカー検出数、局所時間誤差と
終了時の時計差（ms）。-onset.csv は操作順の出力、display.csv は集計。
memory.csv の exit10 は最初の10訪問、exit80 は最後の10訪問の中央値（十進 MB）。
