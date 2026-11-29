# MoneyManagerKMP (Qash) 程式碼健檢與優化建議報告

> 檢視範圍：`:androidApp`、`:composeApp`、`:core:{domain,data,designsystem,presentation}`、`:feature:{home,chart,analytics}`、`build-logic` 及多語系資源。

整體而言，專案的多模組分層、Gradle 9 Convention Plugins、Room KMP + DataStore 遷移、各畫面統一使用 `collectAsStateWithLifecycle()`，以及三語系 271 個 Key 數量一致等基礎都很紮實。以下依**影響程度與優先順序**整理出具體可優化與需修正的項目。

---

## P0：嚴重 Bug、閃退與資料遺失風險（建議優先修復）

> [!CAUTION]
> 以下項目在真實使用情境下會直接造成 **App 閃退、備份資料遺失、iOS 記憶體洩漏或功能靜默失效**。

### 1. 備份功能僅匯出「當月」消費，造成歷史資料遺失
- **位置**：[BackupRepositoryImpl.kt](../feature/analytics/data/src/commonMain/kotlin/feature/analytics/data/BackupRepositoryImpl.kt#L78-L98)
- **問題**：`backup()` 匯出了全部的 `types` 與 `spendingLimits`，但 `expenses` 卻透過 `getExpenseByTime(monthStart, monthEnd)` 只撈取「當月」資料，其餘月份的消費紀錄完全不會被備份。
- **延伸問題**：
  - [L84-L98](../feature/analytics/data/src/commonMain/kotlin/feature/analytics/data/BackupRepositoryImpl.kt#L84-L98)：三個 `coroutineScope.async` 只回傳冷流 `Flow`（沒有在 `async` 內呼叫 `.firstOrNull()`），並未真正平行查詢；且 `spendingLimit` 在 `AppLogger.d` 與 `buildCsv` 各收集了一次。
  - [L100-L107](../feature/analytics/data/src/commonMain/kotlin/feature/analytics/data/BackupRepositoryImpl.kt#L100-L107)：忽略 `FileKit.saveFile(...)` 的回傳值（使用者取消或失敗時會回傳 `null`），仍一律回傳成功；且無 `try/catch`。
  - [L113-L167](../feature/analytics/data/src/commonMain/kotlin/feature/analytics/data/BackupRepositoryImpl.kt#L113-L167)：`restoreData()` 在三個平行 `async` 中無鎖修改 `var result`（data race）、`catch (e: Exception)` 吞掉 `CancellationException`，且三個表未包在同一個 Room Transaction，失敗時會留下殘缺資料。
- **建議**：`backup()` 改用 `expenseRepository.getAll()`（或一次查詢 DAO），使用結構化 `coroutineScope { ... }`，檢查 `FileKit.saveFile` 回傳值，並將 `restoreData()` 三張表寫入包進同一個 Room Transaction。

### 2. 還原備份時以 `timestamp` 去重，導致同日歷史消費被靜默丟棄
- **位置**：[ExpenseRepositoryImpl.kt](../core/data/src/commonMain/kotlin/core/data/repository/ExpenseRepositoryImpl.kt#L65-L71)（搭配 [AddViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L124-L132)）
- **問題**：新增「非當日」消費時，`timestamp` 會被設為該日 `00:00:00.000`，因此同一天有多筆歷史消費會有完全相同的 `timestamp`。還原備份時用 `timestamp.toString()` 去重，只要資料庫已有該日任一筆消費，其餘同日消費都會被靜默忽略。
- **建議**：改以主鍵 `id` 去重，或直接使用 Room `@Insert(onConflict = OnConflictStrategy.IGNORE)` / `@Upsert`。

### 3. `AnalyticsViewModel` 在每個月最後一天必定閃退
- **位置**：[AnalyticsViewModel.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/AnalyticsViewModel.kt#L168-L173)
- **問題**：`LocalDate(year = now.year, monthNumber = now.monthNumber, dayOfMonth = now.dayOfMonth + 1)` 在每月最後一天（如 1/31、2/28、4/30、11/30）會因日期超界直接拋出 `IllegalArgumentException`。
- **建議**：改為 `LocalDate(now.year, now.monthNumber, now.dayOfMonth).plus(DatePeriod(days = 1))`。

### 4. iOS `UUID` 實作回傳 C 指標位址且造成原生記憶體洩漏
- **位置**：[UUID.ios.kt](../core/domain/src/iosMain/kotlin/UUID.ios.kt#L7-L18)
- **問題**：
  1. `CFUUIDCreate(kCFAllocatorDefault).toString()` 回傳的是 `CPointer(raw=0x...)` 指標字串，而非真正的 UUID。
  2. CoreFoundation 建立的物件從未呼叫 `CFRelease`，每次建立 `UUID()` 都會洩漏原生記憶體。
  3. Android 與 iOS 兩端都把 `val uuid` 快取在實例上，同一個 `UUID` 物件連續呼叫兩次 `generateUUID()` 會回傳相同值。
- **建議**：專案已使用 Kotlin 2.3，可直接移除 `expect/actual UUID`，改用標準庫 `kotlin.uuid.Uuid.random().toString()`（或在 iOS 端改用 `NSUUID().UUIDString()`）。

### 5. `LineChart` 單筆資料或等值資料除以 0 導致 `NaN`
- **位置**：[LineChart.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/components/LineChart.kt#L112-L121)、[L238-L241](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/components/LineChart.kt#L238-L241)
- **問題**：
  - 只有 1 筆資料或所有 `y` 值相等時，`maxYValue - minYValue == 0f`，計算 `ratio` 產生 `Float.NaN`，圖表座標全部失效。
  - 畫面高度較矮或初始 layout 高度為 0 時，`labelCountExcludingLastLabel <= 0`，導致除以 0 產生 `Infinity`/`NaN`。
- **建議**：對 `yRange == 0f` 與 `viewPortHeightPx <= 0f` 做防呆，並對 `labelCountExcludingLastLabel` 加上 `.coerceAtLeast(1)`。

### 6. `TypesScreen` 新增分類群組時預設顏色傳入 `0`，靜默阻擋新增
- **位置**：[TypesScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/TypesScreen.kt#L268) 搭配 [TypeViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/TypeViewModel.kt#L67-L72)
- **問題**：`Color.value` 是 `ULong`（ARGB 在高 32 bits，低 bits 為 ColorSpace ID `0`），`.value.toInt()` 會回傳 `0`。使用者若未主動點選色盤直接輸入名稱並儲存，`TypeViewModel.onNew()` 會因 `colorArgb == 0` 直接 `return`。
- **建議**：改用 `MoneyTokens.MacaronPresets.first().toArgb()`；同時 [ColorPickerDialog.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/components/ColorPickerDialog.kt#L172) 的 `if (colorPicker != -1)` 也會誤擋純白色（`0xFFFFFFFF == -1`），建議改以 nullable `Int?` 表示未選取。

### 7. `AddViewModel` 預設分類建立 `index` 遮蔽 + Room 重送清空使用者輸入
- **位置**：[AddViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L86-L107)、[L264-L343](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L264-L343)
- **問題**：
  1. `createDefaultType()` 內層 `mapIndexed { index, category -> ... }` 遮蔽了外層群組的 `index`，導致每個 `Category.typeId` 被設為子項索引而非父 `Type.typeIdTimestamp`。
  2. `setUpData()` 在 `combine(recentlyExpense, types)` 每次發射時都會覆寫 `cost`、`description`、`year/month/day` 與 `categoryUi`。只要使用者中途去編輯分類再返回，尚未儲存的記帳內容就會被清空。
- **建議**：修正變數命名避免遮蔽並將 `baseTimestamp` 移出迴圈；將「表單編輯狀態」與「DB 訂閱列表（`types`/`recentlyItems`）」分離。

### 8. `CalculateLayout` 日期選擇器預設送出 `1970-01-01` 且在負 UTC 時區偏移一天
- **位置**：[CalculateLayout.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/components/CalculateLayout.kt#L72-L92)、[AddViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L223-L233)
- **問題**：`rememberDatePickerState()` 未設定 `initialSelectedDateMillis`，未點選日期直接按確認會送出 `0L`（1970-01-01）；此外 Material 3 `DatePicker` 回傳 UTC 午夜毫秒，直接用本地時區解析會在 UTC-1 ~ UTC-12 往前偏移 1 天。
- **建議**：以 `TimeZone.UTC` 初始化與解析 `selectedDateMillis`，並於 `selectedDateMillis == null` 時停用或忽略確認。

### 9. `EditExpenseViewModel` 傳遞過時資料、返回後不刷新、且可能無法返回
- **位置**：[EditExpenseViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/edit/EditExpenseViewModel.kt#L46-L81)、[L103-L126](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/edit/EditExpenseViewModel.kt#L103-L126)、[L152-L165](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/edit/EditExpenseViewModel.kt#L152-L165)
- **問題**：
  - `OnGoAddScreen(expense)` 傳遞的是建構子舊物件而非最新的 `expenseUi`，導致使用者剛改好的備註被覆蓋。
  - `initData()` 只 `.firstOrNull()` 一次，從 `AddScreen` 改完金額/分類返回後畫面不更新。
  - 若 `currentExpenseUi == null` 時按返回，`updateExpense` 提前 `return` 不呼叫 `onUpdateDone()`，導致無法離開畫面。
- **建議**：改為持續訂閱 `repository.getExpense(id)`（保留未儲存備註），並確保 `onBackClick()` 在任何情況都能發送 `OnBack`。

### 10. `MainActivity` SplashScreen 呼叫順序錯誤 & 螢幕常亮設定誤植
- **位置**：[MainActivity.kt](../androidApp/src/main/kotlin/com/lihan/moneymanager/MainActivity.kt#L13-L16)、[splash.xml](../androidApp/src/main/res/values/splash.xml#L8)
- **問題**：
  - `installSplashScreen()` 必須在 `super.onCreate(savedInstanceState)` **之前**呼叫。
  - `splash.xml` 寫死了 `<item name="android:keepScreenOn">true</item>`，會讓裝置螢幕無法自動休眠，且缺少 `values-night/splash.xml` 造成深色模式啟動白屏閃爍。
- **建議**：將 `installSplashScreen()` 移至 `super.onCreate()` 前、移除 `android:keepScreenOn`、補上夜間模式啟動背景。

### 11. 雙重 URI 解碼 Bug 與非法字元導致導航閃退
- **位置**：[ExpenseNavType.kt](../core/presentation/src/commonMain/kotlin/feature/home/domain/navigation/ExpenseNavType.kt#L19-L29)、[ExpenseListNavType.kt](../core/presentation/src/commonMain/kotlin/feature/home/domain/navigation/ExpenseListNavType.kt#L19-L29)、[TypeNavType.kt](../core/presentation/src/commonMain/kotlin/feature/home/domain/navigation/TypeNavType.kt#L19-L29)
- **問題**：Navigation Compose 2.9 進入 `parseValue()` 前已自動做過一次 URI 解碼，這裡再呼叫 `UriCodec.decode(value)` 會二次解碼，只要消費備註或分類名稱含有 `%`（例如 `"50% off"` 或 `"%22"`），就會破壞 JSON 結構或直接拋出 `SerializationException`。
- **建議**：最佳解是改成只傳 ID（見 P1）；若暫時保留 `NavType`，應移除 `parseValue` 中的 `UriCodec.decode`。

### 12. 金額輸入與預算上限的邊界 Bug
- **數字鍵盤輸入**（[AddViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L114-L163)、[L235-L253](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddViewModel.kt#L235-L253)）：
  - `currentCost.length > COST_MAX_LENGTH` 判斷未考量 `"000"` 長度（最多可拼出 13 碼），且連按 `"0"` 會累積 `"0000..."` 導致後續無法輸入數字；未防止連點重複存檔、未擋 0 元／未選分類存檔；編輯非當日消費時會把原本時分秒清成 `00:00:00` 並遺失 `isIncome`。
- **預算上限 Race Condition 與 Long 溢位**：
  - [HomeViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/HomeViewModel.kt#L62-L142)：切換月份瞬間修改預算，可能因 `currentSpendingLimit` 尚未更新而覆寫到上一個月的資料；清空輸入欄時無法把預算歸零。
  - [SpendingLimitDialog.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/components/SpendingLimitDialog.kt#L70-L187)：未限制輸入位數，17–18 碼時 `(parsedLimit * warnMid) / 100L` 會 `Long` 溢位顯示負數。
- **非美元語系出現雙重貨幣符號**：
  - [ExpenseInfo.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/components/ExpenseInfo.kt#L53)、[EditExpenseScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/edit/EditExpenseScreen.kt#L273-L280)、[SpendingLimitDialog.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/components/SpendingLimitDialog.kt#L116) 寫死 `"$"` 並用 `.removePrefix("$")`，在日圓／台幣／歐元語系下會變成 `$¥1,000` 或 `$NT$1,000`。

---

## P1：架構、DI（Koin）與導航設計優化

### 1. Koin ViewModel 綁定與生命週期問題
- **誤用 `koinInject` 注入 ViewModel**（[TypeCategoryEditScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/category/TypeCategoryEditScreen.kt#L82-L84)）：繞過 `ViewModelStoreOwner`，重組會重建 ViewModel 洗掉未儲存編輯，且離開頁面永不呼叫 `onCleared()`（洩漏 `viewModelScope`）。應改用 `koinViewModel`。
- **不可空參數與無效 `get { parametersOf(...) }`**（[HomePresentationModule.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/di/HomePresentationModule.kt#L23-L43)）：
  - `AddScreenRoot` 傳入 `expense: Expense? = null`，但模組定義為非空 `(expense: Expense)`，在 iOS 或新版 Koin 有 NPE 風險，應改用 `params.getOrNull()`。
  - `EditExpenseViewModel` 與 `TypeCategoryEditViewModel` 在 `viewModel { (x) -> ... }` 中又包了一層 `get { parametersOf(x) }`，直接傳入參數即可。
- **混用 Beta 版 Koin**（[libs.versions.toml](../gradle/libs.versions.toml#L27-L29)）：目前混用 `koin = 3.5.6`、`koinCompose = 1.1.5`、`koinComposeViewModel = 1.2.0-Beta4`。建議統一升級至穩定版 Koin 4.x BOM，移除各處 `@OptIn(KoinExperimentalAPI::class)`。

### 2. 導航傳遞整包物件與無上限 `List<Expense>`
- **位置**：[ChartRoutes.kt](../feature/chart/presentation/src/commonMain/kotlin/feature/chart/presentation/navigation/ChartRoutes.kt#L11-L15)、[HomeRoutes.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/navigation/HomeRoutes.kt#L11-L28)、[HomeGraph.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/navigation/HomeGraph.kt#L36-L40)
- **問題**：
  - `ChartDetail(items: List<Expense>, type: Type)` 把整個月消費清單序列化塞進路由與 Android `SavedState` Bundle，資料量大時有 `TransactionTooLargeException` 風險，且畫面資料不會隨 DB 更新。
  - `HomeAdd` 為了滿足非空型別甚至先建了一個假 `Expense()` 序列化後再丟棄。
- **建議**：全部改傳輕量 Key／ID：
  - `HomeAdd(expenseId: String? = null)`
  - `HomeEdit(expenseId: String)`
  - `TypeCategoryEdit(typeId: String)`
  - `ChartDetail(typeId: Long, year: Int, month: Int)`
- **底部導航列**：[App.kt](../composeApp/src/commonMain/kotlin/app/presentation/App.kt#L98-L166) 重複了兩份切換 Tab 邏輯、使用字串路由（`"Home"`/`"Chart"`/`"Analytics"`）且缺少 `saveState = true` / `restoreState = true`，導致每次切 Tab 狀態都重置。

### 3. 模組邊界與 Package 錯置
多處檔案為了跨 Feature 共用而留在錯誤模組或使用不符路徑的 `package`：
- `:core:presentation` 內放了 6 個 `package feature.home.*` 檔案（`ExpenseUi`、`ExpenseMapper`、`ExpenseItem` 及三個 `NavType`）。
- `:core:domain` 內含 `package core.presentation.date`（[DateConverter.kt](../core/domain/src/commonMain/kotlin/core/presentation/date/DateConverter.kt#L1)），且含平台檔案路徑邏輯 [GetDownloadsPath.android.kt](../core/domain/src/androidMain/kotlin/GetDownloadsPath.android.kt#L5-L15)（在 `targetSdk = 36` Scoped Storage 下直接對公開 `Downloads` `mkdirs()` 會失敗，應移至 `:core:data` 或完全交給 FileKit）。
- `:feature:analytics:domain` 直接對外暴露 `api(libs.filekit.core)` 與 `PlatformFile`（[BackupRepository.kt](../feature/analytics/domain/src/commonMain/kotlin/feature/analytics/domain/BackupRepository.kt#L3-L7)），破壞 Domain 純度。
- `:core:designsystem` 內有 `package app.presentation`（[AppTheme.kt](../core/designsystem/src/commonMain/kotlin/app/presentation/AppTheme.kt#L1)）；多個平台工具檔（`AppLogger`、`Formatter`、`UUID`、`GetScreenSize`）放在無 package 的預設根目錄。

### 4. `TypeCategoryEditViewModel` 狀態與索引安全問題
- **位置**：[TypeCategoryEditViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/category/TypeCategoryEditViewModel.kt#L34-L140)
- **問題**：`OnItemMove` 未檢查索引邊界可能拋出 `IndexOutOfBoundsException`；多個 `_state.update` 內部讀取舊的 `state.value` 而非 lambda 參數 `it`；`OnSaveClick` 後未更新比較基準導致按返回又多寫一次 DB（且透過 JSON 字串比對物件相等而非直接用 `data class` `!=`）。

### 5. `BackupViewModel` 缺少防重入狀態與例外捕捉
- **位置**：[BackupViewModel.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/backup/BackupViewModel.kt#L55-L79)、[BackupState.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/backup/BackupState.kt#L3-L5)
- **問題**：已定義的 `BackupState(isProgressing)` 完全沒使用，連續點擊備份／匯入會同時啟動多個協程；也沒有 `try/catch` 捕捉 FileKit / CSV 解析例外。

---

## P2：資料庫（Room / DataStore）與效能優化

### 1. Room 缺少索引、全表掃描與非原子操作
- **缺少 SQLite 索引**（[1.json](../core/data/schemas/core.data.database.MoneyManagerDatabase/1.json)）：
  - `expenses` 缺少 `timestamp`、`(categoryId, timestamp)` 與 `typeId` 索引。
  - `spending_limits` 缺少 `(year, month)` **唯一索引**，目前只靠 Kotlin 去重，直接 `insert()` 可能寫入重複月份資料導致 `LIMIT 1` 結果不確定。
  - `types` 缺少 `order` 與 `typeIdTimestamp` 索引。
  - 建議在 Room v2 Migration 補齊索引並清理可能重複的 `(year, month)` 列。
- **全表撈進記憶體再過濾**：
  - [ExpenseDao.kt](../core/data/src/commonMain/kotlin/core/data/database/dao/ExpenseDao.kt#L18-L19) + [ExpenseRepositoryImpl.kt](../core/data/src/commonMain/kotlin/core/data/repository/ExpenseRepositoryImpl.kt#L27-L33)：每次表變動都把全部歷史消費撈進記憶體再 `.distinctBy { it.description }.take(8)`，應改用 SQL `ROW_NUMBER() OVER (PARTITION BY description ORDER BY timestamp DESC)` + `LIMIT 8`。
  - [AnalyticsRepositoryImpl.kt](../feature/analytics/data/src/commonMain/kotlin/feature/analytics/data/AnalyticsRepositoryImpl.kt#L12-L14)：撈取整張 `expenses` 表再在 Kotlin 過濾日期與 `!isIncome`，應改由 DAO SQL 查詢。
- **非原子刪除與過度重寫**：
  - 刪除分類群組（[TypeViewModel.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/TypeViewModel.kt#L80-L88)）逐筆 `forEach { expenseRepository.delete(it) }`，應改為單一 `@Transaction` + `DELETE FROM expenses WHERE typeId = :typeId`。
  - [TypeRepositoryImpl.kt](../core/data/src/commonMain/kotlin/core/data/repository/TypeRepositoryImpl.kt#L47-L66)：`restore()` 把未異動的既有分類也全部刪除重插，且用 `(db + restore).distinct()` 合併會導致改名／換順序的子分類重複出現（應改 `distinctBy { it.id }` 且只寫入有變更的群組）。
- **巢狀迴圈 O(N×M)**：[HomeRepositoryImpl.kt](../feature/home/data/src/commonMain/kotlin/feature/home/data/repository/HomeRepositoryImpl.kt#L28-L39) 與 [ChartRepositoryImpl.kt](../feature/chart/data/src/commonMain/kotlin/feature/chart/data/repository/ChartRepositoryImpl.kt#L28-L40) 可改用 `associateBy` / `groupBy` 降為 O(N+M)。

### 2. DataStore 容錯與 iOS 儲存路徑
- **位置**：[DataStoreKeySettings.kt](../core/data/src/commonMain/kotlin/core/data/DataStoreKeySettings.kt#L22-L56)、[DataStoreFactory.ios.kt](../core/data/src/iosMain/kotlin/core/data/datastore/DataStoreFactory.ios.kt#L20-L29)、[DatabaseFactory.ios.kt](../core/data/src/iosMain/kotlin/core/data/database/DatabaseFactory.ios.kt#L20-L27)
- **建議**：
  - 為 DataStore 加上 `ReplaceFileCorruptionHandler` 與 `.catch { if (it is IOException) emit(emptyPreferences()) else throw it }`，避免檔案損毀時 App 啟動就閃退。
  - 所有 `observe*()` 加上 `.distinctUntilChanged()`，避免修改任一設定值觸發所有無關訂閱者重組。
  - iOS 端將內部資料庫與 DataStore 路徑改用 `NSApplicationSupportDirectory`（搭配 `create = true`），避免 `create = false` 回傳 `null` 閃退或暴露在使用者 Documents。

### 3. Compose 渲染與重組效能
- **`LineChart` 在 `Canvas` 繪製階段修改 Compose State**（[LineChart.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/components/LineChart.kt#L69-L71)、[L138](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/components/LineChart.kt#L138)、[L238-L297](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/components/LineChart.kt#L238-L297)）：每幀繪製都修改 `drawPoints`/`xLabelWidth` 狀態並重跑 `measurer.measure`、重建 `Path`/`PathMeasure`/`PathEffect`，同時觸發 `pointerInput` 重啟。應改用 `drawWithCache` + 非 snapshot ref。
- **動畫值在 Composition 階段讀取**：
  - [AnalyticsScreen.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/AnalyticsScreen.kt#L273)（`expenseLineChartProgress.value`，且 `LaunchedEffect(state)` 會在點選資料點時誤觸重播）、[BudgetRingHeroCard.kt](../core/designsystem/src/commonMain/kotlin/core/presentation/components/BudgetRingHeroCard.kt#L131)、[ChartLayout.kt](../feature/chart/presentation/src/commonMain/kotlin/feature/chart/presentation/components/ChartLayout.kt#L136-L141) 皆於組合階段讀取動畫值導致每幀整塊重組。應改傳 `() -> Float` lambda 延遲到 `Canvas` draw 階段讀取。
- **不穩定的 UI / Domain Model 與缺少 Stability Config**：
  - [Category.kt](../core/domain/src/commonMain/kotlin/core/domain/model/Category.kt#L7-L12) 與 [CategoryUi.kt](../core/presentation/src/commonMain/kotlin/core/presentation/model/CategoryUi.kt#L10-L13) 使用 `var` 欄位（且 `CategoryUi` 內含隨機 `uuid` 破壞 `equals`）；[UiText.kt](../core/presentation/src/commonMain/kotlin/core/presentation/UiText.kt#L9-L12) `StringResourceId` 持有 `Array<Any>` 且非 `data class`。
  - [AppTypography.kt](../core/designsystem/src/commonMain/kotlin/core/ui/AppTypography.kt#L20-L52) 每次 `AppTheme` 重組都重新配置 `FontFamily` 與 `Typography`，應以 `remember` 快取。
  - [ObserveAsEvents.kt](../core/presentation/src/commonMain/kotlin/core/presentation/ObserveAsEvents.kt#L20-L25) 應使用 `rememberUpdatedState(onEvent)` 並把 `events` 加入 `LaunchedEffect` key。
- **Lazy 列表虛擬化失效**：
  - [TypesScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/TypesScreen.kt#L145-L235) 把整組列表塞在單一 `item { forEachIndexed }` 裡；[DetailScreen.kt](../feature/chart/presentation/src/commonMain/kotlin/feature/chart/presentation/chartdetail/DetailScreen.kt#L159-L173) 用 `Column.verticalScroll` 展開全部明細；[AddScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/AddScreen.kt#L538) 把 `index` 編進 `key` 中。
- **`DateConverter` 與 `Formatter` 細節**：
  - [DateConverter.kt](../core/domain/src/commonMain/kotlin/core/presentation/date/DateConverter.kt#L26-L68) 的 `getNowDateTimestamp()` 與 `getMonthStartAndEndTime()` 在日光節約時間（DST）切換日會偏移 1 小時；建議改用 `Clock.System.now().toEpochMilliseconds()` 與半開區間 `[startOfMonth.atStartOfDayIn(tz), startOfNextMonth.atStartOfDayIn(tz))`。
  - [AnalyticsViewModel.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/AnalyticsViewModel.kt#L58) 先將 `Long` 金額轉成 `Float` 再轉回 `Long` 加總，超過 `16,777,216` 會遺失精度。

---

## P3：UI 體驗、無障礙、多語系、建置與程式清理

### 1. Android Release 建置安全與體積優化
- **開啟 R8 縮減與移除 Release 工具套件**：
  - [AndroidApplicationConventionPlugin.kt](../build-logic/convention/src/main/kotlin/AndroidApplicationConventionPlugin.kt#L30-L34) 目前 `isMinifyEnabled = false` 且沒有 `proguard-rules.pro`。
  - [CmpApplicationConventionPlugin.kt](../build-logic/convention/src/main/kotlin/CmpApplicationConventionPlugin.kt#L54) 與 [CmpLibraryConventionPlugin.kt](../build-logic/convention/src/main/kotlin/CmpLibraryConventionPlugin.kt#L28) 用 `androidMainImplementation` 引入了 `androidx-compose-ui-tooling`，導致 Debug Preview 工具被打包進 Release APK。
- **權限與平板設定不一致**（[AndroidManifest.xml](../androidApp/src/main/AndroidManifest.xml#L4-L16)）：
  - App 為純離線架構，卻宣告了未使用的 `INTERNET` 與 `ACCESS_NETWORK_STATE`。
  - Manifest 宣告 `android:xlargeScreens="false"`、`largestWidthLimitDp="600"` 禁止平板，但 [App.kt](../composeApp/src/commonMain/kotlin/app/presentation/App.kt#L80-L175) 卻引入 `material3-windowsizeclass` 實作平板 `NavigationRail`。
- **App Insets 與深淺色閃爍**：
  - [App.kt](../composeApp/src/commonMain/kotlin/app/presentation/App.kt#L88-L89) 同時鏈接 `.systemBarsPadding().navigationBarsPadding()` 造成底部雙重間距，且 [AppViewModel.kt](../composeApp/src/commonMain/kotlin/app/presentation/AppViewModel.kt#L16-L24) 初始 `isDarkMode = false` 導致深色模式冷啟動白閃；[MainActivity.kt](../androidApp/src/main/kotlin/com/lihan/moneymanager/MainActivity.kt#L21-L22) 未同步設定 `isAppearanceLightNavigationBars`。

### 2. UI 體驗與無障礙（Accessibility）
- **初期 `"0-00"` 閃爍**：`HomeState`、`ChartState`、`AnalyticsState` 年月初始為空字串，首幀載入前 `DatePicker` 會顯示 `"0-00"`，應以當下年月作為初始值。
- **`AnalyticsScreen` 寫死 10 倍螢幕寬度**：[AnalyticsScreen.kt](../feature/analytics/presentation/src/commonMain/kotlin/feature/analytics/presentation/AnalyticsScreen.kt#L267-L270) 的 `LineChart` 固定 `.width((getScreenWidth().value * 10).dp)`，資料少時會拉出九個螢幕的空白，應依 `dataPoints.size` 動態計算寬度。
- **觸控目標過小（< 48dp）與語意標籤**：
  - [DatePicker.kt](../core/designsystem/src/commonMain/kotlin/core/presentation/components/DatePicker.kt#L67-L95) 左右按鈕被縮成 `36.dp`；[CategoryIconTile.kt](../core/designsystem/src/commonMain/kotlin/core/presentation/components/CategoryIconTile.kt#L90-L98) 刪除徽章僅 `20.dp`；[ColorPickerDialog.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/components/ColorPickerDialog.kt#L187-L201) 色塊僅 `28.dp`。
  - [TypesScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/TypesScreen.kt#L124-L129) 新增群組按鈕的 `contentDescription` 誤用成 `cd_add_expense`；[TypeCategoryEditScreen.kt](../feature/home/presentation/src/commonMain/kotlin/feature/home/presentation/add/type/category/TypeCategoryEditScreen.kt#L105-L139) 出現雙層巢狀 `Scaffold`。

### 3. 多語系（Localization）細節
- **檔名大小寫**：`values-zh/Strings.xml` 的 `S` 為大寫，應透過 `git mv` 改為小寫 `values-zh/strings.xml` 避免 Linux CI／工具相容問題。
- **語意與錯字修正**：
  - `analytics_daily_avg`：中文寫 `"日均 %1$s"`，但在 `3M`/`6M`/`1Y`/`ALL` 是以「月」為單位，建議統一改為 `"平均 %1$s"`（與英／日文一致）或拆分成日均／月均。
  - `values-zh/Strings.xml` 第 154、202 行混入簡體字 `轉賬`（應為 `轉帳`）。
  - `values/strings.xml` 多處英文缺少空白（如 `TotalExpense`、`SpendingLimits`、`DogFood`、`ElectricityBill`）及兩處誤用全形空白 `U+3000`（`Fast　Food`、`Hot　Coffee`）。
  - `DateFilter` 標籤 `"All"` 寫死英文未翻譯。

### 4. 重複程式碼、過時 Vendored 套件與無用依賴清理
- **自帶舊版拖曳套件**（`feature/home/presentation/reorderable/`）：拷貝自 2022 年已封存的 `composereorderable`，僅用於 `TypeCategoryEditScreen` 單一網格，包含 ~300 行未使用的 List 程式碼，且仍使用已棄用的 `forEachGesture` 與過時 `pointerInput(Unit)`。建議改用持續維護的 KMP 套件 `sh.calvin.reorderable:reorderable`。
- **1,300 行重複 `when` 分支**（[CategoryList.kt](../core/presentation/src/commonMain/kotlin/core/presentation/CategoryList.kt#L456-L1768)）：`getCategoryDescriptionById` 與 `getCategoryNameById` 重複寫了兩套 186 個分支，可精簡為單一 `Map<Long, StringResource>`。
- **大量未使用程式碼與依賴**：
  - 無用檔案／元件：`FileLogger.kt`、`DoubleExts.kt`、`DisplayDayString.kt`、`TypeUiEvent.kt`、`SpendingLimitsProgressBar.kt`、`ReceiptShape.kt`、`BuildKonfigConventionPlugin.kt`、`Color.kt` 內多個 legacy color extension。
  - [libs.versions.toml](../gradle/libs.versions.toml) 內未使用的依賴：`junit`、`jetbrainsKotlinJvm`、`koin-test`、`androidx-core-ktx`、`compose-charts`、`androidLibrary`、`konfigplugin` / `buildkonfig`、`core/designsystem` 多餘的 coroutines/datetime、`feature/analytics/presentation` 多餘的 `csv`。
  - **正式環境記錄敏感資料**：`BackupRepositoryImpl`、`HomeViewModel`、`AddViewModel`、`TypeViewModel` 透過 `AppLogger.d` 印出完整消費與預算資料，建議於 Release Build 關閉 Debug Log。

---

## 建議優化路線圖（分批執行）

- [ ] **Phase 1（必修）— 修復資料遺失與閃退 Bug**
  - Backup 匯出全量 + Transaction 原子還原、Expense 以 `id` 去重、`AnalyticsViewModel` 月底閃退、iOS `UUID`、`LineChart` 除零、`TypesScreen` 顏色 `0`、`CalculateLayout` 日期與時區、`MainActivity` Splash & `keepScreenOn`
- [ ] **Phase 2（核心重構）— 導航 ID 化與 DI 修復**
  - `TypeCategoryEditScreenRoot` 改 `koinViewModel`、修正 `HomePresentationModule` 參數、導航全面改傳 ID 移除 JSON `NavType`、升級統一 Koin 4.x、修正 `AddViewModel`/`EditExpenseViewModel` 狀態覆寫
- [ ] **Phase 3（效能與穩定度）— Room v2 索引、DataStore 容錯與 Compose 效能**
  - Room v2 補索引 + 唯一鍵 + SQL 聚合、DataStore 容錯與 `distinctUntilChanged`、`LineChart`/`BudgetRingHeroCard`/`ChartLayout` 延遲讀取與快取、修正 `Category`/`CategoryUi` 不可變性
- [ ] **Phase 4（體驗與清理）— Release 最佳化、UI／多語系與減重**
  - 開啟 R8 與移除 Release `ui-tooling`、修正雙重貨幣符號與 48dp 觸控區、`values-zh/strings.xml` 修正、替換 `reorderable`、精簡 `CategoryList` 與移除無用依賴
