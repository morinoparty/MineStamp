/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.time.Duration

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
}

group = "dev.nikomaru"
version = "1.0-SNAPSHOT"

repositories {
    // fukurou は JitPack にしかないため、JitPack だけに問い合わせる。
    // ほかのリポジトリに問い合わせると、CI では 429 (Too Many Requests) で解決が止まることがある
    exclusiveContent {
        forRepository { maven("https://jitpack.io") }
        filter { includeModule("com.github.morinoparty", "fukurou") }
    }
    // Maven Central の Google Cloud Storage ミラー (settings.gradle.kts 参照)。429 を避けるため先に見る
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://oss.sonatype.org/content/groups/public/")
    maven("https://s01.oss.sonatype.org/content/repositories/snapshots/")
    maven("https://oss.sonatype.org/content/repositories/snapshots/")
    maven("https://jitpack.io")
    maven("https://plugins.gradle.org/m2/")
    maven("https://repo.incendo.org/content/repositories/snapshots")
    maven("https://central.sonatype.com/repository/maven-snapshots/")
    // PacketEvents は CodeMC のリポジトリで配布されている。
    // jitpack が com.github.* に 401 を返して解決が止まるため、このグループは CodeMC だけから取得する
    exclusiveContent {
        forRepository { maven("https://repo.codemc.io/repository/maven-releases/") }
        filter { includeGroup("com.github.retrooper") }
    }
    // ミラーに未反映のものだけ Maven Central に問い合わせる。先に問い合わせると、ほかのリポジトリにある依存でも 429 で止まることがある
    mavenCentral()
}

// Paper が起動時に Maven Central から取得するライブラリ。JAR には同梱せず plugin.yml の libraries に列挙する
val library: Configuration by configurations.creating
configurations.compileOnly { extendsFrom(library) }
configurations.testImplementation { extendsFrom(library) }

dependencies {
    compileOnly(libs.paper.api)

    // cloud は Maven Central にないスナップショット版を使うため JAR に同梱する
    implementation(libs.bundles.commands)

    library(libs.kotlin.stdlib)
    // cloud-kotlin-coroutines-annotations が suspend 関数の呼び出しに使う
    library(libs.kotlin.reflect)
    library(libs.kotlinx.serialization.json)
    library(libs.bundles.coroutines)
    // cloud-kotlin-coroutines が利用する
    library(libs.kotlinx.coroutines.jdk8)
    library(libs.koin.core.jvm)
    library(libs.awsSdkS3)
    library(libs.commonsMath3)
    library(libs.javaJwt)

    // スタンプのパーティクルをパケットで送るために使う。PacketEvents 本体がランタイムでAPIクラスを提供する
    compileOnly(libs.packetevents.spigot)

    // MineAuth連携 (softdepend) — MineAuth本体がランタイムでAPIクラスを提供する
    compileOnly(libs.mineauth.api)

    testImplementation(libs.junit.jupiter)
    // StampHandler のテストで Principal.User や Player を扱うため、実行時に提供される API をテストにも載せる
    testImplementation(libs.paper.api)
    testImplementation(libs.mineauth.api)
    testRuntimeOnly(libs.junit.platform.launcher)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks {
    // main・test・gameTest のすべてのソースセットを Java 25 のバイトコードにそろえる
    withType<KotlinCompile>().configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
    }
    compileKotlin {
        compilerOptions.javaParameters = true
    }
    build {
        dependsOn("shadowJar")
    }
    shadowJar {
        // cloud が推移的に持ち込む Kotlin 系ライブラリは libraries で取得するため同梱しない
        dependencies {
            exclude(dependency("org.jetbrains.kotlin:.*:.*"))
            exclude(dependency("org.jetbrains.kotlinx:.*:.*"))
            exclude(dependency("org.jetbrains:annotations:.*"))
        }
    }
    test {
        useJUnitPlatform()
        testLogging {
            showStandardStreams = true
            events("passed", "skipped", "failed")
            exceptionFormat = TestExceptionFormat.FULL
        }
    }
    runServer {
        // `-PmcVersion=1.21.11` のように起動するMinecraftバージョンを切り替えられるようにする
        val mcVersion = providers.gradleProperty("mcVersion").getOrElse("26.3")
        minecraftVersion(mcVersion)
        // バージョンごとにワールド等が混ざらないよう実行ディレクトリを分ける
        runDirectory.set(layout.projectDirectory.dir("run/$mcVersion"))
        val plugins =
            runPaper.downloadPluginsSpec {
                github("Test-Account666", "PlugManX", "2.4.1", "PlugManX-2.4.1.jar")
                github("retrooper", "packetevents", "v2.15.0", "packetevents-spigot-2.15.0.jar")
                github("jpenilla", "TabTPS", "v1.3.25", "tabtps-spigot-1.3.25.jar")
            }
        downloadPlugins {
            downloadPlugins.from(plugins)
        }
    }
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }
}

testing {
    suites {
        // ゲーム内テストは Minecraft のクライアントと Xvfb が要るため、既定の test（./gradlew build が実行する）とは分ける。
        // 独自の JvmTestSuite は check に含まれないので、build や task check では実行されない
        register<JvmTestSuite>("gameTest") {
            useJUnitJupiter(libs.versions.junit)
            // kotlin.stdlib.default.dependency=false のため、stdlib・kotlin-reflect・coroutines を library から受け取る
            // （JUnit 6 が suspend のテストメソッドを呼ぶには kotlin-reflect と kotlinx-coroutines-core が要る）
            configurations.named(sources.implementationConfigurationName) { extendsFrom(library) }
            dependencies {
                implementation(libs.fukurou)
                // 既定の test と同じく、IDE や Gradle のバージョンに依存せずランチャーを明示する
                runtimeOnly(libs.junit.platform.launcher)
            }
            targets.configureEach {
                testTask.configure {
                    description = "Runs the in-game tests with fukurou (needs Xvfb, xdotool, xmodmap and Mesa; CI only)"
                    // CI は build ジョブの JAR を -Pfukurou.plugin.minestamp で渡す。無ければここで shadowJar を作る
                    val prebuilt = providers.gradleProperty("fukurou.plugin.minestamp")
                    if (!prebuilt.isPresent) dependsOn(tasks.shadowJar)
                    val pluginJar =
                        prebuilt.orElse(tasks.shadowJar.flatMap { it.archiveFile }.map { it.asFile.absolutePath })
                    // -Pfukurou.* をすべてシステムプロパティとして渡す（minecraftVersion, paperChannel, acceptEula, outDir …）
                    val forwarded = providers.gradlePropertiesPrefixedBy("fukurou.")
                    jvmArgumentProviders.add(
                        CommandLineArgumentProvider {
                            // プラグインの JAR は上で決めたパスを 1 回だけ渡す
                            forwarded.get().filterKeys { it != "fukurou.plugin.minestamp" }.map { (k, v) ->
                                "-D$k=$v"
                            } +
                                "-Dfukurou.plugin.minestamp=${pluginJar.get()}"
                        }
                    )
                    // 既定の出力先と作業ディレクトリ。CI は -Pfukurou.outDir / -Pfukurou.workDir（または FUKUROU_WORK_DIR）で上書きする
                    systemProperty(
                        "fukurou.outDir.default",
                        layout.buildDirectory
                            .dir("fukurou/out")
                            .get()
                            .asFile.absolutePath
                    )
                    systemProperty(
                        "fukurou.workDir.default",
                        layout.buildDirectory
                            .dir("fukurou/work")
                            .get()
                            .asFile.absolutePath
                    )
                    // タグの絞り込み（workflow_dispatch の tags 入力）。選択内容は result.selection にも記録する
                    providers.gradleProperty("gameTest.tags").orNull?.takeIf(String::isNotBlank)?.let { tags ->
                        (options as JUnitPlatformOptions).includeTags(*tags.split(',').map(String::trim).toTypedArray())
                        systemProperty("fukurou.selection.tags", tags)
                    }
                    // サーバーのリースとメモリ予算は 1 つの JVM を前提にしている
                    maxParallelForks = 1
                    forkEvery = 0
                    maxHeapSize = "512m"
                    // 実機テストは入力が同じでも結果が変わるので毎回実行する。
                    // Minecraft のバージョンなどは環境変数で届きタスクの入力ではないため、ビルドキャッシュからも復元させない
                    outputs.upToDateWhen { false }
                    outputs.cacheIf { false }
                    // CI の timeout-minutes（30）より短くし、強制終了の前に JUnit の XML と result.json を書き終える
                    timeout.set(Duration.ofMinutes(25))
                    testLogging {
                        showStandardStreams = true
                        events("passed", "skipped", "failed")
                        exceptionFormat = TestExceptionFormat.FULL
                    }
                }
            }
        }
    }
}

sourceSets.main {
    resourceFactory {
        bukkitPluginYaml {
            name = rootProject.name
            version = "versionPlaceholder" // Don't change
            website = "https://github.com/Nlkomaru/AdvancedShopFinder"
            main = "$group.minestamp.MineStamp"
            apiVersion = "1.20"
            // スタンプの描画に PacketEvents が必須のため depend にする
            depend = listOf("packetevents")
            softDepend = listOf("MineAuth")
            libraries =
                library.dependencies.map { dependency ->
                    "${dependency.group}:${dependency.name}:${dependency.version}"
                }
        }
    }
}

ktlint {
    // 当面は非ゲート（`check`/`build` を失敗させない）。`./gradlew ktlintFormat` で整形する。
    ignoreFailures.set(true)
    filter {
        exclude("**/generated/**")
    }
}

spotless {
    // ktlint / detekt と同様、当面は非ゲート（`check`/`build` を失敗させない）。
    // 開発者が任意に `./gradlew spotlessApply`（一括付与・更新）/ `spotlessCheck`（検証）を
    // 実行する運用とする。
    isEnforceCheck = false

    // ライセンスヘッダーは config/spotless/license-header.kt に一元管理し、「2023-$YEAR」で年の範囲を表す。
    // 開始年が固定された範囲テンプレートのため、updateYearWithLatest は終了年のみを現在年へ更新する
    // （例: 2023-2026 → 2023-2027）。新規ファイルも 2023-現在年 になる。
    val licenseHeader = rootProject.file("config/spotless/license-header.kt")
    kotlin {
        target("src/**/*.kt")
        licenseHeaderFile(licenseHeader).updateYearWithLatest(true)
    }
    kotlinGradle {
        target("*.gradle.kts")
        // .gradle.kts の最初の非ヘッダー行（build: import / settings: rootProject 等）を区切りとする。
        licenseHeaderFile(
            licenseHeader,
            "(import|plugins|pluginManagement|dependencyResolutionManagement|rootProject|@file)"
        ).updateYearWithLatest(true)
    }
}

detekt {
    source.setFrom("src/main/kotlin")
    parallel = true
    buildUponDefaultConfig = true
    // ビルドを失敗させない（レポートのみ）
    ignoreFailures = true
}