# 編集時の更新範囲と WebContent の測定

作業ディレクトリは cotoami_desktop/ui。製品変更は fdcfc17e。
10A は既定、10B と 10C は無効。React は COTOAMI_VDOM_TIMELINE を
未設定にし、候補だけ 1 を設定する。各起動で別の未使用の数値 id を指定する。
通常の DB は使用しない。

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_NO_OPEN=1 COTOAMI_CHECK_TIMELINE="$mode" \
  sh src/test/js/readiness-release.sh "$id" check
```

専用アプリの render-metrics の batch が check-$id と一致する JSON を
圧縮したものが ID.json.gz。以下の session.json は results.session.value。

## plain80

111001 React、111002 候補。20行と200行を40往復し、それぞれ選択・解除を
2往復、先頭記事を3回編集保存する。記事の同一性、保存した本文と画面遷移を検査。
計測用の Scala.js 書き換え、WeakRef の登録、FinalizationRegistry、操作ごとの
計測結果の蓄積、人工的な割当負荷は無効。自動操作と退出時刻の記録は残る。
Inspector は接続しない。アプリを起動して、対応する WebContent が
一意であることを確認し、開始前12秒のうちに外部計測を開始する。

```sh
clang -Wall -Wextra -Werror src/test/native/timeline-footprint.c -o target/sample
target/sample "$host" "$webcontent" --soak > footprint.csv
python3 src/test/js/timeline-soak.py session.json footprint.csv --plain80
```

-foot.csv は started から settled までの標本。-plain.json の exits は
退出後600 ms待った後の約1秒の physical footprint 中央値、blocks は10訪問
単位の中央値。median と peak は started から ended までの全標本の中央値と
最大値。idle15 と idle75 は終了15秒後と75秒後の直前1秒の中央値。
時刻は epoch ms、サイズは bytes。各版1起動。両試行の前半には次の検証用の
ビルドが一部重なった。システム全体の負荷は固定していない。

## memory

111003 候補。200行で20編集を3巡。counts.csv は各 results.session.value.runs
を size、action で分けたもの。app、ui、library は各列の中央値、allMedian と
allP95 は操作ごとに3列を足した後の中央値と最近順位法 p95。
dom は seen − time、inputPasses は passes の中央値。
Article と Body は入力生成の数で、シェルや本文の描画回数とは別。
108006 React、109005 変更前の候補が同じ memory 手順の既存記録。
前回の soak（110003 React、110004 候補）も照合用に収録。
20行での memory の編集は初回1件だけのため比較には使用しない。

## inspect-edit

111004 React、111005 候補は Web Inspector の Timelines で JavaScript & Events
と Memory のみを有効化。111006 React、111007 候補は別起動で JavaScript
Allocations も有効化した。200行の Start edits から要素を調査し、記録開始後に
同ボタンを押す。Edits complete を確認して停止、Export する。
編集を開く、入力、保存、記事の同一性と本文確認を20回行う。入力後の350 msと
反映後の100 msの待機を含む。描画機会を追うため rAF を連続で要求する。

```sh
python3 src/test/js/timeline-inspector.py recording.json --edits --no-snapshots
python3 src/test/js/timeline-inspector.py recording-with-heap.json --edits
```

集計器は e53ea254。-inspector.json の時刻は Edit cycle begin 基準の秒。
gc は開始・種別・継続 ms、js は時刻・JavaScript カテゴリの bytes。
frameGaps は開始・間隔 ms・GC と重なるか。これらはマーカー内に限定。
snapshots は区間を挟む前後も含み、時刻・ノード数・浅いサイズ合計・
直前の標本になかった ID の浅いサイズ合計（bytes）。newCodeBlocks は同じ
順番で最後の値のうちコード関連2クラスを抽出した。標本間で回収された
オブジェクトは観測できない。生の Inspector 出力と DB は収録しない。
