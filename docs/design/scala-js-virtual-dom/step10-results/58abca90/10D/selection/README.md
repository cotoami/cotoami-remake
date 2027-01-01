# 選択変更の再測定

UI ディレクトリで実施。製品版 58abca90、診断 445d09c8 と 91b35ab8。
[前回の手順](../../../c6fc7d21/10D/desktop/README.md) と同じ合成 baseline を
毎回複製した。今回の Desktop は COTOAMI_VDOM_TIMELINE=1 のみ有効にした。
比較元は 108001・108002（commit）、108006・108007（構築数）、
108008・108005（Inspector）の順に React と変更前の候補。

- 109001 は memory。classes.csv は 108007 からの差。foot.csv は開始・終了時刻内の
  WebContent の物理メモリとプロセス開始後の最大値（bytes）。
- 109002 は commits。初回はビルドや WKWebView 試験が並行していた。
- 109003 は inspect。P5 の前後だけに絞って Inspector を記録する。
- 109004 は retain。計測中の行を Inspector で選択しないよう通常の編集操作後に
  Inspect retention から要素を調査。Timelines の JavaScript & Events、Memory、
  JavaScript Allocations を有効にし、記録開始後に Inspect retention をクリック。
  Retention complete 後に停止し、Export したファイルを
  python3 src/test/js/timeline-retainers.py FILE で解析する。
  目印は各 DOM から空オブジェクトへのプロパティ。目印の所有者への
  最短経路と直接の参照元を記録する。対照は window.timelinePositive が保持する
  未接続の section。Inspector が列挙しないネイティブの所有者は特定できない。
- wk.json は sh src/test/js/timeline-webkit.sh の events。Desktop と別の検証。

## V8 での選択試験

sh src/test/js/timeline-heap.sh で probe.cjs を生成。変更前は同じ試験コードを使い、
sbt の Compile / sources で TimelineView.scala のみ 6cdd46cd のファイルに
差し替えて同じ最適化とバンドルを行う。react と new は変更後のバンドルで
それぞれ react と timeline を指定し、old は変更前で timeline を指定する。

```sh
node --expose-gc --trace-gc-nvp src/test/js/timeline-allocation.cjs "$bundle" "$variant" selection > "$trace"
python3 src/test/js/timeline-allocation.py < "$trace"
```

初回 concurrent.csv はビルド等と並行し React、旧、新の順で3回。
200行を固定して10往復の準備後に100往復。選択では毎回199個、解除では0個の
新規イト操作を確認。境界の強制 GC は停止時間から除外。growthBytes は各 GC
直後と次の GC 直前のヒープサイズ差の累計で、DOM エミュレーションを含む。

2回目 overlap.csv は順序を巡回したが別の検証ビルドと Inspector も稼働していた。
比較の主結果はその後の gc.csv と各回の V8 JSON。React→旧→新、旧→新→React、
新→React→旧の順で、他のビルドと手動計測を止めて直列実行した。

109004 は編集78の画面で missing edit により中断し、エラーを保存。
109007 は retain で保存ボタンの有効化を待つ処理を追加して再実行。
109005 は memory の繰り返し、109006 は commits の繰り返し。
p5.csv は各版・起動・行数・方向別に先頭10往復ずつを除外し、
2行×3セット×100件の中央値と昇順570番目を集計。時間の単位は ms。

paths.json は 109007。各 path は [参照元のクラス, 辺の名前] で末尾の参照先が
owner。captures は経路上の各 JSLexicalEnvironment の [参照先クラス, 変数名]。
同ビルドのバンドル内で、viewport の Te は scrollTop の読取元、
記事の t は TU (Root.Mounted)、n は gz (Root.Cleanup)、e は wz (Root)。
dispose の子訪問は親 t を捕捉せず、bindings.foreach だけが上記3つを捕捉していた。
圧縮名はビルドごとに変わる。最後の標本は対照の削除後。生のヒープは保存対象外。

109008 は 2662eae6 の終了処理で 109007 と同じ retain 試験を行った。
paths-after.json と paths.json は cd2f3fe0 で抽出。root は Inspector の ID 0。
wk-after.json は変更後の単独 WKWebView。
