package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction32x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference

/**
 * Applies all 32 bytecode hook sites using dynamically resolved class descriptors,
 * method signatures, and error-wrapper types (no hardcoded obfuscated names).
 */
class RedditPatches(
    private val report: ResolutionReport,
    private val symbols: HostSymbolsResolved
) {
    private val appliedSites = LinkedHashSet<String>()
    private val targetByDescriptor: Map<String, ResolvedTarget> =
        report.targets.associateBy {
            it.resolvedDescriptor ?: throw IllegalStateException("Unresolved anchor: ${it.anchor.id}")
        }

    val targetClasses: Set<String> = targetByDescriptor.keys

    val expectedSites: Set<String> = setOf(
        "frontpage_app_on_create",
        "base_screen_on_attach",
        "base_screen_on_detach",
        "feed_page_model_init",
        "comment_ad_placeholder_eligible",
        "comment_ad_repository_retrieve",
        "okhttp_client_init_builder",
        "media_watermark_gate_should_add",
        "share_feature_flags_gallery_download",
        "image_sharing_try_copy_attribution",
        "share_url_params_build",
        "share_link_factory_get_short_url",
        "sso_button_group_render",
        "auth_sso_button_render",
        "device_token_get_cached_value",
        "attestation_scheduler_launch",
        "login_request_v2_init",
        "external_auth_on_create",
        "paged_feed_data_init",
        "hero_paged_feed_data_init",
        "cronet_data_source_open",
        "cache_data_source_open",
        "default_http_data_source_open",
        "reddit_video_data_source_open",
        "video_surface_set_frame_rate",
        "settings_item_section",
        "settings_item_order",
        "settings_item_visibility",
        "settings_item_content",
        "settings_item_click_invoke",
        "download_file_params_init",
        "drawer_section_add"
    )

    fun appliedCount(): Int = appliedSites.size

    fun verifyAllApplied() {
        val missing = expectedSites - appliedSites
        if (missing.isNotEmpty()) {
            throw IllegalStateException("Missing applied hook site(s): ${missing.sorted()}")
        }
    }

    fun patchClass(cls: ClassDef): ClassDef {
        val target = targetByDescriptor[cls.type] ?: return cls
        return when (target.anchor.id) {
            "frontpage_application" -> patchFrontpageApplication(cls, target)
            "base_screen" -> patchBaseScreen(cls, target)
            "feed_page_model" -> patchFeedPageModel(cls, target)
            "comment_ad_placeholder" -> patchCommentAdPlaceholder(cls, target)
            "comment_ad_repository" -> patchCommentAdRepository(cls, target)
            "okhttp_client" -> patchOkHttpClient(cls, target)
            "media_watermark_gate" -> patchMediaWatermarkGate(cls, target)
            "share_feature_flags" -> patchShareFeatureFlags(cls, target)
            "image_sharing_handler" -> patchImageSharingHandler(cls, target)
            "share_url_params" -> patchShareUrlParams(cls, target)
            "share_link_factory" -> patchShareLinkFactory(cls, target)
            "sso_button_group" -> patchSsoButtonGroup(cls, target)
            "auth_sso_button" -> patchAuthSsoButton(cls, target)
            "device_token_repository" -> patchDeviceTokenRepository(cls, target)
            "attestation_scheduler" -> patchAttestationScheduler(cls, target)
            "login_request_v2" -> patchLoginRequestV2(cls, target)
            "external_auth_activity" -> patchExternalAuthActivity(cls, target)
            "paged_feed_data" -> patchPagedFeedData(cls, target)
            "hero_paged_feed_data" -> patchHeroPagedFeedData(cls, target)
            "cronet_data_source" -> patchVideoDataSourceOpen(cls, target, "cronet_data_source_open")
            "cache_data_source" -> patchVideoDataSourceOpen(cls, target, "cache_data_source_open")
            "default_http_data_source" -> patchVideoDataSourceOpen(cls, target, "default_http_data_source_open")
            "reddit_video_data_source" -> patchVideoDataSourceOpen(cls, target, "reddit_video_data_source_open")
            "video_surface_frame_rate" -> patchVideoSurfaceFrameRate(cls, target)
            "settings_test_crash_item" -> patchSettingsItem(cls, target)
            "settings_test_crash_click" -> patchSettingsItemClick(cls, target)
            "download_file_params" -> patchDownloadFileParams(cls, target)
            "drawer_section_helper" -> patchDrawerSectionHelper(cls, target)
            else -> cls
        }
    }

    private fun patchFrontpageApplication(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("frontpage_app_on_create"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onApplicationCreate",
            listOf("Landroid/app/Application;"),
            "V"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 0) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, 1, hookRef))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("frontpage_app_on_create")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchBaseScreen(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val attach = findVirtual(cls, resolved.method("base_screen_on_attach"))
        val detach = findVirtual(cls, resolved.method("base_screen_on_detach"))
        val onAttachRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onScreenAttach",
            listOf("Ljava/lang/Object;", "Landroid/view/View;"),
            "V"
        )
        val onDetachRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onScreenDetach",
            listOf("Ljava/lang/Object;", "Landroid/view/View;"),
            "V"
        )
        val (attachWrap, attachOrig) = DexPatchPrimitives.renameAndStub(attach, localRegisters = 0) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, 2, onAttachRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val (detachWrap, detachOrig) = DexPatchPrimitives.renameAndStub(detach, localRegisters = 0) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, 2, onDetachRef))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("base_screen_on_attach")
        appliedSites.add("base_screen_on_detach")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(
                DexPatchPrimitives.methodKey(attach) to attachWrap,
                DexPatchPrimitives.methodKey(detach) to detachWrap
            ),
            addDirect = listOf(attachOrig, detachOrig)
        )
    }

    private fun patchFeedPageModel(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("feed_page_model_init"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "filterFeedElements",
            listOf("Ljava/util/List;"),
            "Ljava/util/List;"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            val p1 = p0 + 1
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p1, 1, hookRef))
            mutable.addInstruction(insertIndex + 1, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, p1))
        }
        appliedSites.add("feed_page_model_init")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchCommentAdPlaceholder(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("comment_ad_placeholder_eligible"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldBlockCommentAdPlaceholder",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        }
        appliedSites.add("comment_ad_placeholder_eligible")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchCommentAdRepository(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("comment_ad_repository_retrieve"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldBlockCommentAds",
            emptyList(),
            "Z"
        )
        val errInitRef = DexPatchPrimitives.methodRef(
            symbols.commentAdErrorType,
            "<init>",
            listOf("Ljava/lang/String;"),
            "V"
        )
        val wrapInitRef = DexPatchPrimitives.methodRef(
            symbols.commentAdWrapperType,
            "<init>",
            listOf("Ljava/lang/Object;"),
            "V"
        )

        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 3) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction21c(Opcode.NEW_INSTANCE, 0, ImmutableTypeReference(symbols.commentAdWrapperType)))
            b.addInstruction(BuilderInstruction21c(Opcode.NEW_INSTANCE, 1, ImmutableTypeReference(symbols.commentAdErrorType)))
            b.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 2, ImmutableStringReference("No ad result available")))
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_DIRECT, 2, 1, 2, 0, 0, 0, errInitRef))
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_DIRECT, 2, 0, 1, 0, 0, 0, wrapInitRef))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        }
        appliedSites.add("comment_ad_repository_retrieve")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchOkHttpClient(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("okhttp_client_init_builder"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onOkHttpBuilder",
            listOf("Ljava/lang/Object;"),
            "V"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            val p1 = p0 + 1
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p1, 1, hookRef))
        }
        appliedSites.add("okhttp_client_init_builder")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchMediaWatermarkGate(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("media_watermark_gate_should_add"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldDisableWatermark",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        }
        appliedSites.add("media_watermark_gate_should_add")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchShareFeatureFlags(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("share_feature_flags_gallery_download"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldDisableWatermark",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 1))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        }
        appliedSites.add("share_feature_flags_gallery_download")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchImageSharingHandler(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("image_sharing_try_copy_attribution"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldDisableWatermark",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        }
        appliedSites.add("image_sharing_try_copy_attribution")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchShareUrlParams(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findDirect(cls, resolved.method("share_url_params_build"))
        val sanitizeRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "sanitizeShareUrl",
            listOf("Ljava/lang/String;"),
            "Ljava/lang/String;"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 0, 1, sanitizeRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        }
        appliedSites.add("share_url_params_build")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchShareLinkFactory(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("share_link_factory_get_short_url"))
        val bypassRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldBypassShortUrl",
            emptyList(),
            "Z"
        )
        val sanitizeRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "sanitizeShareUrl",
            listOf("Ljava/lang/String;"),
            "Ljava/lang/String;"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, bypassRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0 + 2, 1, sanitizeRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        }
        appliedSites.add("share_link_factory_get_short_url")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchSsoButtonGroup(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findDirect(cls, resolved.method("sso_button_group_render"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldHideNonEmailAuth",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("sso_button_group_render")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchAuthSsoButton(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findDirect(cls, resolved.method("auth_sso_button_render"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldHideAuthButton",
            listOf("I", "Ljava/lang/String;"),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 2, p0, p0 + 2, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("auth_sso_button_render")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchDeviceTokenRepository(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("device_token_get_cached_value"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldBypassPlayIntegrity",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        }
        appliedSites.add("device_token_get_cached_value")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchAttestationScheduler(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("attestation_scheduler_launch"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldBypassPlayIntegrity",
            emptyList(),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("attestation_scheduler_launch")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchLoginRequestV2(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("login_request_v2_init"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onLoginRequestCredentials",
            listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            "V"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0 + 1, 2, hookRef))
        }
        appliedSites.add("login_request_v2_init")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchExternalAuthActivity(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("external_auth_on_create"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "allowExternalAuth",
            listOf("Z"),
            "Z"
        )
        val patched = DexPatchPrimitives.injectAfterStringComparisonResult(target, "benchmark", hookRef)
        appliedSites.add("external_auth_on_create")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to patched)
        )
    }

    private fun patchPagedFeedData(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("paged_feed_data_init"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "filterFeedElements",
            listOf("Ljava/util/List;"),
            "Ljava/util/List;"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            val p1 = p0 + 1
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p1, 1, hookRef))
            mutable.addInstruction(insertIndex + 1, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, p1))
        }
        appliedSites.add("paged_feed_data_init")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchHeroPagedFeedData(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("hero_paged_feed_data_init"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "filterFeedElements",
            listOf("Ljava/util/List;"),
            "Ljava/util/List;"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            val p2 = p0 + 2
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p2, 1, hookRef))
            mutable.addInstruction(insertIndex + 1, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, p2))
        }
        appliedSites.add("hero_paged_feed_data_init")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchVideoDataSourceOpen(cls: ClassDef, resolved: ResolvedTarget, siteId: String): ClassDef {
        val target = findVirtual(cls, resolved.method(siteId))
        val dataSpecType = target.parameterTypes[0].toString()
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "rewriteVideoDataSpec",
            listOf("Ljava/lang/Object;"),
            "Ljava/lang/Object;"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 2) { b, origRef, p0, totalParams ->
            val p1 = p0 + 1
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p1, 1, hookRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            b.addInstruction(BuilderInstruction21c(Opcode.CHECK_CAST, 0, ImmutableTypeReference(dataSpecType)))
            b.addInstruction(BuilderInstruction32x(Opcode.MOVE_OBJECT_16, p1, 0))
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_WIDE, 0))
            b.addInstruction(BuilderInstruction11x(Opcode.RETURN_WIDE, 0))
        }
        appliedSites.add(siteId)
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchVideoSurfaceFrameRate(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findDirect(cls, resolved.method("video_surface_set_frame_rate"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldPreventVideoFrameRateThrottle",
            listOf("F"),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0 + 1, 1, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("video_surface_set_frame_rate")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun patchSettingsItem(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val sectionMethod = findVirtual(cls, resolved.method("settings_item_section"))
        val orderMethod = findVirtual(cls, resolved.method("settings_item_order"))
        val visibilityMethod = findVirtual(cls, resolved.method("settings_item_visibility"))
        val contentMethod = findVirtual(cls, resolved.method("settings_item_content"))

        val generalRef = DexPatchPrimitives.fieldRef(
            "Lcom/reddit/settings/usersettings/UserSettingsSection;",
            "General",
            "Lcom/reddit/settings/usersettings/UserSettingsSection;"
        )
        val sectionMb = MethodImplementationBuilder(1)
        sectionMb.addInstruction(BuilderInstruction21c(Opcode.SGET_OBJECT, 0, generalRef))
        sectionMb.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        val newSection = ImmutableMethod(
            sectionMethod.definingClass,
            sectionMethod.name,
            sectionMethod.parameters,
            sectionMethod.returnType,
            sectionMethod.accessFlags,
            sectionMethod.annotations,
            sectionMethod.hiddenApiRestrictions,
            sectionMb.methodImplementation
        )

        val orderMb = MethodImplementationBuilder(1)
        orderMb.addInstruction(BuilderInstruction21s(Opcode.CONST_16, 0, -100))
        orderMb.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        val newOrder = ImmutableMethod(
            orderMethod.definingClass,
            orderMethod.name,
            orderMethod.parameters,
            orderMethod.returnType,
            orderMethod.accessFlags,
            orderMethod.annotations,
            orderMethod.hiddenApiRestrictions,
            orderMb.methodImplementation
        )

        val visibleRef = DexPatchPrimitives.fieldRef(
            symbols.visibleVisibilityOwner,
            symbols.visibleVisibilityFieldName,
            symbols.visibleVisibilityFieldType
        )
        val visMb = MethodImplementationBuilder(1)
        visMb.addInstruction(BuilderInstruction21c(Opcode.SGET_OBJECT, 0, visibleRef))
        visMb.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))
        val newVisibility = ImmutableMethod(
            visibilityMethod.definingClass,
            visibilityMethod.name,
            visibilityMethod.parameters,
            visibilityMethod.returnType,
            visibilityMethod.accessFlags,
            visibilityMethod.annotations,
            visibilityMethod.hiddenApiRestrictions,
            visMb.methodImplementation
        )

        val titleHookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "getNativeSettingsTitle",
            emptyList(),
            "Ljava/lang/String;"
        )
        val origContentImpl = contentMethod.implementation
            ?: throw IllegalStateException("settings_item_content has no implementation")
        val mutable = MutableMethodImplementation(origContentImpl)
        val insns = mutable.instructions
        var replaced = false
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn.opcode == Opcode.INVOKE_STATIC && insn is ReferenceInstruction) {
                val mRef = insn.reference as? MethodReference ?: continue
                if (mRef.returnType == "Ljava/lang/String;" && i + 1 < insns.size &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT
                ) {
                    val reg = (insns[i + 1] as OneRegisterInstruction).registerA
                    mutable.addInstruction(
                        i + 2,
                        BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, titleHookRef)
                    )
                    mutable.addInstruction(i + 3, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, reg))
                    replaced = true
                    break
                }
            }
        }
        check(replaced) { "Could not locate title string load in ${cls.type}->${contentMethod.name}" }

        val iconFieldRef = DexPatchPrimitives.fieldRef(
            symbols.settingsIconOwner,
            symbols.settingsIconFieldName,
            symbols.settingsIconFieldType
        )
        var iconInjected = false
        val updatedInsns = mutable.instructions
        for (i in updatedInsns.indices) {
            val insn = updatedInsns[i]
            if (insn.opcode == Opcode.INVOKE_STATIC_RANGE && insn is ReferenceInstruction &&
                insn is RegisterRangeInstruction
            ) {
                val mRef = insn.reference as? MethodReference ?: continue
                val params = mRef.parameterTypes.map(CharSequence::toString)
                if (mRef.returnType == "V" &&
                    params.size == 12 &&
                    params[0] == "Ljava/lang/String;" &&
                    params[1] == "Lkotlin/jvm/functions/Function0;" &&
                    params[5] == "Lkotlin/jvm/functions/Function2;" &&
                    params[10] == "I" &&
                    params[11] == "I"
                ) {
                    val baseReg = insn.startRegister
                    mutable.addInstruction(
                        i,
                        BuilderInstruction21c(Opcode.SGET_OBJECT, baseReg + 5, iconFieldRef)
                    )
                    mutable.addInstruction(
                        i + 1,
                        BuilderInstruction31i(Opcode.CONST, baseReg + 10, 196608)
                    )
                    mutable.addInstruction(
                        i + 2,
                        BuilderInstruction21s(Opcode.CONST_16, baseReg + 11, 476)
                    )
                    iconInjected = true
                    break
                }
            }
        }
        check(iconInjected) { "Could not locate settings row composable call in ${cls.type}->${contentMethod.name}" }

        val newContent = ImmutableMethod(
            contentMethod.definingClass,
            contentMethod.name,
            contentMethod.parameters,
            contentMethod.returnType,
            contentMethod.accessFlags,
            contentMethod.annotations,
            contentMethod.hiddenApiRestrictions,
            mutable
        )

        appliedSites.add("settings_item_section")
        appliedSites.add("settings_item_order")
        appliedSites.add("settings_item_visibility")
        appliedSites.add("settings_item_content")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(
                DexPatchPrimitives.methodKey(sectionMethod) to newSection,
                DexPatchPrimitives.methodKey(orderMethod) to newOrder,
                DexPatchPrimitives.methodKey(visibilityMethod) to newVisibility,
                DexPatchPrimitives.methodKey(contentMethod) to newContent
            )
        )
    }

    private fun patchSettingsItemClick(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findVirtual(cls, resolved.method("settings_item_click_invoke"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "openSettingsFromCurrentActivity",
            emptyList(),
            "V"
        )
        val mb = MethodImplementationBuilder(1)
        mb.addInstruction(BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, hookRef))
        mb.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        val replacement = ImmutableMethod(
            target.definingClass,
            target.name,
            target.parameters,
            target.returnType,
            target.accessFlags,
            target.annotations,
            target.hiddenApiRestrictions,
            mb.methodImplementation
        )
        appliedSites.add("settings_item_click_invoke")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceVirtual = mapOf(DexPatchPrimitives.methodKey(target) to replacement)
        )
    }

    private fun patchDownloadFileParams(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val ctor = findDirect(cls, resolved.method("download_file_params_init"))
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "resolveDownloadUrl",
            listOf("Ljava/lang/String;"),
            "Ljava/lang/String;"
        )
        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            val p2 = p0 + 2
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p2, 1, hookRef))
            mutable.addInstruction(insertIndex + 1, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, p2))
        }
        appliedSites.add("download_file_params_init")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(ctor) to patched)
        )
    }

    private fun patchDrawerSectionHelper(cls: ClassDef, resolved: ResolvedTarget): ClassDef {
        val target = findDirect(cls, resolved.method("drawer_section_add"))
        val checkRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "shouldHideDrawerSection",
            listOf("Ljava/lang/Object;"),
            "Z"
        )
        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(target, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0 + 2, 1, checkRef))
            b.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
            b.addInstruction(BuilderInstruction21t(Opcode.IF_EQZ, 0, b.getLabel("call_orig")))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            b.addLabel("call_orig")
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        appliedSites.add("drawer_section_add")
        return DexPatchPrimitives.replaceMethods(
            cls,
            replaceDirect = mapOf(DexPatchPrimitives.methodKey(target) to wrapper),
            addDirect = listOf(renamed)
        )
    }

    private fun ResolvedTarget.method(siteId: String): ResolvedMethod =
        resolvedMethodDetails[siteId]
            ?: throw IllegalStateException("Resolved method missing for site '$siteId' on ${anchor.id}")

    private fun findDirect(cls: ClassDef, spec: ResolvedMethod): Method =
        cls.directMethods.firstOrNull {
            it.name == spec.name && it.returnType == spec.returnType && it.parameterTypes.map(CharSequence::toString) == spec.params
        } ?: throw IllegalStateException("Direct method not found: ${cls.type}->${spec.signature}")

    private fun findVirtual(cls: ClassDef, spec: ResolvedMethod): Method =
        cls.virtualMethods.firstOrNull {
            it.name == spec.name && it.returnType == spec.returnType && it.parameterTypes.map(CharSequence::toString) == spec.params
        } ?: throw IllegalStateException("Virtual method not found: ${cls.type}->${spec.signature}")
}
