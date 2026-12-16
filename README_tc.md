<!--
SPDX-FileCopyrightText: 2015 - 2024 Rime community
SPDX-License-Identifier: GPL-3.0-or-later
-->

# xrime

xrime 是基於 [Trime](https://github.com/osfans/trime)、[X2M7/trime](https://github.com/X2M7/trime) 與 [Rime](https://rime.im/) 輸入法引擎的獨立 Android 輸入法。應用程式 ID 為 `com.x2m7.xrime`，可與原 Trime 同時安裝；舊應用程式的私有資料不會自動遷移。

[English](README.md) · [简体中文](README_sc.md) · [專案首頁](https://x2m7.github.io/xrime/) · [下載](https://github.com/X2M7/xrime/releases)

## 下載與狀態

正式版 **[v1.0.10](https://github.com/X2M7/xrime/releases/tag/v1.0.10)** 支援 Android 5.0 以上版本。**已安裝 v1.0.9 或更早正式版的使用者可直接覆蓋升級，日後可在設定中檢查更新。**

### v1.0.10 更新內容

- 在設定底部點選「檢查更新」，查看 xrime 和已安裝的 LaTeX 外掛是否有新正式版。選擇要更新的項目後，依 Android 提示確認安裝。
- 在設定中開啟「LaTeX 公式外掛」。若尚未安裝，請閱讀說明並點選「同意並安裝」。安裝成功後外掛自動啟用，連線預覽仍需手動開啟。也可[下載外掛 APK](https://github.com/X2M7/xrime-latex/releases/download/v1.0.1/xrime-latex-1.0.1.apk)。
- 主程式新增網路存取和要求安裝應用程式的權限。只有在上述操作中才會連線至 GitHub，驗證下載的 APK 後才會要求系統安裝。查詢和下載不會上傳輸入內容。詳見[隱私說明](PRIVACY.md)。
- 在設定中開關「應用程式通知」。開啟 xrime 時不會再跳出通知權限提示。
- 數學模式中，拼音正文使用 `，。`，ABC 正文使用 `,.`，進入公式後這兩個鍵恢復為 `_` 和 `\`。[xrime-latex v1.0.1](https://github.com/X2M7/xrime-latex/releases/tag/v1.0.1) 會將無編號的獨立公式置中，並支援高解析度 JPEG。舊版外掛或只接受 PNG 的編輯器繼續使用 PNG。

### 數學模式

- 輸入 `/latex` 直接在本機編輯正文。用「拼音」寫中文，輸入公式或反斜線指令時自動切換為英文直輸。點選「ABC」可持續直輸英文。單獨輸入公式也要加上定界符，例如 `$E=mc^2$`。詳見[快速鍵與排版範例](docs/latex-plugin.md)。
- 點選「公式連線」開啟即時預覽，外掛會將整篇草稿（含貼上的內容）傳送至 tex.xumin.net。之後每次編輯停頓約 0.5 秒會再次傳送。網址可能被記錄或快取，請勿輸入敏感資訊。
- 點選預覽圖可在支援的應用程式中插入圖片。點選「停止連線」即可繼續在本機編輯。每次進入時預設關閉連線。

### 快速上手

- 首次設定時，選好全拼或九鍵、簡繁和鍵盤字型，點選「完成」即可使用，也可以先試打。
- 在主鍵盤上點選地球鍵切換中英文，長按可在全拼和九鍵之間切換。
- 網址列和搜尋框沿用目前的輸入方案。電子郵件、密碼、電話和應用程式明確要求英文的輸入框會暫時切換鍵盤，回到一般輸入框時恢復。
- 全拼採用五列配置，長按數字鍵可輸入右上角的符號。點選 `!#1` 開啟單頁符號，最上列的符號與數字鍵右上角的標示一一對應。
- 九鍵點選 `123` 開啟與拼音鍵位對齊的數字頁，點選 `!@#` 開啟四頁符號。可上下滑動瀏覽，也可點選右側箭頭翻頁。
- 全拼和九鍵都能左右滑動空白鍵移動游標，關閉一般滑動手勢後仍可使用。
- 鍵盤選項統一放在「常用設定」，候選與主題選項放在「候選與樣式」。
- 可在首次設定或「使用者詞典」中[匯入本機詞庫](docs/user-dictionary-transfer.md)，全拼與九鍵共用。
- 點選「… → 鍵盤配色」即可更換配色。選擇簡體或繁體後，設定、對話框與內建主題名稱會同步切換。
- [下載數學物理詞庫（TXT）](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys.txt)，在「使用者詞典 → 匯入本機詞庫」中選取該檔案。可用[中英查詞表（CSV）](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-index.csv)查詢拼音和[數理小倉庫](https://math-phys.wiki/dictionary)原詞條。
  - 想用拼音打出 **Abel群**、**Schrödinger方程** 等寫法，可選[人名原文版 TXT](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original.txt) 和配套的[查詞表 CSV](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original-index.csv)。兩版任選一份 TXT，匯入會保留已有詞條。

> [!WARNING]
> **Alpha 使用者請先備份，再解除安裝。** Alpha 與正式版的套件名稱均為 `com.x2m7.xrime`，簽章不同，無法直接覆蓋升級。
>
> 1. 保留並啟用備用輸入法。將詞典與設定匯出至 xrime 應用程式目錄以外的獨立位置，確認備份可用。
> 2. 確認備份後再解除安裝 Alpha 版。解除安裝會刪除應用程式的私有資料。
> 3. 安裝 v1.0.10 並匯入備份。

相容的手機與平板請選擇 [ARM64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-arm64-v8a.apk)，對應架構的裝置與模擬器請選擇 [x86_64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-x86_64.apk)。

ARM64 安裝包尚未在實體裝置上驗證。部分上游問題仍待處理，完整 lint 仍有建置外掛升級提示。詳見[驗證紀錄](docs/xrime-verification.md)及[上游問題清單](docs/xrime-upstream-issues.md)。

## 取得原始碼與建置

遞迴複製以取得原生依賴：

```sh
git -c core.autocrlf=false -c core.eol=lf clone --recurse-submodules https://github.com/X2M7/xrime.git xrime
```

固定原始碼及本工作區 Windows 建置環境見[原始碼取得與建置說明](docs/source-checkout.md)。應用程式 ID、簽章與歷史工具限制見[身分說明](docs/xrime-identity.md)，資料處理方式見[隱私說明](PRIVACY.md)。

## 參與貢獻與授權

歡迎透過 [xrime Issues](https://github.com/X2M7/xrime/issues) 回報，並參閱[貢獻指南](CONTRIBUTING.md)。專案採用 [GPL-3.0-or-later](LICENSE) 授權。感謝 Rime、Trime 社群及 [AUTHORS](AUTHORS) 中列出的貢獻者；第三方聲明隨原始碼保留。
