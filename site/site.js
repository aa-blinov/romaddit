(function () {
  "use strict";

  var STORAGE_KEY = "romaddit_lang";
  var RELEASE_CACHE_KEY = "romaddit_latest_release";
  var RELEASE_CACHE_TTL_MS = 10 * 60 * 1000;
  var LATEST_RELEASE_API = "https://api.github.com/repos/aa-blinov/romaddit/releases/latest";
  var RELEASE_BASE_URL = "https://github.com/aa-blinov/romaddit/releases/download";
  var VERSION_RE = /^\d+\.\d+\.\d+(?:[-+][A-Za-z0-9.]+)?$/;

  var translations = {
    en: {
      skip: "Skip to content",
      navAria: "Primary navigation",
      brandAria: "Romaddit home",
      navFeatures: "Features",
      navAll: "Full list",
      navBuilds: "Patch & Release",
      navInstall: "Install",
      navFaq: "FAQ",
      navDisclaimer: "Disclaimer",
      navDownload: "Get Patcher",
      navMenu: "Menu",
      navClose: "Close",
      langAria: "Language",
      iconAlt: "Romaddit app icon",
      heroTitle: "Take back control of Reddit.",
      heroLede: "Open-source native Android mod for Reddit without root or LSPatch. Cuts feed and comment ads, drops telemetry, hides recommended clutter, plays Redgifs with audio, saves media without watermarks, cleans share links, and unlocks 120+ Hz.",
      downloadPatcher: "Download Patcher",
      downloadPayload: "Download Payload",
      buildLocal: "How to patch & update",
      heroNote: "Self-signed open-source patcher and runtime, not affiliated with Reddit or Google. Modifying the app carries account risk, so use a secondary account.",
      viewSource: "Source on GitHub",
      showcaseTabsAria: "Preview screens",
      tabFeed: "Clean Feed",
      tabMenu: "Mod Menu",
      tabShare: "Clean Share",
      showcaseAlt: "Romaddit settings dialog inside Reddit",
      stageCapFeed: "Clean Feed without ads or clutter",
      stageCapMenu: "Native Romaddit menu inside Reddit",
      stageCapShare: "Clean links and watermark-free media",
      mockPostTitle: "Native DEX bytecode patching with automatic 64K overflow spilling",
      mockPostTitle2: "Promoted slots, surveys, and telemetry dropped locally",
      mockShare: "Share",
      mockFeedBadge: "Clean Feed active",
      mockShareHead: "Share link",
      mockBefore: "Before",
      mockAfter: "After",
      mockMediaTitle: "Watermark-free save",
      mockMediaDesc: "Saves and copies images without the bottom Reddit attribution bar.",
      mockShareBadge: "Shortlinks bypassed",
      featuresTitle: "What Romaddit changes",
      featuresSub: "Every tweak runs directly inside the Reddit APK as shrunk DEX bytecode, with no companion app, no Xposed framework, and no root required.",
      hl1Title: "Feed and comment ad removal",
      hl1Text: "Removes promoted posts from feeds, suppresses comment ad placeholders, and drops in-thread ad slots before rendering.",
      hl2Title: "Telemetry and tracker blocking",
      hl2Text: "Short-circuits EventKit, ad pixels, Firebase logging, Crashlytics, AppsFlyer, and Branch requests locally with a clean 200 OK JSON response so queues drain without retries.",
      hl3Title: "Clean feed and watermark-free media",
      hl3Text: "Hides suggested recommendation banners, surveys, contribution copilot cards, and guidance prompts. Downloads and copies images without attribution watermarks.",
      hl4Title: "Clean sharing and smooth upgrades",
      hl4Text: "Strips share tracking query parameters and bypasses /s/ shortlinks. Structural anchor resolution and a persistent release keystore keep Reddit base-APK updates seamless.",
      allTitle: "Complete list of capabilities",
      allSub: "All toggles and runtime guarantees included in Romaddit {version}, matched directly to RomadditPrefs.kt.",
      grpFeed: "Feed and Ads",
      grpPrivacy: "Privacy and Sharing",
      grpMedia: "Media and In-App Controls",
      grpArch: "Architecture and Upgrades",
      defOn: "On by default",
      fAdsT: "Remove Ads",
      fAdsD: "Filters promoted feed elements, suppresses comment ad placeholders, and blocks in-thread comment ad loads.",
      fRecT: "Hide Recommended",
      fRecD: "Drops feed entries carrying recommendation context cells or MetadataHeaderElement.isRecommended while keeping a non-empty page guard so For You never stalls.",
      fClutterT: "Hide Feed Clutter",
      fClutterD: "Removes feed surveys, contribution copilot cards, community guidance, and contributor inspiration prompts.",
      fTelemetryT: "Disable Telemetry",
      fTelemetryD: "Blocks Reddit EventKit, ad pixels, and third-party analytics endpoints on OkHttp via a zero-allocation singleton interceptor with a strict core API allowlist.",
      fShareT: "Clean Share Links",
      fShareD: "Strips share_id, rdt, ref, ref_source, ref_campaign, ref_share, p, correlation_id, sh, st, and utm_* parameters while preserving context, t, sort, q, and fragments.",
      fShortT: "Bypass /s/ Shortlinks",
      fShortD: "Returns canonical post URLs directly from the share link factory instead of wrapping them in opaque /s/ tracking redirects.",
      fWatermarkT: "Remove Watermarks",
      fWatermarkD: "Forces clean gallery downloads without Reddit attribution banners and skips watermarked clipboard copies.",
      fRedgifsT: "Redgifs Audio",
      fRedgifsD: "Resolves Redgifs HD/SD MP4 streams via the Redgifs v2 API inside ExoPlayer data sources so Redgifs videos play with native stereo sound.",
      fRefreshT: "120+ Hz Refresh Rate",
      fRefreshD: "Requests the highest matching Display.Mode, enables touch frame-rate boost on Android 14+, and blocks Media3 Surface.setFrameRate from dropping to 60 Hz during video autoplay.",
      fSettingsT: "In-App Settings Menu",
      fSettingsD: "Adds a floating Romaddit pill button inside Reddit User Settings plus an ADB broadcast trigger (dev.romaddit.mod.OPEN_SETTINGS).",
      fCountersT: "Live Session Counters",
      fCountersD: "Tracks ads removed, recommendations hidden, clutter dropped, telemetry blocked, watermarks stripped, and links cleaned right inside the dialog.",
      fEmailAuthT: "Email-Only Login",
      fEmailAuthD: "Hides broken Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds while keeping Email/Username and Magic Link login.",
      fBrowserLoginT: "Browser Login",
      fBrowserLoginD: "Opens Reddit web login inside an embedded WebView overlay and passes the authenticated session into the app without Play Integrity or API setup.",
      fNativeT: "Native DEX Bytecode Patch",
      fNativeD: "R8-shrunk payload injected straight into a new DEX file with zero Xposed/LSPatch runtime overhead and pure java.* hot paths immune to host kotlin-stdlib stripping.",
      fAnchorsT: "Dynamic Base-APK Upgrades",
      fAnchorsD: "23 structural anchors and dynamic symbol resolution stamp 15 HostSymbols at patch time with zero hardcoded obfuscated names.",
      fAlignT: "ART Profiles and 16 KiB Alignment",
      fAlignD: "Remaps P010 baseline.prof and M002 baseline.profm with a synthetic payload profile, aligns ZIP pages to 16 KiB, and signs with a persistent local keystore.",
      buildsTitle: "Release assets and local patching",
      buildsSub: "Romaddit distributes its open-source patcher and R8-shrunk payload without bundling Reddit's proprietary APK.",
      buildPatcherTag: "Recommended",
      buildPatcherDesc: "Standalone dexlib2 bytecode rewriter with structural anchor verification and dynamic HostSymbol resolution.",
      bp1: "Patches your own arm64-v8a Reddit APK or .apkm bundle",
      bp2: "Handles 64K DEX method overflow automatically",
      bp3: "Verifies every anchor before writing output DEX files",
      buildPayloadTag: "Runtime payload",
      buildPayloadDesc: "Shrunk Kotlin/JVM runtime injected directly into the host APK as an extra classesN.dex file.",
      br1: "Built with R8 and verified against SHA256SUMS",
      br2: "Zero external trackers, zero companion app required",
      br3: "Signed output uses your persistent local release key",
      installTitle: "Patch, install, and upgrade",
      step1Title: "Provide a base Reddit APK",
      step1Text: "Place an arm64-v8a Reddit APK or .apkm bundle inside work/. Never commit proprietary APKs or signing keys.",
      step1PatcherLink: "romaddit-patcher-{version}.zip",
      step1PayloadLink: "romaddit-payload-{version}.apk",
      step2Title: "Run the build script",
      step2Text: "The script merges splits, verifies anchors, builds the payload, rewrites DEX bytecode, aligns to 16 KiB, and signs with work/keystore/romaddit-release.p12.",
      step3Title: "Install or upgrade in place",
      step3Text: "Remove stock Reddit once before the first install. Tap the single standalone APK on your phone with no adb or root required; later updates reuse your local keystore to keep your login intact.",
      faqTitle: "FAQ",
      faqSub: "Practical answers about compatibility, upgrades, and known limits.",
      faq1Q: "Do I need root or LSPatch?",
      faq1A: "No. Romaddit patches DEX bytecode directly before installation and runs as a normal arm64-v8a Android app.",
      faq2Q: "Which Reddit version is verified?",
      faq2A: "Reddit 2026.49.0 (versionCode 2649050, arm64-v8a) is verified on Android 15. All 23 structural anchors resolve uniquely without hardcoded obfuscated names.",
      faq3Q: "How do Reddit base-APK updates work?",
      faq3A: "Drop the newer Reddit .apk or .apkm into work/ and rerun ./scripts/build-patched.sh. The patcher re-resolves anchors and signs with the same local keystore so adb install -r preserves your data.",
      faq4Q: "Why does Android show an unknown developer warning?",
      faq4A: "Your patched APK is self-signed outside Google Play. Keep your local keystore private and verify SHA-256 checksums for downloaded release archives.",
      faq5Q: "Does Romaddit collect any data?",
      faq5A: "No. Preferences stay in local SharedPreferences (romaddit_prefs) and telemetry blocking drops requests inside the Reddit process without contacting any maintainer server.",
      disclaimerTitle: "Disclaimer",
      disc1: "Independent, self-signed project, not affiliated with Reddit, Inc. or Google. Android's unknown developer warning is expected during installation.",
      disc2: "romaddit-patcher-{version}.zip and romaddit-payload-{version}.apk produce patched builds provided as-is without warranty. Modifying Reddit may violate its Terms of Service and risk a permanent ban, so use a secondary account.",
      footerProject: "Project links",
      footerGithub: "GitHub",
      footerReleases: "Releases",
      footerLicense: "License"
    },
    ru: {
      skip: "Перейти к содержанию",
      navAria: "Основная навигация",
      brandAria: "На главную Romaddit",
      navFeatures: "Возможности",
      navAll: "Полный список",
      navBuilds: "Патчер и релиз",
      navInstall: "Установка",
      navFaq: "Вопросы",
      navDisclaimer: "Дисклеймер",
      navDownload: "Скачать патчер",
      navMenu: "Меню",
      navClose: "Закрыть",
      langAria: "Язык",
      iconAlt: "Иконка приложения Romaddit",
      heroTitle: "Верни контроль над Reddit.",
      heroLede: "Открытый нативный Android-мод для Reddit без root и LSPatch. Убирает рекламу в ленте и комментариях, режет телеметрию, скрывает рекомендации, включает звук в Redgifs, сохраняет медиа без водяных знаков, чистит ссылки и держит 120+ Гц.",
      downloadPatcher: "Скачать патчер",
      downloadPayload: "Скачать payload",
      buildLocal: "Как пропатчить и обновить",
      heroNote: "Самоподписанный открытый патчер и рантайм, не связанный с Reddit или Google. Изменение приложения несет риск для аккаунта, лучше использовать запасной.",
      viewSource: "Код на GitHub",
      showcaseTabsAria: "Экраны предпросмотра",
      tabFeed: "Чистая лента",
      tabMenu: "Меню мода",
      tabShare: "Чистые ссылки",
      showcaseAlt: "Диалог настроек Romaddit внутри Reddit",
      stageCapFeed: "Чистая лента без рекламы и мусора",
      stageCapMenu: "Встроенное меню Romaddit внутри Reddit",
      stageCapShare: "Чистые ссылки и медиа без водяных знаков",
      mockPostTitle: "Нативный патч DEX-байткода с автоматическим переносом при лимите 64K",
      mockPostTitle2: "Промо-посты, опросы и телеметрия отсекаются локально",
      mockShare: "Поделиться",
      mockFeedBadge: "Чистая лента активна",
      mockShareHead: "Поделиться",
      mockBefore: "До",
      mockAfter: "После",
      mockMediaTitle: "Сохранение без водяного знака",
      mockMediaDesc: "Скачивает и копирует изображения без нижней плашки Reddit.",
      mockShareBadge: "Короткие ссылки обойдены",
      featuresTitle: "Что меняет Romaddit",
      featuresSub: "Все правки встраиваются прямо в APK Reddit как сжатый DEX-байткод. Без отдельного приложения, Xposed и root.",
      hl1Title: "Вырезание рекламы в ленте и комментариях",
      hl1Text: "Убирает промо-посты из ленты, подавляет заглушки рекламы в комментариях и отключает загрузку рекламных слотов внутри веток.",
      hl2Title: "Блокировка телеметрии и трекеров",
      hl2Text: "Локально отбрасывает запросы EventKit, пикселей, Firebase logging, Crashlytics, AppsFlyer и Branch с чистым ответом 200 OK JSON, чтобы очереди очищались без ретраев.",
      hl3Title: "Чистая лента и медиа без водяных знаков",
      hl3Text: "Скрывает рекомендованные карточки, опросы, блоки contribution copilot и подсказки сообществ. Скачивает и копирует фото без полосы атрибуции.",
      hl4Title: "Чистые ссылки и простые обновления",
      hl4Text: "Вырезает параметры отслеживания и обходит короткие ссылки /s/. Структурный поиск якорей и постоянный ключ подписи сохраняют данные при обновлении базы Reddit.",
      allTitle: "Полный список возможностей",
      allSub: "Все переключатели и гарантии рантайма Romaddit {version} в точном соответствии с RomadditPrefs.kt.",
      grpFeed: "Лента и реклама",
      grpPrivacy: "Приватность и ссылки",
      grpMedia: "Медиа и меню внутри",
      grpArch: "Архитектура и обновления",
      defOn: "Включено сразу",
      fAdsT: "Remove Ads",
      fAdsD: "Фильтрует рекламные элементы в ленте, подавляет заглушки рекламы в комментариях и блокирует загрузку рекламных блоков внутри веток.",
      fRecT: "Hide Recommended",
      fRecD: "Скрывает посты с ячейками рекомендаций и флагом MetadataHeaderElement.isRecommended, оставляя защиту от пустой страницы, чтобы For You не зависал.",
      fClutterT: "Hide Feed Clutter",
      fClutterD: "Убирает опросы в ленте, карточки contribution copilot, community guidance и подсказки авторам.",
      fTelemetryT: "Disable Telemetry",
      fTelemetryD: "Блокирует EventKit, рекламные пиксели и стороннюю аналитику в OkHttp через синглтон-интерцептор с жестким белым списком основных API.",
      fShareT: "Clean Share Links",
      fShareD: "Удаляет share_id, rdt, ref, ref_source, ref_campaign, ref_share, p, correlation_id, sh, st и utm_*, сохраняя context, t, sort, q и якоря.",
      fShortT: "Обход коротких ссылок /s/",
      fShortD: "Возвращает канонический адрес поста прямо из фабрики ссылок вместо непрозрачного редиректа /s/.",
      fWatermarkT: "Remove Watermarks",
      fWatermarkD: "Включает чистое сохранение в галерею без баннера Reddit и пропускает копирование с водяным знаком.",
      fRedgifsT: "Redgifs Audio",
      fRedgifsD: "Резолвит HD/SD MP4 потоки через Redgifs v2 API прямо в data source плеера, чтобы видео Redgifs играли со штатным стереозвуком.",
      fRefreshT: "120+ Hz Refresh Rate",
      fRefreshD: "Запрашивает максимальный Display.Mode, включает ускорение при касании на Android 14+ и блокирует сброс герцовки Media3 Surface.setFrameRate до 60 Гц при автовоспроизведении видео.",
      fSettingsT: "Меню настроек внутри приложения",
      fSettingsD: "Добавляет плавающую кнопку Romaddit в настройках пользователя Reddit и триггер через ADB (dev.romaddit.mod.OPEN_SETTINGS).",
      fCountersT: "Счетчики за сессию",
      fCountersD: "Показывает прямо в диалоге, сколько скрыто рекламы, рекомендаций, мусора, телеметрии, водяных знаков и очищено ссылок.",
      fEmailAuthT: "Email-Only Login",
      fEmailAuthD: "Скрывает неработающие кнопки входа через Google, телефон, Apple и Passkey на самоподписанных сборках, оставляя только Email/Username и Magic Link.",
      fBrowserLoginT: "Browser Login",
      fBrowserLoginD: "Открывает обычный веб-вход Reddit внутри встроенного WebView и передает полученную сессию в приложение без Play Integrity и настройки API.",
      fNativeT: "Нативный патч DEX-байткода",
      fNativeD: "Сжатый R8 рантайм встраивается в отдельный DEX-файл без Xposed/LSPatch и использует только java.* на горячих путях, не завися от урезанного kotlin-stdlib хоста.",
      fAnchorsT: "Динамическое обновление базы APK",
      fAnchorsD: "23 структурных якоря и автопоиск символов записывают 15 HostSymbols при патчинге без захардкоженных обфусцированных имен.",
      fAlignT: "ART-профили и выравнивание 16 КиБ",
      fAlignD: "Переносит P010 baseline.prof и M002 baseline.profm с профилем payload, выравнивает ZIP по 16 КиБ и подписывает постоянным локальным ключом.",
      buildsTitle: "Файлы релиза и локальный патчинг",
      buildsSub: "Romaddit публикует открытый патчер и сжатый R8 рантайм без распространения чужого APK Reddit.",
      buildPatcherTag: "Рекомендуется",
      buildPatcherDesc: "Автономный патчер на dexlib2 со структурной проверкой якорей и динамическим поиском HostSymbols.",
      bp1: "Патчит твой arm64-v8a APK или бандл .apkm Reddit",
      bp2: "Сам переносит классы при переполнении лимита 64K методов DEX",
      bp3: "Проверяет каждый якорь до записи итоговых DEX-файлов",
      buildPayloadTag: "Рантайм payload",
      buildPayloadDesc: "Компактный Kotlin/JVM-рантайм, который встраивается в хост-APK как отдельный classesN.dex.",
      br1: "Собирается с R8 и проверяется по SHA256SUMS",
      br2: "Ноль сторонних трекеров и без отдельного приложения",
      br3: "Итоговая сборка подписывается твоим постоянным ключом",
      installTitle: "Патчинг, установка и обновление",
      step1Title: "Подготовь базовый APK Reddit",
      step1Text: "Положи arm64-v8a APK или бандл .apkm Reddit в папку work/. Никогда не коммить чужие APK и ключи подписи.",
      step1PatcherLink: "romaddit-patcher-{version}.zip",
      step1PayloadLink: "romaddit-payload-{version}.apk",
      step2Title: "Запусти скрипт сборки",
      step2Text: "Скрипт объединит сплиты, проверит якоря, соберет payload, пропатчит DEX, выровняет по 16 КиБ и подпишет ключом work/keystore/romaddit-release.p12.",
      step3Title: "Установи или обнови поверх",
      step3Text: "Перед первой установкой один раз удали обычный Reddit. Дальше ставь один готовый APK прямо с телефона без adb и root; обновления с тем же ключом сохраняют вход.",
      faqTitle: "Частые вопросы",
      faqSub: "Короткие ответы про совместимость, обновления и ограничения.",
      faq1Q: "Нужен ли root или LSPatch?",
      faq1A: "Нет. Romaddit переписывает DEX-байткод до установки и работает как обычное приложение Android arm64-v8a.",
      faq2Q: "Какая версия Reddit проверена?",
      faq2A: "Reddit 2026.49.0 (versionCode 2649050, arm64-v8a) проверен на Android 15. Все 23 структурных якоря находятся однозначно без жестко прописанных обфусцированных имен.",
      faq3Q: "Как обновлять базовый APK Reddit?",
      faq3A: "Положи новый .apk или .apkm Reddit в work/ и снова запусти ./scripts/build-patched.sh. Патчер заново найдет якоря и подпишет тем же ключом, чтобы adb install -r сохранил данные.",
      faq4Q: "Почему Android предупреждает о неизвестном разработчике?",
      faq4A: "Собранный APK самоподписан вне Google Play. Храни локальный ключ в секрете и проверяй контрольные суммы SHA-256 для скачанных архивов релиза.",
      faq5Q: "Собирает ли Romaddit какие-нибудь данные?",
      faq5A: "Нет. Настройки лежат локально в SharedPreferences (romaddit_prefs), а блокировка телеметрии отбрасывает запросы внутри процесса Reddit без внешних серверов.",
      disclaimerTitle: "Дисклеймер",
      disc1: "Независимый самоподписанный проект, не связанный с Reddit, Inc. или Google. Предупреждение Android о неизвестном разработчике нормально при установке.",
      disc2: "romaddit-patcher-{version}.zip и romaddit-payload-{version}.apk создают пропатченные сборки «как есть» без гарантий. Изменение Reddit может нарушать Условия использования и привести к блокировке аккаунта, поэтому лучше заходить с запасного.",
      footerProject: "Ссылки проекта",
      footerGithub: "GitHub",
      footerReleases: "Релизы",
      footerLicense: "Лицензия"
    }
  };

  function normalizeLang(value) {
    return value && String(value).toLowerCase().indexOf("ru") === 0 ? "ru" : "en";
  }

  function initialLang() {
    try {
      var params = new URLSearchParams(window.location.search);
      var query = params.get("lang");
      if (query === "ru" || query === "en") {
        return query;
      }
    } catch (e) {
      // Ignore environments without URLSearchParams.
    }
    try {
      var saved = window.localStorage ? localStorage.getItem(STORAGE_KEY) : null;
      if (saved === "ru" || saved === "en") {
        return saved;
      }
    } catch (e) {
      // Ignore storage access errors.
    }
    var languages = navigator.languages && navigator.languages.length
      ? navigator.languages
      : [navigator.language || "en"];
    for (var i = 0; i < languages.length; i += 1) {
      if (String(languages[i]).toLowerCase().indexOf("ru") === 0) {
        return "ru";
      }
    }
    return "en";
  }

  var currentLang = initialLang();
  var currentVersion = document.documentElement.getAttribute("data-version") || "0.1.0";

  function formatTemplate(text) {
    return String(text).replace(/\{version\}/g, currentVersion);
  }

  function translation(key) {
    var dict = translations[currentLang] || translations.en;
    var raw = Object.prototype.hasOwnProperty.call(dict, key) ? dict[key] : key;
    return formatTemplate(raw);
  }

  function applyVersion(version) {
    var clean = String(version || "").trim().replace(/^v/i, "");
    if (!VERSION_RE.test(clean)) {
      return;
    }
    currentVersion = clean;
    document.documentElement.setAttribute("data-version", clean);

    var patcherFile = "romaddit-patcher-" + clean + ".zip";
    var payloadFile = "romaddit-payload-" + clean + ".apk";
    var patcherUrl = RELEASE_BASE_URL + "/v" + clean + "/" + patcherFile;
    var payloadUrl = RELEASE_BASE_URL + "/v" + clean + "/" + payloadFile;

    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="patcher"]'), function (link) {
      link.setAttribute("href", patcherUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="payload"]'), function (link) {
      link.setAttribute("href", payloadUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('[data-release-filename="patcher"]'), function (node) {
      node.textContent = patcherFile;
    });
    Array.prototype.forEach.call(document.querySelectorAll('[data-release-filename="payload"]'), function (node) {
      node.textContent = payloadFile;
    });
    Array.prototype.forEach.call(document.querySelectorAll("[data-version-label]"), function (node) {
      node.textContent = "v" + clean;
    });

    applyLanguage(currentLang, false);
  }

  function applyLanguage(lang, persist) {
    currentLang = normalizeLang(lang);
    var dict = translations[currentLang] || translations.en;
    var root = document.documentElement;
    root.lang = currentLang;

    if (persist) {
      try {
        if (window.localStorage) {
          localStorage.setItem(STORAGE_KEY, currentLang);
        }
      } catch (e) {
        // Ignore storage write errors.
      }
    }

    Array.prototype.forEach.call(document.querySelectorAll("[data-i18n]"), function (node) {
      var key = node.getAttribute("data-i18n");
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        node.textContent = formatTemplate(dict[key]);
      }
    });

    Array.prototype.forEach.call(document.querySelectorAll("[data-i18n-alt]"), function (node) {
      var key = node.getAttribute("data-i18n-alt");
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        node.setAttribute("alt", formatTemplate(dict[key]));
      }
    });

    Array.prototype.forEach.call(document.querySelectorAll("[data-i18n-aria-label]"), function (node) {
      var key = node.getAttribute("data-i18n-aria-label");
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        node.setAttribute("aria-label", formatTemplate(dict[key]));
      }
    });

    Array.prototype.forEach.call(document.querySelectorAll("[data-lang-btn]"), function (btn) {
      var active = btn.getAttribute("data-lang-btn") === currentLang;
      btn.setAttribute("aria-pressed", active ? "true" : "false");
    });

    var navToggle = document.querySelector("[data-nav-toggle]");
    if (navToggle) {
      var label = navToggle.querySelector(".nav-toggle-label");
      var isOpen = navToggle.getAttribute("aria-expanded") === "true";
      if (label) {
        label.textContent = translation(isOpen ? "navClose" : "navMenu");
      }
    }

    document.title = currentLang === "ru"
      ? "Romaddit, открытый Android-мод для Reddit"
      : "Romaddit, an open-source Android mod for Reddit";

    var meta = document.querySelector('meta[name="description"]');
    if (meta) {
      meta.setAttribute("content", currentLang === "ru"
        ? "Открытый нативный Android-мод для Reddit без root. Убирает рекламу в ленте и комментариях, блокирует телеметрию, скрывает рекомендации, сохраняет медиа без водяных знаков и чистит ссылки."
        : "Open-source native DEX bytecode mod for Reddit on Android without root. Removes feed and comment ads, blocks telemetry, hides recommended clutter, saves media without watermarks, and cleans share links.");
    }

    root.classList.remove("i18n-boot");
  }

  function syncLatestRelease() {
    try {
      if (window.sessionStorage) {
        var cachedRaw = sessionStorage.getItem(RELEASE_CACHE_KEY);
        if (cachedRaw) {
          var cached = JSON.parse(cachedRaw);
          if (cached && cached.version && (Date.now() - cached.ts) < RELEASE_CACHE_TTL_MS) {
            if (cached.version !== currentVersion) {
              applyVersion(cached.version);
            }
            return;
          }
        }
      }
    } catch (e) {
      // Ignore cache read errors.
    }

    if (typeof window.fetch !== "function") {
      return;
    }

    window.fetch(LATEST_RELEASE_API, {
      headers: { "Accept": "application/vnd.github+json" }
    }).then(function (resp) {
      if (!resp || !resp.ok) {
        return null;
      }
      return resp.json();
    }).then(function (data) {
      if (!data || !data.tag_name) {
        return;
      }
      var ver = String(data.tag_name).trim().replace(/^v/i, "");
      if (!VERSION_RE.test(ver)) {
        return;
      }
      if (Array.isArray(data.assets) && data.assets.length > 0) {
        var hasPatcher = data.assets.some(function (a) { return a && a.name === "romaddit-patcher-" + ver + ".zip"; });
        var hasPayload = data.assets.some(function (a) { return a && a.name === "romaddit-payload-" + ver + ".apk"; });
        if (!hasPatcher || !hasPayload) {
          return;
        }
      }
      try {
        if (window.sessionStorage) {
          sessionStorage.setItem(RELEASE_CACHE_KEY, JSON.stringify({ version: ver, ts: Date.now() }));
        }
      } catch (e) {
        // Ignore storage write errors.
      }
      if (ver !== currentVersion) {
        applyVersion(ver);
      }
    }).catch(function () {
      // Keep the baked-in fallback version when offline or rate-limited.
    });
  }

  function setUpLanguage() {
    applyLanguage(currentLang, false);
    Array.prototype.forEach.call(document.querySelectorAll("[data-lang-btn]"), function (btn) {
      btn.addEventListener("click", function () {
        var target = btn.getAttribute("data-lang-btn");
        if (target) {
          applyLanguage(target, true);
        }
      });
    });
  }

  function setUpNav() {
    var toggle = document.querySelector("[data-nav-toggle]");
    var links = document.querySelector("[data-nav-links]");
    if (!toggle || !links) {
      return;
    }

    function setOpen(open, returnFocus) {
      toggle.setAttribute("aria-expanded", open ? "true" : "false");
      links.classList.toggle("is-open", open);
      var label = toggle.querySelector(".nav-toggle-label");
      if (label) {
        label.textContent = translation(open ? "navClose" : "navMenu");
      }
      if (!open && returnFocus) {
        toggle.focus();
      }
    }

    toggle.addEventListener("click", function () {
      setOpen(toggle.getAttribute("aria-expanded") !== "true", false);
    });

    Array.prototype.forEach.call(links.querySelectorAll("a[href]"), function (link) {
      link.addEventListener("click", function () {
        setOpen(false, false);
      });
    });

    document.addEventListener("click", function (event) {
      if (toggle.getAttribute("aria-expanded") !== "true") {
        return;
      }
      if (!links.contains(event.target) && !toggle.contains(event.target)) {
        setOpen(false, false);
      }
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape" && toggle.getAttribute("aria-expanded") === "true") {
        setOpen(false, true);
      }
    });
  }

  function setUpShowcaseTabs() {
    var stage = document.querySelector("[data-showcase-stage]");
    var tabs = Array.prototype.slice.call(document.querySelectorAll("[data-showcase-tab]"));
    if (!stage || !tabs.length) {
      return;
    }

    function activate(tab, focusTab) {
      var target = tab.getAttribute("data-showcase-tab");
      if (!target) {
        return;
      }
      stage.setAttribute("data-showcase-stage", target);
      tabs.forEach(function (item) {
        var active = item === tab;
        item.classList.toggle("is-active", active);
        item.setAttribute("aria-selected", active ? "true" : "false");
        item.setAttribute("tabindex", active ? "0" : "-1");
      });
      if (focusTab) {
        tab.focus();
      }
    }

    tabs.forEach(function (tab, index) {
      tab.setAttribute("tabindex", tab.classList.contains("is-active") ? "0" : "-1");
      tab.addEventListener("click", function () {
        activate(tab, false);
      });
      tab.addEventListener("keydown", function (event) {
        if (event.key === "ArrowRight") {
          event.preventDefault();
          activate(tabs[(index + 1) % tabs.length], true);
        } else if (event.key === "ArrowLeft") {
          event.preventDefault();
          activate(tabs[(index - 1 + tabs.length) % tabs.length], true);
        } else if (event.key === "Home") {
          event.preventDefault();
          activate(tabs[0], true);
        } else if (event.key === "End") {
          event.preventDefault();
          activate(tabs[tabs.length - 1], true);
        }
      });
    });
  }

  function setUpFaq() {
    var items = Array.prototype.slice.call(document.querySelectorAll(".faq-list details"));
    if (!items.length) {
      return;
    }
    items.forEach(function (item) {
      item.addEventListener("toggle", function () {
        if (!item.open) {
          return;
        }
        items.forEach(function (other) {
          if (other !== item && other.open) {
            other.open = false;
          }
        });
      });
    });
  }

  function init() {
    setUpLanguage();
    setUpNav();
    setUpShowcaseTabs();
    setUpFaq();
    syncLatestRelease();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
