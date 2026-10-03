plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "dev.lalogo.lensfx"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.lalogo.lensfx"
        minSdk = 35
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.mlkit.text.japanese)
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
