import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun prop(key: String, fallback: String): String =
    localProps.getProperty(key) ?: System.getenv(key) ?: fallback

android {
    namespace = "com.skylark.tasks.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.skylark.tasks.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "EVERFRAME_APP_ID", "\"${prop("EVERFRAME_TV_APP_ID", "")}\"")
        buildConfigField("String", "EVERFRAME_SDK_KEY", "\"${prop("EVERFRAME_TV_SDK_KEY", "")}\"")
    }

    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("String", "SUPABASE_URL", "\"${prop("SUPABASE_DEV_URL", "https://placeholder-dev.supabase.co")}\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("SUPABASE_DEV_ANON_KEY", "placeholder-dev-key")}\"")
            resValue("string", "app_name", "Skylark TV (Dev)")
        }
        create("prod") {
            dimension = "env"
            buildConfigField("String", "SUPABASE_URL", "\"${prop("SUPABASE_PROD_URL", "https://placeholder-prod.supabase.co")}\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("SUPABASE_PROD_ANON_KEY", "placeholder-prod-key")}\"")
            resValue("string", "app_name", "Skylark Tasks TV")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))

    implementation(platform(libs.androidx.compose.bom))
    
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.kotlinx.datetime)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.everframe.core)
}
