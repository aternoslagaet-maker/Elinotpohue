# MEMORY.md — файл памяти проекта Elinotpohue

> Сверяться с этим файлом перед ответом. Обновлять/дублировать каждые ~3 ответа, даже если нового ничего нет.

## Проект
- Minecraft Fabric **клиентский** мод «Elinotpohue» для MC **1.21.11** (yarn-мэппинги).
- Репозиторий: `github.com/aternoslagaet-maker/Elinotpohue` (GitHub App подключён).
- Рабочая ветка: `vibe/server-pack-cache-523bf7`, PR #1 открыт (draft).
- Клон в песочнице: `/workspace/github__aternoslagaet-maker__Elinotpohue`.

## Окружение / сборка
- JDK 21: `~/jdk21`.
- **Сборка**: `export JAVA_HOME=~/jdk21; export PATH=~/jdk21/bin:~/bin:$PATH` → `gradle -q build` (Gradle 9.5.1 + fabric-loom **1.17.21** в build.gradle). Loom <1.17 НЕ работает: вложенный playerrelay jar собран Loom 1.17.21 (маркер версии). Gradle 8.14.3 не работает с loom 1.17. Если дистрибутивы пропали — gradle-9.5.1-bin.zip + JDK21 (adoptium tarball).
- Jar результата: `build/libs/elinotpohue-<version>.jar`.
- Merged MC jar (yarn) для javap: `/home/appuser/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged/1.21.11-net.fabricmc.yarn.1_21_11.1.21.11+build.6-v2/minecraft-merged-...jar` (восстанавливается первой сборкой).
- Сборка Player-Relay: клон в `/tmp/player-relay` (github.com/HintSystem/Player-Relay), собирать его собственным wrapper'ом: `cd /tmp/player-relay && ./gradlew -q build --no-daemon` (нужен Gradle 9.5.1, jar в `build/libs/playerrelay-1.5.1+1.21.11.jar`).
- Player-Relay встроен в наш мод как nested jar: `src/main/resources/META-INF/jars/playerrelay-1.5.1+1.21.11.jar` + `"jars"` в fabric.mod.json; добавлен depends `yet_another_config_lib_v3 >=3.8.1` (у пользователя установлен). Патчи и процедура пересборки: `player-relay-patches/README.md` (ElinotpohueBridge + фикс NPE PaperDollRenderer + modmenu-parent). Наш compileOnly: `modCompileOnly files(...)` на этот же jar в build.gradle.

## Версионирование
- Схема: 1.0 → 1.1 → … → 1.10 → 2.0. Текущая: **1.1.0** (`gradle.properties: mod_version`).
- Повышать при каждом релизе.

## Предпочтения пользователя
- Все ответы — на русском.
- Цикл доставки: Merge PR → Ctrl+T (терминал) → `gradle build` → заменить jar в инстансе (PolyMC, `.minecraft`).
- **TPS-метр — это ДРУГОЙ мод.** 20 TPS = идеал; НЕ винить сервер из-за 20 TPS на скрине.
- Пользователь сразу удалил just-enough-keybinds (краш KeyBindsScreen больше не актуален).
- Файл памяти MEMORY.md ведётся в корне репо, дублируется каждые ~3 ответа.

## Важные факты по коду
- Кэш серверного РП: `ServerPackCache`, `PackUpdater`, `CachedPackManager`; кэш-hit логируется как «CACHE HIT: serving pack …». Ручная проверка обновления сбрасывает кэш-байпас (cache busting); битый кэш чинится при ручной проверке.
- Проверка целостности РП: PNG валидируются (bad PNG → перекачка/починка кэша), не только версия/хэш.
- Размеры предметов: `ItemSizes`; ключи `R|fp`, `L|fp` — рука-специфичные; **простые ключи применяются только к основной руке** (размер правой руки не течёт в левую).
- Перетаскивание руки: `ModConfig.heldItemOffsets` (Map<String, List<Double>> x,y,z), `ItemSizes.heldOffset()`, применяется в `HeldItemRendererMixin` ТОЛЬКО при `renderMode.isFirstPerson()`; UI — тумблер «Перетаскивание» в `SizeScreen` + `mouseDragged(Click, deltaX, deltaY)` (X зеркалится для `L|`).
- Хаб инвентарей друзей: `FriendsInvHud` (авто-обновление из RelayState, без команд), настройки в `RelayScreen` («Реле инвентарей...»): friendsInvHub / friendsInvOpacity / friendsInvScale / friendsInvStats (строка хп/голод/уровень — по умолчанию выкл; 3D-модель не рисуется). Рисуется в цепочке HUD под хабом легов (LegsHud.render теперь возвращает nextY).
- **Данные для хаба идут из nested Player Relay**: `RelayBridge.tick()` (END_CLIENT_TICK, раз в секунду) → `dev.hintsystem.playerrelay.ElinotpohueBridge.listedPlayers()` заполняет RelayState, инвентари запрашиваются round-robin раз в 4с (`ElinotpohueBridge.requestInventory`). Свой P2P (RelayManager) тоже пишет в RelayState. Пользователь подключается через playerrelay — наш P2P вторичен.
- Реле: RelayState.inv — 0-8 хотбар, 9-35 основной, 36-39 броня, 40 вторая рука; echest 27. STALE_MS 15с.
- Thread API: `PackUpdater.send()` оборачивает `sendMessage` в `mc.execute()` — НЕ звать рендер-системы с ForkJoinPool (краш «Rendersystem called from wrong thread»). send() package-visible.
- Экраны: `mouseClicked(Click click, boolean doubled)`, `mouseDragged(Click click, double deltaX, double deltaY)` (1.21.11).
- Скин-чейнджер: по UUID, локально (не через РП). 3D-превью редактора связано с ним. PNG-выбор: поле имени файла (SkinChangerScreen.pngField) + папка `.minecraft/config/elinotpohue/skins/` (SkinChanger.skinsDir()); JFileChooser убран (HeadlessException).
- Спуфф компонентов предмета: `ItemSpoof` — «Запомнить предмет (в руке)» сериализует стек в `ModConfig.spoofSampleSnbt` (шаблон компонентов) и включает `config.itemSpoof=true`. «Заменить предмет (в руке)» (applyToHeld) ЗАПОМИНАЕТ конкретный предмет (его состояние ДО применения) в `ModConfig.spoofTargetSnbt` (список SNBT, до 16 шт.) и переносит компоненты шаблона. tick() в END_CLIENT_TICK восстанавливает компоненты ТОЛЬКО на закреплённых стаках: стак считается закреплённым, если его компоненты совпадают с записанным целевым SNBT (серверный resync возвращает стак к "до-применению" состоянию). НЕ красит все предметы одного типа (это был баг — исправлен a1709e6). Ограничение: одинаковые "пустые" стаки неотличимы клиентски — покрасятся все. ПЕРЕТАСКИВАНИЕ: стак при drag лежит в `player.currentScreenHandler.getCursorStack()` — tick накрывает и его. Парсинг шаблона и целей ретраится на каждый заход в мир (ItemSpoof.onWorldJoin() в ClientPlayConnectionEvents.JOIN). Привязка показывается в SkinChangerScreen («Привязка скина: ... закреплено: N»). yarn: `StringNbtReader.readCompound(String)` (НЕ parse).
- **Урок**: `enemyGlowDistance`/`droppedGlowDistance` = 0 означает «всегда»; НИКОГДА не оборачивать в Math.max(8, dist) — это ломало режим «всегда» (игроки не светились). Проверка: `if (maxDistance > 0 && distSq > maxDistance²) return 0`.
- Миксины: `src/main/resources/elinotpohue.mixins.json`.
- Мод-ид: `elinotpohue`, entrypoints `org.example.ronin.ElinotpohueMod` / `client.ElinotpohueClient`.
- Player Relay: исходники /tmp/player-relay (HintSystem/Player-Relay), фикс краша в PaperDollRenderer.tick (try/catch NPE); пересборка: `cd /tmp/player-relay && chmod +x gradlew && ./gradlew -q build --no-daemon`, затем modmenu-parent патч и копия jar в META-INF/jars/.

## Известный шум в логах (НЕ чинить, уже объяснено)
- `Ignoring player info update for unknown player` (UPDATE_GAME_MODE/DISPLAY_NAME) — сервер присылает обновления по игрокам вне tab-list (P2P/кеш сессии); это варны ванильного клиента, не ошибка мода.
- `Received passengers for unknown entity`, `Failed to retrieve profile key pair (401)` (не-лицензия), `Can't ping mc.splin.space` — не наши.
- Краш `EXCEPTION_ACCESS_VIOLATION ig11icd64.dll` — нативный краш Intel-драйвера; после фикса wrong-thread наблюдать.

## Уроки (не повторять)
- **AWT/Swing в Minecraft headless**: `JFileChooser`/`FileDialog`/`Desktop` бросают `java.awt.HeadlessException` → «Ошибка сохранения: java.awt.HeadlessException». Файловые диалоги нельзя использовать; импорт/экспорт PNG делает через поле имени файла в UI + папка `.minecraft/elinotpohue/png` (EditorCanvasScreen.pngField, pngFolder()).
- Nested jar (Player Relay) виден в Mod Menu как отдельный мод — по умолчанию это норма; сгруппирован под Elinotpohue через `"custom": {"modmenu": {"parent": "elinotpohue"}}` в fabric.mod.json ВНУТРИ вложенного jar (правится zip-ом в src/main/resources/META-INF/jars/). При ПЕРЕСБОРКЕ player-relay патч modmenu-parent надо накладывать заново (см. /tmp/player-relay, git-патч не сохраняется).
- **SodiumButton-дубли на одних координатах**: в SettingsScreen «Реле инвентарей...» и «Клавиши мода...» стояли на одной точке — клик уходил в первую кнопку. Всегда проверять, что координаты кнопок не пересекаются.
- **FakePlayer (paper doll) краш**: поза SITTING → isPassenger()==true без vehicle → ванильный Entity.baseTick (1.21.11) зовёт getVehicle().isRemoved() → NPE. В PaperDollRenderer.tick (player-relay) tick() обёрнут в try/catch NPE.
- Диагностика РП на входе: applyCachedPackForLogin пишет в чат «Применяю серверный пак из кэша (...)» или ошибку; при blockServerPacks=true ручная проверка предупреждает в чат. Если «пак не прогружается» — запросить latest.log у пользователя.

## История фиксов (кратко)
- b9de1a7: валидация битых PNG в оверлеях; починка битого кэша при ручной проверке; простые ключи размеров — только правая рука; чекерборд в редакторе; безопасный тумблер оверлея.
- 2617beb: хаб «Лег» (3x3 рецепты, позиция/масштаб/прозрачность); авто-рыбалка; скрытие своего поплавка.
- 71e3110: скин-чейнджер по UUID; изометрическое превью; 3D-превью в редакторе + экспорт PNG; xray-подсветка блоков уведомлений; фикс дельта-оверлея; cache-busting ручной проверки.
- Текущий (в работе): фикс «Rendersystem called from wrong thread» (mc.execute в PackUpdater.send); диагностика ошибки null при импорте/экспорте PNG; перетаскивание руки; Player-Relay nested; версия 1.1.0; MEMORY.md.
- 8e112d5: прогноз брони — PlayerArmorLabelMixin привязывает render-state к entity через WeakHashMap в updateRenderState(@TAIL) (сравнение по displayName ломалось на §-кодах astrummc); ItemSpoof (спуфф компонентов) + кнопки в SkinChangerScreen; SkinChangerScreen без Swing (HeadlessException); SettingsScreen stealth-режим = только Проверить / Применить / «Скрытный режим: ВЫКЛЮЧИТЬ» / Готово.
- a7107ee: stealth-настройки = РОВНО 2 кнопки (Проверить/Применить), без кнопки выключения и Готово; выход из stealth — клавишей stealthKey (экран закрыть по Esc).
- Вкладки SettingsScreen теперь 4: «Паки» (список серверов + ТОЛЬКО Проверить/Применить), «Бой и мир», «Частицы», «Разное» (авто-обновления, дельта-оверлей, предпросмотр, запрет паков, очистка кэша, порядок, Леги/Хаб/Реле/Клавиши/Редактор, тумблер скрытного режима). Пользователь требовал: из первой группы убрать всё кроме 2 кнопок, остальное разложить, НИ ОДНА кнопка не теряется.
- Клавиши мода СКРЫТЫ из ванильного экрана «Управление → Назначение клавиш» ВСЕГДА (не только в stealth): ControlsListWidgetMixin @Redirect на ArrayUtils.clone в конструкторе → Stealth.filterVisibleKeys убирает все binding с префиксом key.elinotpohue. Изменён с безусловного вызова фильтра (раньше только при active()). Переназначение клавиш мода — только через наш KeysScreen («Клавиши мода...» во вкладке «Разное»).
- **ВАЖНО (урок)**: filterVisibleKeys ДОЛЖЕН возвращать KeyBinding[] (типизированный массив), не Object[] — ванильный код после @Redirect делает checkcast на KeyBinding[], Object[] даёт ClassCastException при открытии «Назначение клавиш» (краш был, исправлен в 05f5536). Gradle wrapper поднят до 9.5.1 (loom 1.17.21 требует plugin api 9.5.0; у пользователя был 9.2.1).

## Открытые вопросы
- «Ошибка null» при скачивании/иморте PNG: РЕШЕНО — это был java.awt.HeadlessException от JFileChooser; заменено на поле пути + папку .minecraft/elinotpohue/png.
- «Вход висит 10+ минут после долгого перерыва (сессия сервера истекла)»: НАЙДЕНА И ИСПРАВЛЕНА причина a516d99 — ServerPackInterceptor.intercept возвращал true даже когда applyCachedPackForLogin упал (manager==null или файл кэша не найден) → пакет пакета съедался, статус APPLIED серверу не отправлялся, сервер ждал вечно. Теперь при неудаче возвращается false → ванилла сама обрабатывает пакет (prompt/скачивание). ПОДТВЕРЖДЕНО логом пользователя: Configuration finished за 2с, капча на 7й секунде. Если снова — нужны строки latest.log: «Login-phase cached apply failed».
- Спам в логе (Duplicate sprite, Missing texture references, Missing block model builtin/entity, Invalid path) — от серверного пака astrum (дубли спрайтов в атласах), НЕ наш баг. Подавляется LogNoiseFilter (log4j config filter, install() в onInitializeClient; best-effort, Filter.Result, reconfigure()). Дисконнект «Вы провалили проверку» = не пройдена капча бота на сервере, не мод.
- «РП не прогружается» при актуальном sha: путь применения при входе теперь пишет в чат, что делает; ждать от пользователя latest.log (строки «Применяю серверный пак из кэша», «Configuration finished», «Removing stale pack») и/или проверить настройку blockServerPacks.
- Фризы/низкий FPS в редакторе при зуме — частично (чекерборд/clipping), следить за новыми репортами.
- Капча бота не успевает за таймаутом (экран загрузки до кика): причина — при КАЖДОМ входе интерсептор заново addResourcePack + firePackChanged даже когда идентичный пак уже жив (запушен при старте) → полная пересборка ресурсов ~45-50с на слабом железе, сервер кикает через ~48с. Фикс: в applyCachedPackForLogin проверка isSamePackAlreadyLive (findEntry по packetId + accepted + sha1Hex файлов равны) → только reportAccepted/reportApplied, БЕЗ add/firePackChanged/onIncomingPush → нет reload. В mixin-пути (ServerResourcePackManagerMixin cache-hit) такая логика уже была (entry!=null → reportApplied). Проверять по логу: «Identical server pack ... already live ... skipping re-add and resource reload» и ОТСУТСТВИЕ «Reloading ResourceManager» при входе.
- **Reload-suppression v2 (14908bf + следующий коммит)**: javap доказал — ванильный ServerResourcePackLoader.reload() при КАЖДОМ вызове создаёт НОВЫЕ профили `server/%08X/<uuid>` (packIndex растёт → server/00000000→00000001) и БЕЗУСЛОВНО зовёт client.reloadResources(). Мод подавлял только при isStartup(). Теперь: CachedPackManager.loadedPackShas (path→sha1, кэш по size+mtime) пишется после реального reload (redirect цепляет thenRun), shouldSuppressServerPackReload() = startup || internalRemove || (loaded != null && current ⊆ loaded). Эффект: вход без reload (мгновенная капча), кик/дисконнект БЕЗ 45-сек reload на экране дисконнекта (это был «висящий экран после кика»), ре rejoins тоже без reload. MinecraftClientMixin (HEAD reloadResources) инвалидирует loadedPackShas при любом reload вне пачкового пути (F3+T, одиночка, экран паков). initWorldPack тоже инвалидирует.
- **LogNoiseFilter был сломан**: config.addFilter() + context.reconfigure() — reconfigure пересобирает конфиг из файла и ВЫБРАСЫВАЕТ фильтр (в логах пользователя спам продолжался при «Log noise filter installed»). Фикс: filter.start(), addFilter на Configuration + getRootLogger(), context.updateLoggers() (НЕ reconfigure).
- **ЗАГАДКА (не решена)**: в логах пользователя НИКОГДА нет ни одной строки путей интерсептора («CACHE HIT», «Login-phase pack update postponed», «Vanilla download finished», «Identical server pack») — неизвестно, каким путём пак применяется при входе (возможно, vanilla seeded downloads cache без hash-сопоставления, либо логи теряются). Новая архитектура подавления reload от интерсептора НЕ зависит — сверяется контент (sha) живых паков с загруженным. Если вход снова медленный — смотреть «Server pack reload suppressed» и «Reloading ResourceManager» при коннекте.
- **Фикс подавления v3 (после лога 18:02)**: лог показал — запись loadedPackShas заполнялась ТОЛЬКО в thenRun redirect'а при реальном reload через загрузчик; но на старте тот reload подавляется (startup) → запись навсегда null → при входе подавление не срабатывало → 50-сек фриз → кик. Фикс: MinecraftClientMixin теперь на RETURN reloadResources() оборачивает future в thenRun(recordLoadedPacks) — запись обновляется после КАЖДОГО reload ресурсов (стартовый ванилла-reload в т.ч.). Сравнение изменено с path→sha на SET sha1 (при входе ванилла создаёт новый путь server/00000001 — сравнение по путям ломалось). Новый лог при loaded==null: "Loaded server pack content unknown". Подтверждено логом: висящий экран после кика исчез (нет reload на disconnect), LogNoiseFilter работает (нет Duplicate sprite), капча приходит на 18:04:35 но фриз 18:04:28→18:05:16 её съедает.
