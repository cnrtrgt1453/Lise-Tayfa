package com.cotx.app.data.repository

import android.util.Log
import com.cotx.app.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bildirim sunucusuna (push-worker/) "yeni kayıt var" der; sunucu alıcının telefonuna anlık bildirim yollar.
 * Yalnızca kaydın kimliği gönderilir; metni ve alıcıyı sunucu Firestore'daki kayıttan okur.
 *
 * Adres (BuildConfig.PUSH_RELAY_URL) boşsa hiçbir şey yapmaz. Şu an yalnızca test derlemesinde doludur.
 * Başarısızlık asıl işlemi etkilemez: kayıt zaten uygulama içinde görünür.
 */
object PushRelay {
    private const val TAG = "PushRelay"
    /** Sunucudaki MAX_IDS ile aynı */
    private const val MAX_IDS = 20
    private const val BATCH_DELAY_MS = 300L
    private const val TIMEOUT_MS = 10_000
    /** Her denemeden önceki bekleme; toplam süre sunucunun 10 dakikalık sınırının çok altında kalır */
    private val RETRY_DELAYS_MS = longArrayOf(0, 2_000, 8_000, 30_000)

    private val enabled = BuildConfig.PUSH_RELAY_URL.isNotEmpty()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingIds = LinkedHashSet<String>()

    /** Art arda yazılan bildirimler (ör. tüm takipçilere) tek istekte toplanır */
    fun notificationCreated(id: String) {
        if (!enabled) return
        val first = synchronized(pendingIds) {
            pendingIds.add(id)
            pendingIds.size == 1
        }
        if (!first) return
        scope.launch {
            delay(BATCH_DELAY_MS)
            val ids = synchronized(pendingIds) { pendingIds.toList().also { pendingIds.clear() } }
            ids.chunked(MAX_IDS).forEach { post(JSONObject().put("notificationIds", JSONArray(it))) }
        }
    }

    fun messageCreated(roomId: String, messageId: String) {
        if (!enabled) return
        scope.launch { post(JSONObject().put("roomId", roomId).put("messageId", messageId)) }
    }

    /**
     * Bağlantı ya da sunucu hatasında birkaç kez yeniden dener. Yanıt yolda kaybolduysa bile bildirim
     * iki kez gitmez: sunucu her kaydı yalnızca bir kez gönderir.
     */
    private suspend fun post(body: JSONObject) {
        for (wait in RETRY_DELAYS_MS) {
            delay(wait)
            val code = try {
                send(body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Bildirim sunucusuna ulaşılamadı: ${e.javaClass.simpleName}")
                continue
            }
            if (code == HttpURLConnection.HTTP_OK) return
            Log.w(TAG, "Bildirim sunucusu $code döndü")
            if (code < 500) return // istek hatalı ya da yetkisiz: yeniden denemek sonucu değiştirmez
        }
    }

    private suspend fun send(body: JSONObject): Int {
        val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
            ?: return HttpURLConnection.HTTP_UNAUTHORIZED
        val connection = URL(BuildConfig.PUSH_RELAY_URL + "/push").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}
