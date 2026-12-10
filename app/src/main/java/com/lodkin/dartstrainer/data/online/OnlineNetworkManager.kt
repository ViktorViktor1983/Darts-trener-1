package com.lodkin.dartstrainer.data.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

data class OnlineInvite(
    val id: String,
    val fromUser: String,
    val matchId: String,
    val inviteType: String
)

data class GameStateRecord(
    val id: String,
    val matchId: String,
    val gameType: String,
    val stateJson: String,
    val player1Id: String,
    val player2Id: String
)

data class GameStateSyncResult(
    val success: Boolean,
    val errorMessage: String? = null
)

data class ChatMessageRecord(
    val id: String,
    val fromUser: String,
    val text: String,
    val created: String
)

enum class FriendStatus { ONLINE, PLAYING, OFFLINE }

object OnlineNetworkManager {
    private const val BASE_URL = "http://179.236.147.116:8090"
    private const val PLAYERS_URL = "$BASE_URL/api/collections/players/records"
    private const val INVITES_URL = "$BASE_URL/api/collections/invites/records"
    private const val GAME_STATES_URL = "$BASE_URL/api/collections/game_states/records"
    private const val MESSAGES_URL = "$BASE_URL/api/collections/messages/records"

    // Присутствие: активен, если heartbeat был не позже 120 секунд назад
    private const val PRESENCE_TTL_MS = 120_000L
    private val playerIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun checkConnection(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$BASE_URL/api/health").get().build()
            client.newCall(request).execute().use { response -> response.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun checkNicknameExists(nickname: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"
            
            val request = Request.Builder().url(checkUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        return@withContext (items != null && items.length() > 0)
                    }
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    // ── ХЕШИРОВАНИЕ ПАРОЛЕЙ ──
    // Формат хранения: "sha256|<salt>|<hex>" — открытый пароль в базе больше не хранится.
    // Легаси-пароли (открытый текст) сравниваются как есть и мигрируют на хеш при первом входе.

    private fun sha256Hex(value: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun hashPassword(password: String): String {
        val salt = UUID.randomUUID().toString().replace("-", "").take(16)
        return "sha256|$salt|" + sha256Hex(salt + password)
    }

    private fun isHashedPassword(stored: String): Boolean =
        stored.startsWith("sha256|") && stored.split("|").size == 3

    private fun verifyPassword(stored: String, entered: String): Boolean {
        if (!isHashedPassword(stored)) return stored == entered // легаси: открытый пароль
        val parts = stored.split("|")
        if (parts.size != 3) return false
        return sha256Hex(parts[1] + entered).equals(parts[2], ignoreCase = true)
    }

    // Обновленная регистрация (сохраняем настройки приглашений)
    suspend fun registerPlayer(nickname: String, level: Int, password: String, allowGlobal: Boolean, allowPrivate: Boolean): String? = withContext(Dispatchers.IO) {
        try {
            val lowerName = nickname.lowercase()
            val checkName = lowerName.replace("_", "")
            
            if (lowerName != "admin_viktor") {
                if (checkName.contains("adm") || checkName.contains("адм")) {
                    return@withContext "Никнейм содержит запрещенные буквы (adm/адм)"
                }
            }

            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"
            
            val checkRequest = Request.Builder().url(checkUrl).get().build()
            var existingPlayer: JSONObject? = null
            var existingId: String? = null

            client.newCall(checkRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            existingPlayer = items.getJSONObject(0)
                            existingId = existingPlayer?.optString("id")
                        }
                    }
                } else {
                    return@withContext "Ошибка проверки: ${response.code}"
                }
            }

            // Пароль хранится только в виде хеша: sha256|salt|hex
            val payload = JSONObject().apply {
                put("nickname", nickname)
                put("level", level)
                put("allow_global", allowGlobal)
                put("allow_private", allowPrivate)
            }

            if (existingId != null) {
                val dbPassword = existingPlayer?.optString("password") ?: ""
                
                if (dbPassword.isNotBlank()) {
                    if (!verifyPassword(dbPassword, password)) {
                        return@withContext "Неверный пароль"
                    }
                    // Легаси-пароль (открытый текст) — незаметно мигрируем на хеш
                    if (!isHashedPassword(dbPassword) && password.isNotBlank()) {
                        payload.put("password", hashPassword(password))
                    }
                } else if (password.isBlank()) {
                    return@withContext "Этот никнейм уже занят. Введите пароль, чтобы войти."
                } else {
                    payload.put("password", hashPassword(password))
                }

                val updateRequest = Request.Builder().url("$PLAYERS_URL/$existingId").patch(payload.toString().toRequestBody(JSON)).build()
                client.newCall(updateRequest).execute().use { response ->
                    if (response.isSuccessful) return@withContext null
                    else {
                        val err = response.body?.string() ?: ""
                        return@withContext "Ошибка обновления: ${response.code} $err"
                    }
                }
            } else {
                if (password.isNotBlank()) payload.put("password", hashPassword(password))
                val createRequest = Request.Builder().url(PLAYERS_URL).post(payload.toString().toRequestBody(JSON)).build()
                client.newCall(createRequest).execute().use { response ->
                    if (response.isSuccessful) return@withContext null
                    else {
                        val err = response.body?.string() ?: ""
                        return@withContext "Ошибка создания: ${response.code} $err"
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext "Исключение: ${e.message}"
        }
    }

    // Обновленная функция поиска (учитываем, кто хочет получать приглашения)
    suspend fun findMatchingOpponents(myNickname: String, levels: List<Int>, isGlobal: Boolean): List<String> = withContext(Dispatchers.IO) {
        try {
            val levelsFilter = levels.joinToString(" || ") { "level=$it" }
            val settingFilter = if (isGlobal) "&& allow_global = true" else "&& allow_private = true"
            val filter = "(nickname!='$myNickname' && ($levelsFilter) $settingFilter)"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$PLAYERS_URL?filter=$encodedFilter"
            
            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<String>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            result.add(items.getJSONObject(i).optString("nickname"))
                        }
                    }
                }
            }
            result
        } catch (e: Exception) { emptyList() }
    }

    // ── ПРИСУТСТВИЕ (СТАТУСЫ ИГРОКОВ) ──

    private fun resolvePlayerId(nickname: String): String? {
        playerIdCache[nickname]?.let { return it }
        return try {
            val filter = "(nickname='${nickname.replace("'", "")}')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val request = Request.Builder().url("$PLAYERS_URL?filter=$encodedFilter").get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val items = JSONObject(body).optJSONArray("items") ?: return null
                if (items.length() == 0) return null
                val id = items.getJSONObject(0).optString("id")
                if (id.isBlank()) return null
                playerIdCache[nickname] = id
                id
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Отправляет heartbeat: last_seen_ms = сейчас, status = playing/idle. */
    suspend fun updatePresence(nickname: String, playing: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val id = resolvePlayerId(nickname) ?: return@withContext false
            val jsonBody = JSONObject().apply {
                put("last_seen_ms", System.currentTimeMillis())
                put("status", if (playing) "playing" else "idle")
            }.toString()
            val request = Request.Builder().url("$PLAYERS_URL/$id").patch(jsonBody.toRequestBody(JSON)).build()
            client.newCall(request).execute().use { response -> response.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    /** Возвращает статусы друзей по никнеймам одним запросом. Ненайденные — OFFLINE. */
    suspend fun getFriendPresences(nicknames: List<String>): Map<String, FriendStatus> = withContext(Dispatchers.IO) {
        if (nicknames.isEmpty()) return@withContext emptyMap()
        try {
            val filterParts = nicknames.mapNotNull { raw ->
                val clean = raw.trim().replace("'", "")
                if (clean.isBlank()) null else "nickname='$clean'"
            }
            if (filterParts.isEmpty()) return@withContext emptyMap()

            val filter = "(" + filterParts.joinToString(" || ") + ")"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$PLAYERS_URL?filter=$encodedFilter&perPage=200"
            val request = Request.Builder().url(url).get().build()

            val result = mutableMapOf<String, FriendStatus>()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        val now = System.currentTimeMillis()
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val obj = items.getJSONObject(i)
                                val nick = obj.optString("nickname")
                                val lastSeen = obj.optLong("last_seen_ms", 0L)
                                val isFresh = lastSeen > 0 && (now - lastSeen) <= PRESENCE_TTL_MS
                                val status = when {
                                    !isFresh -> FriendStatus.OFFLINE
                                    obj.optString("status") == "playing" -> FriendStatus.PLAYING
                                    else -> FriendStatus.ONLINE
                                }
                                if (nick.isNotBlank()) result[nick] = status
                            }
                        }
                    }
                }
            }
            for (n in nicknames) { if (n !in result) result[n] = FriendStatus.OFFLINE }
            result
        } catch (e: Exception) {
            nicknames.associateWith { FriendStatus.OFFLINE }
        }
    }

    suspend fun sendBroadcastInvites(fromUser: String, toUsers: List<String>, matchId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            var allSuccess = true
            for (toUser in toUsers) {
                val jsonBody = JSONObject().apply {
                    put("from_user", fromUser)
                    put("to_user", toUser)
                    put("status", "pending")
                    put("match_id", matchId)
                    put("invite_type", "global")
                }.toString()

                val request = Request.Builder().url(INVITES_URL).post(jsonBody.toRequestBody(JSON)).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) allSuccess = false
                }
            }
            allSuccess
        } catch (e: Exception) { false }
    }

    suspend fun sendSingleInvite(fromUser: String, toUser: String): String? = withContext(Dispatchers.IO) {
        try {
            // ПЕРЕД ОТПРАВКОЙ ЛИЧНОГО ПРИГЛАШЕНИЯ ПРОВЕРЯЕМ, РАЗРЕШИЛ ЛИ ИГРОК ИХ
            val filter = "nickname='$toUser' && allow_private = true" // Исправлено: убран двойной амперсанд
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"
            
            val checkReq = Request.Builder().url(checkUrl).get().build()
            var allowed = false
            client.newCall(checkReq).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        allowed = items != null && items.length() > 0
                    }
                }
            }
            
            if (!allowed) return@withContext null // Игрок выключил личные приглашения

            val matchId = UUID.randomUUID().toString()
            val jsonBody = JSONObject().apply {
                put("from_user", fromUser)
                put("to_user", toUser)
                put("status", "pending")
                put("match_id", matchId)
                put("invite_type", "private")
            }.toString()

            val request = Request.Builder().url(INVITES_URL).post(jsonBody.toRequestBody(JSON)).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) return@withContext matchId
                null
            }
        } catch (e: Exception) { null }
    }

    suspend fun checkIncomingInvite(myNickname: String): OnlineInvite? = withContext(Dispatchers.IO) {
        try {
            val filter = "(to_user='$myNickname'%26%26status='pending')"
            val url = "$INVITES_URL?filter=$filter" 
            val request = Request.Builder().url(url).get().build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext null
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null && items.length() > 0) {
                        val inv = items.getJSONObject(0)
                        val type = inv.optString("invite_type", "global")
                        return@withContext OnlineInvite(inv.getString("id"), inv.getString("from_user"), inv.getString("match_id"), type)
                    }
                }
            }
            null
        } catch (e: Exception) { null }
    }

    suspend fun acceptInvite(inviteId: String, matchId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply { put("status", "accepted") }.toString()
            val patchReq = Request.Builder().url("$INVITES_URL/$inviteId").patch(jsonBody.toRequestBody(JSON)).build()
            
            var success = false
            client.newCall(patchReq).execute().use { response -> success = response.isSuccessful }

            if (success) {
                val filter = "(match_id='$matchId'%26%26id!='$inviteId')"
                val url = "$INVITES_URL?filter=$filter"
                val getReq = Request.Builder().url(url).get().build()
                
                client.newCall(getReq).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string()
                        if (body != null) {
                            val items = JSONObject(body).optJSONArray("items")
                            if (items != null) {
                                for (i in 0 until items.length()) {
                                    val otherId = items.getJSONObject(i).optString("id")
                                    val deleteReq = Request.Builder().url("$INVITES_URL/$otherId").delete().build()
                                    client.newCall(deleteReq).execute().close()
                                }
                            }
                        }
                    }
                }
            }
            success
        } catch (e: Exception) { false }
    }

    suspend fun checkIfMatchAccepted(matchId: String): String? = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId'%26%26status='accepted')"
            val url = "$INVITES_URL?filter=$filter"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            return@withContext items.getJSONObject(0).optString("to_user")
                        }
                    }
                }
            }
            null
        } catch (e: Exception) { null }
    }

    suspend fun cancelMatchSearch(matchId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val url = "$INVITES_URL?filter=$filter"
            val request = Request.Builder().url(url).get().build()
            var deletedAny = false

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val id = items.getJSONObject(i).optString("id")
                                val deleteReq = Request.Builder().url("$INVITES_URL/$id").delete().build()
                                client.newCall(deleteReq).execute().close()
                                deletedAny = true
                            }
                        }
                    }
                }
            }
            deletedAny
        } catch (e: Exception) { false }
    }

    suspend fun deleteInvite(inviteId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$INVITES_URL/$inviteId").delete().build()
            client.newCall(request).execute().use { response -> response.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun upsertGameState(matchId: String, gameType: String, newJson: String, p1Name: String, p2Name: String): Boolean =
        upsertGameStateWithResult(matchId, gameType, newJson, p1Name, p2Name).success

    suspend fun upsertGameStateWithResult(
        matchId: String,
        gameType: String,
        newJson: String,
        p1Name: String,
        p2Name: String
    ): GameStateSyncResult = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"
            
            val getRequest = Request.Builder().url(url).get().build()
            val lookupBody = client.newCall(getRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext GameStateSyncResult(
                        success = false,
                        errorMessage = formatGameStateHttpError("Поиск матча", response)
                    )
                }
                response.body?.string().orEmpty()
            }
            val items = JSONObject(lookupBody).optJSONArray("items")
            val existingId = if (items != null && items.length() > 0) {
                items.getJSONObject(0).optString("id")
            } else null

            if (existingId != null) {
                val jsonBody = JSONObject().apply { put("state_json", newJson) }.toString()
                val patchRequest = Request.Builder().url("$GAME_STATES_URL/$existingId").patch(jsonBody.toRequestBody(JSON)).build()
                client.newCall(patchRequest).execute().use { response ->
                    if (response.isSuccessful) GameStateSyncResult(success = true)
                    else GameStateSyncResult(false, formatGameStateHttpError("Обновление матча", response))
                }
            } else {
                val jsonBody = JSONObject().apply {
                    put("match_id", matchId)
                    put("game_type", gameType)
                    put("state_json", newJson)
                    put("player1_id", p1Name)
                    put("player2_id", p2Name)
                }.toString()
                val postRequest = Request.Builder().url(GAME_STATES_URL).post(jsonBody.toRequestBody(JSON)).build()
                client.newCall(postRequest).execute().use { response ->
                    if (response.isSuccessful) GameStateSyncResult(success = true)
                    else GameStateSyncResult(false, formatGameStateHttpError("Создание матча", response))
                }
            }
        } catch (_: UnknownHostException) {
            GameStateSyncResult(false, "Не удалось найти сервер (ошибка DNS)")
        } catch (_: SocketTimeoutException) {
            GameStateSyncResult(false, "Сервер не ответил вовремя (тайм-аут)")
        } catch (_: IOException) {
            GameStateSyncResult(false, "Сетевая ошибка при связи с сервером")
        } catch (e: Exception) {
            GameStateSyncResult(false, "Ошибка синхронизации (${e.javaClass.simpleName})")
        }
    }

    private fun formatGameStateHttpError(operation: String, response: Response): String {
        val serverMessage = response.body?.string()?.let { body ->
            runCatching { JSONObject(body).optString("message").takeIf { it.isNotBlank() } }.getOrNull()
        }
        val status = "HTTP ${response.code}"
        return if (serverMessage == null) "$operation: $status" else "$operation: $status — $serverMessage"
    }

    suspend fun getGameState(matchId: String): GameStateRecord? = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"
            
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext null
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null && items.length() > 0) {
                        val obj = items.getJSONObject(0)
                        return@withContext GameStateRecord(
                            id = obj.getString("id"),
                            matchId = obj.getString("match_id"),
                            gameType = obj.getString("game_type"),
                            stateJson = obj.getString("state_json"),
                            player1Id = obj.optString("player1_id"),
                            player2Id = obj.optString("player2_id")
                        )
                    }
                }
            }
            null
        } catch (e: Exception) { null }
    }

    suspend fun deleteGameState(recordId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$GAME_STATES_URL/$recordId").delete().build()
            client.newCall(request).execute().use { response -> response.isSuccessful }
        } catch (e: Exception) { false }
    }

    suspend fun cleanupOldGames(): Boolean = withContext(Dispatchers.IO) {
        try {
            val threeHoursAgo = System.currentTimeMillis() - (3 * 60 * 60 * 1000)
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            dateFormat.timeZone = TimeZone.getTimeZone("UTC")
            val dateString = dateFormat.format(Date(threeHoursAgo))

            val filter = "(created < '$dateString')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"
            
            val request = Request.Builder().url(url).get().build()
            var deletedAny = false

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val id = items.getJSONObject(i).optString("id")
                                val deleteReq = Request.Builder().url("$GAME_STATES_URL/$id").delete().build()
                                client.newCall(deleteReq).execute().close()
                                deletedAny = true
                            }
                        }
                    }
                }
            }
            deletedAny
        } catch (e: Exception) { false }
    }

    suspend fun sendChatMessage(matchId: String, fromUser: String, text: String): String? = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("match_id", matchId)
                put("from_user", fromUser)
                put("text", text)
            }.toString()

            val request = Request.Builder().url(MESSAGES_URL).post(jsonBody.toRequestBody(JSON)).build()
            client.newCall(request).execute().use { response -> 
                if (response.isSuccessful) null
                else {
                    val err = response.body?.string() ?: ""
                    "Ошибка ${response.code}: $err"
                }
            }
        } catch (e: Exception) { 
            "Исключение: ${e.message}" 
        }
    }
        suspend fun getChatMessages(matchId: String): List<ChatMessageRecord> = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$MESSAGES_URL?filter=$encodedFilter&sort=created"
            
            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<ChatMessageRecord>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            result.add(
                                ChatMessageRecord(
                                    id = obj.getString("id"),
                                    fromUser = obj.getString("from_user"),
                                    text = obj.getString("text"),
                                    created = obj.getString("created")
                                )
                            )
                        }
                    }
                }
            }
            result
        } catch (e: Exception) { emptyList() }
    }
}
