plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
}

group = "com.caprinelogic"
version = "0.1.0"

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
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
        vendor.set(JvmVendorSpec.AMAZON)
    }
}

val entryPoint = "com.caprinelogic.relay.MainKt"
val nativeAccess = "--enable-native-access=ALL-UNNAMED"
val appJava = javaToolchains.launcherFor(java.toolchain)
val jarName = "app"

//#region Tasks
tasks.processResources {
    // App icon .ico files are only needed at packaging time (relay.ico for jpackage/setup.iss); runtime uses PNGs and tray-*.ico.
    exclude("icons/relay*.ico")
}

tasks.shadowJar {
    manifest.attributes("Main-Class" to entryPoint, "Enable-Native-Access" to "ALL-UNNAMED")

    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    // R8 fails on duplicate multi-release classes when merged by Shadow
    exclude("META-INF/versions/**")
    // The Win32 UI uses SWT directly. Only its optional AWT bridge needs java.desktop.
    exclude("org/eclipse/swt/awt/**", "swt-awt-win32-*.dll")
    // Native DLLs are staged directly alongside the app image via prepareJpackageInput.
    exclude("*.dll")

    sourceSetsClassesDirs.setFrom(sourceSets.main.get().output.classesDirs.filter { it.isDirectory })

    filesMatching("META-INF/*.kotlin_module") {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
}

val r8Jar = tasks.register<JavaExec>("r8Jar") {
    group = "build"
    description = "Shrinks, optimizes, and obfuscates the shadowed JAR using R8."
    dependsOn(tasks.shadowJar)

    val inputJar = tasks.shadowJar.flatMap { it.archiveFile }
    val outputJar = layout.buildDirectory.file("libs/${project.name}-${project.version}-r8.jar")
    val mappingFile = layout.buildDirectory.file("outputs/mapping/mapping.txt")
    val rulesFile = layout.projectDirectory.file("proguard-rules.pro")
    val jdkHome = appJava.get().metadata.installationPath.asFile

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
            "--release",
            "--classfile",
            "--output", outputJar.get().asFile.absolutePath,
            "--pg-conf", rulesFile.asFile.absolutePath,
            "--pg-map-output", mappingFile.get().asFile.absolutePath,
            "--lib", jdkHome.absolutePath,
            inputJar.get().asFile.absolutePath
        )
    }
}

val packageInput = tasks.register<Sync>("prepareJpackageInput") {
    description = "Stages the application JAR and SWT native libraries for jpackage."

    inputs.property("jarName", jarName)

    val minifiedJar = r8Jar.flatMap { it ->
        it.outputs.files.elements.map {
            files -> files.first {
                it.asFile.extension == "jar"
            }
        }
    }
    val runtimeJars = configurations.runtimeClasspath

    // Stage the R8-processed JAR for jpackage
    from(minifiedJar) { rename { "$jarName.jar" } }
    // Extract native .dll files from runtime dependencies (SWT jar) without duplicating them inside the JAR.
    from({ runtimeJars.get().files.map(::zipTree) }) {
        include("*.dll")
        exclude("swt-awt-win32-*.dll")
    }
    into(layout.buildDirectory.dir("jpackage/input"))
}

abstract class CreateImage : Exec() {
    @get:Inject
    abstract val files: FileSystemOperations
}

val runtimeDir = layout.buildDirectory.dir("jpackage/runtime")
val linkRuntime = tasks.register<CreateImage>("jlinkRuntime") {
    group = "distribution"
    description = "Links the Windows runtime independently of application code."
    val jdk = appJava.get().metadata
    val runtime = runtimeDir.get().asFile
    val options = listOf(
        "--add-modules", "java.base,java.logging",
        "--strip-native-commands",
        "--strip-debug",
        "--no-man-pages",
        "--no-header-files",
        "--compress=zip-9",
        "--exclude-files=glob:**/jvm.lib",
    )

    inputs.property("jdk", jdk.javaRuntimeVersion)
    inputs.property("options", options)
    inputs.file(jdk.installationPath.file("jmods/java.base.jmod"))
    inputs.file(jdk.installationPath.file("jmods/java.logging.jmod"))
    outputs.dir(runtimeDir)

    executable(jdk.installationPath.file("bin/jlink.exe"))
    args(options)
    args("--output", runtime)
    doFirst { files.delete { delete(runtime) } }
}

val appName = project.name
val distributionsDir = layout.buildDirectory.dir("distributions")
val imageDir = distributionsDir.map { it.dir(appName) }
val packageImage = tasks.register<CreateImage>("jpackage") {
    group = "distribution"
    description = "Creates a Windows x64 application image with a bundled runtime."

    val jdk = appJava.get().metadata
    val input = packageInput.map { it.destinationDir }
    val icon = layout.projectDirectory.file("src/main/resources/icons/relay.ico")

    inputs.file(icon)
    inputs.dir(input)
    inputs.files(linkRuntime)
    inputs.property("jdk", jdk.javaRuntimeVersion)
    inputs.property("appVersion", project.version.toString())
    outputs.dir(imageDir)

    val image = imageDir.get().asFile
    executable(jdk.installationPath.file("bin/jpackage.exe"))
    args(
        "--type", "app-image",
        "--name", appName,
        "--app-version", project.version,
        "--vendor", "Caprine Logic",
        "--icon", icon.asFile,
        "--input", input.get(),
        "--dest", image.parentFile,
        "--runtime-image", runtimeDir.get().asFile,
        "--java-options", nativeAccess,
        "--java-options", $$"-Dswt.library.path=$APPDIR",
    )
    doFirst {
        val mainJar = input.get().listFiles { f -> f.extension == "jar" }!!.single().name
        args("--main-jar", mainJar)
        files.delete { delete(image) }
    }
}

val distZip = tasks.register<Zip>("distZip") {
    description = "Archives the Windows application and its bundled runtime."
    group = "distribution"
    dependsOn(packageImage)
    from(imageDir) { into(appName) }
    archiveClassifier.set("windows-x64")
    destinationDirectory.set(distributionsDir)
}

tasks.register<JavaExec>("run") {
    group = "application"
    description = "Runs the application locally with native access enabled."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(entryPoint)
    jvmArgs(nativeAccess)
}

tasks.assemble { dependsOn(distZip) }
//#endregion
