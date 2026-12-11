import java.util.Properties

plugins {
    id("com.android.application")
}

// Release key lives outside the project: %USERPROFILE%\.android-keys\headswap-release.properties
val releaseProps = Properties().apply {
    val f = file("${System.getProperty("user.home")}/.android-keys/headswap-release.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.headswap.desk"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.headswap.desk"
        minSdk = 33
        targetSdk = 37
        testInstrumentationRunner = "com.headswap.desk.qa.CompatibilityProbe"
        versionCode = 63
        versionName = "0.6.20"
        // Wireless CarLife uses the same desktop source and channel protocol as USB.
        buildConfigField("boolean", "WIRELESS_BETA", "true")
        // Protocol integration: universal Android Auto / CarPlay projection path.
        // Defaults to false so native CarLife stays the production default until the
        // BridgeService template-method reconciliation is complete and verified (see
        // docs/engineering/PROTOCOL_INTEGRATION_PLAN.md). Flip to true only in a build
        // that has the reconciled universal BridgeService base.
        buildConfigField("boolean", "PHONE_PROJECTION", "false")
        // Product name used in diagnostic output and projection status text.
        buildConfigField("String", "BRAND", "\"DriveBridge\"")
        buildConfigField("String", "APP_TITLE", "\"DriveBridge\"")
    }

    buildFeatures {
        buildConfig = true
        aidl = true
    }

    // Both APKs use the same pixels-to-dp calculation for their application windows.
    sourceSets.getByName("main").java.srcDir(rootProject.file("../tools/drivedeck-companion/shared"))

    packaging {
        // Preserve the notices shipped by each Bouncy Castle module used by Kadb.
        resources.merges += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
    }

    signingConfigs {
        if (releaseProps.isNotEmpty()) {
            create("release") {
                storeFile = file(releaseProps.getProperty("storeFile"))
                storePassword = releaseProps.getProperty("storePassword")
                keyAlias = releaseProps.getProperty("keyAlias")
                keyPassword = releaseProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // The existing local activation architecture requires run-as. Opt in explicitly.
            isDebuggable = providers.gradleProperty("drivebridge.activationCompatibility").orNull == "true"
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// Connection diagnostic rules shared with tools/logdiag.py: stored in tools/ and copied into the APK as assets/logdiag_rules.json.
abstract class CopyLogdiagRules : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val rules: RegularFileProperty

    @get:OutputDirectory
    abstract val outDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        rules.get().asFile.copyTo(File(dir, "logdiag_rules.json"), overwrite = true)
    }
}

val copyLogdiagRules = tasks.register<CopyLogdiagRules>("copyLogdiagRules") {
    rules.set(rootProject.layout.projectDirectory.file("../tools/logdiag_rules.json"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyLogdiagRules, CopyLogdiagRules::outDir)
    }
}

dependencies {
    implementation(project(":desktop-panel-sdk"))
    implementation(project(":aap-transport"))
    implementation("org.bouncycastle:bcprov-jdk18on:1.83")
    implementation("androidx.core:core:1.7.0") // FileProvider for verified component APKs
    implementation("androidx.annotation:annotation:1.8.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // 2.1.5 keeps the transport alive when a not-yet-listening scrcpy socket rejects OPEN.
    implementation("com.flyfishxu:kadb:2.1.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    // Unit tests use android.jar stubs (isReturnDefaultValues); LogDiag needs the real org.json.
    testImplementation("org.json:json:20240303")
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.83")
}

// AA head unit certificates (assets/aa/<profile>/cert.pem, key.pem) are not in Git and are absent in a fresh worktree.
// Retrieve from the main checkout (parent of the Git common directory) or HEADSWAP_AA_CERTS / -Pheadswap.aaCertsDir.
// Do not build a release without them: an APK without certificates fails with a missing head unit certificate error.
val syncAaCerts = tasks.register("syncAaCerts") {
    val dst = file("src/main/assets/aa")
    val root = projectDir
    val override = System.getenv("HEADSWAP_AA_CERTS") ?: (project.findProperty("headswap.aaCertsDir") as String?)
    val release = gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }
    doLast {
        val need = listOf("hur", "jvc").flatMap { p -> listOf("$p/cert.pem", "$p/key.pem") }
        fun missing() = need.filter { !File(dst, it).isFile }
        if (missing().isNotEmpty()) {
            val src = override?.let(::File) ?: try {
                val p = ProcessBuilder("git", "rev-parse", "--path-format=absolute", "--git-common-dir")
                    .directory(root).redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText().trim()
                if (p.waitFor() == 0) File(out).parentFile.resolve("android/app/src/main/assets/aa") else null
            } catch (e: Exception) {
                null
            }
            if (src != null && src.canonicalFile != dst.canonicalFile) {
                for (rel in missing()) {
                    val from = File(src, rel)
                    if (from.isFile) {
                        from.copyTo(File(dst, rel), overwrite = true)
                        logger.lifecycle("syncAaCerts: $rel <- $from")
                    }
                }
            }
        }
        val left = missing()
        if (left.isNotEmpty()) {
            // Use English to avoid corrupted Cyrillic in Windows cp1251/cp866 consoles.
            val msg = "AA head unit certs missing in $dst: ${left.joinToString()}. " +
                "Put them there or point HEADSWAP_AA_CERTS / -Pheadswap.aaCertsDir to a directory with them"
            if (release) throw GradleException(msg) else logger.warn("syncAaCerts: $msg")
        }
    }
}

// This DeX fork never opens Android Auto. Its builds must not require or copy AA keys.
