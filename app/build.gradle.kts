import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.romaddit.mod"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.romaddit.mod"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Optional maintainer-supplied Reddit "script" app credentials for
        // zero-setup OAuth login. Stored in work/oauth.properties (gitignored)
        // or ROMADDIT_SCRIPT_CLIENT_ID / ROMADDIT_SCRIPT_CLIENT_SECRET env vars.
        val oauthProps = Properties()
        val oauthFile = rootProject.file("work/oauth.properties")
        if (oauthFile.isFile) {
            oauthFile.inputStream().use { oauthProps.load(it) }
        }
        val embeddedId = System.getenv("ROMADDIT_SCRIPT_CLIENT_ID")
            ?: oauthProps.getProperty("script_client_id", "")
        val embeddedSecret = System.getenv("ROMADDIT_SCRIPT_CLIENT_SECRET")
            ?: oauthProps.getProperty("script_client_secret", "")
        fun escapeKotlin(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "")
        buildConfigField("String", "SCRIPT_CLIENT_ID", "\"${escapeKotlin(embeddedId)}\"")
        buildConfigField("String", "SCRIPT_CLIENT_SECRET", "\"${escapeKotlin(embeddedSecret)}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
        create("nativePayload") {
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-native-payload.pro"
            )
            matchingFallbacks += listOf("release", "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xno-param-assertions",
            "-Xno-call-assertions",
            "-Xno-receiver-assertions"
        )
    }

    packaging {
        resources {
            excludes += setOf("META-INF/INDEX.LIST", "META-INF/*.kotlin_module")
        }
    }
}

dependencies {
    compileOnly("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
