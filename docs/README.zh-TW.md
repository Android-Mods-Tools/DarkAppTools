# Dark App Tools v0.4.64

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · 繁體中文 · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Dark App Tools 是一款非官方的 Xposed 模組，用於為 povo 與 UgreenConnect 加入深色模式。你可以針對各個應用程式個別開啟或關閉外觀變更，並從**跟隨裝置主題**、**一律深色**與**原始淺色外觀**中選擇主題。

**系統需求：** Android 15（API 35）以上版本、64 位元 ARM（`arm64-v8a`）裝置，以及支援 Xposed API 102 的架構（例如 Vector 或 NPatch）。無須安裝其他 Android Mods Tools 應用程式。

## 安裝與更新

可透過 [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) 提供的已簽章正式版 APK，或透過 [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager) 安裝與更新。自 0.3.0 起，一般更新可直接覆蓋安裝並保留既有設定。若你目前使用 0.2.x 或更早版本，請在移除舊版前先詳閱下方的移轉步驟。

### 搭配 Vector 使用

1. 在 Vector 中啟用 Dark App Tools，再從 povo 和 UgreenConnect 中選取想調整配色的應用程式，將其加入作用範圍。
2. 在 Dark App Tools 中開啟目標應用程式的分頁，開啟外觀變更並選擇主題。
3. 點選**目標應用程式資訊**，強制停止目標應用程式後再重新開啟。無須重新啟動裝置或 SystemUI。

一般更新後無須重新啟用模組。每當變更目標應用程式的外觀設定或裝置主題時，也請強制停止並重新開啟目標應用程式。若要還原原始配色，請關閉外觀變更或選擇**原始淺色外觀**。

### 搭配 NPatch 使用（無須 root）

已在 [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0)（API 102）上完成驗證。不需要 root 與 Shizuku。

**簽章不同的 APK 無法直接覆蓋安裝。** 若必須先移除原始應用程式，請事先備份重要設定與裝置資訊。[NPatch 安裝指南](https://npatch.nkbe.top/en/guide/usage)

1. 安裝已簽章版本的 Dark App Tools。
2. 在 NPatch 中以本機模式（Local）修補目標應用程式，並將 Dark App Tools 加入其模組範圍；若採用整合模式（Integrated），請嵌入相同版本的 Dark App Tools。
3. 安裝修補後的目標應用程式，在 Dark App Tools 中選擇主題後重新開啟目標應用程式。

本機模式已驗證 povo 1.72.0-JP 的初次啟動畫面。Google Play 版本的 UgreenConnect 1.6.0.6 在整合模式下可載入本模組，但在模擬器中會停在應用程式本身的授權驗證階段。

## 支援的應用程式與外觀變更

本模組會將背景、文字、單色圖示及已驗證的內建 UI 圖示調整為深色配色，同時保留povo 的黃色強調色和 UgreenConnect 的裝置狀態指示色。

| 應用程式 | 已驗證版本 | 主要調整項目 |
| --- | --- | --- |
| povo | 1.71.0-JP、1.72.0-JP | 將個人檔案背景改為不透明，讓各項目、白色箭頭以及地址與付款方式編輯圖示更易辨識。在通知清單中，捲動時新出現的列會在顯示前完成重新著色。 |
| UgreenConnect | 1.6.0.6（69）、1.7.0.9（78） | 裝置清單、充電器連接埠輸出、「我的」頁面，以及從該頁面開啟的語言設定、權限管理、隱私權保護、意見回饋與應用程式資訊畫面。 |

已在 Android 17 實機上驗證 povo 1.71.0-JP 的主畫面、povo 的加購方案清單與個人檔案、通知清單捲動，以及關閉外觀變更後還原原始配色的行為。另於同一裝置驗證了 UgreenConnect 1.6.0.6 的裝置清單、「我的」頁面與充電器連接埠輸出。povo 1.72.0-JP 的算繪程式則已與原廠 APK 比對確認。

**UgreenConnect 的啟動畫面**是由 Android 在應用程式啟動前先行繪製，因此變更主題後須先開啟一次應用程式，下次啟動時才會套用新的啟動畫面配色。在將 UgreenConnect 移出 Vector 作用範圍前，請先關閉外觀變更並開啟一次，啟動畫面即可一併還原為原始配色。

## 設定畫面與授權條款

Dark App Tools 的設定畫面支援全部 10 種語言，並以標準藍色 Material 3（DayNight）主題為基礎切換淺色與深色模式。你可以在**設定 / 關於**分頁中開啟以下選項與資訊：

- **Material You**（在支援的裝置上預設開啟）：啟用後會透過動態配色（Dynamic Color）將桌布色調套用至設定畫面與各分頁的配色預覽；關閉或裝置不支援時則使用標準藍色主題。預覽畫面僅供配色參考。
- **開放原始碼授權條款**：開啟全螢幕清單，分類列出應用程式本體與開放原始碼函式庫。可使用搜尋列依名稱、ID、授權類型或版本篩選項目。進入詳細資訊畫面後，若有聲明內容，可在**授權條款全文**與**歸屬與聲明**之間切換；點選**複製**即可複製目前顯示的全文。
- **裝置開機後自動啟動**（預設開啟）：在裝置開機後首次解鎖時預先準備設定。已儲存的關閉狀態會維持不變；即使關閉，在開啟支援的目標應用程式時仍可依需求取得設定。自動啟動僅會恢復已設定好的功能，不會更動任何開關、權限或鎖定狀態下的限制。

凡涉及設定或已快取掃描結果的初始化處理，皆會等待裝置開機後首次解鎖才執行。後續再次鎖定螢幕不會重複初始化。解鎖事件是透過系統通知偵測，不會新增常駐服務或定期輪詢，同時維持螢幕關閉時的省電與安全性行為。

## 支援語言

支援以下 10 種語言：

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

你可以透過應用程式內的語言選擇器（跟隨系統語言＋全部 10 種語言），或 Android 13 以上系統的「應用程式語言」設定（`locales_config.xml`）切換顯示語言。

## 更新後的相容性與當機保護

**更新目標應用程式後**，請先開啟一次 Dark App Tools 完成準備作業，再重新開啟目標應用程式。你可以在各應用程式的分頁中檢視**模組狀態**。

- **相容性檢查**採用 DexKit 分析基礎 APK 與分割 APK（Split APK）中的算繪程式碼。掃描結果會依目標應用程式分別快取於 Dark App Tools 內部儲存空間中，若組態未變動則直接重複使用。
- **面對目標應用程式的新版本**，只要畫面結構仍符合比對條件，便會持續調整 UgreenConnect 的「我的」頁面等配色。UgreenConnect 在更新後會自動恢復與設定的連線，並對標準畫面套用所選配色。本模組未對 Android 版本設下固定上限，但無法唯一鎖定目標的功能將會自動停用。不保證相容於所有作業系統或應用程式更新。

### 當機保護（CrashGuard）

若同一個應用程式在 **2 分鐘內確認發生 3 次當機**，當機保護將僅暫停該應用程式的外觀變更。正常結束與手動重新載入不會計入次數。

- 若要**手動解除**，請在受影響應用程式的分頁中點選**解除保護**，再重新開啟該應用程式。
- 當模組或目標應用程式版本變更，或系統更新使 `Build.FINGERPRINT` 改變時，保護將會**自動解除**。

## 從 0.2.x 移轉設定

0.3.0 起套件名稱變更為 `net.ryuya_dev.darkapps`，會與 0.2.x 及先前版本所使用的 `dev.ryuya.sesameui` 分開安裝為獨立應用程式，因此需要手動移轉設定。

1. 保留舊版不移除，先安裝新版的已簽章正式版 APK。
2. 手動將 povo 的啟用狀態與主題，以及 Dark App Tools 的語言設定帶入新版。若具備 root 與 ADB 環境，也可參考[設定移轉指南（日文）](migration.md)使用輔助工具進行備份、移轉與驗證。
3. 在 Vector 中停用舊模組，並啟用新的 Dark App Tools 模組。
4. 強制停止並重新開啟 povo，確認外觀與**模組狀態**。若有使用 UgreenConnect，請在新版模組中設定其主題。
5. 確認新版運作無誤後，僅解除安裝舊模組即可。

## 限制與隱私權

本模組不涵蓋所有畫面或自訂繪製實作，也不會全面反轉相片、影片、廣告橫幅或 QR 碼。相片與網頁內容仍可能保留淺色區域。網頁配色同時取決於 Android System WebView 及網頁本身的支援情況。外部瀏覽器與其他應用程式不在支援範圍內。

設定應用程式沒有任何網路權限，不會傳送使用狀況，亦無廣告。所有設定、相容性掃描結果與當機保護狀態均僅儲存於裝置本機。本模組不會新增或修改裝置控制、購買或合約變更等功能。此為非官方專案，與 KDDI 及 UGREEN 均無關聯。

## 發行檔案與建置規格

GitHub Releases 發行內容包含已簽章正式版 APK、對應提交的原始碼 ZIP、SHA256SUMS 與簽章驗證結果。本專案採用 [MIT License](../LICENSE) 授權條款釋出。

- 建置組態為 `minSdk 35`、`targetSdk 37`、`compileSdk 37.2`、Android SDK Build Tools `37.0.0`。
- **為縮減 APK 體積**，原生函式庫僅包含 `arm64-v8a`，翻譯資源僅限支援的 10 種語言；並透過 R8 縮減程式碼、移除未使用的資源與多餘的中繼資料。
- **JNI 函式庫**以未壓縮方式封裝，以便直接從 APK 載入。DexKit 會依序嘗試標準載入方式（`System.loadLibrary`）、模組的 `nativeLibraryDir`，以及 APK 內的 `lib/<abi>/libdexkit.so`。

[開發者架構與測試紀錄（日文）](development.md) · [建置環境](build-environment.md) · [發行流程（日文）](releasing.md)

## 支持開發

如果這個專案對你有幫助，歡迎透過 [GitHub Sponsors](https://github.com/sponsors/ryuya0124) 支持我的開發工作。

[![支持開發](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
