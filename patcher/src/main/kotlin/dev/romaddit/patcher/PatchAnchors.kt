package dev.romaddit.patcher

data class MethodAnchor(
    val siteId: String,
    val knownName: String,
    val knownParams: List<String>,
    val knownReturnType: String,
    val isStatic: Boolean? = null,
    val requiredParamCount: Int = knownParams.size,
    val requiredParamTypes: List<String> = knownParams,
    val requiredReturnType: String? = knownReturnType,
    val requiredStrings: Set<String> = emptySet(),
    val matchKnownNameWhenUnobfuscated: Boolean = false
)

data class ClassAnchor(
    val id: String,
    val knownDescriptor: String,
    val isObfuscated: Boolean,
    val requiredSuperclass: String? = null,
    val requiredInterfaces: Set<String> = emptySet(),
    val requiredPackagePrefix: String? = null,
    val requiredFieldCountRange: IntRange? = null,
    val requiredMethodCountRange: IntRange? = null,
    val requiredFieldTypeCounts: Map<String, Int> = emptyMap(),
    val requiredStrings: Set<String> = emptySet(),
    val requiredExternalRefs: Set<String> = emptySet(),
    val requiredWideConsts: Set<Long> = emptySet(),
    val requiredMethods: List<MethodAnchor> = emptyList()
)

/**
 * Structural anchors verified on Reddit 2026.49.0 (versionCode 2649050) and designed
 * to resolve cleanly across future R8-obfuscated Reddit releases using wildcard ("*")
 * slots for obfuscated parameter types.
 */
object PatchAnchors {
    const val FRONTPAGE_APPLICATION = "Lcom/reddit/frontpage/FrontpageApplication;"
    const val BASE_SCREEN = "Lcom/reddit/screen/BaseScreen;"
    const val FEED_PAGE_MODEL = "Lxmj;"
    const val COMMENT_AD_PLACEHOLDER = "Lcom/reddit/ads/impl/commentspage/placeholder/a;"
    const val COMMENT_AD_REPOSITORY = "Lcom/reddit/ads/impl/postdetail/e;"
    const val OKHTTP_CLIENT = "Lokhttp3/OkHttpClient;"
    const val MEDIA_WATERMARK_GATE = "Lv7s0;"
    const val SHARE_FEATURE_FLAGS = "Lh1i0;"
    const val IMAGE_SHARING_HANDLER = "Lcom/reddit/sharing/actions/handler/action/b;"
    const val SHARE_URL_PARAMS = "La9l;"
    const val SHARE_LINK_FACTORY = "Lcom/reddit/sharing/custom/url/a;"
    const val SSO_BUTTON_GROUP = "Lgwg0;"
    const val AUTH_SSO_BUTTON = "Ltvg0;"
    const val DEVICE_TOKEN_REPOSITORY = "Lcom/reddit/auth/core/accesstoken/attestation/repository/b;"
    const val ATTESTATION_SCHEDULER = "Lcom/reddit/auth/core/accesstoken/attestation/b;"
    const val LOGIN_REQUEST_V2 = "Lcom/reddit/auth/login/model/LoginRequestV2;"
    const val EXTERNAL_AUTH_ACTIVITY = "Lcom/reddit/session/ui/external/ExternalAuthActivity;"
    const val PAGED_FEED_DATA = "Ll920;"
    const val HERO_PAGED_FEED_DATA = "Luap;"
    const val CRONET_DATA_SOURCE = "Ljje;"
    const val CACHE_DATA_SOURCE = "Lo57;"
    const val DEFAULT_HTTP_DATA_SOURCE = "Lunf;"
    const val REDDIT_VIDEO_DATA_SOURCE = "Lwmb0;"
    const val VIDEO_SURFACE_FRAME_RATE = "Lxg0;"
    const val SETTINGS_TEST_CRASH_ITEM = "Lcom/reddit/settings/usersettings/employeeonly/a;"
    const val SETTINGS_TEST_CRASH_CLICK = "Lcom/reddit/settings/usersettings/employeeonly/SendTestCrashUserSettingsItem\$Content\$1\$1;"
    const val DOWNLOAD_FILE_PARAMS = "Lg3h;"
    const val DRAWER_SECTION_HELPER = "Lqgo0;"

    val ALL_TARGETS: List<ClassAnchor> = listOf(
        ClassAnchor(
            id = "frontpage_application",
            knownDescriptor = FRONTPAGE_APPLICATION,
            isObfuscated = false,
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "frontpage_app_on_create",
                    knownName = "onCreate",
                    knownParams = emptyList(),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "base_screen",
            knownDescriptor = BASE_SCREEN,
            isObfuscated = false,
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "base_screen_on_attach",
                    knownName = "U3",
                    knownParams = listOf("Landroid/view/View;"),
                    knownReturnType = "V",
                    isStatic = false,
                    requiredStrings = setOf("onAttach")
                ),
                MethodAnchor(
                    siteId = "base_screen_on_detach",
                    knownName = "g4",
                    knownParams = listOf("Landroid/view/View;"),
                    knownReturnType = "V",
                    isStatic = false,
                    requiredStrings = setOf("onDetach")
                )
            )
        ),
        ClassAnchor(
            id = "feed_page_model",
            knownDescriptor = FEED_PAGE_MODEL,
            isObfuscated = true,
            requiredFieldTypeCounts = mapOf(
                "Lcom/reddit/feeds/caching/data/DataSourceType;" to 1,
                "Lcom/reddit/feeds/data/paging/ChunkLoadingPhase;" to 1,
                "Ljava/util/List;" to 2
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "feed_page_model_init",
                    knownName = "<init>",
                    knownParams = listOf(
                        "Ljava/util/List;",
                        "Lcom/reddit/feeds/caching/data/DataSourceType;",
                        "Ljava/lang/String;",
                        "Ljava/lang/Integer;",
                        "Ljava/lang/Integer;",
                        "Ljava/time/Instant;",
                        "Ljava/lang/Long;",
                        "Ljava/time/Instant;",
                        "*",
                        "Lcom/reddit/feeds/data/paging/ChunkLoadingPhase;",
                        "Ljava/util/List;"
                    ),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "comment_ad_placeholder",
            knownDescriptor = COMMENT_AD_PLACEHOLDER,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/ads/impl/commentspage/placeholder/",
            requiredExternalRefs = setOf(
                "Lcom/reddit/type/PostAdEligibilityStatus;.ELIGIBLE",
                "Lcom/reddit/type/UserAdEligibilityStatus;.ELIGIBLE"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "comment_ad_placeholder_eligible",
                    knownName = "g",
                    knownParams = listOf("Ljava/lang/String;"),
                    knownReturnType = "Z",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "comment_ad_repository",
            knownDescriptor = COMMENT_AD_REPOSITORY,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/ads/impl/postdetail/",
            requiredStrings = setOf("No ad result available"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "comment_ad_repository_retrieve",
                    knownName = "g",
                    knownParams = listOf(
                        "Ljava/lang/String;",
                        "Lcom/reddit/listing/model/sort/CommentSortType;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Z",
                        "Ljava/lang/Integer;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/Integer;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Lcom/reddit/type/PDPReferrerType;",
                        "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"
                    ),
                    knownReturnType = "Ljava/lang/Object;",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "okhttp_client",
            knownDescriptor = OKHTTP_CLIENT,
            isObfuscated = false,
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "okhttp_client_init_builder",
                    knownName = "<init>",
                    knownParams = listOf("Lokhttp3/OkHttpClient\$Builder;"),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "media_watermark_gate",
            knownDescriptor = MEDIA_WATERMARK_GATE,
            isObfuscated = true,
            requiredWideConsts = setOf(java.lang.Double.doubleToRawLongBits(0.46182265877723694)),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "media_watermark_gate_should_add",
                    knownName = "B",
                    knownParams = listOf("*"),
                    knownReturnType = "Z",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "share_feature_flags",
            knownDescriptor = SHARE_FEATURE_FLAGS,
            isObfuscated = true,
            requiredStrings = setOf(
                "android_share_gallery_download_ks",
                "android_share_gallery_copy_watermark_ks"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "share_feature_flags_gallery_download",
                    knownName = "c",
                    knownParams = emptyList(),
                    knownReturnType = "Z",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "image_sharing_handler",
            knownDescriptor = IMAGE_SHARING_HANDLER,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/sharing/actions/handler/action/",
            requiredExternalRefs = setOf(
                "Lcom/reddit/sharing/analytics/ShareSheetAnalytics\$DownloadImageType;.Watermark"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "image_sharing_try_copy_attribution",
                    knownName = "k",
                    knownParams = listOf("Ljava/lang/String;", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
                    knownReturnType = "Ljava/lang/Object;",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "share_url_params",
            knownDescriptor = SHARE_URL_PARAMS,
            isObfuscated = true,
            requiredStrings = setOf("utm_source", "android_app", "androidcss", "utm_content"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "share_url_params_build",
                    knownName = "a",
                    knownParams = listOf(
                        "*",
                        "Lcom/reddit/sharing/SharingNavigator\$ShareTrigger;",
                        "Ljava/lang/String;",
                        "Z"
                    ),
                    knownReturnType = "Ljava/lang/String;",
                    isStatic = true
                )
            )
        ),
        ClassAnchor(
            id = "share_link_factory",
            knownDescriptor = SHARE_LINK_FACTORY,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/sharing/custom/url/",
            requiredStrings = setOf("share_id", "empty_response", "gql_error"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "share_link_factory_get_short_url",
                    knownName = "c",
                    knownParams = listOf(
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"
                    ),
                    knownReturnType = "Ljava/lang/Object;",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "sso_button_group",
            knownDescriptor = SSO_BUTTON_GROUP,
            isObfuscated = true,
            requiredStrings = setOf("sso_button_group", "divider"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "sso_button_group_render",
                    knownName = "k",
                    knownParams = listOf(
                        "I",
                        "I",
                        "*",
                        "*",
                        "Lkotlin/jvm/functions/Function0;",
                        "Lkotlin/jvm/functions/Function0;",
                        "Z"
                    ),
                    knownReturnType = "V",
                    isStatic = true,
                    requiredStrings = setOf("sso_button_group", "divider")
                )
            )
        ),
        ClassAnchor(
            id = "auth_sso_button",
            knownDescriptor = AUTH_SSO_BUTTON,
            isObfuscated = true,
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "auth_sso_button_render",
                    knownName = "b",
                    knownParams = listOf(
                        "I",
                        "*",
                        "Ljava/lang/String;",
                        "Lkotlin/jvm/functions/Function0;",
                        "*",
                        "Z",
                        "Ljava/lang/String;",
                        "Z",
                        "*",
                        "I",
                        "I"
                    ),
                    knownReturnType = "V",
                    isStatic = true
                )
            )
        ),
        ClassAnchor(
            id = "device_token_repository",
            knownDescriptor = DEVICE_TOKEN_REPOSITORY,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/auth/core/accesstoken/attestation/repository/",
            requiredStrings = setOf("reddit_device_token_meta_key"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "device_token_get_cached_value",
                    knownName = "i",
                    knownParams = listOf("Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
                    knownReturnType = "Ljava/lang/Object;",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "attestation_scheduler",
            knownDescriptor = ATTESTATION_SCHEDULER,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/auth/core/accesstoken/attestation/",
            requiredStrings = setOf("Expedited workers currently not allowed below Android 12", "forceRefresh"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "attestation_scheduler_launch",
                    knownName = "a",
                    knownParams = listOf("Z", "Z"),
                    knownReturnType = "V",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "login_request_v2",
            knownDescriptor = LOGIN_REQUEST_V2,
            isObfuscated = false,
            requiredFieldTypeCounts = mapOf("Ljava/lang/String;" to 6),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "login_request_v2_init",
                    knownName = "<init>",
                    knownParams = listOf(
                        "I",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                        "Ljava/lang/String;"
                    ),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "external_auth_activity",
            knownDescriptor = EXTERNAL_AUTH_ACTIVITY,
            isObfuscated = false,
            requiredStrings = setOf(
                "ExternalAuthActivity",
                "benchmark",
                "com.reddit.extra.command",
                "com.reddit.extra.username"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "external_auth_on_create",
                    knownName = "onCreate",
                    knownParams = listOf("Landroid/os/Bundle;"),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "paged_feed_data",
            knownDescriptor = PAGED_FEED_DATA,
            isObfuscated = true,
            requiredStrings = setOf(
                "PagedData(data=",
                ", adDistance=",
                ", prefetchDistance=",
                ", gqlErrors="
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "paged_feed_data_init",
                    knownName = "<init>",
                    knownParams = listOf(
                        "Ljava/util/List;",
                        "Ljava/lang/String;",
                        "*",
                        "Ljava/lang/Integer;",
                        "Ljava/lang/Integer;",
                        "Ljava/util/List;"
                    ),
                    knownReturnType = "V",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "hero_paged_feed_data",
            knownDescriptor = HERO_PAGED_FEED_DATA,
            isObfuscated = true,
            requiredStrings = setOf(
                "HeroPagedData(hero=",
                ", adDistance=null, prefetchDistance=null, gqlErrors="
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "hero_paged_feed_data_init",
                    knownName = "<init>",
                    knownParams = listOf(
                        "*",
                        "Ljava/util/List;",
                        "Ljava/lang/String;",
                        "*",
                        "Ljava/util/List;"
                    ),
                    knownReturnType = "V",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "cronet_data_source",
            knownDescriptor = CRONET_DATA_SOURCE,
            isObfuscated = true,
            requiredStrings = setOf(
                "media3.datasource.cronet",
                "err_cleartext_not_permitted",
                "Content-Range"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "cronet_data_source_open",
                    knownName = "a",
                    knownParams = listOf("Lo7f;"),
                    requiredParamTypes = listOf("*"),
                    knownReturnType = "J",
                    requiredReturnType = "J",
                    isStatic = false,
                    requiredStrings = setOf(
                        "err_cleartext_not_permitted",
                        "Content-Range"
                    )
                )
            )
        ),
        ClassAnchor(
            id = "cache_data_source",
            knownDescriptor = CACHE_DATA_SOURCE,
            isObfuscated = true,
            requiredStrings = setOf("exo_redir", "exo_len"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "cache_data_source_open",
                    knownName = "a",
                    knownParams = listOf("Lo7f;"),
                    requiredParamTypes = listOf("*"),
                    knownReturnType = "J",
                    requiredReturnType = "J",
                    isStatic = false,
                    requiredStrings = setOf("exo_redir")
                )
            )
        ),
        ClassAnchor(
            id = "default_http_data_source",
            knownDescriptor = DEFAULT_HTTP_DATA_SOURCE,
            isObfuscated = true,
            requiredStrings = setOf(
                "Unexpected error while disconnecting",
                "Content-Range",
                "Accept-Encoding"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "default_http_data_source_open",
                    knownName = "a",
                    knownParams = listOf("Lo7f;"),
                    requiredParamTypes = listOf("*"),
                    knownReturnType = "J",
                    requiredReturnType = "J",
                    isStatic = false,
                    requiredStrings = setOf(
                        "Content-Range",
                        "Content-Encoding"
                    )
                )
            )
        ),
        ClassAnchor(
            id = "reddit_video_data_source",
            knownDescriptor = REDDIT_VIDEO_DATA_SOURCE,
            isObfuscated = true,
            requiredFieldCountRange = 2..2,
            requiredStrings = setOf("x-reddit-ct"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "reddit_video_data_source_open",
                    knownName = "a",
                    knownParams = listOf("Lo7f;"),
                    requiredParamTypes = listOf("*"),
                    knownReturnType = "J",
                    requiredReturnType = "J",
                    isStatic = false,
                    requiredStrings = setOf("x-reddit-ct")
                )
            )
        ),
        ClassAnchor(
            id = "video_surface_frame_rate",
            knownDescriptor = VIDEO_SURFACE_FRAME_RATE,
            isObfuscated = true,
            requiredStrings = setOf("Failed to call Surface.setFrameRate"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "video_surface_set_frame_rate",
                    knownName = "l",
                    knownParams = listOf("Landroid/view/Surface;", "F"),
                    knownReturnType = "V",
                    isStatic = true,
                    requiredStrings = setOf("Failed to call Surface.setFrameRate")
                )
            )
        ),
        ClassAnchor(
            id = "settings_test_crash_item",
            knownDescriptor = SETTINGS_TEST_CRASH_ITEM,
            isObfuscated = true,
            requiredPackagePrefix = "Lcom/reddit/settings/usersettings/employeeonly/",
            requiredStrings = setOf("key_pref_send_test_crash"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "settings_item_section",
                    knownName = "b",
                    knownParams = emptyList(),
                    knownReturnType = "Lcom/reddit/settings/usersettings/UserSettingsSection;",
                    isStatic = false
                ),
                MethodAnchor(
                    siteId = "settings_item_order",
                    knownName = "getOrder",
                    knownParams = emptyList(),
                    knownReturnType = "I",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                ),
                MethodAnchor(
                    siteId = "settings_item_visibility",
                    knownName = "getVisibility",
                    knownParams = emptyList(),
                    knownReturnType = "*",
                    requiredReturnType = null,
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                ),
                MethodAnchor(
                    siteId = "settings_item_content",
                    knownName = "d",
                    knownParams = listOf("*", "*", "I"),
                    knownReturnType = "V",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "settings_test_crash_click",
            knownDescriptor = SETTINGS_TEST_CRASH_CLICK,
            isObfuscated = false,
            requiredPackagePrefix = "Lcom/reddit/settings/usersettings/employeeonly/",
            requiredStrings = setOf("onSendTestCrashClick", "Test crash"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "settings_item_click_invoke",
                    knownName = "invoke",
                    knownParams = emptyList(),
                    knownReturnType = "V",
                    isStatic = false,
                    matchKnownNameWhenUnobfuscated = true
                )
            )
        ),
        ClassAnchor(
            id = "download_file_params",
            knownDescriptor = DOWNLOAD_FILE_PARAMS,
            isObfuscated = true,
            requiredStrings = setOf(
                "DownloadFileParams(screen=",
                ", uri=",
                ", showOnCompleteNotification="
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "download_file_params_init",
                    knownName = "<init>",
                    knownParams = listOf(
                        "Lcom/reddit/screen/BaseScreen;",
                        "Ljava/lang/String;",
                        "Z",
                        "Lkotlin/jvm/functions/Function1;"
                    ),
                    knownReturnType = "V",
                    isStatic = false
                )
            )
        ),
        ClassAnchor(
            id = "drawer_section_helper",
            knownDescriptor = DRAWER_SECTION_HELPER,
            isObfuscated = true,
            requiredExternalRefs = setOf(
                "Lcom/reddit/navdrawer/analytics/CommunityDrawerAnalytics\$Section;.PRO",
                "Lcom/reddit/navdrawer/analytics/CommunityDrawerAnalytics\$Section;.RESOURCES",
                "Lcom/reddit/navdrawer/analytics/CommunityDrawerAnalytics\$Section;.GAMES"
            ),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "drawer_section_add",
                    knownName = "h",
                    knownParams = listOf("Ljava/util/List;", "Ljava/util/Collection;", "*", "*", "Z", "I"),
                    knownReturnType = "V",
                    isStatic = true
                )
            )
        )
    )
}
