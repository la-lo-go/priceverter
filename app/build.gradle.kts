import java.net.URL
import java.time.Instant
import java.time.ZoneOffset
import java.util.Properties

// Release signing values come from the git-ignored root keystore.properties file, else from LENSFX_KEYSTORE_FILE,
// LENSFX_KEYSTORE_PASSWORD, LENSFX_KEY_ALIAS and LENSFX_KEY_PASSWORD (the release workflow sets these).
val keystoreProperties = Properties().apply { rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use(::load) }
fun signingValue(property: String, environment: String): String? = keystoreProperties.getProperty(property)?.takeIf(String::isNotBlank) ?: System.getenv(environment)?.takeIf(String::isNotBlank)
val releaseSigning = listOf(
    "storeFile" to "LENSFX_KEYSTORE_FILE", "storePassword" to "LENSFX_KEYSTORE_PASSWORD", "keyAlias" to "LENSFX_KEY_ALIAS", "keyPassword" to "LENSFX_KEY_PASSWORD",
).map { (p, e) -> signingValue(p, e) }.takeIf { values -> values.all { it != null } }?.filterNotNull()

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "dev.lalogo.lensfx"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.lalogo.priceverter"
        // The test package keeps the old name: the test manifest and the retarget task use it.
        testApplicationId = "dev.lalogo.lensfx.test"
        minSdk = 35
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    releaseSigning?.let { (file, storePass, alias, keyPass) ->
        signingConfigs.create("release") {
            storeFile = rootProject.file(file)
            storePassword = storePass
            keyAlias = alias
            keyPassword = keyPass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // -PlocalReleaseSign=true signs with the debug keystore for local checks. Else the upload key signs, when its values exist.
            signingConfig = if (providers.gradleProperty("localReleaseSign").orNull == "true") signingConfigs.getByName("debug") else signingConfigs.findByName("release")
        }
    }

    buildFeatures.compose = true

    // The test process stands alone. Copy the app assets (test images, ML Kit models) and native libraries into the test APK.
    sourceSets.getByName("androidTest").assets.srcDir("build/intermediates/assets/debug/mergeDebugAssets")
    sourceSets.getByName("androidTest").jniLibs.srcDir("build/intermediates/merged_native_libs/debug/mergeDebugNativeLibs/out/lib")
}

// The test process must not run inside the app process. Tests kill and revoke the app. Point the instrumentation at the test package.
abstract class RetargetManifestTask : DefaultTask() {
    @get:InputFile abstract val input: RegularFileProperty
    @get:OutputFile abstract val output: RegularFileProperty

    @TaskAction
    fun run() = output.get().asFile.writeText(
        input.get().asFile.readText().replace(Regex("android:targetPackage=\"[^\"]*\""), "android:targetPackage=\"dev.lalogo.lensfx.test\""),
    )
}

androidComponents.onVariants { variant ->
    val task = tasks.register<RetargetManifestTask>("retarget${variant.name}TestManifest")
    variant.androidTest?.artifacts?.use(task)?.wiredWithFiles(RetargetManifestTask::input, RetargetManifestTask::output)
        ?.toTransform(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
}

val appClassesJar = tasks.register<Jar>("appClassesJar") {
    dependsOn("compileDebugKotlin")
    from(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes"))
    archiveFileName.set("app-classes.jar")
}

// AGP removes libraries shared with the app from the test APK. The test process now stands alone, so add them back as plain jars.
dependencies {
    // The test process has no app classes. Add the compiled app classes too.
    androidTestImplementation(files(appClassesJar))
    androidTestImplementation(
        files(
            provider {
                configurations.getByName("debugRuntimeClasspath").incoming.artifactView {
                    attributes.attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar")
                }.files
            },
        ),
    )
}

tasks.configureEach {
    if (name == "mergeDebugAndroidTestAssets" || name == "mergeDebugAndroidTestJniLibFolders") dependsOn("mergeDebugAssets", "mergeDebugNativeLibs")
}

val detektCli by configurations.creating

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    androidTestImplementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.mlkit.text.japanese)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.datastore.preferences)
    debugImplementation(libs.compose.ui.tooling)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.test.ext.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.uiautomator)
    debugImplementation(libs.compose.ui.test.manifest)
    detektCli(libs.detekt.cli)
}

tasks.register<JavaExec>("detektComplexity") {
    group = "verification"
    description = "Checks Kotlin cyclomatic and cognitive complexity."
    classpath = detektCli
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    args(
        "--input", projectDir.resolve("src/main/java").absolutePath,
        "--config", "${rootProject.projectDir}/config/detekt-complexity.yml",
        "--report", "txt:${layout.buildDirectory.get()}/reports/detekt/complexity.txt",
    )
}

// Rates seed: written at build time into a generated assets dir. Offline build uses the fallback seed.
val ratesSeedDir = layout.buildDirectory.dir("generated/ratesSeed/assets")

val generateRatesSeed = tasks.register("generateRatesSeed") {
    val out = ratesSeedDir.get().asFile.resolve("rates-seed.json")
    outputs.file(out)
    outputs.upToDateWhen { false }
    doLast {
        val now = System.currentTimeMillis()
        val fallback = """{"base":"EUR","date":"2026-01-01","fetchedAtMillis":1767225600000,"rates":{"EUR":1.0,"USD":1.17,"CNY":8.2,"JPY":183.0,"GBP":0.87,"CHF":0.93,"KRW":1700.0,"HKD":9.1,"TWD":36.5,"THB":37.5,"INR":105.0,"MXN":21.0,"CAD":1.6,"AUD":1.75,"SGD":1.5,"TRY":50.0,"BRL":6.3}}"""
        fun read(url: String) = URL(url).openConnection().run { connectTimeout = 10_000; readTimeout = 10_000; getInputStream().bufferedReader().use { it.readText() } }
        fun rates(text: String) = Regex(""""rates"\s*:\s*\{([^}]*)\}""").find(text)!!.groupValues[1].trim()
        // open.er-api first (about 160 currencies), Frankfurter (ECB, about 30) as the fallback. Same order as the app (FX-FAILURES 25).
        val erApi = runCatching {
            val text = read("https://open.er-api.com/v6/latest/EUR")
            val unix = Regex(""""time_last_update_unix"\s*:\s*(\d+)""").find(text)!!.groupValues[1].toLong()
            val date = Instant.ofEpochSecond(unix).atZone(ZoneOffset.UTC).toLocalDate()
            """{"base":"EUR","date":"$date","fetchedAtMillis":$now,"rates":{${rates(text)}}}"""
        }.getOrNull()
        val live = erApi ?: runCatching {
            val text = read("https://api.frankfurter.dev/v1/latest?base=EUR")
            val date = Regex(""""date"\s*:\s*"([^"]+)"""").find(text)!!.groupValues[1]
            """{"base":"EUR","date":"$date","fetchedAtMillis":$now,"rates":{"EUR":1.0,${rates(text)}}}"""
        }.getOrNull()
        out.parentFile.mkdirs()
        out.writeText(live ?: fallback)
    }
}

android.sourceSets.getByName("main").assets.srcDir(ratesSeedDir.get().asFile)
tasks.named("preBuild") { dependsOn(generateRatesSeed) }
