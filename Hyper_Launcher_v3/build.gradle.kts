import com.android.build.api.variant.FilterConfiguration
import de.undercouch.gradle.tasks.download.Download
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.util.Properties


plugins {
    id("com.android.application")
    id("de.undercouch.download") version "5.7.0"
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProperties = Properties()
val localPropertiesFile = project.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
}

fun getCFApiKey(): String {
    val key = System.getenv("CURSEFORGE_API_KEY")
    if (key != null) return key
    val curseforgeKeyFile = File("./curseforge_key.txt")
    if (curseforgeKeyFile.canRead() && curseforgeKeyFile.isFile) {
        return curseforgeKeyFile.readText().trim()
    }
    return "DUMMY"
}

fun getHyperLauncherApiKey(): String {
    val key = System.getenv("HYPER_LAUNCHER_API_KEY")
    if (key != null) return key
    val keyFile = File("../hyper_launcher_api_key.txt")
    if (keyFile.canRead() && keyFile.isFile) {
        return keyFile.readText().trim()
    }
    val rootKeyFile = File("hyper_launcher_api_key.txt")
    if (rootKeyFile.canRead() && rootKeyFile.isFile) {
        return rootKeyFile.readText().trim()
    }
    return "AIzaSy_HYPER_LAUNCHER_SECRET_KEY_PLACEHOLDER"
}

fun getDcKey(): String {
    val key = System.getenv("DC_KEY")
    if (key != null) return key
    val prop = localProperties.getProperty("DC_KEY")
    if (prop != null) return prop
    return ""
}
fun getSigningProp(name: String): String? =
    System.getenv(name) ?: localProperties.getProperty(name)

val releaseKeystorePath: String? = getSigningProp("RELEASE_KEYSTORE")
val hasReleaseSigning: Boolean =
    releaseKeystorePath != null && file(releaseKeystorePath).isFile &&
            getSigningProp("RELEASE_STORE_PASSWORD") != null &&
            getSigningProp("RELEASE_KEY_ALIAS") != null &&
            getSigningProp("RELEASE_KEY_PASSWORD") != null

if (!hasReleaseSigning) {
    logger.warn(
        "WARNING: release signing is not configured (RELEASE_KEYSTORE / RELEASE_STORE_PASSWORD / " +
                "RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD). Release and gplay APKs will be UNSIGNED " +
                "and cannot be installed."
    )
}

configurations {
    create("instrumentedClasspath") {
        isCanBeConsumed = false
        isCanBeResolved = true
    }
}

val hyperVersionNumber = localProperties.getProperty("VERSION_NUMBER")
    ?: (project.findProperty("VERSION_NUMBER")?.toString() ?: "1.0.0")
val hyperVersionSuffix = localProperties.getProperty("VERSION_NAME")
    ?: (project.findProperty("VERSION_NAME")?.toString() ?: "saturn")

val isBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }

configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "net.ashmeet.hyperlauncher"

    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    lint {
        abortOnError = false
    }

    signingConfigs {
        create("customDebug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }


        if (hasReleaseSigning) {
            create("releaseKey") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = getSigningProp("RELEASE_STORE_PASSWORD")
                keyAlias = getSigningProp("RELEASE_KEY_ALIAS")
                keyPassword = getSigningProp("RELEASE_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    defaultConfig {
        applicationId = "net.ashmeet.hyperlauncher"
        minSdk = 27
        targetSdk = 37

        val propVersionCode = localProperties.getProperty("VERSION_CODE")?.toIntOrNull()
            ?: project.findProperty("VERSION_CODE")?.toString()?.toIntOrNull()
            ?: localProperties.getProperty("hyperversioncode")?.toIntOrNull()
            ?: 1
        versionCode = propVersionCode

        versionName = if (hyperVersionSuffix.isBlank()) hyperVersionNumber else "$hyperVersionNumber-$hyperVersionSuffix"

        resValue("string", "curseforge_api_key", getCFApiKey())
        resValue("string", "hyper_launcher_api_key", getHyperLauncherApiKey())
        resValue("string", "dc_key", getDcKey())
        buildConfigField("String", "DC_KEY", "\"${getDcKey()}\"")
        resValue("string", "group_id", "git.artdeell")

        manifestPlaceholders["driver"] = "default"

        ndk {
            abiFilters.addAll(setOf("armeabi-v7a", "arm64-v8a", "x86_64"))
        }

        @Suppress("UnstableApiUsage")
        externalNativeBuild {
            cmake {
                arguments(
                    "-DANDROID_STL=c++_shared",
                    "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384"
                )
            }
        }
    }

    splits {
        abi {
            isEnable = !isBundle
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    flavorDimensions.add("runtime")

    productFlavors {
        create("full") {
            dimension = "runtime"
        }

        create("noruntime") {
            dimension = "runtime"
            versionNameSuffix = "-noruntime"
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
            //noinspection NotShrinkingResources
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("customDebug")
            resValue("string", "application_package", "net.ashmeet.hyperlauncher.debug")
            resValue("string", "storageProviderAuthorities", "net.ashmeet.hyperlauncher.scoped.gamefolder.debug")
        }
        create("proguard") {
            initWith(getByName("debug"))
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            matchingFallbacks += listOf("debug")
        }
        create("proguardNoDebug") {
            initWith(getByName("proguard"))
            isDebuggable = false
        }

        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "storageProviderAuthorities", "net.ashmeet.hyperlauncher.scoped.gamefolder")
            resValue("string", "application_package", "net.ashmeet.hyperlauncher")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("releaseKey")
            }
        }

        create("gplay") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
        }
    }

    ndkVersion = "30.0.16248370"

    externalNativeBuild {
        cmake {
            path = file("src/main/jni/CMakeLists.txt")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    bundle {
        language {
            @Suppress("UnstableApiUsage")
            enableSplit = false
        }
    }

    // i dont care about x86 support we will first fix the 16KB app page issue
    packaging {
        jniLibs {
            useLegacyPackaging = true
            excludes += "**/x86/libshaderc.so"
            excludes += "**/x86/libspirv-cross-c-shared.so"
            excludes += "**/x86_64/libshaderc.so"
            excludes += "**/x86_64/libspirv-cross-c-shared.so"
        }
        resources {
            pickFirsts.add("**/libbytehook.so")
            pickFirsts.add("META-INF/INDEX.LIST")
            pickFirsts.add("META-INF/DEPENDENCIES")
            pickFirsts.add("META-INF/LICENSE")
            pickFirsts.add("META-INF/NOTICE")
            pickFirsts.add("META-INF/LICENSE.txt")
            pickFirsts.add("META-INF/NOTICE.txt")
            pickFirsts.add("META-INF/ASL2.0")
        }
    }

    buildFeatures {
        buildConfig = true
        prefab = true
        compose = true
        resValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
        )
    }
}

class AssetTaskRegistrar(private val project: Project) {
    private lateinit var targetAssetsDir: File
    private lateinit var variantName: String
    private val targetDownloadDir: File = File(project.projectDir, "build/intermediates/download_deps")
    private val projectJarDir: File = File(project.projectDir, "build/intermediates/package_jar_deps")

    init {
        createDirectories(targetDownloadDir)
        createDirectories(projectJarDir)
    }

    fun setVariant(variant: com.android.build.api.variant.ApplicationVariant) {
        variantName = variant.name.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        targetAssetsDir = File(project.projectDir, "build/intermediates/remote_asset_set/${variantName.lowercase()}/")
        createDirectories(targetAssetsDir)

        variant.sources.assets?.addStaticSourceDirectory(targetAssetsDir.absolutePath)
    }

    private fun createDirectories(location: File) {
        if (!location.isDirectory && !location.mkdirs()) {
            throw RuntimeException("Failed to create directory ${location.absolutePath}")
        }
    }

    private fun writeVersion(dir: File) {
        File(dir, "version").writeText(System.currentTimeMillis().toString())
    }

    private fun assetDestination(relativePath: String): File {
        return File(targetAssetsDir, relativePath)
    }

    private fun dependsOnAssetTask(taskProvider: TaskProvider<*>) {
        val currentVariantName = variantName
        project.tasks.matching {
            val name = it.name
            (name.equals("pre${currentVariantName}Build", ignoreCase = true) ||
                    name.equals("preBuild${currentVariantName}", ignoreCase = true) ||
                    name.equals("merge${currentVariantName}Assets", ignoreCase = true) ||
                    name.equals("generate${currentVariantName}Assets", ignoreCase = true)) ||
                    (name.contains("Lint", ignoreCase = true) && name.contains(currentVariantName, ignoreCase = true))
        }.configureEach {
            dependsOn(taskProvider)
        }
    }

    private fun onlineUnzipTask(downloadUrl: String, name: String, targetExtractionDir: File): TaskProvider<Copy> {
        createDirectories(targetExtractionDir)

        val downloadTarget = File(targetDownloadDir, "$name-$variantName")
        val dependencySuffix = "$name$variantName"

        val downloadTask = project.tasks.register<Download>("download$dependencySuffix") {
            description = "Download $name for variant $variantName"
            src(downloadUrl)
            dest(downloadTarget)
            overwrite(false)
        }

        return project.tasks.register<Copy>("unzip$dependencySuffix") {
            description = "Unzip $name for variant $variantName"
            from(project.zipTree(downloadTarget))
            into(targetExtractionDir)
            dependsOn(downloadTask)
        }
    }

    fun onlineZipDependency(downloadUrl: String, name: String, relativePath: String) {
        val unzipTask = onlineUnzipTask(downloadUrl, name, assetDestination(relativePath))
        dependsOnAssetTask(unzipTask)
    }

    fun projectJarDependency(targetProject: Project, relativePath: String) {
        project.evaluationDependsOn(targetProject.path)
        val assetTargetDir = assetDestination(relativePath)
        val jarTargetDir = File(projectJarDir, relativePath)
        createDirectories(assetTargetDir)
        createDirectories(jarTargetDir)

        val copyTaskName = "copyProjectJar${jarTargetDir.name}$variantName"
        val copyTask = project.tasks.register<Copy>(copyTaskName) {
            description = "Copy project jar for ${targetProject.name} to assets"
            from(jarTargetDir)
            into(assetTargetDir)
            dependsOn(targetProject.tasks.withType<org.gradle.jvm.tasks.Jar>())
            doLast {
                writeVersion(assetTargetDir)
            }
        }

        dependsOnAssetTask(copyTask)

        targetProject.tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
            destinationDirectory.set(jarTargetDir)
            doLast {
                if (!didWork) return@doLast
                writeVersion(jarTargetDir)
            }
        }
    }

    fun onlineJarDependency(jarUrl: String, jarProject: String, dependency: String, version: String, suffix: String, relativePath: String) {
        val targetDir = assetDestination(relativePath)
        createDirectories(targetDir)
        val dependencySuffix = "$jarProject$dependency$variantName"
        val downloadTask = project.tasks.register<Download>("download$dependencySuffix") {
            description = "Download $dependency for variant $variantName"
            src(String.format(jarUrl, jarProject, dependency, version, suffix))
            dest(targetDir)
            overwrite(false)
            doLast {
                if (!didWork) return@doLast
                writeVersion(targetDir)
            }
        }
        dependsOnAssetTask(downloadTask)
    }

    fun jreRuntimeDependency(version: Int, relPath: String) {
        val jreUrl = "https://github.com/MojoLauncher/android-openjdk-build-multiarch/releases/download/rolling/jre%d-pojav.zip"
        onlineZipDependency(String.format(jreUrl, version), "ComponentRuntime$version", relPath)
    }
}

val registrar = AssetTaskRegistrar(project)
val androidComponents = project.extensions.getByType(com.android.build.api.variant.ApplicationAndroidComponentsExtension::class.java)

androidComponents.onVariants { variant ->
    registrar.setVariant(variant)

    variant.outputs.forEach { output ->
        val abiFilter = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
        val archSuffix = if (abiFilter != null) "-$abiFilter" else ""
        @Suppress("UnstableApiUsage")
        output.outputFileName.set(output.versionName.map { "hyper_launcher-$it$archSuffix.apk" })
    }

    registrar.projectJarDependency(project(":forge_installer"), "components/forge_installer")
    registrar.projectJarDependency(project(":NoBlocklist"), "components/noblocklist")

    if (variant.name.lowercase().contains("full")) {
        registrar.jreRuntimeDependency(8, "components/jre")
    }

    val cacioJarUrl = "https://jitpack.io/com/github/MojoLauncher/%1" + "$" + "s/%2" + "$" + "s/%3" + "$" + "s/%2" + "$" + "s-%3" + "$" + "s%4" + "$" + "s.jar"

    registrar.onlineJarDependency(cacioJarUrl, "caciocavallo", "cacio-shared", "-01d2dc1d65-1", "", "components/caciocavallo")
    registrar.onlineJarDependency(cacioJarUrl, "caciocavallo", "cacio-androidnw", "-01d2dc1d65-1", "", "components/caciocavallo")
    registrar.onlineJarDependency(cacioJarUrl, "caciocavallo17", "cacio-tta", "72a9ab6323", "-jar-with-dependencies", "components/caciocavallo17")
}

dependencies {
    val ktorVersion = "3.6.3"
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    val lwjglVersion = "3.4.3"
    val imguiVersion = "1.92.7.1"

    implementation("androidx.compose.foundation:foundation-layout:1.13.1")
    implementation("org.ow2.asm:asm:9.11.1")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.5.0")
    implementation("javax.annotation:javax.annotation-api:1.3.2")
    implementation("commons-codec:commons-codec:1.23.0")
    implementation("androidx.preference:preference:1.2.1")
    implementation("androidx.activity:activity:1.13.1")
    implementation("androidx.games:games-activity:4.4.2")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.annotation:annotation:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("com.github.duanhong169:checkerboarddrawable:1.0.2")
    implementation("com.github.PojavLauncherTeam:portrait-sdp:ed33e89cbc")
    implementation("com.github.PojavLauncherTeam:portrait-ssp:6c02fd739b")
    implementation("com.github.Mathias-Boulay:ExtendedView:1.0.0")
    implementation("com.github.Mathias-Boulay:android_gamepad_remapper:2.0.3")
    implementation("com.github.Mathias-Boulay:virtual-joystick-android:1.14")
    implementation("com.tencent:mmkv-kmp:2.5.0")
    implementation("org.tukaani:xz:1.13")
    implementation("net.sourceforge.htmlcleaner:htmlcleaner:2.29")
    implementation("com.github.MojoLauncher:alsoft-android-aar:f369161d5f")
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-cio:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-cio:$ktorVersion")
    implementation("io.ktor:ktor-client-android:$ktorVersion")
    implementation("io.ktor:ktor-client-websockets:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation(project(":glfw:jni_bindings"))
    implementation(project(":sdl:jni_bindings"))
    implementation(project(":mojoexec:jni_bindings"))
    implementation(project(":ColorPicker"))
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil:2.7.0")

    implementation(fileTree("libs") { include("*.jar", "*.aar") })

    implementation("com.bytedance:bytehook:1.1.2") {
        exclude(group = "com.bytedance.android", module = "shadowhook")
    }

    compileOnly("org.lwjgl:lwjgl:$lwjglVersion")
    compileOnly("org.lwjgl:lwjgl-glfw:$lwjglVersion")
    compileOnly("org.lwjgl:lwjgl-opengl:$lwjglVersion")

    implementation("io.github.spair:imgui-java-binding:$imguiVersion")
    implementation("io.github.spair:imgui-java-lwjgl3:$imguiVersion")
    implementation("top.fifthlight.touchcontroller:proxy-client-android:0.0.9")
}

tasks.register("prepareKotlinBuildScriptModel") {
    description = "Prepare Kotlin build script model"
}