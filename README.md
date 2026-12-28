# 4G / 5G 電波品質モニター (LteSignalMonitor)

Android の `TelephonyManager` API を用いて、**4G (LTE)** および **5G (NSA / SA)** の **周波数・EARFCN / NR-ARFCN・RSRP / SS-RSRP・RSRQ / SS-RSRQ・SINR / SS-SINR・基地局情報・周辺セル** と **Ping 品質** をフォアグラウンドでリアルタイム測定する Kotlin + Jetpack Compose 製 Android アプリです。

---

## スマホだけでダウンロード・インストール（Google Play 不要）

PC 不要で、スマートフォンのブラウザから直接 APK をダウンロードしてインストールできます。

- **Web ダウンロードページ（GitHub Pages）**: https://b5034.github.io/lte-signal-monitor/
- **最新リリース APK（GitHub Releases）**: https://github.com/b5034/lte-signal-monitor/releases/latest

### インストール手順（Android スマホ単体）
1. スマホのブラウザで [Releases ページ](https://github.com/b5034/lte-signal-monitor/releases/latest) または [ダウンロード案内ページ](https://b5034.github.io/lte-signal-monitor/) を開きます。
2. **`LteSignalMonitor-v1.0.2.apk`** をタップしてダウンロードします（v1.0.0 / v1.0.1 からそのまま上書きアップデート可能）。
3. ダウンロード完了通知または「Files」アプリから `.apk` をタップします。
4. 「セキュリティ上の理由から、この提供元からの不明なアプリをインストールすることはできません」と表示された場合は、**「設定」→「この提供元を許可」** をオンにして戻り、「インストール」をタップします。
5. 初回起動時に **正確な位置情報** と **電話の状態** の権限を許可し、端末の **位置情報（GPS）** をオンにしてください（Android の仕様上、基地局・周波数情報の取得に必須です）。

---

## 主な機能

### 1. 4G / 5G 電波品質タブ
- **接続モード自動判別**: **5G SA** / **5G NSA (EN-DC: 4G アンカー + 5G NR 同時表示)** / **4G LTE** を自動判別
- **0.1 単位の測定表示**: RSRP / SS-RSRP（dBm）・RSRQ / SS-RSRQ（dB）を小数第1位（0.1 単位）で表示し、最小 / 平均 / 最大統計を集計
- **周波数・ARFCN 自動算出**: 3GPP TS 36.101 / TS 38.104 に基づき下り中心周波数 (MHz) と国内主要バンド（4G B1〜B42 / 5G n1, n3, n28, n40, n77, n78, n79, n257 等）を解決
- **RF エンジニア向け基地局詳細 & 周辺セル**: PLMN（MCC-MNC＋国内キャリア判別）、PCI、TAC、eNB-LCID 分解、帯域幅 (MHz)、Timing Advance（概算距離）、5G NCI、およびサービング以外の周辺セル・CA 候補一覧を表示
- **測定間隔（0.5秒単位）& 常時 8.8.8.8 通信維持 Ping**: 0.5秒〜10.0秒を 0.5秒刻みで指定可能（初期値 `0.5秒`）。4G / 5G 測定中は 5G NSA レッグ維持のため `8.8.8.8` へ ICMP Ping を自動継続（CSV ログ非混入・停止／バックグラウンド移行時は即停止）
- **5G NR SS-RSRP 優先補完抽出**: `CellInfoNr`・`SignalStrength` 全要素から `SS-RSRP` → `CSI-RSRP` → `NR dBm` の順で探索し、NSA 休止中の直近取得値も表示
- **再生 / 停止＆記録モード選択**: **`再生`** 時に **「ログを保存して再生」** か **「保存せずにモニタリングのみ」** を選択可能。保存モード時は **`停止`** で CSV ファイルへ自動保存

### 2. RSRP・RSRQ グラフタブ
- `自動 / 5G NR / 4G LTE` 切替・`30件 / 60件 / 120件 / 240件` ウィンドウ表示・品質基準ライン・チャネル変化縦マーカー（モニタリングのみモード時も含めリアルタイム描画）
- **ハンドオーバ / バンド切替履歴**: 方式・バンド・PCI 変化を自動検知してタイムライン記録
- **CSV エクスポート & ファイル管理**: 24 列 CSV のコピー / 共有 / 端末への書き出し（SAF）

### 3. バンド固定タブ（Samsung Galaxy 支援）
- Galaxy 標準バンド選択画面 / ServiceMode (`*#2263#`) / `*#*#4636#*#*` / モバイルネットワーク設定の呼び出し
- 目標バンド・ARFCN を設定し、意図したバンドに接続されているかをリアルタイム監視（**固定確認済み / 別バンドへ切替検知**）
- ※非 Root の docomo 版 Galaxy（One UI 6〜8 / Android 14〜16）では、OS・キャリア制限により外部からの特定 RF バンド強制固定（`*#2263#` 等）がブロックされている場合があります

### 4. Ping モニタータブ（Pingmon 風 UI）
- **ICMP / TCP / HTTPS** 対応（セキュリティ保護のため HTTP モード時は暗号化 `https://` のみ許可）
- リアルタイム RTT 折れ線グラフ・ジッター・パケットロス・ゲーム / 通話 / 動画視聴の快適度判定
- **`再生` / `停止` & 記録モード選択**: 「ログを保存して再生（最大 2,000 件記録・自動 CSV 保存）」と「保存せずにモニタリングのみ」に対応

---

## セキュリティ設計

- `android:allowBackup="false"` および `backup_rules.xml` / `data_extraction_rules.xml` により、基地局情報・位置関連ログのクラウド／ADB バックアップ除外
- `android:usesCleartextTraffic="false"`・`network_security_config.xml`・`https://` 強制・リダイレクト無効化による平文通信防止
- ICMP / TCP ホスト検証による引数インジェクション対策および CSV 数式／ログ改行インジェクション無害化

---

## 動作環境 & CLI ビルド手順

- **対応 Android OS**: Android 8.0 (API 26) 以上（`compileSdk = 37`, `targetSdk = 35`）
- **テスト・ビルド**:
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```
