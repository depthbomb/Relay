import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.versions)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.preprocessors)
    alias(libs.plugins.shadow)
}

group = "com.caprinelogic.relay"
version = "0.3.0"

val appOrganization = "Caprine Logic"
val appCopyright = "© ${LocalDate.now().year} $appOrganization"
val appDescription = "Converts X/Twitter and Instagram URLs into Discord-friendly embeds."

//#region Dependencies
repositories {
    google() // Required to resolve com.android.tools:r8
    mavenCentral()
}

val r8: Configuration = configurations.create("r8")

dependencies {
    implementation(libs.eclipse.swt.win.x64) {
        isTransitive = false // The platform jar contains both the SWT classes and their native libraries.
    }
    implementation(libs.eclipse.jface) {
        exclude(group = "org.eclipse.platform", module = "org.eclipse.swt")
    }
    implementation(libs.jna)
    implementation(libs.jna.platform)
    implementation(libs.kotlinx.serialization.json)

    r8(libs.r8)

    testImplementation(kotlin("test"))
}
//#endregion

//#region Configuration
kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
        vendor.set(JvmVendorSpec.AMAZON)
    }
}

kotlinDefinitions {
    definitionsPackage.set("com.caprinelogic.relay.generated")

    define("APP_VERSION", version)
    define("APP_DESCRIPTION", appDescription)
    define("APP_ORG", appOrganization)
    define("APP_COPYRIGHT", appCopyright)
    define("APP_REPO_URL", "https://github.com/depthbomb/Relay")
    define("APP_COMMIT_URL") {
        "https://github.com/depthbomb/Relay/commit/${getCommitHash()}"
    }
    define("APP_GIT_HASH") {
        getCommitHash()
    }
    define("APP_BUILD_DATE") {
        OffsetDateTime.now().format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss xxx"))
    }
    define("APP_JDK_VENDOR") {
        jdk.get().vendor
    }
    define("APP_JDK_VERSION") {
        jdk.get().javaRuntimeVersion
    }
}

val appName = project.name
val jarName = "app.jar"
val entryPoint = "com.caprinelogic.relay.MainKt"
val nativeAccess = "--enable-native-access=ALL-UNNAMED"
val runtimeModules = listOf("java.base", "java.logging")

val jdk = javaToolchains.launcherFor(java.toolchain).map { it.metadata }
val runtimeDir = layout.buildDirectory.dir("jpackage/runtime")
val distributionsDir = layout.buildDirectory.dir("distributions")
val imageDir = distributionsDir.map { it.dir(appName) }

abstract class CleanExec : Exec() {
    @get:Inject
    abstract val fileSystem: FileSystemOperations
}
//#endregion

//#region Development tasks
tasks.processResources {
    // relay*.ico files are only needed for packaging; runtime uses PNGs and tray-*.ico.
    exclude("icons/relay*.ico")
}

tasks.register<JavaExec>("run") {
    group = "application"
    description = "Runs the application locally with native access enabled."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(entryPoint)
    jvmArgs(nativeAccess)
}

tasks.test {
    useJUnitPlatform()
}
//#endregion

//#region JAR tasks
tasks.shadowJar {
    manifest.attributes("Main-Class" to entryPoint, "Enable-Native-Access" to "ALL-UNNAMED")

    exclude("META-INF/*.kotlin_module")

    // Signatures and metadata
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    exclude("OSGI-INF/**", "META-INF/maven/**")

    // R8 fails on duplicate multi-release classes when merged by Shadow
    exclude("META-INF/versions/**")

    // The Win32 UI uses SWT directly. Only its optional AWT bridge needs java.desktop.
    exclude("org/eclipse/swt/awt/**", "swt-awt-win32-*.dll")

    // Root-level DLLs are staged by prepareJpackageInput
    exclude("*.dll")

    // JNA natives for platforms we don't ship
    exclude(
        listOf("aix", "darwin", "dragonflybsd", "freebsd", "linux", "openbsd", "sunos")
            .map { "com/sun/jna/$it*/**" },
    )
    exclude("com/sun/jna/win32-x86/**", "com/sun/jna/win32-aarch64/**")
}

val r8Jar = tasks.register<JavaExec>("r8Jar") {
    group = "build"
    description = "Shrinks, optimizes, and obfuscates the shadowed JAR using R8."

    val inputJar = tasks.shadowJar.flatMap { it.archiveFile }
    val outputJar = layout.buildDirectory.file("libs/$appName-$version-r8.jar")
    val mappingFile = layout.buildDirectory.file("outputs/mapping/mapping.txt")
    val rulesFile = layout.projectDirectory.file("proguard-rules.pro")
    val jdkHome = jdk.get().installationPath.asFile

    inputs.file(inputJar)
    inputs.file(rulesFile)
    inputs.property("jdkHome", jdkHome.absolutePath)
    outputs.file(outputJar)
    outputs.file(mappingFile)

    classpath = r8
    mainClass.set("com.android.tools.r8.R8")

    doFirst {
        mappingFile.get().asFile.parentFile.mkdirs()
        args(
            "--classfile",
            "--output", outputJar.get().asFile.absolutePath,
            "--pg-conf", rulesFile.asFile.absolutePath,
            "--pg-map-output", mappingFile.get().asFile.absolutePath,
            "--lib", jdkHome.absolutePath,
            inputJar.get().asFile.absolutePath,
        )
    }
}
//#endregion

//#region Distribution tasks
val packageInput = tasks.register<Sync>("prepareJpackageInput") {
    description = "Stages the application JAR and SWT native libraries for jpackage."
    inputs.property("jarName", jarName)

    from(r8Jar) {
        include("*.jar")
        rename { jarName }
    }

    val runtimeJars = configurations.runtimeClasspath
    from({ runtimeJars.get().files.map(::zipTree) }) {
        include("*.dll")
        exclude("swt-awt-win32-*.dll")
    }

    into(layout.buildDirectory.dir("jpackage/input"))
}

val linkRuntime = tasks.register<CleanExec>("jlinkRuntime") {
    group = "distribution"
    description = "Links the Windows runtime independently of application code."

    val javaHome = jdk.get().installationPath
    val runtime = runtimeDir.get().asFile
    val options = listOf(
        "--add-modules", runtimeModules.joinToString(","),
        "--strip-native-commands",
        "--strip-debug",
        "--no-man-pages",
        "--no-header-files",
        "--compress=zip-9",
        "--exclude-files=glob:**/jvm.lib",
    )

    inputs.property("jdk", jdk.get().javaRuntimeVersion)
    inputs.property("options", options)
    runtimeModules.forEach { inputs.file(javaHome.file("jmods/$it.jmod")) }
    outputs.dir(runtimeDir)

    executable(javaHome.file("bin/jlink.exe"))
    args(options)
    args("--output", runtime)
    doFirst { fileSystem.delete { delete(runtime) } }
}

val packageImage = tasks.register<CleanExec>("jpackage") {
    group = "distribution"
    description = "Creates a Windows x64 application image with a bundled runtime."

    val input = packageInput.map { it.destinationDir }
    val icon = layout.projectDirectory.file("src/main/resources/icons/relay.ico")
    val image = imageDir.get().asFile

    inputs.file(icon)
    inputs.dir(input)
    inputs.files(linkRuntime)
    inputs.property("jdk", jdk.get().javaRuntimeVersion)
    inputs.property("appVersion", version.toString())
    outputs.dir(imageDir)

    executable(jdk.get().installationPath.file("bin/jpackage.exe"))
    args(
        "--type", "app-image",
        "--name", appName,
        "--app-version", version,
        "--vendor", appOrganization,
        "--copyright", appCopyright,
        "--description", appDescription,
        "--icon", icon.asFile,
        "--input", input.get(),
        "--main-jar", jarName,
        "--dest", image.parentFile,
        "--runtime-image", runtimeDir.get().asFile,
        "--java-options", nativeAccess,
        "--java-options", $$"-Dswt.library.path=$APPDIR",
    )
    doFirst { fileSystem.delete { delete(image) } }
}

val distZip = tasks.register<Zip>("distZip") {
    group = "distribution"
    description = "Archives the Windows application and its bundled runtime."
    dependsOn(packageImage)
    from(imageDir) { into(appName) }
    archiveClassifier.set("windows-x64")
    destinationDirectory.set(distributionsDir)
}

tasks.assemble { dependsOn(distZip) }
//#endregion

//#region Helpers
fun getCommitHash(): String {
    return providers.exec {
        commandLine("git", "rev-parse", "--verify", "HEAD")
    }.standardOutput.asText.get().trim()
}
//#endregion
