package net.ryuya_dev.darkapps.compat

import java.io.*
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 世代単位で DexKit 探索結果を永続化するストア。
 * 途中中断 ("interrupted") は上限回数まで再探索を許可し、クラッシュループを抑止しつつ回復を可能にする。
 */
class GenerationStore(
    private val directory: File,
    private val maxInterruptedAttempts: Int = DEFAULT_MAX_INTERRUPTED_ATTEMPTS,
) {
    init {
        require(maxInterruptedAttempts >= 1) { "中断リトライ上限は 1 以上である必要があります" }
    }

    data class Result(val state: String, val bindings: Map<String, String?> = emptyMap())

    /**
     * 確定済みの既存キャッシュを読み込む。
     * 未確定の中断状態（再試行可能回数未満）の場合は null を返し、再探索を促す。
     */
    fun readExisting(generation: String): Result? {
        val file = File(directory, digest(generation) + ".bin")
        if (!file.exists()) return null
        val existing = read(file)
        if (existing.state == "interrupted") {
            val attempts = interruptedAttempts(existing)
            return if (attempts >= maxInterruptedAttempts) Result("interrupted") else null
        }
        return existing
    }

    private fun <T> locked(generation: String, block: (File) -> T): T {
        // 別プロセスと同時にディレクトリを作成すると mkdirs() が false を返す場合があるため再確認する。
        check(directory.isDirectory || directory.mkdirs() || directory.isDirectory) {
            "Cache directory unavailable"
        }
        val key = digest(generation)
        return synchronized(
            locks.computeIfAbsent(File(directory, "$key.bin").absolutePath) { Any() },
        ) {
            FileChannel.open(
                    File(directory, "$key.lock").toPath(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                )
                .use { channel ->
                    channel.lock().use { block(File(directory, "$key.bin")) }
                }
        }
    }

    /**
     * キャッシュ済みの結果を返すか、未確定であれば探索を実行して永続化する。
     * 前回が途中中断であった場合も、上限回数に達するまでは再探索を許可する。
     */
    fun readOrExplore(generation: String, explore: () -> Map<String, String?>): Result =
        locked(generation) { file ->
            val nextAttempt =
                if (file.exists()) {
                    val existing = read(file)
                    if (existing.state != "interrupted") return@locked existing
                    val attempts = interruptedAttempts(existing)
                    if (attempts >= maxInterruptedAttempts) return@locked Result("interrupted")
                    attempts + 1
                } else {
                    1
                }
            // ネイティブ探索前に試行回数を永続化し、繰り返し異常終了時の無限再探索を防ぐ。
            write(file, Result("interrupted", mapOf(INTERRUPTED_ATTEMPTS_KEY to nextAttempt.toString())))
            val result =
                try {
                    Result("ready", explore())
                } catch (_: Exception) {
                    Result("failed")
                } catch (_: LinkageError) {
                    Result("native-unavailable")
                }
            write(file, result)
            result
        }

    /**
     * 指定した最新世代以外の古いキャッシュファイル (.bin / .lock / .tmp) を削除する。
     */
    fun pruneExcept(activeGeneration: String): Int {
        if (!directory.isDirectory) return 0
        val activeDigest = digest(activeGeneration)
        var removed = 0
        val entries = directory.listFiles().orEmpty()
        for (entry in entries) {
            if (!entry.isFile) continue
            val name = entry.name
            val isManagedFile =
                name.endsWith(".bin") || name.endsWith(".lock") || name.endsWith(".tmp")
            if (!isManagedFile) continue
            val prefix = name.substringBefore('.')
            if (prefix != activeDigest && entry.delete()) {
                removed++
            }
        }
        return removed
    }

    /**
     * 手動リセット時などにストア配下のキャッシュファイルを全消去し、再探索可能な状態に戻す。
     */
    fun clear(): Int {
        if (!directory.isDirectory) return 0
        var removed = 0
        for (entry in directory.listFiles().orEmpty()) {
            if (!entry.isFile) continue
            val name = entry.name
            val isManagedFile =
                name.endsWith(".bin") || name.endsWith(".lock") || name.endsWith(".tmp")
            if (isManagedFile && entry.delete()) {
                removed++
            }
        }
        return removed
    }

    data class ExternalClaim(val result: Result, val token: String?)

    /** ホストプロセス側で探索を実行する場合も、キャッシュファイルの所有権はモジュール側で管理する。 */
    fun beginExternal(generation: String): ExternalClaim =
        locked(generation) { file ->
            if (file.exists()) {
                val result = read(file)
                return@locked ExternalClaim(
                    if (result.state == "interrupted") Result("interrupted") else result,
                    null,
                )
            }
            val token = java.util.UUID.randomUUID().toString()
            write(file, Result("interrupted", mapOf("claim" to token)))
            ExternalClaim(Result("interrupted"), token)
        }

    /** 重複・期限切れのクレイムで完了済み結果が上書きされないようにする。 */
    fun finishExternal(generation: String, token: String, result: Result): Boolean =
        locked(generation) { file ->
            require(result.state in setOf("ready", "failed", "native-unavailable"))
            if (!file.exists()) return@locked false
            val current = read(file)
            if (current.state != "interrupted" || current.bindings["claim"] != token)
                return@locked false
            write(file, result)
            true
        }

    private fun interruptedAttempts(result: Result): Int =
        result.bindings[INTERRUPTED_ATTEMPTS_KEY]?.toIntOrNull()?.coerceAtLeast(1) ?: 1

    private fun read(file: File): Result =
        try {
            check(file.length() <= MAX_BYTES)
            decode(file.readBytes())
        } catch (_: Exception) {
            Result("corrupt")
        }

    private fun write(file: File, result: Result) {
        val bytes = encode(result)
        val pending = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(pending).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        Files.move(
            pending.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    companion object {
        private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
        const val MAX_BYTES = 16 * 1024 * 1024
        const val DEFAULT_MAX_INTERRUPTED_ATTEMPTS = 3
        private const val INTERRUPTED_ATTEMPTS_KEY = "__attempts"
        private const val MAGIC = 0x4f554431

        fun digest(value: String): String {
            val bytes =
                MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            val hex = "0123456789abcdef"
            val output = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val byte = bytes[i].toInt() and 255
                output[i * 2] = hex[byte ushr 4]
                output[i * 2 + 1] = hex[byte and 15]
            }
            return output.concatToString()
        }

        fun encode(result: Result): ByteArray =
            ByteArrayOutputStream()
                .also { bytes ->
                    GZIPOutputStream(bytes).use { gzip ->
                        DataOutputStream(gzip).use { out ->
                            require(result.bindings.size <= 40_000)
                            out.writeInt(MAGIC)
                            out.writeUTF(result.state)
                            out.writeInt(result.bindings.size)
                            for ((key, value) in result.bindings.toSortedMap()) {
                                require(key.length <= 4096 && (value?.length ?: 0) <= 4096)
                                out.writeUTF(key)
                                out.writeBoolean(value != null)
                                if (value != null) out.writeUTF(value)
                            }
                        }
                    }
                }
                .toByteArray()

        fun decode(bytes: ByteArray): Result {
            require(bytes.size <= MAX_BYTES)
            // Java シリアライズを使わず、サイズ上限を検証しながら展開・パースする。
            val expanded =
                GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(out.size() + count <= MAX_BYTES)
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
            return DataInputStream(ByteArrayInputStream(expanded)).use { input ->
                require(input.readInt() == MAGIC)
                val state = input.readUTF()
                require(state in setOf("ready", "failed", "interrupted", "native-unavailable"))
                val count = input.readInt()
                require(count in 0..40_000)
                val map = linkedMapOf<String, String?>()
                repeat(count) {
                    val key = input.readUTF()
                    require(key.length <= 4096 && !map.containsKey(key))
                    val value = if (input.readBoolean()) input.readUTF() else null
                    require((value?.length ?: 0) <= 4096)
                    map[key] = value
                }
                require(input.available() == 0)
                Result(state, map)
            }
        }
    }
}
