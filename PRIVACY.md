<!-- SPDX-FileCopyrightText: 2015 - 2026 Rime community -->
<!-- SPDX-License-Identifier: GPL-3.0-or-later -->

# xrime 隐私说明

更新时间：2026 年 12 月 16 日。

xrime 基于同文输入法和 Rime。输入法需要处理你在当前应用中输入的文字，以提供候选词和输入功能。用户词典、配置、可选的剪贴板历史及收藏可以保存在设备上；所保存的内容取决于你的设置和操作。关闭历史记录或启用隐私模式不会自动删除此前保存的数据，可在相应的管理页面删除记录或导出、迁移所需数据。

启用剪贴板监听后，符合条件的 PNG 或 JPEG 图片也可能保存在应用私有存储中；图片原始内容可能包含 EXIF、位置等元数据。关闭监听或启用隐私模式不会删除已有图片，可在剪贴板图片页逐项删除。图片文件不参加安卓自动备份，恢复备份后可能出现缺少图片文件的记录。

在 Android 7.0 及以上版本，xrime 会跳过标记为敏感的系统剪贴板内容。如果敏感标记存在但格式异常，xrime 也会跳过该条记录。其他应用可能没有标记敏感内容。

密码输入框、应用请求不进行个性化学习的输入框，以及手动开启的隐私模式会启用隐私限制，例如暂停学习、剪贴板历史和朗读。切换前已获准写入的剪贴板操作可能仍会完成；切换后开始的操作不会因此获准。不同应用、安卓版本和外部服务的行为不完全由 xrime 控制，请勿将这一模式视为对所有系统或第三方记录的保证。

只有当你点「检查更新」或同意安装 LaTeX 公式插件时，xrime 主程序才会联系 GitHub。检查更新会查询主程序和已安装插件的最新正式版信息，在本地比较版本号，选择更新后才下载 APK。主程序不会定期检查更新，也不会向 GitHub 发送输入内容、拼音候选、草稿、词典或剪贴板内容。

查询和下载仅通过 HTTPS 访问 api.github.com、github.com、release-assets.githubusercontent.com 和 objects.githubusercontent.com。GitHub 可看到你的 IP 地址和请求的文件名，其中可能包含目标版本和处理器架构。xrime 核对 APK 的 SHA-256、包名、版本、签名和主程序架构后，交由 Android 提示你确认安装。通过此流程安装成功的插件会自动启用，联网预览仍需单独开启。

以下操作也可能将内容交给其他应用或服务。

- 你主动选择网页搜索、分享或打开链接时，相关文本或地址会交给你选择的浏览器、搜索应用或分享目标；其处理方式由对方决定。
- 启用按键或上屏朗读时，需朗读的内容会交给设备所选的文字转语音（TTS）引擎。语音输入使用你选择的其他输入法或系统服务，它们可能具有各自的隐私政策和网络行为。
- 选择外部目录或导出数据时，配置、词典或同步数据会交给你选择的存储提供方。系统备份功能也可能根据设备与系统设置备份应用数据。
- 普通复制会将内容放入系统剪贴板；系统和其他有权访问剪贴板的应用可能处理它。“私有复制”将选中文字保存到已启用的本地剪贴板历史，不写入系统剪贴板。日志或诊断信息由你主动查看或分享，可能包含设备信息或其他敏感信息，请在分享前检查。
- 安装并启用可选插件 xrime-latex 后，输入 /latex 即可在本地编辑。点「粘贴」时，xrime 仅读取剪贴板首项中未标记为敏感的纯文本。插件不读取剪贴板。点「公式联网」会开启本次实时预览，插件会将当前整篇草稿（含粘贴的内容）发送至 tex.xumin.net，之后每次修改并停顿约 0.5 秒会再次发送整篇草稿。拼音和候选词在本地处理，只有写入草稿的文字参与预览。点「停止联网」或退出编辑器可关闭预览，下次进入默认关闭。网址包含可还原的输入内容，可能留在服务器日志和缓存中。已发送的请求无法撤回，请勿输入敏感内容。密码框和隐私模式下无法启用。点预览图或主动分享时，接收应用会获得图片的临时只读权限，约 5 分钟后或输入法进程退出后无法重新打开。接收方保存的副本仍会保留。
- 你在支持图片的编辑器中选择粘贴剪贴板图片时，目标应用会获得该图片的临时只读访问权限。约 15 分钟后不能再打开该图片，延迟读取可能失败；已经打开的文件或接收方保存的副本无法撤回。
- 自定义主题和配置可以定义打开链接、调用其他应用或使用当前文本的动作。安装或使用第三方配置前，请检查其来源与命令。

xrime 主程序声明了联网、请求安装应用、接收开机广播、振动、通知和调用同签名公式插件的权限。你可以在设置中开关「应用通知」。只有主动开启时，xrime 才会按需请求系统通知权限。独立插件使用自己的联网权限预览正文。实际权限取决于 Android 版本和系统设置，其他应用与服务自行管理其权限。

# xrime 隱私說明

更新於 2026 年 12 月 16 日。

xrime 以同文輸入法和 Rime 為基礎。為了提供候選詞和輸入功能，輸入法需要處理你在目前應用程式中輸入的文字。使用者詞典、設定、剪貼簿歷史記錄及收藏可儲存在裝置上，實際儲存的內容取決於你的設定和操作。關閉歷史記錄或開啟隱私模式不會自動刪除先前儲存的資料。你可以在各項管理頁面刪除記錄，或匯出、移轉需要保留的資料。

開啟剪貼簿監聽後，xrime 也可能將符合條件的 PNG 或 JPEG 圖片儲存在應用程式的私有儲存空間。原始圖片可能包含 EXIF、位置等中繼資料。關閉監聽或開啟隱私模式不會刪除已有的圖片。你可以在剪貼簿的「圖片」頁面逐一刪除。Android 自動備份不包含圖片檔案，因此還原備份後，部分記錄可能缺少對應的圖片檔案。

在 Android 7.0 以上版本，xrime 會略過系統剪貼簿中標示為敏感的內容。若敏感標記的格式異常，xrime 也會略過該筆記錄。其他應用程式可能未標示敏感內容。

在密碼欄位、應用程式要求停用個人化學習的輸入欄位，或你手動開啟隱私模式時，xrime 會啟用隱私限制，例如暫停學習、記錄剪貼簿歷史和朗讀。切換前已獲准寫入剪貼簿的操作仍可能完成。切換後才開始的操作不會因此獲得授權。xrime 無法完全控制不同應用程式、Android 版本及外部服務的行為，因此隱私模式無法保證系統或第三方不會留下記錄。

只有當你點選「檢查更新」或同意安裝 LaTeX 公式外掛時，xrime 主程式才會連線至 GitHub。檢查更新會查詢主程式和已安裝外掛的最新正式版資訊，在本機比較版本號，選擇更新後才會下載 APK。主程式不會定期檢查更新，也不會將輸入內容、拼音候選詞、草稿、詞典或剪貼簿內容傳送至 GitHub。

查詢和下載僅透過 HTTPS 存取 api.github.com、github.com、release-assets.githubusercontent.com 和 objects.githubusercontent.com。GitHub 可看到你的 IP 位址和請求的檔名，其中可能包含目標版本和處理器架構。xrime 核對 APK 的 SHA-256、套件名稱、版本、簽章和主程式架構後，交由 Android 提示你確認安裝。透過此流程安裝成功的外掛會自動啟用，連線預覽仍需另外開啟。

使用下列功能時，其他應用程式或服務也可能會收到相關內容。

- 你主動選擇網頁搜尋、分享或開啟連結時，相關文字或網址會交給你選擇的瀏覽器、搜尋應用程式或分享對象，由對方決定如何處理。
- 開啟按鍵朗讀或輸入文字朗讀時，需要朗讀的內容會交給裝置選用的文字轉語音（TTS）引擎。語音輸入會使用你選擇的其他輸入法或系統服務，這些服務可能有各自的隱私權政策及網路使用方式。
- 選擇外部資料夾或匯出資料時，設定、詞典或同步資料會交給你選擇的儲存空間提供者。系統備份功能也可能依照裝置和系統設定備份應用程式資料。
- 一般複製會將內容放入系統剪貼簿，系統和其他有權存取剪貼簿的應用程式可能處理這些內容。「私有複製」會將選取的文字儲存到已啟用的本機剪貼簿歷史記錄，不會寫入系統剪貼簿。你主動檢視或分享的日誌或診斷資訊可能包含裝置資訊或其他敏感資訊，請在分享前先檢查。
- 安裝並啟用選用外掛 xrime-latex 後，輸入 /latex 即可在本機編輯。點選「貼上」時，xrime 僅讀取剪貼簿首項中未標示為敏感的純文字。外掛不讀取剪貼簿。點選「公式連線」會開啟本次即時預覽，外掛會將目前的整篇草稿（含貼上的內容）傳送至 tex.xumin.net，之後每次修改並停頓約 0.5 秒會再次傳送整篇草稿。拼音和候選詞在本機處理，只有寫入草稿的文字參與預覽。點選「停止連線」或離開編輯器可關閉預覽，下次進入時預設關閉。網址包含可還原的輸入內容，可能留在伺服器記錄和快取中。已傳送的請求無法撤回，請勿輸入敏感內容。密碼欄位和隱私模式下無法啟用。點選預覽圖或主動分享時，接收應用程式會取得圖片的暫時唯讀權限，約 5 分鐘後或輸入法程序結束後無法重新開啟。接收方儲存的副本仍會保留。
- 在支援圖片的編輯器中貼上剪貼簿圖片時，目標應用程式會取得該圖片的暫時唯讀存取權。約 15 分鐘後就無法再開啟該圖片，因此延遲讀取可能失敗。已開啟的檔案或接收方儲存的副本無法撤回。
- 自訂主題和設定可以定義開啟連結、啟動其他應用程式或使用目前文字的動作。安裝或使用第三方設定前，請檢查其來源與指令。

xrime 主程式宣告了網路存取、要求安裝應用程式、接收開機廣播、震動、通知和呼叫同簽章公式外掛的權限。你可以在設定中開關「應用程式通知」。只有主動開啟時，xrime 才會視需要要求系統通知權限。獨立外掛使用自己的網路權限預覽正文。實際權限取決於 Android 版本和系統設定，其他應用程式和服務自行管理其權限。

# xrime privacy notice

Updated December 16, 2026.

xrime is based on Trime and Rime. It processes text entered in the current app to provide input and candidates. Depending on your settings and actions, user dictionaries, configuration, optional clipboard history, and collections can be stored on the device. Turning off history or enabling privacy mode does not erase previously saved data; use the corresponding management screens to delete records or export data you want to keep.

When clipboard listening is enabled, eligible PNG or JPEG images may also be saved in private app storage; original image data may contain EXIF, location, or other metadata. Disabling listening or enabling privacy mode does not delete saved images; delete them individually on the clipboard images page. Image files are excluded from Android automatic backup, so restored records may refer to missing image files.

On Android 7.0 and later, xrime skips system clipboard entries marked as sensitive. It also skips entries with a malformed sensitivity flag. Other apps may leave sensitive content unmarked.

Password fields, editors that request no personalized learning, and manually enabled privacy mode activate restrictions such as suspending learning, clipboard history, and speech feedback. Clipboard writes already authorized before a transition may still finish; a later operation does not gain authorization from that earlier approval. xrime cannot control every behavior of Android, other apps, or external services; privacy mode is not a guarantee that they keep no records.

The main xrime app contacts GitHub only when you tap Check for updates or agree to install the LaTeX formula plugin. An update check retrieves the latest stable release information for xrime and the plugin if installed. The app compares versions on your device and downloads an APK only if you choose to update. It does not check on a schedule or send typed text, pinyin candidates, drafts, dictionaries or clipboard contents to GitHub.

These requests use HTTPS and are limited to api.github.com, github.com, release-assets.githubusercontent.com and objects.githubusercontent.com. GitHub can see your IP address and the requested filename, which may include the target version and processor architecture. xrime verifies the APK's SHA-256 digest, package name, version and signature. It also checks the processor architecture for the main app. Android then asks you to confirm installation. Installing the plugin this way enables it automatically. You still need to turn on live preview separately.

Other optional features may transfer information to apps or services.

- Web search, sharing, or opening a link passes relevant text or an address to the chosen browser, search app, or recipient. That service controls its own processing.
- When keypress or commit speech feedback is enabled, text to be spoken is passed to the selected text-to-speech engine. Voice input uses another selected input method or system service, which may have its own privacy and network practices.
- Selecting an external folder or exporting data gives configuration, dictionaries, or synchronization data to the selected storage provider. System backup may also back up app data according to device and system settings.
- Ordinary copying places content on the system clipboard, which the system and other apps with access may process. Private copy saves selected text in the enabled local clipboard history without writing to the system clipboard. Logs or diagnostics viewed or shared by you may contain device details or other sensitive information; inspect them before sharing.
- After installing and enabling the optional xrime-latex plugin, type /latex to edit a draft offline. When you tap Paste, xrime reads only plain text from the first clipboard item and skips clips marked sensitive. The plugin does not read the clipboard. Tapping Live formula sends the entire draft, including pasted text, to tex.xumin.net. The plugin resends the entire draft each time you pause for about half a second after editing. Pinyin input and candidate selection stay on your device. Only text added to the draft goes into the preview. Tap Stop preview or close the editor to stop sending updates. Each session starts offline. Your input can be recovered from the request URL, which may remain in server logs and shared caches. You cannot recall requests already sent. Avoid sensitive content. Password fields and privacy mode block this feature. Tapping a preview or choosing to share gives the recipient read-only image access for up to five minutes or until the keyboard process exits. Recipients can keep their own copies.
- Pasting a clipboard image into a supporting editor gives that app temporary read-only access. New opens are rejected after about 15 minutes, so delayed reads may fail; already opened files and copies saved by the recipient cannot be recalled.
- Custom themes and configuration can define actions that open links, launch other apps, or use current text. Review the source and commands of third-party configuration before using it.

The main app declares permissions for internet access, requesting app installation, receiving boot broadcasts, vibration, notifications and access to the formula plugin signed with the same key. You can switch App notifications on or off in settings. xrime requests notification permission only when you turn notifications on and the system requires it. The plugin uses its own internet permission to render previews. Available permissions depend on your Android version and system settings. Other apps and services manage their own permissions.
