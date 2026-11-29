/*
 * Written in 2023-2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package dev.nikomaru.minestamp.config

import dev.nikomaru.minestamp.MineStamp
import dev.nikomaru.minestamp.config.migration.ConfigMigrator
import dev.nikomaru.minestamp.config.storage.FileType
import dev.nikomaru.minestamp.data.ImageListData
import dev.nikomaru.minestamp.font.EmojiFont
import dev.nikomaru.minestamp.font.EmojiFontLoader
import dev.nikomaru.minestamp.font.EmojiImageWarmup
import dev.nikomaru.minestamp.stamp.StampManager
import dev.nikomaru.minestamp.utils.LangUtils
import dev.nikomaru.minestamp.utils.Utils
import dev.nikomaru.minestamp.utils.Utils.bucketExists
import dev.nikomaru.minestamp.utils.Utils.getObjectAsString
import dev.nikomaru.minestamp.utils.Utils.getS3Client
import dev.nikomaru.minestamp.utils.Utils.json
import dev.nikomaru.minestamp.utils.Utils.objectExists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import software.amazon.awssdk.core.sync.RequestBody
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties

object Config : KoinComponent {
    val plugin: MineStamp by inject()

    /** 新しい minor 版の config.json を読み込んだ場合は true。ファイルを書き換えない（新しい版のキーを消さない）ために使う */
    @Volatile
    private var readOnly = false

    /**
     * config.json を読み込み、必要なら移行・既定値の補完をしてファイルへ書き戻す。Koin には登録しない。
     *
     * 呼び出し側はこの関数の例外だけを「設定が不正」として扱う（例外時はファイルにも Koin にも触れない）。
     *
     * @return 読み込んだ設定
     * @throws IllegalStateException config.json が不正、または対応していないバージョンの場合
     * @throws kotlinx.serialization.SerializationException config.json の値の型が正しくない場合
     */
    suspend fun readLocalConfig(): LocalConfig =
        withContext(Dispatchers.IO) {
            plugin.logger.info("Loading config.")
            readLocalConfig(plugin.dataFolder.resolve("config.json"))
        }

    /**
     * 読み込んだ設定を Koin に登録し、関連する設定とデータを読み込む。
     *
     * ここで出た例外は設定の不正ではなく読み込み処理の失敗として、呼び出し側へそのまま伝える。
     *
     * @param localConfig [readLocalConfig] で読み込んだ設定
     */
    suspend fun loadConfig(localConfig: LocalConfig) {
        withContext(Dispatchers.IO) {
            loadKoinModules(
                module {
                    single { localConfig }
                }
            )
            // リロードでS3設定が変わり得るため、キャッシュ済みクライアントを破棄する
            Utils.resetS3Client()

            if (localConfig.storage.type == FileType.S3) {
                plugin.logger.info("File type is s3. Loading from s3.")
                // 並列実行される各処理がバケット作成で競合しないよう、先に一度だけ確認する
                ensureBucket()
            } else {
                plugin.logger.info("File type is local.")
            }

            // 以降は互いに独立した処理のため並列に実行する
            coroutineScope {
                // フォントの取得（初回はダウンロード）は時間がかかるため最初に開始する
                val emojiFontJob =
                    launch {
                        val emojiFont = EmojiFontLoader.load(localConfig.font)
                        loadKoinModules(module { single<EmojiFont> { emojiFont } })
                    }
                launch { LangUtils.loadLocale() }
                launch {
                    // 最初の /stamp でメインスレッドが止まらないよう、画像デコーダーの初期化を先に済ませる
                    emojiFontJob.join()
                    EmojiImageWarmup.warmUp(get<EmojiFont>(), get<Properties>(), plugin.logger)
                }
                launch {
                    // sanitizeRandomConfigがフォントに依存するため、フォントの登録を待つ
                    emojiFontJob.join()
                    if (localConfig.storage.type == FileType.LOCAL) {
                        loadConfigForSingle()
                    } else {
                        loadConfigForProxy()
                    }
                }
                launch {
                    makeFolder()
                    loadImages()
                }
            }
        }
    }

    /**
     * config.json を読み込み、必要なら移行・既定値の補完をしてファイルへ書き戻す。Koin には登録しない。
     *
     * 手順: version の読み取り（デコード前）→ 対応しない major の拒否 → 移行 → デコード → 検証 → 必要なときだけ書き込み。
     * 検証までに例外が出た場合は、ファイルに触れない。
     *
     * @param configFile config.json
     * @return 読み込んだ設定
     */
    private fun readLocalConfig(configFile: File): LocalConfig {
        if (!configFile.exists()) {
            // 新規作成時は最新の version が入るため、移行もバックアップも不要
            configFile.parentFile.mkdirs()
            writeConfig(configFile, json.encodeToJsonElement(LocalConfig()))
        }
        val rawConfig = configFile.readText()
        val rawObject =
            runCatching { json.parseToJsonElement(rawConfig) }.getOrNull() as? JsonObject
                ?: throw IllegalStateException(
                    "config.json is not valid JSON (expected an object at the top level). The file was not modified."
                )
        // LocalConfig.version には既定値があるため、バージョンは必ずデコード前の生の JSON から読む
        val from = ConfigMigrator.readVersion(rawObject)
        val current = ConfigMigrator.CURRENT
        if (from.major > current.major) {
            throw IllegalStateException(
                "config.json version $from is not supported (this MineStamp supports ${current.major}.x). " +
                    "Refusing to load; update MineStamp or restore a backup."
            )
        }
        // 同じ major で新しい版は ignoreUnknownKeys で読めるが、書き戻すと新しいキーが消えるため書き換えない
        val loadReadOnly = from > current
        if (loadReadOnly) {
            plugin.logger.warning(
                "config.json version $from is newer than supported ($current); loading read-only, the file will not be rewritten."
            )
        }
        val migrated = from < current
        if (from == ConfigMigrator.LEGACY) {
            plugin.logger.info(
                "config.json has no \"version\"; treating it as legacy ($from) and upgrading to $current."
            )
        }
        val migratedJson = if (migrated) ConfigMigrator.migrate(rawObject, from) else rawObject
        val localConfig = json.decodeFromJsonElement<LocalConfig>(migratedJson)
        // 以前は !! による NPE になっていたため、原因が分かる例外にする
        if (localConfig.storage.type == FileType.S3 && localConfig.storage.s3 == null) {
            throw IllegalStateException("storage.type is S3 but storage.s3 is missing in config.json")
        }
        // ここから先はファイルと Koin を更新する（検証を通った後だけ）
        readOnly = loadReadOnly
        if (!loadReadOnly) {
            val encoded = json.encodeToJsonElement(localConfig)
            if (migrated) {
                // 移行時は正規のキー順で書き出す。LocalConfig が知らないキー（平らな boop の値など）は消えるが、バックアップに残る
                persistMigratedConfig(configFile, from, encoded)
            } else if (hasMissingKeys(migratedJson, encoded)) {
                // 同じスキーマで欠けているキーだけを既定値で補う。既存のキーの値と並び順、未知のキーはそのまま残す
                runCatching { writeConfig(configFile, mergeMissingKeys(migratedJson, encoded)) }
                    .onSuccess { plugin.logger.info("Added missing default settings to config.json.") }
                    .onFailure { plugin.logger.warning("Failed to write config.json: ${it.message}") }
            }
        }
        return localConfig
    }

    /**
     * 移行した config.json を、元のファイルをバックアップしてから書き込む。
     *
     * 失敗してもメモリ上の設定で動作を続ける（移行は冪等なので、次回の読み込みで再び移行される）。
     *
     * @param file config.json
     * @param from 移行前のバージョン（バックアップのファイル名に使う）
     * @param config 書き込む内容
     */
    private fun persistMigratedConfig(
        file: File,
        from: KotlinVersion,
        config: JsonElement
    ) {
        try {
            val backup = backupConfig(file, from)
            plugin.logger.info("Backed up config.json to ${backup.name} (contains S3 credentials; keep it private).")
            writeConfig(file, config)
            // 1.0.0 への移行だけキーの対応を案内する（それ以降の段は追加時にここへ足す）
            val changes =
                if (from < KotlinVersion(1, 0, 0)) {
                    ": type -> storage.type, s3Config -> storage.s3, " +
                        "stamp.second -> stamp.durationSeconds, stamp.waitSecond -> stamp.cooldownSeconds."
                } else {
                    "."
                }
            plugin.logger.info("Migrated config.json $from -> ${ConfigMigrator.CURRENT}$changes")
        } catch (e: IOException) {
            plugin.logger.warning(
                "Failed to back up or rewrite config.json; using the migrated settings in memory: ${e.message}"
            )
        }
    }

    /**
     * config.json を同じフォルダーの config.backup-<from>-<日時>.json に複製する。
     *
     * 既存のバックアップは上書きせず、同名があれば -1、-2… を付ける。S3 には上げない。
     *
     * @param file config.json
     * @param from 移行前のバージョン
     * @return 作成したバックアップのファイル
     */
    private fun backupConfig(
        file: File,
        from: KotlinVersion
    ): File {
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val baseName = "config.backup-$from-$timestamp"
        val dir = file.absoluteFile.parentFile
        // 同じ秒に複数回移行しても既存のバックアップを消さないよう、空いている名前を探す
        val target =
            generateSequence(0) { it + 1 }
                .map { index -> dir.resolve(if (index == 0) "$baseName.json" else "$baseName-$index.json") }
                .first { !it.exists() }
        // 権限も複製して、secretKey を含むファイルが元より緩い権限にならないようにする
        Files.copy(file.toPath(), target.toPath(), StandardCopyOption.COPY_ATTRIBUTES)
        return target
    }

    /**
     * config.json を一時ファイルに書いてから置き換える（書き込み途中で壊れたファイルを残さない）。
     *
     * @param file config.json
     * @param config 書き込む内容
     */
    private fun writeConfig(
        file: File,
        config: JsonElement
    ) {
        val tmp = file.resolveSibling("${file.name}.tmp").toPath()
        Files.writeString(tmp, json.encodeToString(config))
        try {
            // 管理者が設定したパーミッション（S3 の秘密鍵を守る chmod 600 など）を置き換え後も保つ
            if (file.exists()) {
                // POSIX 非対応のファイルシステム（Windows など）では UnsupportedOperationException になるため無視する
                runCatching { Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(file.toPath())) }
            }
            try {
                Files.move(tmp, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                // アトミックな移動に対応しないファイルシステムでは、通常の置き換えにする
                Files.move(tmp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            // 移動に失敗した場合に、秘密情報を含む一時ファイルを残さない（移動済みなら何もしない）
            Files.deleteIfExists(tmp)
        }
    }

    /**
     * 既存の設定に、既定値付きで書き出した設定のキーが欠けているかを再帰的に調べる。
     *
     * オブジェクト同士のときだけ中まで比較する。値の型の違い（null と オブジェクトなど）は管理者の設定として尊重し、欠落とはみなさない。
     *
     * @param existing ファイルから読んだ設定
     * @param defaults 現在の設定を既定値込みで書き出したもの
     * @return 1 つでも欠けているキーがあれば true
     */
    internal fun hasMissingKeys(
        existing: JsonElement,
        defaults: JsonElement
    ): Boolean {
        if (existing !is JsonObject || defaults !is JsonObject) return false
        return defaults.any { (key, defaultValue) ->
            val value = existing[key] ?: return@any true
            hasMissingKeys(value, defaultValue)
        }
    }

    /**
     * 既存の設定に、既定値の側にしか無いキーを再帰的に書き足す。
     *
     * 既存のキーは値も並び順もそのまま残し、LocalConfig が知らないキーも消さない。
     * オブジェクト同士のときだけ中まで書き足し、値の型の違いは管理者の設定として尊重する（[hasMissingKeys] と同じ方針）。
     *
     * @param existing ファイルから読んだ設定
     * @param defaults 現在の設定を既定値込みで書き出したもの
     * @return 欠けていたキーを書き足した設定
     */
    internal fun mergeMissingKeys(
        existing: JsonElement,
        defaults: JsonElement
    ): JsonElement {
        if (existing !is JsonObject || defaults !is JsonObject) return existing
        val merged = existing.toMutableMap()
        defaults.forEach { (key, defaultValue) ->
            // 既にあるキーは中身だけを再帰的に補い、無いキーは既定値を足す
            merged[key] = existing[key]?.let { mergeMissingKeys(it, defaultValue) } ?: defaultValue
        }
        return JsonObject(merged)
    }

    private fun ensureBucket() {
        val s3 = getS3Client()
        val s3Config = get<LocalConfig>().storage.s3 ?: throw IllegalStateException("S3 config is not found")
        if (!s3.bucketExists(s3Config.bucket)) {
            s3.createBucket { it.bucket(s3Config.bucket) }
        }
    }

    private fun loadConfigForSingle() {
        val randomConfigFile = plugin.dataFolder.resolve("random.json")
        val playerDefaultConfigFile = plugin.dataFolder.resolve("player-default.json")
        if (!randomConfigFile.exists()) {
            randomConfigFile.parentFile.mkdirs()
            randomConfigFile.createNewFile()
            val resourceStream = plugin.javaClass.getResourceAsStream("/default-random.json")
            if (resourceStream != null) {
                randomConfigFile.writeText(resourceStream.bufferedReader().readText())
            } else {
                plugin.logger.warning("default-random.json is not found.")
            }
        }
        if (!playerDefaultConfigFile.exists()) {
            val defaultPlayerConfig = PlayerDefaultEmojiConfigData()
            playerDefaultConfigFile.parentFile.mkdirs()
            playerDefaultConfigFile.createNewFile()
            playerDefaultConfigFile.writeText(json.encodeToString(defaultPlayerConfig))
        }
        val randomConfig =
            sanitizeRandomConfig(json.decodeFromString<HashMap<String, Int>>(randomConfigFile.readText()))
        val playerDefaultConfig =
            migratePlayerDefaultConfig(playerDefaultConfigFile.readText()) {
                playerDefaultConfigFile.writeText(it)
            }
        loadKoinModules(
            module {
                single { randomConfig }
                single { playerDefaultConfig }
            }
        )
    }

    private suspend fun loadConfigForProxy() =
        coroutineScope {
            val s3 = getS3Client()
            val s3Config = get<LocalConfig>().storage.s3 ?: throw IllegalStateException("S3 config is not found")

            // random.jsonとplayer-default.jsonは独立しているため並列に初期化・取得する
            val randomConfigDeferred =
                async {
                    if (!s3.objectExists(s3Config.bucket, "random.json")) {
                        val defaultRandom =
                            plugin.javaClass.getResourceAsStream("/default-random.json")
                                ?: throw IllegalStateException("default-random.json is not found")
                        s3.putObject(
                            { it.bucket(s3Config.bucket).key("random.json") },
                            RequestBody.fromBytes(defaultRandom.use { stream -> stream.readAllBytes() })
                        )
                    }
                    sanitizeRandomConfig(
                        json.decodeFromString<HashMap<String, Int>>(
                            s3.getObjectAsString(s3Config.bucket, "random.json")
                        )
                    )
                }
            val playerDefaultConfigDeferred =
                async {
                    if (!s3.objectExists(s3Config.bucket, "player-default.json")) {
                        val defaultPlayerConfig = PlayerDefaultEmojiConfigData()
                        s3.putObject(
                            { it.bucket(s3Config.bucket).key("player-default.json") },
                            RequestBody.fromString(json.encodeToString(defaultPlayerConfig))
                        )
                    }
                    migratePlayerDefaultConfig(
                        s3.getObjectAsString(s3Config.bucket, "player-default.json")
                    ) { migratedText ->
                        s3.putObject(
                            { it.bucket(s3Config.bucket).key("player-default.json") },
                            RequestBody.fromString(migratedText)
                        )
                    }
                }

            val randomConfig = randomConfigDeferred.await()
            val playerDefaultConfig = playerDefaultConfigDeferred.await()
            loadKoinModules(
                module {
                    single { randomConfig }
                    single { playerDefaultConfig }
                }
            )
        }

    // 既存サーバーのrandom.jsonにはフォント更新で描画できなくなった絵文字が残り得るため、
    // 抽選対象からメモリ上で除外する（ファイルは管理者のデータなので書き換えない）
    private fun sanitizeRandomConfig(randomConfig: HashMap<String, Int>): HashMap<String, Int> {
        val unrenderable = randomConfig.keys.filter { StampManager.isUnrenderableEmoji(it) }
        if (unrenderable.isNotEmpty()) {
            plugin.logger.warning(
                "random.json contains ${unrenderable.size} emoji(s) that cannot be rendered; they are excluded from random tickets."
            )
            unrenderable.forEach(randomConfig::remove)
        }
        return randomConfig
    }

    // 旧フォーマットのplayer-default.json（描画パラメータを含む）を検出したら、
    // パラメータをconfig.jsonのstampセクションへ移し、player-default.jsonをdefaultEmojiのみに書き換える。
    // player-default.json 側の旧キー名（second / waitSecond）はそのまま読む
    private fun migratePlayerDefaultConfig(
        rawText: String,
        persist: (String) -> Unit
    ): PlayerDefaultEmojiConfigData {
        val data = json.decodeFromString<PlayerDefaultEmojiConfigData>(rawText)
        val jsonObject = json.parseToJsonElement(rawText).jsonObject
        val legacyKeys = listOf("second", "size", "particleSize", "accuracy", "waitSecond")
        if (legacyKeys.none { it in jsonObject }) return data
        val localConfig = get<LocalConfig>()
        val current = localConfig.stamp
        val migrated =
            StampRenderConfig(
                durationSeconds = jsonObject["second"]?.jsonPrimitive?.int ?: current.durationSeconds,
                cooldownSeconds = jsonObject["waitSecond"]?.jsonPrimitive?.double ?: current.cooldownSeconds,
                size = jsonObject["size"]?.jsonPrimitive?.double ?: current.size,
                particleSize = jsonObject["particleSize"]?.jsonPrimitive?.double ?: current.particleSize,
                accuracy = jsonObject["accuracy"]?.jsonPrimitive?.int ?: current.accuracy
            )
        val newConfig = localConfig.copy(stamp = migrated)
        // 新しい minor 版を読み取り専用で読み込んだ場合は、新しい版のキーを消さないよう config.json を書き換えない
        if (!readOnly) {
            val configFile = plugin.dataFolder.resolve("config.json")
            // stamp セクションだけを差し替え、その他のキー（未知のキーを含む）と並び順は残す
            val existing = json.parseToJsonElement(configFile.readText()).jsonObject
            writeConfig(configFile, JsonObject(existing + ("stamp" to json.encodeToJsonElement(migrated))))
            // config.json に値を移した後でだけ player-default.json から旧キーを消す（先に消すと値が失われる）
            persist(json.encodeToString(data))
            plugin.logger.info("Migrated stamp render settings from player-default.json to config.json.")
        } else {
            plugin.logger.info(
                "Using legacy stamp render settings from player-default.json (config.json is read-only; not migrated)."
            )
        }
        loadKoinModules(module { single { newConfig } })
        return data
    }

    /**
     * random.jsonから描画できない絵文字を削除してファイル（またはS3オブジェクト）へ書き戻す。
     * 抽選対象のKoinモジュールも更新する。削除したコードの一覧を返す。
     */
    fun purgeRandomConfigFile(): List<String> {
        val localConfig = get<LocalConfig>()
        val raw =
            if (localConfig.storage.type == FileType.LOCAL) {
                plugin.dataFolder.resolve("random.json").readText()
            } else {
                val s3Config = localConfig.storage.s3 ?: throw IllegalStateException("S3 config is not found")
                getS3Client().getObjectAsString(s3Config.bucket, "random.json")
            }
        val randomConfig = json.decodeFromString<HashMap<String, Int>>(raw)
        val removed = randomConfig.keys.filter { StampManager.isUnrenderableEmoji(it) }.sorted()
        if (removed.isEmpty()) return emptyList()
        removed.forEach(randomConfig::remove)
        val newText = json.encodeToString(randomConfig)
        if (localConfig.storage.type == FileType.LOCAL) {
            plugin.dataFolder.resolve("random.json").writeText(newText)
        } else {
            val s3Config = localConfig.storage.s3!!
            getS3Client().putObject(
                { it.bucket(s3Config.bucket).key("random.json") },
                RequestBody.fromString(newText)
            )
        }
        loadKoinModules(module { single { randomConfig } })
        return removed
    }

    private fun makeFolder() {
        if (!plugin.dataFolder.exists()) {
            plugin.dataFolder.mkdir()
        }
        if (!plugin.dataFolder.resolve("image").exists()) {
            plugin.dataFolder.resolve("image").mkdir()
            val file = plugin.dataFolder.resolve("image").resolve("test.jpg")
            val inputStream = plugin.javaClass.classLoader.getResourceAsStream("test.jpg")
            if (inputStream != null) {
                file.writeBytes(inputStream.readAllBytes())
            }
        }
        if (get<LocalConfig>().storage.type == FileType.S3) {
            val s3Client = getS3Client()
            val s3Config = get<LocalConfig>().storage.s3!!
            if (!s3Client.objectExists(s3Config.bucket, "image/test.jpg")) {
                s3Client.putObject({ it.bucket(s3Config.bucket).key("image/") }, RequestBody.empty())
                val inputStream =
                    plugin.javaClass.classLoader.getResourceAsStream("test.jpg")
                        ?: throw IllegalStateException("test.jpg is not found")
                s3Client.putObject(
                    { it.bucket(s3Config.bucket).key("image/test.jpg") },
                    RequestBody.fromBytes(inputStream.use { stream -> stream.readAllBytes() })
                )
            }
        }
    }

    // 呼び出し元（loadConfig）のDispatchers.IOコンテキストで実行する。
    // 以前はplugin.launch（メインスレッド）でS3のブロッキングIOを行っていた
    private fun loadImages() {
        val localConfig = get<LocalConfig>()
        val imageList =
            if (localConfig.storage.type == FileType.LOCAL) {
                plugin.dataFolder
                    .resolve("image")
                    .listFiles()
                    ?.map { it.name } ?: emptyList()
            } else {
                val s3Client = getS3Client()
                val s3Config = localConfig.storage.s3 ?: throw IllegalStateException("S3 config is not found")
                s3Client
                    .listObjectsV2Paginator { it.bucket(s3Config.bucket).prefix("image/") }
                    .contents()
                    .map { it.key().removePrefix("image/") }
                    .filter { it.isNotEmpty() }
            }
        loadKoinModules(
            module {
                single { ImageListData(imageList) }
            }
        )
    }
}