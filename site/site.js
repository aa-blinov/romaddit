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
      navBuilds: "Download",
      navInstall: "Install",
      navFaq: "FAQ",
      navDisclaimer: "Disclaimer",
      navDownload: "Download APK",
      navMenu: "Menu",
      navClose: "Close",
      langAria: "Language",
      iconAlt: "Romaddit app icon",
      heroTitle: "Take back control of Reddit.",
      heroLede: "Open-source native Android mod for Reddit without root or LSPatch. Cuts feed and comment ads, drops telemetry, hides recommended clutter, plays Redgifs with audio, saves media without watermarks, cleans share links, and unlocks 120+ Hz.",
      downloadFull: "Download Full APK",
      downloadClone: "Download Clone APK",
      heroNote: "Self-signed open-source APK, not affiliated with Reddit or Google. Modifying the app carries account risk, so use a secondary account.",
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
      fDrawerT: "Hide Drawer Promos",
      fDrawerD: "5 independent toggles for Games on Reddit, Reddit Pro, Reddit Premium/Earn/Ads, Recently Visited, and About in the side drawer.",
      fTelemetryT: "Disable Telemetry",
      fTelemetryD: "Blocks Reddit EventKit, ad pixels, and third-party analytics endpoints on OkHttp via a zero-allocation singleton interceptor with a strict core API allowlist.",
      fShareT: "Clean Share Links",
      fShareD: "Strips share_id, rdt, ref, ref_source, ref_campaign, ref_share, p, correlation_id, sh, st, and utm_* parameters while preserving context, t, sort, q, and fragments.",
      fShortT: "Bypass /s/ Shortlinks",
      fShortD: "Returns canonical post URLs directly from the share link factory instead of wrapping them in opaque /s/ tracking redirects.",
      fWatermarkT: "Remove Watermarks",
      fWatermarkD: "Forces clean gallery downloads without Reddit attribution banners and skips watermarked clipboard copies.",
      fRedgifsT: "Redgifs Audio",
      fRedgifsD: "Auto-picks HD on Wi-Fi and SD on cellular with dual HD+SD cache, smart native prefetch rewriting, and configurable download quality.",
      fRefreshT: "120+ Hz Refresh Rate",
      fRefreshD: "Choose Max Hz, balanced 90 Hz, or System mode, plus an independent toggle stopping Media3 Surface.setFrameRate drops during autoplay.",",
      fSettingsT: "In-App Settings Menu",
      fSettingsD: "Grouped EN/RU dialog at the top of Reddit Settings with 3 quick presets (Default, Data Saver, Max Quality), 16 toggles, 4 selectors, cache clear, and reset.",
      fCountersT: "Live Session Counters",
      fCountersD: "Tracks ads removed, recommendations hidden, clutter dropped, telemetry blocked, watermarks stripped, and links cleaned right inside the dialog.",
      fEmailAuthT: "Email-Only Login",
      fEmailAuthD: "Hides broken Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds while keeping Email/Username and Magic Link login.",
      fBrowserLoginT: "Browser Login",
      fBrowserLoginD: "Opens Reddit web login inside an embedded WebView overlay and passes the authenticated session into the app without Play Integrity or API setup.",
      fNativeT: "Native DEX Bytecode Patch",
      fNativeD: "R8-shrunk payload injected straight into a new DEX file with zero Xposed/LSPatch runtime overhead and pure java.* hot paths immune to host kotlin-stdlib stripping.",
      fAnchorsT: "Dynamic Base-APK Upgrades",
      fAnchorsD: "28 structural anchors and dynamic symbol resolution stamp 18 HostSymbols at patch time with zero hardcoded obfuscated names.",
      fAlignT: "ART Profiles and 16 KiB Alignment",
      fAlignD: "Remaps P010 baseline.prof and M002 baseline.profm with a synthetic payload profile, aligns ZIP pages to 16 KiB, and signs with a persistent local keystore.",
      buildsTitle: "Choose your build",
      buildsSub: "Both APKs carry 16 toggles, 4 selectors, and 3 presets for arm64-v8a Android and install directly without adb, root, or LSPatch.",
      buildFullTag: "Replaces Reddit",
      buildFullDesc: "Uses package com.reddit.frontpage so Reddit links and share targets open natively.",
      bf1: "Remove stock Reddit once before the first install",
      bf2: "Install directly on your phone with no adb, root, or LSPatch",
      bf3: "Future updates install over the existing app without losing login",
      buildCloneTag: "Side by side",
      buildCloneDesc: "Uses package com.romaddit.clone with custom icon and label Romaddit Clone to coexist with official Reddit.",
      bc1: "No need to uninstall stock Reddit",
      bc2: "Separate app icon, storage, and login session",
      bc3: "Practical for testing with a secondary account",
      installTitle: "Installation",
      step1Title: "Download an APK",
      step1Text: "Pick Full to replace Reddit, or Clone to keep both apps installed side by side.",
      step1FullLink: "romaddit-full-{version}.apk",
      step1CloneLink: "romaddit-clone-{version}.apk",
      step2Title: "Install directly on your phone",
      step2Text: "For Full, uninstall stock Reddit once before the first install. For Clone, just tap the APK. Later updates install right over it and keep your login intact.",
      step3Title: "Sign in and tweak settings",
      step3Text: "Sign in via Log in via browser, then open You, Settings, and tap Romaddit at the top of General to pick a preset or tune any setting.",
      faqTitle: "FAQ",
      faqSub: "Practical answers about compatibility, builds, and known limits.",
      faq1Q: "Do I need root, adb, or LSPatch?",
      faq1A: "No. Both Full and Clone are single standalone APKs for 64-bit arm64-v8a Android phones and install just like regular apps.",
      faq2Q: "Which Reddit version is inside?",
      faq2A: "Reddit 2026.49.0 (versionCode 2649050, arm64-v8a) verified on Android 15. Disable Google Play auto-updates so the store does not overwrite the Full build.",
      faq3Q: "Full or Clone: which build should I pick?",
      faq3A: "Pick Clone if you want to keep official Reddit or test with a secondary account first. Pick Full if you want Romaddit as your single Reddit client.",
      faq4Q: "Why does Android show an unknown developer warning?",
      faq4A: "Romaddit APKs are self-signed outside Google Play. Check the SHA-256 checksum on GitHub Releases before installing.",
      faq5Q: "Does Romaddit collect any data?",
      faq5A: "No. Preferences stay in local SharedPreferences (romaddit_prefs) and telemetry blocking drops requests inside the Reddit process without contacting any maintainer server.",
      disclaimerTitle: "Disclaimer",
      disc1: "Independent, self-signed project, not affiliated with Reddit, Inc. or Google. Android's unknown developer warning is expected during installation.",
      disc2: "romaddit-full-{version}.apk and romaddit-clone-{version}.apk are provided as-is without warranty. Modifying Reddit may violate its Terms of Service and risk a permanent ban, so use a secondary account.",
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
      navBuilds: "Скачать",
      navInstall: "Установка",
      navFaq: "Вопросы",
      navDisclaimer: "Дисклеймер",
      navDownload: "Скачать APK",
      navMenu: "Меню",
      navClose: "Закрыть",
      langAria: "Язык",
      iconAlt: "Иконка приложения Romaddit",
      heroTitle: "Верни контроль над Reddit.",
      heroLede: "Открытый нативный Android-мод для Reddit без root и LSPatch. Убирает рекламу в ленте и комментариях, режет телеметрию, скрывает рекомендации, включает звук в Redgifs, сохраняет медиа без водяных знаков, чистит ссылки и держит 120+ Гц.",
      downloadFull: "Скачать Full APK",
      downloadClone: "Скачать Clone APK",
      heroNote: "Самоподписанный открытый APK, не связанный с Reddit или Google. Изменение приложения несет риск для аккаунта, лучше заходить с запасного.",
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
      fDrawerT: "Hide Drawer Promos",
      fDrawerD: "5 отдельных переключателей для Games on Reddit, Reddit Pro, Reddit Premium/Earn/Ads, Recently Visited и About в боковой панели.",
      fTelemetryT: "Disable Telemetry",
      fTelemetryD: "Блокирует EventKit, рекламные пиксели и стороннюю аналитику в OkHttp через синглтон-интерцептор с жестким белым списком основных API.",
      fShareT: "Clean Share Links",
      fShareD: "Удаляет share_id, rdt, ref, ref_source, ref_campaign, ref_share, p, correlation_id, sh, st и utm_*, сохраняя context, t, sort, q и якоря.",
      fShortT: "Обход коротких ссылок /s/",
      fShortD: "Возвращает канонический адрес поста прямо из фабрики ссылок вместо непрозрачного редиректа /s/.",
      fWatermarkT: "Remove Watermarks",
      fWatermarkD: "Включает чистое сохранение в галерею без баннера Reddit и пропускает копирование с водяным знаком.",
      fRedgifsT: "Redgifs Audio",
      fRedgifsD: "Автовыбор HD на Wi-Fi и SD на мобильной сети, двойной кэш HD+SD, умная подмена нативного префетча и настройка качества скачивания.",
      fRefreshT: "120+ Hz Refresh Rate",
      fRefreshD: "Выбор режима Макс, 90 Гц или Система плюс отдельный переключатель блокировки сброса герцовки Media3 Surface.setFrameRate на видео.",
      fSettingsT: "Меню настроек внутри приложения",
      fSettingsD: "Группированное EN/RU меню в верху настроек Reddit с 3 быстрыми пресетами (Баланс, Экономия, Максимум), 16 переключателями, 4 селекторами, очисткой кэша и сбросом.",
      fCountersT: "Счетчики за сессию",
      fCountersD: "Показывает прямо в диалоге, сколько скрыто рекламы, рекомендаций, мусора, телеметрии, водяных знаков и очищено ссылок.",
      fEmailAuthT: "Email-Only Login",
      fEmailAuthD: "Скрывает неработающие кнопки входа через Google, телефон, Apple и Passkey на самоподписанных сборках, оставляя только Email/Username и Magic Link.",
      fBrowserLoginT: "Browser Login",
      fBrowserLoginD: "Открывает обычный веб-вход Reddit внутри встроенного WebView и передает полученную сессию в приложение без Play Integrity и настройки API.",
      fNativeT: "Нативный патч DEX-байткода",
      fNativeD: "Сжатый R8 рантайм встраивается в отдельный DEX-файл без Xposed/LSPatch и использует только java.* на горячих путях, не завися от урезанного kotlin-stdlib хоста.",
      fAnchorsT: "Динамическое обновление базы APK",
      fAnchorsD: "28 структурных якорей и автопоиск символов записывают 18 HostSymbols при патчинге без захардкоженных обфусцированных имен.",
      fAlignT: "ART-профили и выравнивание 16 КиБ",
      fAlignD: "Переносит P010 baseline.prof и M002 baseline.profm с профилем payload, выравнивает ZIP по 16 КиБ и подписывает постоянным локальным ключом.",
      buildsTitle: "Выбери сборку",
      buildsSub: "Обе сборки включают 16 переключателей, 4 селектора и 3 пресета для arm64-v8a Android и ставятся напрямую без adb, root и LSPatch.",
      buildFullTag: "Вместо Reddit",
      buildFullDesc: "Использует пакет com.reddit.frontpage, поэтому ссылки Reddit и меню Поделиться работают штатно.",
      bf1: "Один раз удали обычный Reddit перед первой установкой",
      bf2: "Ставь прямо с телефона без adb, root и LSPatch",
      bf3: "Новые версии ставятся поверх без потери логина",
      buildCloneTag: "Рядом с Reddit",
      buildCloneDesc: "Пакет com.romaddit.clone со своей иконкой и названием Romaddit Clone, не конфликтует с официальным Reddit.",
      bc1: "Не нужно удалять обычный Reddit",
      bc2: "Отдельная иконка, память и сессия входа",
      bc3: "Удобно тестировать на запасном аккаунте",
      installTitle: "Установка",
      step1Title: "Скачай APK",
      step1Text: "Выбери Full вместо Reddit или Clone, чтобы держать оба приложения рядом.",
      step1FullLink: "romaddit-full-{version}.apk",
      step1CloneLink: "romaddit-clone-{version}.apk",
      step2Title: "Установи прямо с телефона",
      step2Text: "Для Full один раз удали обычный Reddit перед первой установкой. Для Clone просто нажми на APK. Обновления ставятся поверх и сохраняют вход.",
      step3Title: "Зайди и настрой под себя",
      step3Text: "Зайди через Log in via browser, затем открой You, Settings и нажми Romaddit в верху раздела General, чтобы выбрать пресет или настроить все под себя.",
      faqTitle: "Частые вопросы",
      faqSub: "Короткие ответы про совместимость, сборки и ограничения.",
      faq1Q: "Нужны ли root, adb или LSPatch?",
      faq1A: "Нет. И Full, и Clone ставятся как обычные приложения из одного APK на 64-битные телефоны arm64-v8a.",
      faq2Q: "Какая версия Reddit внутри?",
      faq2A: "Reddit 2026.49.0 (versionCode 2649050, arm64-v8a), проверен на Android 15. Отключи автообновление в Google Play, чтобы стор не перезаписал Full.",
      faq3Q: "Full или Clone: какую выбрать?",
      faq3A: "Выбирай Clone, если хочешь оставить официальный Reddit или проверить на запасном аккаунте. Выбирай Full, если нужен один основной клиент.",
      faq4Q: "Почему Android предупреждает о неизвестном разработчике?",
      faq4A: "Сборки Romaddit самоподписаны вне Google Play. Проверяй контрольную сумму SHA-256 на странице релизов GitHub перед установкой.",
      faq5Q: "Собирает ли Romaddit какие-нибудь данные?",
      faq5A: "Нет. Настройки лежат локально в SharedPreferences (romaddit_prefs), а блокировка телеметрии отбрасывает запросы внутри процесса Reddit без внешних серверов.",
      disclaimerTitle: "Дисклеймер",
      disc1: "Независимый самоподписанный проект, не связанный с Reddit, Inc. или Google. Предупреждение Android о неизвестном разработчике нормально при установке.",
      disc2: "romaddit-full-{version}.apk и romaddit-clone-{version}.apk распространяются «как есть» без гарантий. Изменение Reddit может нарушать Условия использования и привести к блокировке аккаунта, поэтому лучше заходить с запасного.",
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

    var fullFile = "romaddit-full-" + clean + ".apk";
    var fullShaFile = fullFile + ".sha256";
    var cloneFile = "romaddit-clone-" + clean + ".apk";
    var cloneShaFile = cloneFile + ".sha256";
    var fullUrl = RELEASE_BASE_URL + "/v" + clean + "/" + fullFile;
    var fullShaUrl = RELEASE_BASE_URL + "/v" + clean + "/" + fullShaFile;
    var cloneUrl = RELEASE_BASE_URL + "/v" + clean + "/" + cloneFile;
    var cloneShaUrl = RELEASE_BASE_URL + "/v" + clean + "/" + cloneShaFile;

    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="full"]'), function (link) {
      link.setAttribute("href", fullUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="full-sha256"]'), function (link) {
      link.setAttribute("href", fullShaUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="clone"]'), function (link) {
      link.setAttribute("href", cloneUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('a[data-release-asset="clone-sha256"]'), function (link) {
      link.setAttribute("href", cloneShaUrl);
    });
    Array.prototype.forEach.call(document.querySelectorAll('[data-release-filename="full"]'), function (node) {
      node.textContent = fullFile;
    });
    Array.prototype.forEach.call(document.querySelectorAll('[data-release-filename="clone"]'), function (node) {
      node.textContent = cloneFile;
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
        ? "Открытый нативный Android-мод для Reddit без root. Убирает рекламу в ленте и комментариях, блокирует телеметрию, скрывает рекомендации, включает звук в Redgifs, сохраняет медиа без водяных знаков, чистит ссылки и держит 120+ Гц."
        : "Open-source native DEX bytecode mod for Reddit on Android without root. Removes feed and comment ads, blocks telemetry, hides recommended clutter, plays Redgifs with audio, saves media without watermarks, cleans share links, and unlocks 120+ Hz.");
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
        var hasFull = data.assets.some(function (a) { return a && a.name === "romaddit-full-" + ver + ".apk"; });
        var hasClone = data.assets.some(function (a) { return a && a.name === "romaddit-clone-" + ver + ".apk"; });
        if (!hasFull || !hasClone) {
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
