package net.ryuya_dev.darkapps.compat

import android.content.Context
import android.net.Uri
import android.os.Bundle
import org.luckypray.dexkit.DexKitBridge

/**
 * 機能固有のコールグラフ探索結果をキャッシュするユーティリティ。
 * 不安定クライアント経由でモジュール側 Provider と通信し、ネイティブ読込も3段階で安全に行う。
 */
object DexRuntimeCache {
    @Volatile private var hostContext: Context? = null

    fun configure(context: Context) {
        hostContext = context
    }

    fun query(
        apk: String,
        rule: String,
        block: (DexKitBridge) -> Map<String, String?>,
    ): Map<String, String?> {
        val context = checkNotNull(hostContext) { "Discovery cache not configured" }
        val uri = Uri.parse("content://${DexKitConfig.MODULE_ID}.dexkit/ready")
        val request =
            Bundle().apply {
                putString("apk", apk)
                putString("rule", rule)
            }
        val start =
            checkNotNull(callUnstable(context, uri, "feature_begin", context.packageName, request))
        val token = start.getString("token")
        val result =
            if (token == null) {
                GenerationStore.decode(checkNotNull(start.getByteArray("snapshot")))
            } else {
                val explored =
                    try {
                        DexKitNative.load(context)
                        DexKitBridge.create(apk).use { bridge ->
                            bridge.setThreadNum(2)
                            GenerationStore.Result("ready", block(bridge))
                        }
                    } catch (_: Exception) {
                        GenerationStore.Result("failed")
                    } catch (_: LinkageError) {
                        GenerationStore.Result("native-unavailable")
                    }
                val bytes = GenerationStore.encode(explored)
                check(bytes.size <= 512 * 1024) { "Feature result too large" }
                request.putString("token", token)
                request.putByteArray("snapshot", bytes)
                val saved = callUnstable(context, uri, "feature_finish", context.packageName, request)
                check(saved?.getBoolean("saved") == true) { "Discovery claim changed" }
                explored
            }
        check(result.state == "ready") { "Discovery unavailable for this version: ${result.state}" }
        return result.bindings
    }

    private fun callUnstable(
        context: Context,
        uri: Uri,
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        val client =
            context.contentResolver.acquireUnstableContentProviderClient(uri) ?: return null
        return try {
            client.call(method, arg, extras)
        } finally {
            runCatching { client.close() }
        }
    }

    fun list(values: Map<String, String?>, key: String): List<String> =
        (0 until (values["$key.count"]?.toInt() ?: 0)).map { checkNotNull(values["$key.$it"]) }

    fun putList(values: MutableMap<String, String?>, key: String, list: List<String>) {
        values["$key.count"] = list.size.toString()
        list.forEachIndexed { index, value -> values["$key.$index"] = value }
    }
}
