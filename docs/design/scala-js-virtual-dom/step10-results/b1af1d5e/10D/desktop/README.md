# 10D の画面反映・連続訪問・GC 記録

製品コードは 3b507ea0。macOS 26.7.1 arm64、システム WKWebView。
作業ディレクトリは cotoami_desktop/ui。各 id は未使用の数値に置き換える。
既存の desktop-webview-v1 の合成 baseline から起動ごとに DB を複製。
React は COTOAMI_VDOM_TIMELINE 未設定、候補だけ同変数を 1 にする。
10A は有効、10B と 10C は無効。計測アプリのビルドには以下を使用した。

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_DISPLAY_REPEAT=1 COTOAMI_CHECK_NO_OPEN=1 COTOAMI_CHECK_TIMELINE="$mode" \
  sh src/test/js/readiness-release.sh "$id" check
```

アプリの render-metrics の batch が check-$id に一致するファイルを抽出した。
ID.json.gz はその JSON。session.json は results.session.value のみ。
DB、バンドル、タイルのハッシュ、生の Inspector 出力、ローカルパスは除外した。

## display

110001 React、110002 Timeline。sh src/test/js/timeline-display.sh "$id" で専用ウィンドウ
だけを記録。トレースの各行は操作順。前回と同じタイムスタンプ、本文、ダイアログ中央の
領域で操作直前と終了30 ms前までの最後の取得フレームを比較。変化した8×8タイルに対し、
最終値に一致したタイルが初めて1個、50%、90%以上となったフレームの表示時刻から
クリック直前の時刻を引いたものが firstMatchMs、halfMs、visible90Ms。
changedHalfMs は直前から半数変化した時刻、domMs は DOM 条件成立時刻。
capturedFrames は開始から90%到達までの取得フレーム数で、リフレッシュの欠落数は不明。
最初の1タイルだけでは内容の可読性や最前面を保証しない。従来と同じ90%を主指標とした。

```sh
python3 src/test/js/timeline-paint.py "$id" session.json --onset
# 候補の P3 は、先頭記事の投稿時刻中央を16フレーム連続で確認する
python3 src/test/js/timeline-paint.py "$id" session.json --onset --check-front
```

capture.txt は id、幅、高さ、取得数、較正マーカーの検出数、局所時刻誤差の最大値、
終了時の時計のずれ（ms）。局所誤差が2 msを超える場合は無効。
行数を交互に変え、20回ずつ編集・保存と先頭追加を繰り返す。各行数の初回に
選択と解除、再投稿ダイアログの開閉を各10回。独立した起動の反復ではない。
display.csv は最近順位法で p95 を算出。10回の群の p95 は最大値。
obscured は追加直後に別の要素が投稿時刻中央に重なった操作数。

## soak

110003 React、110004 Timeline。検証アプリを open し、ホストに帰属する
WebContent が一つであることを確認してから計測を開始した。

```sh
clang -Wall -Wextra -Werror src/test/native/timeline-footprint.c -o target/sample
target/sample "$host" "$webcontent" --soak > footprint.csv
python3 src/test/js/timeline-soak.py session.json footprint.csv
```

20行と200行を交互に40回訪問。毎回選択と解除を2往復し、先頭の投稿を3回編集保存。
別の部屋へ移り旧 viewport が外れてから600 ms待ち、続く1秒間の physical footprint
中央値を比較する。10訪問単位で両サイズを均等に含める。最古の生存訪問の年齢は
今回の訪問番号から旧 DOM の登録番号を引いた値。各退出で viewport、一覧、先頭記事、
選択ボタンを1件ずつ監視。未回収の WeakRef は強参照の存在を証明しない。
visits の各値は登録数・生存数・finalizer 実行数。モデルとリポジトリは全件、
TimelineArticle と TimelineBody は200件に1件を追跡する。試験コード自体にも
WeakRef や出力データの蓄積がある。constructors は fullLinkJS で残った
Scala.js コンストラクタ呼び出し累計で、親クラスの呼び出しも含む。
割当バイト数には変換しない。計測終了後に15秒待機し、180フレームで各9万個の
一時オブジェクトを作り、さらに15秒待機する。強制 GC は行わない。
tails は各待機終了直前1秒の中央値。時刻は epoch ms、サイズは bytes。

110007 Timeline、110008 React。別 DB で mode=soak80、40組。集計には末尾に
`--soak80` を付ける。80回用の試験コードは a5e07c76。各 -foot.csv は
started から settled までの標本で、-soak.json は集計結果。
visit は0始まり。退出後の比較には exits の footprint を10件ずつ区切った
中央値を使用。負荷中の集計は started から ended までに限定した。

## inspect

110005 React、110006 Timeline。200行の Start P5 から要素を調査し、
Timelines で JavaScript & Events と Memory の2項目だけを選択する。
記録開始後に Start P5 を押し、P5 complete の後に停止し Export する。
最初の React 試行では Memory が無効だったため、同じ検証用アプリを再起動して
取り直した。P5 は選択・解除のみで DB に投稿しない。計測後は設定を戻した。

```sh
python3 src/test/js/timeline-inspector.py recording.json --no-snapshots
```

-inspector.json の区間は P5 begin から P5 end まで。初回10往復を含む
110往復で、アプリ側の成功値200は初回10往復を除く操作数。
gc は開始秒・種別・継続 ms、js は時刻秒・JavaScript カテゴリの bytes、
frameGaps は連続する animation-frame-fired の開始秒・間隔 ms・
GC 区間との重なりの有無。秒は全て開始マーカー基準。
gcWithAnimationFrame は内部にコールバック開始点がある GC の件数。
同一描画機会に複数コールバックがあり得る。これだけで停止時間を推定しない。
