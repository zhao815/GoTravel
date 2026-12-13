import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// 高德 Key 不写在仓库里：按顺序读 根目录 amap.properties → local.properties 的 AMAP_KEY
// → 环境变量 AMAP_KEY，都没有就用占位串（App 会显示“地图未启用”，不影响其他功能）。
fun readKey(vararg files: java.io.File): String? = files.firstNotNullOfOrNull { f ->
    if (!f.exists()) return@firstNotNullOfOrNull null
    Properties().apply { f.inputStream().use { load(it) } }.getProperty("AMAP_KEY")
        ?.trim()?.takeUnless { it.isEmpty() }
}

val amapKey: String = readKey(
    rootProject.file("amap.properties"),
    rootProject.file("local.properties")
) ?: System.getenv("AMAP_KEY")?.trim()?.takeUnless { it.isNullOrEmpty() }
?: "REPLACE_WITH_YOUR_AMAP_KEY"

android {
    namespace = "com.gotravel.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.gotravel.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // 清单里的 ${AMAP_KEY} 由这里替换，仓库中永远只有占位符
        manifestPlaceholders["AMAP_KEY"] = amapKey
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    testOptions {
        unitTests.all {
            it.useJUnit()
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)
    implementation(libs.kotlinx.coroutines.android)
    // glide 的 annotations 工件与 JetBrains annotations 在 classpath 上重名，摘掉（本工程不用 glide 注解处理）。
    implementation(libs.glide) {
        exclude(group = "com.github.bumptech.glide", module = "annotations")
    }
    // 高德地图 SDK（联网白名单内：地图渲染 / 路径规划算真实距离 / 输入提示）
    implementation(libs.amap.map3d)
    implementation(libs.amap.search)

    testImplementation(libs.junit)
}
