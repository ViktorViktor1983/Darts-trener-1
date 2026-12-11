package com.lodkin.dartstrainer.ui.game501

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lodkin.dartstrainer.data.SettingsStorage
import com.lodkin.dartstrainer.data.freerecords.FreePlayRecordsRepository
import com.lodkin.dartstrainer.data.game501.*
import com.lodkin.dartstrainer.data.online.OnlineNetworkManager
import com.lodkin.dartstrainer.data.training.TrainingRepository
import com.lodkin.dartstrainer.data.training.TrainingUnfinishedStorage
import com.lodkin.dartstrainer.theme.Accent
import com.lodkin.dartstrainer.theme.DarkBg
import com.lodkin.dartstrainer.theme.ErrorColor
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBg
import com.lodkin.dartstrainer.theme.TileBgDark
import com.lodkin.dartstrainer.ui.common.CelebrationOverlay
import com.lodkin.dartstrainer.ui.online.ChatMessage
import com.lodkin.dartstrainer.ui.online.OnlineChatOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

private val PaleYellow = Color(0xFFFFE082)
private val PaleYellowText = Color(0xFF3E2723)

private const val RECORD_KEY_LEG = "game501_leg"
private const val RECORD_KEY_MATCH = "game501_match"
private const val UNDO_MESSAGE_PREFIX = "__DARTS_UNDO__"
private fun validatedVoiceProfileUrl(platform: String, rawUrl: String): String? {
    val url = rawUrl.trim()
    val uri = Uri.parse(url)
    val host = uri.host?.lowercase() ?: return null
    val allowedHosts = when (platform) {
        "vk" -> setOf("vk.ru", "www.vk.ru", "vk.com", "www.vk.com")
        "max" -> setOf("max.ru", "www.max.ru")
        else -> return null
    }
    return url.takeIf { uri.scheme.equals("https", ignoreCase = true) && host in allowedHosts }
}
private const val VOICE_INVITE_MESSAGE_PREFIX = "__DARTS_VOICE__"

private data class PendingLegRecord(
    val isFirst: Boolean,
    val isBetter: Boolean,
    val darts: Int,
    val ppr: Double,
    val prevDarts: Int?
)

private data class PendingMatchRecord(
    val isFirst: Boolean,
    val isBetter: Boolean,
    val ppr: Double,
    val doublesPercent: Int,
    val prevPpr: Float?
)

private data class IncomingVoiceInvite(
    val senderName: String,
    val platform: String,
    val profileUrl: String
)

@Composable
fun Game501Screen(
    repository: Game501Repository,
    freePlayRecordsRepository: FreePlayRecordsRepository? = null,
    initialGame: Game501,
    existingId: Long = 0L,
    isTrainingMode: Boolean = false,
    isOnlineGame: Boolean = false,
    onlineMatchId: String? = null,
    onlinePlayerIndex: Int = 0, 
    trainingRepository: TrainingRepository? = null,
    onGameFinish: (Game501, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val localPlayerName = SettingsStorage.getPlayerName(context).ifBlank { "Игрок" }
    // В онлайн-игре всё (чат, отмена хода, рекорды) должно оперировать онлайн-ником,
    // а не именем из локальной анкеты — иначе соперник видит чужое имя.
    val onlineNickname = context.getSharedPreferences("online_prefs", android.content.Context.MODE_PRIVATE)
        .getString("nickname", "") ?: ""
    val myName = if (isOnlineGame && onlineNickname.isNotBlank()) onlineNickname else localPlayerName
    
    var game by remember { mutableStateOf(initialGame) }
    var inputText by remember { mutableStateOf("") }

    var currentId by remember { mutableStateOf(existingId) }

    var lastScoreA by remember { mutableStateOf<Int?>(null) }
    var lastScoreB by remember { mutableStateOf<Int?>(null) }

    var showWinDialog by remember { mutableStateOf(false) }
    var showBackConfirm by remember { mutableStateOf(false) }
    var showLegWonDialog by remember { mutableStateOf(false) }
    var showSetWonDialog by remember { mutableStateOf(false) }
    var showLegQuestionDialog by remember { mutableStateOf(false) }
    var showDoublesQuestionDialog by remember { mutableStateOf(false) }
    var showDoublesOnlyDialog by remember { mutableStateOf(false) }
    var chosenDarts by remember { mutableStateOf(0) }
    var showBustMessage by remember { mutableStateOf(false) }

    var quickSums by remember { mutableStateOf(Game501SettingsStorage.getQuickSums(context)) }
    var recordSum by remember { mutableStateOf<Int?>(null) }

    var lastSeenLegHistorySize by remember { mutableStateOf(game.legHistory.size) }
    var lastSeenSetNumber by remember { mutableStateOf(game.currentSetNumber) }

    var isChatExpanded by remember { mutableStateOf(true) }
    var unreadChatCount by remember { mutableStateOf(0) }
    val chatMessages = remember { mutableStateListOf<ChatMessage>() }
    var lastSeenMessageCount by remember { mutableStateOf(0) }
    var pendingUndoRequestId by remember { mutableStateOf<String?>(null) }
    var pendingUndoFingerprint by remember { mutableStateOf<String?>(null) }
    var incomingUndoRequestId by remember { mutableStateOf<String?>(null) }
    var incomingUndoFingerprint by remember { mutableStateOf<String?>(null) }
    var incomingUndoTargetFingerprint by remember { mutableStateOf<String?>(null) }
    var awaitingUndoSyncFingerprint by remember { mutableStateOf<String?>(null) }
    var showVoiceInvitePrompt by remember(onlineMatchId) { mutableStateOf(false) }
    var didOfferVoiceInvite by remember(onlineMatchId) { mutableStateOf(false) }
    var incomingVoiceInvite by remember(onlineMatchId) { mutableStateOf<IncomingVoiceInvite?>(null) }

    var pendingLegRecord by remember { mutableStateOf<PendingLegRecord?>(null) }
    var pendingMatchRecord by remember { mutableStateOf<PendingMatchRecord?>(null) }
    var showLegRecordCelebration by remember { mutableStateOf(false) }
    var showMatchRecordCelebration by remember { mutableStateOf(false) }

    // === НОВАЯ ЛОГИКА СИНХРОНИЗАЦИИ ===
    var lastSyncedJson by remember { mutableStateOf("") }
    var isSendingMove by remember { mutableStateOf(false) }
    var pendingMoveToSync by remember { mutableStateOf<String?>(null) }
    var hasConnectionError by remember { mutableStateOf(false) }
    var connectionErrorMessage by remember { mutableStateOf("") }
    var forceSyncTrigger by remember { mutableStateOf(0) }

    val allBots = game.players.all { it.isBot }

    val showCheckoutHints = isOnlineGame && context.getSharedPreferences("online_prefs", android.content.Context.MODE_PRIVATE)
        .getBoolean("show_checkout_hints", false)
    val voiceProfilePrefs = remember { context.getSharedPreferences("online_prefs", android.content.Context.MODE_PRIVATE) }
    val voiceInvitePlatforms = buildList {
        if (validatedVoiceProfileUrl("vk", voiceProfilePrefs.getString("vk_profile_link", "") ?: "") != null) add("vk")
        if (validatedVoiceProfileUrl("max", voiceProfilePrefs.getString("max_profile_link", "") ?: "") != null) add("max")
    }
    val localPlayer = game.players.getOrNull(onlinePlayerIndex)
    val localCheckoutPaths = localPlayer?.let { CheckoutTable.pathsFor(it.score) }
    val undoPending = pendingUndoRequestId != null || incomingUndoRequestId != null || awaitingUndoSyncFingerprint != null

    val isMyTurn = !isOnlineGame || (game.currentPlayerIndex == onlinePlayerIndex)
    val canInteract = !game.isFinished && game.currentPlayer?.isBot != true && isMyTurn && !isSendingMove && !hasConnectionError && !undoPending

    val history = remember { mutableStateListOf<Game501>() }

    fun saveHistory() { history.add(game); if (history.size > 300) history.removeAt(0) }

    fun undoFingerprint(state: Game501): String = buildString {
        append(state.currentPlayerIndex).append(':')
        append(state.currentSetNumber).append(':')
        append(state.currentLegNumber).append(':')
        append(state.legHistory.size)
        state.players.forEach { player ->
            append(';').append(player.score)
                .append(',').append(player.matchScoreGained)
                .append(',').append(player.matchDarts)
                .append(',').append(player.matchDoublesHit)
                .append(',').append(player.matchDoublesAttempted)
        }
    }

    fun hasUndoableOnlineTurn(): Boolean {
        val beforeTurn = history.lastOrNull() ?: return false
        return isOnlineGame && !game.isFinished && !game.isBullPhase &&
            game.currentPlayerIndex != onlinePlayerIndex &&
            beforeTurn.currentPlayerIndex == onlinePlayerIndex &&
            beforeTurn.currentSetNumber == game.currentSetNumber &&
            beforeTurn.currentLegNumber == game.currentLegNumber &&
            beforeTurn.legHistory.size == game.legHistory.size
    }

    val dialogOpen = showLegWonDialog || showSetWonDialog || showWinDialog ||
        showLegQuestionDialog || showDoublesQuestionDialog || showDoublesOnlyDialog
    
    val canUndo = if (isOnlineGame) {
        hasUndoableOnlineTurn() && !dialogOpen && !undoPending && pendingMoveToSync == null && !isSendingMove && !hasConnectionError
    } else {
        history.isNotEmpty() && !dialogOpen && !isSendingMove && !hasConnectionError
    }

    LaunchedEffect(isOnlineGame) {
        if (isOnlineGame) {
            chatMessages.add(ChatMessage("sys1", "Система", "Игра началась! Удачной игры.", isSystem = true))
        }
    }

    LaunchedEffect(isOnlineGame, onlineMatchId, game.isBullPhase) {
        if (isOnlineGame && onlineMatchId != null && onlinePlayerIndex == 0 &&
            game.isBullPhase && !didOfferVoiceInvite
        ) {
            didOfferVoiceInvite = true
            showVoiceInvitePrompt = true
        }
    }

    fun addChatSystemMessage(text: String) {
        if (isOnlineGame) {
            chatMessages.add(ChatMessage(System.currentTimeMillis().toString(), "Система", text, isSystem = true))
        }
    }

    fun sendVoiceInvite(platform: String) {
        val preferenceKey = if (platform == "vk") "vk_profile_link" else "max_profile_link"
        val profileUrl = validatedVoiceProfileUrl(platform, voiceProfilePrefs.getString(preferenceKey, "") ?: "")
        if (profileUrl == null) {
            addChatSystemMessage("Ссылка профиля не задана или неверна. Добавьте её в настройках онлайн-лобби.")
            showVoiceInvitePrompt = false
            return
        }
        val matchId = onlineMatchId ?: return
        val messageText = "$VOICE_INVITE_MESSAGE_PREFIX|$platform|${Uri.encode(profileUrl)}"
        val platformName = if (platform == "vk") "ВКонтакте" else "MAX"
        showVoiceInvitePrompt = false
        scope.launch {
            val error = OnlineNetworkManager.sendChatMessage(matchId, myName, messageText)
            if (error != null) {
                addChatSystemMessage("Не удалось отправить приглашение: $error")
            } else {
                chatMessages.add(
                    ChatMessage(
                        id = System.currentTimeMillis().toString(),
                        senderName = myName,
                        text = "Предложение звонка через $platformName отправлено сопернику",
                        isMyMessage = true
                    )
                )
            }
        }
    }

    fun openVoiceProfile(url: String) {
        runCatching { uriHandler.openUri(url) }
            .onFailure { addChatSystemMessage("Не удалось открыть ссылку профиля") }
    }

    // ────────────────────────────────────────────────────────
    // ЛОГИКА СИНХРОНИЗАЦИИ
    // ────────────────────────────────────────────────────────
    
    fun prepareAndSendMove() {
        if (isOnlineGame && onlineMatchId != null) {
            val currentJson = Game501Serializer.toJson(game)
            if (currentJson != lastSyncedJson) {
                pendingMoveToSync = currentJson
                hasConnectionError = false
                connectionErrorMessage = ""
                forceSyncTrigger++ 
            }
        }
    }

    fun applyAcceptedUndo(expectedFingerprint: String): Boolean {
        if (!hasUndoableOnlineTurn() || undoFingerprint(game) != expectedFingerprint) return false
        val previousState = history.removeAt(history.lastIndex)
        game = previousState
        inputText = ""
        lastScoreA = null
        lastScoreB = null
        lastSeenLegHistorySize = game.legHistory.size
        lastSeenSetNumber = game.currentSetNumber
        pendingUndoRequestId = null
        pendingUndoFingerprint = null
        prepareAndSendMove()
        return true
    }

    fun sendUndoResponse(requestId: String, fingerprint: String, targetFingerprint: String, accepted: Boolean) {
        if (onlineMatchId == null) return
        scope.launch {
            val decision = if (accepted) "ACCEPT" else "REJECT"
            val text = "$UNDO_MESSAGE_PREFIX|RESPONSE|$requestId|$decision|$fingerprint"
            val error = OnlineNetworkManager.sendChatMessage(onlineMatchId, myName, text)
            if (error != null) {
                addChatSystemMessage("Не удалось отправить ответ на отмену: $error")
            } else {
                if (accepted) awaitingUndoSyncFingerprint = targetFingerprint
                incomingUndoRequestId = null
                incomingUndoFingerprint = null
                incomingUndoTargetFingerprint = null
            }
        }
    }

    fun cancelUndoRequest() {
        val requestId = pendingUndoRequestId ?: return
        val fingerprint = pendingUndoFingerprint ?: return
        if (onlineMatchId == null) return
        scope.launch {
            val text = "$UNDO_MESSAGE_PREFIX|RESPONSE|$requestId|CANCEL|$fingerprint"
            val error = OnlineNetworkManager.sendChatMessage(onlineMatchId, myName, text)
            if (error != null) {
                addChatSystemMessage("Не удалось отменить запрос: $error")
            } else {
                pendingUndoRequestId = null
                pendingUndoFingerprint = null
            }
        }
    }

    fun undo() {
        if (!isOnlineGame) {
            if (history.isNotEmpty() && !isSendingMove && !hasConnectionError) {
                game = history.removeAt(history.lastIndex)
            }
            return
        }
        if (!canUndo || onlineMatchId == null) return
        val requestId = UUID.randomUUID().toString()
        val fingerprint = undoFingerprint(game)
        val targetFingerprint = history.lastOrNull()?.let { undoFingerprint(it) } ?: return
        pendingUndoRequestId = requestId
        pendingUndoFingerprint = fingerprint
        scope.launch {
            val text = "$UNDO_MESSAGE_PREFIX|REQUEST|$requestId|$onlinePlayerIndex|$fingerprint|$targetFingerprint"
            val error = OnlineNetworkManager.sendChatMessage(onlineMatchId, myName, text)
            if (error != null && pendingUndoRequestId == requestId) {
                pendingUndoRequestId = null
                pendingUndoFingerprint = null
                addChatSystemMessage("Не удалось отправить запрос отмены: $error")
            }
        }
    }

    LaunchedEffect(forceSyncTrigger, pendingMoveToSync) {
        val jsonToSend = pendingMoveToSync
        if (isOnlineGame && onlineMatchId != null && jsonToSend != null) {
            isSendingMove = true
            
            while (true) {
                val result = withContext(Dispatchers.IO) {
                    OnlineNetworkManager.upsertGameStateWithResult(
                        onlineMatchId,
                        "501",
                        jsonToSend,
                        game.players[0].name,
                        game.players[1].name
                    )
                }

                if (result.success) {
                    lastSyncedJson = jsonToSend
                    pendingMoveToSync = null
                    hasConnectionError = false
                    connectionErrorMessage = ""
                    isSendingMove = false
                    break
                } else {
                    hasConnectionError = true
                    connectionErrorMessage = result.errorMessage ?: "Причина не указана сервером"
                    isSendingMove = false
                    delay(3000L)
                    isSendingMove = true
                }
            }
        }
    }

    LaunchedEffect(isOnlineGame, onlineMatchId) {
        if (!isOnlineGame || onlineMatchId == null) return@LaunchedEffect
        while (true) {
            delay(1500L)
            if (isSendingMove || pendingMoveToSync != null || dialogOpen || hasConnectionError) continue 
            
            val remote = OnlineNetworkManager.getGameState(onlineMatchId)
            if (remote != null) {
                // ДОПОЛНИТЕЛЬНАЯ ПРОВЕРКА: если мы только что открыли диалог или начали отправку, не перезаписываем
                if (isSendingMove || pendingMoveToSync != null || dialogOpen || hasConnectionError) continue

                val remoteGame = Game501Serializer.fromJson(remote.stateJson)
                if (remoteGame != null) {
                    val remoteJson = Game501Serializer.toJson(remoteGame)
                    val localJson = Game501Serializer.toJson(game)
                    
                    val remoteDarts = remoteGame.players.sumOf { it.matchDarts }
                    val localDarts = game.players.sumOf { it.matchDarts }

                    val remoteSets = remoteGame.currentSetNumber
                    val localSets = game.currentSetNumber
                    val remoteLegs = remoteGame.currentLegNumber
                    val localLegs = game.currentLegNumber

                    val isRemoteBehind = (remoteSets < localSets) || 
                                         (remoteSets == localSets && remoteLegs < localLegs) ||
                                         (remoteSets == localSets && remoteLegs == localLegs && remoteDarts < localDarts)

                    val isRemoteMyTurn = remoteGame.currentPlayerIndex == onlinePlayerIndex
                    val isAcceptedUndoState = awaitingUndoSyncFingerprint != null &&
                        undoFingerprint(remoteGame) == awaitingUndoSyncFingerprint

                    if (remoteJson != localJson) {
                        if (isAcceptedUndoState) {
                            awaitingUndoSyncFingerprint = null
                            lastScoreA = null
                            lastScoreB = null
                            inputText = ""
                            game = remoteGame
                            lastSyncedJson = remoteJson
                        } else if (isRemoteMyTurn || remoteGame.isFinished) {
                            // ИСПРАВЛЕНО: не перезаписываем, если сервер прислал устаревшее состояние (race condition)
                            if (!isRemoteBehind) {
                                val remoteP1Score = remoteGame.players[0].matchScoreGained
                                val remoteP2Score = remoteGame.players[1].matchScoreGained
                                val localP1Score = game.players[0].matchScoreGained
                                val localP2Score = game.players[1].matchScoreGained

                                if (remoteP1Score < localP1Score || remoteP2Score < localP2Score) {
                                    lastScoreA = null
                                    lastScoreB = null
                                    inputText = ""
                                }
                                
                                if (remoteP1Score > localP1Score) lastScoreA = remoteP1Score - localP1Score
                                if (remoteP2Score > localP2Score) lastScoreB = remoteP2Score - localP2Score

                                game = remoteGame
                                lastSyncedJson = remoteJson
                            }
                        } else {
                            if (!isRemoteBehind) {
                                val scoreWentBack = remoteGame.players.indices.any { index ->
                                    remoteGame.players[index].matchScoreGained < (game.players.getOrNull(index)?.matchScoreGained ?: 0)
                                }
                                if (scoreWentBack) {
                                    lastScoreA = null
                                    lastScoreB = null
                                    inputText = ""
                                }
                                game = remoteGame
                                lastSyncedJson = remoteJson
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(isOnlineGame, onlineMatchId) {
        if (!isOnlineGame || onlineMatchId == null) return@LaunchedEffect
        while (true) {
            delay(2500L)
            val remoteMsgs = OnlineNetworkManager.getChatMessages(onlineMatchId)
            if (remoteMsgs.size > lastSeenMessageCount) {
                val newMsgs = remoteMsgs.drop(lastSeenMessageCount)
                for (msg in newMsgs) {
                    if (msg.fromUser == myName && msg.text.startsWith("$UNDO_MESSAGE_PREFIX|")) continue
                    if (msg.fromUser != myName) {
                        if (msg.text.startsWith("$VOICE_INVITE_MESSAGE_PREFIX|")) {
                            val parts = msg.text.split('|', limit = 3)
                            val platform = parts.getOrNull(1)
                            val encodedUrl = parts.getOrNull(2)
                            val profileUrl = if (platform != null && encodedUrl != null) {
                                validatedVoiceProfileUrl(platform, Uri.decode(encodedUrl))
                            } else null
                            if (profileUrl != null && platform != null) {
                                incomingVoiceInvite = IncomingVoiceInvite(
                                    senderName = msg.fromUser,
                                    platform = platform,
                                    profileUrl = profileUrl
                                )
                                chatMessages.add(
                                    ChatMessage(
                                        id = msg.id,
                                        senderName = msg.fromUser,
                                        text = "Приглашение на аудиосвязь · открыть профиль",
                                        isMyMessage = false,
                                        actionUrl = profileUrl
                                    )
                                )
                                if (!isChatExpanded) unreadChatCount++
                            } else {
                                addChatSystemMessage("Получена некорректная ссылка приглашения")
                            }
                            lastSeenMessageCount = remoteMsgs.size
                            continue
                        }
                        if (msg.text.startsWith("$UNDO_MESSAGE_PREFIX|")) {
                            val parts = msg.text.split('|')
                            when (parts.getOrNull(1)) {
                                "REQUEST" -> {
                                    val requestId = parts.getOrNull(2)
                                    val requesterIndex = parts.getOrNull(3)?.toIntOrNull()
                                    val fingerprint = parts.getOrNull(4)
                                    val targetFingerprint = parts.getOrNull(5)
                                    val requester = requesterIndex?.let { game.players.getOrNull(it) }
                                    if (requestId != null && requesterIndex != null && fingerprint != null && targetFingerprint != null &&
                                        requesterIndex != onlinePlayerIndex &&
                                        requester?.name == msg.fromUser &&
                                        !game.isFinished && !game.isBullPhase &&
                                        game.currentPlayerIndex == onlinePlayerIndex &&
                                        undoFingerprint(game) == fingerprint
                                    ) {
                                        incomingUndoRequestId = requestId
                                        incomingUndoFingerprint = fingerprint
                                        incomingUndoTargetFingerprint = targetFingerprint
                                    } else {
                                        if (requestId != null && fingerprint != null) {
                                            scope.launch {
                                                OnlineNetworkManager.sendChatMessage(
                                                    onlineMatchId,
                                                    myName,
                                                    "$UNDO_MESSAGE_PREFIX|RESPONSE|$requestId|REJECT|$fingerprint"
                                                )
                                            }
                                        }
                                        addChatSystemMessage("Запрос отмены устарел или состояние ходов не совпало")
                                    }
                            }
                                "RESPONSE" -> {
                                    val requestId = parts.getOrNull(2)
                                    val decision = parts.getOrNull(3)
                                    val fingerprint = parts.getOrNull(4)
                                    if (requestId == incomingUndoRequestId &&
                                        fingerprint == incomingUndoFingerprint && decision == "CANCEL"
                                    ) {
                                        incomingUndoRequestId = null
                                        incomingUndoFingerprint = null
                                    }
                                    if (requestId != null && fingerprint != null && requestId == pendingUndoRequestId &&
                                        fingerprint == pendingUndoFingerprint
                                    ) {
                                        when (decision) {
                                            "ACCEPT" -> {
                                                if (!applyAcceptedUndo(fingerprint)) {
                                                    pendingUndoRequestId = null
                                                    pendingUndoFingerprint = null
                                                    addChatSystemMessage("Не удалось отменить: последний ход уже изменился")
                                                }
                                            }
                                            "REJECT" -> {
                                                pendingUndoRequestId = null
                                                pendingUndoFingerprint = null
                                                addChatSystemMessage("Соперник отклонил отмену хода")
                                            }
                                            "CANCEL" -> {
                                                if (incomingUndoRequestId == requestId) {
                                                    incomingUndoRequestId = null
                                                    incomingUndoFingerprint = null
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            lastSeenMessageCount = remoteMsgs.size
                            continue
                        }
                        chatMessages.add(ChatMessage(msg.id, msg.fromUser, msg.text, isMyMessage = false))
                        if (!isChatExpanded) unreadChatCount++
                    }
                }
                lastSeenMessageCount = remoteMsgs.size
            }
        }
    }

    fun syncFinishGame() {
        if (isOnlineGame && onlineMatchId != null) {
            scope.launch(Dispatchers.IO) {
                val remoteRecord = OnlineNetworkManager.getGameState(onlineMatchId)
                if (remoteRecord != null) {
                    OnlineNetworkManager.deleteGameState(remoteRecord.id)
                }
            }
        }
    }

    suspend fun checkLegRecord(): PendingLegRecord? {
        if (game.isPairGame) return null
        if (myName.isBlank()) return null
        val snapshot = game.legHistory.lastOrNull() ?: return null
        val mySnap = snapshot.players.firstOrNull { it.name == myName && !it.isBot } ?: return null
        if (mySnap.teamIndex != snapshot.winningTeam) return null
        val darts = mySnap.darts
        if (darts <= 0) return null
        val ppr = mySnap.scoreGained.toDouble() / (darts / 3.0)

        val prevDarts: Int?
        val isFirst: Boolean
        if (isTrainingMode && trainingRepository != null) {
            val prev = withContext(Dispatchers.IO) { trainingRepository.getTrainingRecord(RECORD_KEY_LEG) }
            prevDarts = prev?.bestDarts?.takeIf { it > 0 }
            isFirst = prev == null
        } else if (freePlayRecordsRepository != null) {
            val prev = withContext(Dispatchers.IO) { freePlayRecordsRepository.get(FreePlayRecordsRepository.KEY_501_LEG) }
            prevDarts = prev?.bestInt?.takeIf { it > 0 }
            isFirst = prev == null
        } else {
            return null
        }

        val isBetter = prevDarts == null || darts < prevDarts
        val isAlmost = !isBetter && !isFirst && prevDarts != null && prevDarts > 0 &&
                (darts - prevDarts).toDouble() / prevDarts <= 0.10
        if (!isBetter && !isAlmost) return null

        if (isBetter) {
            if (isTrainingMode && trainingRepository != null) {
                withContext(Dispatchers.IO) { trainingRepository.update501LegRecord(darts, ppr.toFloat()) }
            } else if (freePlayRecordsRepository != null) {
                withContext(Dispatchers.IO) { freePlayRecordsRepository.tryUpdate501Leg(darts, ppr.toFloat()) }
            }
        }

        return PendingLegRecord(isFirst, isBetter, darts, ppr, prevDarts)
    }

    suspend fun checkAndUpdateMatchRecord(): PendingMatchRecord? {
        if (game.isPairGame) return null
        if (myName.isBlank()) return null
        val myIdx = game.players.indexOfFirst { it.name == myName && !it.isBot }
        if (myIdx < 0) return null
        val myPlayer = game.players[myIdx]
        if (game.winnerIndex != myPlayer.teamIndex) return null
        val ppr = Game501Logic.matchPpr(myPlayer)
        val doublesPct = Game501Logic.doublesAccuracy(myPlayer)
        if (ppr <= 0.0) return null

        val prevPpr: Float?
        val isFirst: Boolean
        if (isTrainingMode && trainingRepository != null) {
            val prev = withContext(Dispatchers.IO) { trainingRepository.getTrainingRecord(RECORD_KEY_MATCH) }
            prevPpr = prev?.bestFloat?.takeIf { it > 0f }
            isFirst = prev == null
        } else if (freePlayRecordsRepository != null) {
            val prev = withContext(Dispatchers.IO) { freePlayRecordsRepository.get(FreePlayRecordsRepository.KEY_501_MATCH) }
            prevPpr = prev?.bestFloat?.takeIf { it > 0f }
            isFirst = prev == null
        } else {
            return null
        }

        val isBetter = prevPpr == null || ppr > prevPpr
        val isAlmost = !isBetter && !isFirst && prevPpr != null && prevPpr > 0f &&
                (prevPpr - ppr) / prevPpr <= 0.10f
        if (!isBetter && !isAlmost) return null

        if (isBetter) {
            if (isTrainingMode && trainingRepository != null) {
                withContext(Dispatchers.IO) { trainingRepository.update501MatchRecord(ppr.toFloat(), doublesPct.toInt()) }
            } else if (freePlayRecordsRepository != null) {
                withContext(Dispatchers.IO) { freePlayRecordsRepository.tryUpdate501Match(ppr.toFloat(), doublesPct.toInt()) }
            }
        }

        return PendingMatchRecord(isFirst, isBetter, ppr, doublesPct.toInt(), prevPpr)
    }

    LaunchedEffect(Unit) {
        if (game.sessionStartTime == 0L) {
            val form = 0.85 + Random.nextDouble() * 0.30
            game = game.copy(sessionForm = form, sessionStartTime = System.currentTimeMillis())
        }
        quickSums = Game501SettingsStorage.getQuickSums(context)
    }

    LaunchedEffect(recordSum) {
        val s = recordSum
        if (s != null && s > 0) Game501SettingsStorage.recordHumanSum(context, s)
        recordSum = null
    }

    LaunchedEffect(game) {
        if (!game.isFinished && !isOnlineGame) currentId = repository.saveUnfinishedGame(game, currentId)
    }

    fun setLastScore(value: Int) {
        val team = game.currentPlayer?.teamIndex ?: 0
        if (team == 0) lastScoreA = value else lastScoreB = value
    }

    fun applySum(value: Int) {
        if (!canInteract) return 
        if (value < 0 || value > 180) return
        val currentPlayer = game.players.getOrNull(game.currentPlayerIndex) ?: return

        saveHistory()
        val scoreBefore = currentPlayer.score
        val scoreAfter = scoreBefore - value
        val requiresDouble = game.outMode == OutMode.DOUBLE_OUT || game.outMode == OutMode.DOUBLE_IN_OUT

        if (scoreAfter < 0 || (scoreAfter == 1 && requiresDouble)) {
            val updated = Game501Logic.applyTurnScore(game, value)
            showBustMessage = true
            game = updated
            if (scoreBefore in 2..50) showDoublesOnlyDialog = true
            else { 
                game = Game501Logic.finishTurn(game)
                prepareAndSendMove()
            }
            if (isOnlineGame) addChatSystemMessage("${currentPlayer.name}: Перебор!")
            return
        }

        if (scoreAfter == 0) {
            val updated = Game501Logic.applyTurnScore(game, value)
            game = updated
            chosenDarts = 0
            showLegQuestionDialog = true
            return
        }

        val updated = Game501Logic.applyTurnScore(game, value)
        if (!updated.isFinished) {
            recordSum = value
            setLastScore(value)
        }
        game = updated

        if (isOnlineGame) addChatSystemMessage("${currentPlayer.name} набрал $value. Остаток: $scoreAfter")
        
        if (scoreAfter in 2..50) {
            showDoublesOnlyDialog = true
        } else {
            game = Game501Logic.finishTurn(game)
            prepareAndSendMove()
        }
    }

    fun submitSum() {
        if (!canInteract) return
        // Пустой ввод = 0 очков (все дротики мимо), чтобы не набирать «0» вручную
        val value = if (inputText.isBlank()) 0 else (inputText.toIntOrNull() ?: return)
        inputText = ""
        applySum(value)
    }

    fun pressQuickButton(sum: Int) {
        if (!canInteract) return
        inputText = ""
        applySum(sum)
    }

    fun submitRemaining() {
        if (!canInteract) return
        val value = inputText.toIntOrNull() ?: return
        inputText = ""
        val currentPlayer = game.players.getOrNull(game.currentPlayerIndex) ?: return
        if (value < 0 || value >= currentPlayer.score) return
        val gained = currentPlayer.score - value
        if (gained < 0) return

        saveHistory()
        val scoreBefore = currentPlayer.score
        val requiresDouble = game.outMode == OutMode.DOUBLE_OUT || game.outMode == OutMode.DOUBLE_IN_OUT

        if (value == 0) {
            chosenDarts = 0
            showLegQuestionDialog = true
            return
        }

        if (value == 1 && requiresDouble) {
            val updated = Game501Logic.applyTurnRemaining(game, value)
            showBustMessage = true
            game = updated
            if (scoreBefore in 2..50) showDoublesOnlyDialog = true
            else { 
                game = Game501Logic.finishTurn(game)
                prepareAndSendMove()
            }
            if (isOnlineGame) addChatSystemMessage("${currentPlayer.name}: Перебор!")
            return
        }

        val updated = Game501Logic.applyTurnRemaining(game, value)
        recordSum = gained
        setLastScore(gained)
        game = updated

        if (isOnlineGame) addChatSystemMessage("${currentPlayer.name} набрал $gained. Остаток: $value")
        
        if (value in 2..50) {
            showDoublesOnlyDialog = true
        } else {
            game = Game501Logic.finishTurn(game)
            prepareAndSendMove()
        }
    }

    fun pressLeg() {
        val currentPlayer = game.players.getOrNull(game.currentPlayerIndex) ?: return
        if (!canInteract || currentPlayer.score > 170) return
        chosenDarts = 0
        showLegQuestionDialog = true
    }

    LaunchedEffect(
        game.currentPlayerIndex, game.currentLegNumber, game.currentSetNumber, game.isFinished,
        showLegQuestionDialog, showDoublesQuestionDialog, showDoublesOnlyDialog, showWinDialog,
        showLegWonDialog, showSetWonDialog
    ) {
        if (game.isFinished) return@LaunchedEffect
        if (showLegQuestionDialog || showDoublesQuestionDialog || showDoublesOnlyDialog) return@LaunchedEffect
        if (showWinDialog) return@LaunchedEffect

        val currentPlayer = game.players.getOrNull(game.currentPlayerIndex) ?: return@LaunchedEffect
        if (!currentPlayer.isBot) return@LaunchedEffect
        
        if (isOnlineGame) return@LaunchedEffect

        if (!allBots && (showLegWonDialog || showSetWonDialog)) return@LaunchedEffect

        delay(if (allBots) 400L else 900L)

        if (game.isFinished) return@LaunchedEffect
        if (showLegQuestionDialog || showDoublesQuestionDialog || showDoublesOnlyDialog) return@LaunchedEffect
        if (game.players.getOrNull(game.currentPlayerIndex)?.isBot != true) return@LaunchedEffect
        if (!allBots && (showLegWonDialog || showSetWonDialog)) return@LaunchedEffect

        val idx = game.currentPlayerIndex
        val teamIdx = game.players.getOrNull(idx)?.teamIndex ?: 0
        val scoreBefore = game.players.getOrNull(idx)?.matchScoreGained ?: 0

        saveHistory()
        game = Game501BotAI.performTurn(game, idx)

        val scoreAfter = game.players.getOrNull(idx)?.matchScoreGained ?: 0
        val gained = scoreAfter - scoreBefore
        if (teamIdx == 0) lastScoreA = gained else lastScoreB = gained
        
        if (isOnlineGame && game.players[idx].isBot) {
            addChatSystemMessage("Соперник набрал $gained. Остаток: ${game.players[idx].score}")
        }
    }

    LaunchedEffect(showBustMessage) { if (showBustMessage) { delay(1500L); showBustMessage = false } }

    LaunchedEffect(game.legHistory.size, allBots) {
        if (allBots) { lastSeenLegHistorySize = game.legHistory.size; return@LaunchedEffect }
        if (game.legHistory.size > lastSeenLegHistorySize) {
            lastSeenLegHistorySize = game.legHistory.size
            pendingLegRecord = checkLegRecord()
            showLegWonDialog = true
        }
    }

    LaunchedEffect(game.currentSetNumber, allBots, showLegWonDialog) {
        if (allBots) { lastSeenSetNumber = game.currentSetNumber; return@LaunchedEffect }
        if (game.currentSetNumber > lastSeenSetNumber && !showLegWonDialog && !showWinDialog) {
            lastSeenSetNumber = game.currentSetNumber
            showSetWonDialog = true
        }
    }

    LaunchedEffect(game.isFinished, allBots, showLegWonDialog, showSetWonDialog) {
        if (!game.isFinished) return@LaunchedEffect
        
        if (allBots) {
            Game501SettingsStorage.updateQuickSumsIfNeeded(context)
            onGameFinish(game, currentId)
        } else if (!showLegWonDialog && !showSetWonDialog && !showWinDialog) {
            showWinDialog = true
        }
    }

    val activeTeam = game.currentPlayer?.teamIndex ?: 0
    val showGameControls = !(isOnlineGame && isChatExpanded)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0D1117))) {
            TopBar501(
                game = game, 
                onBack = { showBackConfirm = true },
                isOnlineGame = isOnlineGame,
                isChatExpanded = isChatExpanded,
                unreadCount = unreadChatCount,
                onToggleChat = { isChatExpanded = !isChatExpanded; if (isChatExpanded) unreadChatCount = 0 }
            )

            if (isOnlineGame && game.isBullPhase) {
                BullThrowScreen(
                    game = game,
                    myIndex = onlinePlayerIndex,
                    onThrow = { score ->
                        game = game.copy(
                            bullThrowP1 = if (onlinePlayerIndex == 0) score else game.bullThrowP1,
                            bullThrowP2 = if (onlinePlayerIndex == 1) score else game.bullThrowP2
                        )
                        prepareAndSendMove()
                    },
                    onReThrow = {
                        game = game.copy(bullThrowP1 = null, bullThrowP2 = null)
                        prepareAndSendMove()
                    },
                    onStartGame = { winner ->
                        game = game.copy(
                            isBullPhase = false,
                            currentPlayerIndex = winner,
                            lastLegStartingTeam = winner
                        )
                        prepareAndSendMove()
                    }
                )
            } else {
                PlayersHeader501(game = game, onlinePlayerIndex = onlinePlayerIndex)

                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF16202C)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftIdx = if (onlinePlayerIndex == 1) 1 else 0
                    val rightIdx = if (onlinePlayerIndex == 1) 0 else 1
                    
                    val leftLastScore = if (leftIdx == 0) lastScoreA else lastScoreB
                    val rightLastScore = if (rightIdx == 0) lastScoreA else lastScoreB

                    PrevScoreBlock("Пред.", leftLastScore, activeTeam == leftIdx, Alignment.Start)
                    Text(
                        if (inputText.isEmpty()) "—" else inputText,
                        color = if (inputText.isEmpty()) Color.White.copy(alpha = 0.3f) else GoldAccent,
                        fontSize = 36.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                    )
                    PrevScoreBlock("Пред.", rightLastScore, activeTeam == rightIdx, Alignment.End)
                }

                if (showGameControls) {
                    if (isOnlineGame && !isMyTurn && !game.isFinished) {
                        Box(modifier = Modifier.fillMaxWidth().background(GoldAccent.copy(alpha = 0.15f)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("ОЖИДАНИЕ ХОДА СОПЕРНИКА...", color = GoldAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (isOnlineGame && (isSendingMove || pendingMoveToSync != null || hasConnectionError)) {
                        val msg = if (hasConnectionError) {
                            "ОШИБКА СИНХРОНИЗАЦИИ\n$connectionErrorMessage\nПовторяем отправку..."
                        } else "ОТПРАВКА ХОДА..."
                        val col = if (hasConnectionError) ErrorColor else Accent
                        Box(modifier = Modifier.fillMaxWidth().background(col.copy(alpha = 0.15f)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(msg, color = col, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }

                    QuickButtonsWithLeg(
                        sums = quickSums,
                        enabled = canInteract,
                        legEnabled = canInteract && (game.currentPlayer?.score ?: 0) <= 170,
                        onQuick = { pressQuickButton(it) },
                        onLeg = { pressLeg() }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BigActionButton("Остаток", canInteract, TileBg, Accent, Modifier.weight(2f)) { submitRemaining() }
                        BigActionButton("OK", canInteract, Accent, Color(0xFF121212), Modifier.weight(4f)) { submitSum() }
                    }

                    Keyboard501(
                        enabled = canInteract,
                        canUndo = canUndo,
                        isOnlineGame = isOnlineGame,
                        onDigit = { inputText = if (inputText.length < 3) inputText + it else inputText },
                        onBackspace = { inputText = if (inputText.isNotEmpty()) inputText.dropLast(1) else "" },
                        onClear = { inputText = "" },
                        onUndo = { undo() }
                    )
                }
            }

            if (isOnlineGame) {
                if (isChatExpanded) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        OnlineChatOverlay(
                            modifier = Modifier.fillMaxSize(),
                            isExpanded = isChatExpanded,
                            messages = chatMessages,
                            unreadCount = unreadChatCount,
                            onSendMessage = { text ->
                                chatMessages.add(ChatMessage(System.currentTimeMillis().toString(), myName, text, isMyMessage = true))
                                if (onlineMatchId != null) {
                                    scope.launch {
                                        val error = OnlineNetworkManager.sendChatMessage(onlineMatchId, myName, text)
                                        if (error != null) {
                                            chatMessages.add(ChatMessage(System.currentTimeMillis().toString(), "Система", "ОШИБКА ЧАТА: $error", isSystem = true))
                                        }
                                    }
                                }
                                isChatExpanded = false 
                            },
                            onClose = { isChatExpanded = false },
                            onExpand = { isChatExpanded = true; unreadChatCount = 0 },
                            onOpenLink = { openVoiceProfile(it) },
                            voiceInvitePlatforms = voiceInvitePlatforms,
                            onVoiceInvite = { sendVoiceInvite(it) }
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f)) 
                    OnlineChatOverlay(
                        modifier = Modifier.fillMaxWidth(),
                        isExpanded = false,
                        messages = chatMessages,
                        unreadCount = unreadChatCount,
                        onSendMessage = {},
                        onClose = {},
                        onExpand = { isChatExpanded = true; unreadChatCount = 0 },
                        onOpenLink = { openVoiceProfile(it) },
                        voiceInvitePlatforms = voiceInvitePlatforms,
                        onVoiceInvite = { sendVoiceInvite(it) }
                    )
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        if (showCheckoutHints && isOnlineGame && !isMyTurn && !game.isFinished && !localCheckoutPaths.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 96.dp)
            ) {
                CheckoutHintOverlay(localPlayer?.score ?: 0, localCheckoutPaths)
            }
        }

        if (showBustMessage) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(ErrorColor).padding(horizontal = 32.dp, vertical = 20.dp)) {
                    Text("ПЕРЕБОР", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showLegQuestionDialog && !allBots) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { Text("Сколько дротиков ушло на закрытие лега?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Accent)
                                .clickable {
                                    chosenDarts = n
                                    showLegQuestionDialog = false
                                    showDoublesQuestionDialog = true
                                }.padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("$n", color = Color(0xFF121212), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        )
    }

    if (showDoublesQuestionDialog && !allBots) {
        val allowZero = game.outMode == OutMode.STRAIGHT_OUT
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { Text("Сколько попыток в удвоение было?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1, 2, 3).forEach { n ->
                            val btnEnabled = !(n == 0 && !allowZero)
                            Box(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                    .background(if (btnEnabled) Accent else Accent.copy(alpha = 0.25f))
                                    .clickable(enabled = btnEnabled) {
                                        saveHistory()
                                        game = Game501Logic.closeLegManually(game, chosenDarts, n)
                                        showDoublesQuestionDialog = false
                                        chosenDarts = 0
                                        prepareAndSendMove()
                                    }.padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("$n", color = if (btnEnabled) Color(0xFF121212) else Color(0xFF121212).copy(alpha = 0.4f), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (allowZero) "0 — если в этом подходе ты вообще не целился в удвоение" else "В этом режиме закрыть лег без попытки в дабл невозможно", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }
        )
    }

    if (showDoublesOnlyDialog && !allBots) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {},
            title = { Text("Сколько попыток в удвоение было?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1, 2, 3).forEach { n ->
                            Box(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Accent)
                                    .clickable {
                                        saveHistory()
                                        game = Game501Logic.recordDoublesAttempts(game, n)
                                        game = Game501Logic.finishTurn(game)
                                        showDoublesOnlyDialog = false
                                        prepareAndSendMove()
                                    }.padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("$n", color = Color(0xFF121212), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("0 — если в этом подходе ты вообще не целился в удвоение", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }
        )
    }

    if (showLegWonDialog && !allBots) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = {
                TextButton(onClick = {
                    showLegWonDialog = false
                    if (pendingLegRecord != null) showLegRecordCelebration = true
                }) { Text("Продолжить", color = Accent) }
            },
            title = {
                Column {
                    Text("ЛЕГ ЗАВЕРШЁН", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("Сет ${game.currentSetNumber}/${game.setsPerMatch}  •  Лег ${game.currentLegNumber}/${game.legsPerSet}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            },
            text = {
                Column {
                    val snapshot = game.legHistory.lastOrNull()
                    if (snapshot != null) {
                        snapshot.players.forEachIndexed { idx, p ->
                            if (idx > 0) Spacer(Modifier.height(8.dp))
                            val ppr = if (p.darts < 3) 0.0 else p.scoreGained.toDouble() / (p.darts / 3.0)
                            val dblPct = if (p.doublesAttempted > 0) p.doublesHit.toDouble() / p.doublesAttempted * 100.0 else 0.0
                            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TileBg).padding(10.dp)) {
                                Text(p.name, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                StatLine501("Средний набор", String.format(Locale.US, "%.2f", ppr))
                                StatLine501("Дротиков", p.darts.toString())
                                StatLine501("Удвоения", "${p.doublesHit} из ${p.doublesAttempted} (${String.format(Locale.US, "%.1f%%", dblPct)})")
                            }
                        }
                    }
                }
            }
        )
    }

    if (showSetWonDialog && !allBots) {
        AlertDialog(
            onDismissRequest = { },
            confirmButton = { TextButton(onClick = { showSetWonDialog = false }) { Text("Продолжить", color = Accent) } },
            title = { Text("СЕТ ЗАВЕРШЁН", color = GoldAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Победитель:", color = Color.White, fontSize = 14.sp)
                    val winnerTeam = game.legHistory.lastOrNull()?.winningTeam ?: 0
                    Text(game.playersOfTeam(winnerTeam).joinToString("/") { it.name }, color = GoldAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showWinDialog && !allBots) {
        WinDialog501(
            game = game,
            onUndo = { undo(); showWinDialog = false },
            onContinue = {
                showWinDialog = false
                scope.launch {
                    val pending = checkAndUpdateMatchRecord()
                    if (pending != null) {
                        pendingMatchRecord = pending
                        showMatchRecordCelebration = true
                    } else {
                        Game501SettingsStorage.updateQuickSumsIfNeeded(context)
                        if (isOnlineGame) syncFinishGame()
                        onGameFinish(game, currentId)
                    }
                }
            }
        )
    }

    if (showLegRecordCelebration && pendingLegRecord != null) {
        val rec = pendingLegRecord!!
        val recordScale by animateFloatAsState(targetValue = if (rec.isBetter) 1f else 0.85f, animationSpec = tween(durationMillis = 500), label = "leg_record_scale")
        CelebrationOverlay(visible = true, isNewRecord = rec.isBetter, onConfirm = { showLegRecordCelebration = false; pendingLegRecord = null }, onUndo = { showLegRecordCelebration = false; pendingLegRecord = null }) {
            Text("ЛЕГ", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(12.dp))
            if (rec.isFirst) { FirstResultBlock501(); Spacer(Modifier.height(14.dp)) } 
            else if (rec.isBetter) { CelebrationRecordBlock501(title = "🏆 НОВЫЙ РЕКОРД!", value = "${rec.darts} ${pluralDarts501(rec.darts)}", prevValue = "${rec.prevDarts ?: 0} ${pluralDarts501(rec.prevDarts ?: 0)}", scale = recordScale); Spacer(Modifier.height(14.dp)) } 
            else { val missing = rec.darts - (rec.prevDarts ?: 0); AlmostRecordBlock501(text = "До нового рекорда не хватило $missing ${pluralDarts501(missing)}", bestValue = "${rec.prevDarts ?: 0} ${pluralDarts501(rec.prevDarts ?: 0)}"); Spacer(Modifier.height(14.dp)) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Дротиков:", color = Color.White, fontSize = 15.sp); Text("${rec.darts}", color = GoldAccent, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("PPR лега:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp); Text(String.format(Locale.US, "%.1f", rec.ppr), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (showMatchRecordCelebration && pendingMatchRecord != null) {
        val rec = pendingMatchRecord!!
        val recordScale by animateFloatAsState(targetValue = if (rec.isBetter) 1f else 0.85f, animationSpec = tween(durationMillis = 500), label = "match_record_scale")
        CelebrationOverlay(visible = true, isNewRecord = rec.isBetter, onConfirm = { showMatchRecordCelebration = false; pendingMatchRecord = null; Game501SettingsStorage.updateQuickSumsIfNeeded(context); if (isOnlineGame) syncFinishGame(); onGameFinish(game, currentId) }, onUndo = { showMatchRecordCelebration = false; pendingMatchRecord = null; Game501SettingsStorage.updateQuickSumsIfNeeded(context); if (isOnlineGame) syncFinishGame(); onGameFinish(game, currentId) }) {
            Text("МАТЧ", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(12.dp))
            if (rec.isFirst) { FirstResultBlock501(); Spacer(Modifier.height(14.dp)) } 
            else if (rec.isBetter) { CelebrationRecordBlock501(title = "🏆 НОВЫЙ РЕКОРД!", value = "PPR ${String.format(Locale.US, "%.1f", rec.ppr)}", prevValue = "PPR ${String.format(Locale.US, "%.1f", rec.prevPpr ?: 0f)}", scale = recordScale); Spacer(Modifier.height(14.dp)) } 
            else { val missing = ((rec.prevPpr ?: 0f) - rec.ppr).toFloat(); AlmostRecordBlock501(text = "До нового рекорда не хватило ${String.format(Locale.US, "%.1f", missing)} PPR", bestValue = "PPR ${String.format(Locale.US, "%.1f", rec.prevPpr ?: 0f)}"); Spacer(Modifier.height(14.dp)) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("PPR матча:", color = Color.White, fontSize = 15.sp); Text(String.format(Locale.US, "%.1f", rec.ppr), color = GoldAccent, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Удвоения:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp); Text("${rec.doublesPercent}%", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (showBackConfirm) {
        AlertDialog(
            onDismissRequest = { showBackConfirm = false },
            confirmButton = { 
                TextButton(onClick = { 
                    if (isTrainingMode) {
                        TrainingUnfinishedStorage.addUnfinished501(context, currentId)
                    }
                    if (isOnlineGame) syncFinishGame()
                    showBackConfirm = false; onBack() 
                }) { Text("Продолжить позже", color = Accent) } 
            },
            dismissButton = { 
                TextButton(onClick = { 
                    if (isOnlineGame) syncFinishGame()
                    showBackConfirm = false; scope.launch { if (currentId > 0L) repository.deleteGame(currentId); onBack() } 
                }) { Text("Удалить партию", color = ErrorColor) } 
            },
            title = { Text("Прервать игру?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Партия автоматически сохраняется. Ты можешь вернуться к ней позже из статистики — она будет отмечена красным.\n\nЛибо удалить её навсегда.", color = Color.White, fontSize = 14.sp) }
        )
    }

    if (showVoiceInvitePrompt && isOnlineGame && onlinePlayerIndex == 0) {
        val vkAvailable = validatedVoiceProfileUrl(
            "vk",
            voiceProfilePrefs.getString("vk_profile_link", "") ?: ""
        ) != null
        val maxAvailable = validatedVoiceProfileUrl(
            "max",
            voiceProfilePrefs.getString("max_profile_link", "") ?: ""
        ) != null
        AlertDialog(
            onDismissRequest = { showVoiceInvitePrompt = false },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showVoiceInvitePrompt = false }) {
                    Text("Отмена", color = ErrorColor, fontWeight = FontWeight.Bold)
                }
            },
            title = {
                Text("Позвать соперника на аудиосвязь?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        "Выбранный профиль появится у соперника в игровом чате. Он сможет открыть страницу и сам начать звонок в мессенджере.",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { sendVoiceInvite("vk") }, enabled = vkAvailable) {
                        Text(
                            if (vkAvailable) "Пригласить во ВКонтакте" else "ВКонтакте · ссылка не задана",
                            color = if (vkAvailable) Accent else Color.White.copy(alpha = 0.35f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = { sendVoiceInvite("max") }, enabled = maxAvailable) {
                        Text(
                            if (maxAvailable) "Пригласить в MAX" else "MAX · ссылка не задана",
                            color = if (maxAvailable) Accent else Color.White.copy(alpha = 0.35f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!vkAvailable && !maxAvailable) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Сначала добавьте ссылки в настройках онлайн-лобби.",
                            color = GoldAccent,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            containerColor = TileBgDark
        )
    }

    val voiceInvite = incomingVoiceInvite
    if (voiceInvite != null && isOnlineGame && onlinePlayerIndex != 0) {
        val platformName = if (voiceInvite.platform == "vk") "ВКонтакте" else "MAX"
        AlertDialog(
            onDismissRequest = { incomingVoiceInvite = null },
            confirmButton = {
                TextButton(onClick = {
                    incomingVoiceInvite = null
                    openVoiceProfile(voiceInvite.profileUrl)
                }) {
                    Text("Открыть $platformName", color = Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { incomingVoiceInvite = null }) {
                    Text("Позже", color = Color.White.copy(alpha = 0.65f))
                }
            },
            title = {
                Text("Аудиосвязь с ${voiceInvite.senderName}?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Соперник приглашает связаться через $platformName. Откроется его профиль; звонок можно начать в приложении мессенджера.",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            containerColor = TileBgDark
        )
    }

    if (pendingUndoRequestId != null) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {
                TextButton(onClick = { cancelUndoRequest() }) {
                    Text("Отменить запрос", color = ErrorColor)
                }
            },
            title = { Text("Запрос отправлен", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Ожидаем согласия соперника. Ввод очков временно заблокирован.", color = Color.White.copy(alpha = 0.75f)) }
        )
    }

    if (awaitingUndoSyncFingerprint != null) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Отмена подтверждена", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Синхронизируем возврат последнего хода. Подожди немного.", color = Color.White.copy(alpha = 0.8f)) }
        )
    }

    if (incomingUndoRequestId != null && incomingUndoFingerprint != null && incomingUndoTargetFingerprint != null) {
        val requestId = incomingUndoRequestId!!
        val fingerprint = incomingUndoFingerprint!!
        val targetFingerprint = incomingUndoTargetFingerprint!!
        AlertDialog(
            onDismissRequest = { sendUndoResponse(requestId, fingerprint, targetFingerprint, accepted = false) },
            confirmButton = {
                TextButton(onClick = { sendUndoResponse(requestId, fingerprint, targetFingerprint, accepted = true) }) {
                    Text("Подтвердить", color = Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { sendUndoResponse(requestId, fingerprint, targetFingerprint, accepted = false) }) {
                    Text("Отклонить", color = ErrorColor)
                }
            },
            title = { Text("Отменить последний ход?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Соперник просит вернуть его последний ход. Лег не должен быть завершён.", color = Color.White.copy(alpha = 0.8f)) }
        )
    }
}

@Composable
private fun BullThrowScreen(
    game: Game501,
    myIndex: Int,
    onThrow: (Int) -> Unit,
    onReThrow: () -> Unit,
    onStartGame: (Int) -> Unit
) {
    val p1Name = game.players.getOrNull(0)?.name ?: "Хост"
    val p2Name = game.players.getOrNull(1)?.name ?: "Гость"

    val p1Throw = game.bullThrowP1
    val p2Throw = game.bullThrowP2

    val myThrow = if (myIndex == 0) p1Throw else p2Throw
    val oppThrow = if (myIndex == 0) p2Throw else p1Throw

    val bothThrown = p1Throw != null && p2Throw != null
    val isTie = bothThrown && p1Throw == p2Throw

    var winnerIndex: Int? = null
    if (bothThrown && !isTie) {
        winnerIndex = if ((p1Throw ?: 0) > (p2Throw ?: 0)) 0 else 1
    }

    LaunchedEffect(winnerIndex) {
        if (winnerIndex != null) {
            delay(2000L)
            onStartGame(winnerIndex)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("РОЗЫГРЫШ БУЛЛА", color = GoldAccent, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 24.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BullPlayerBox(p1Name, p1Throw, isMyIndex = myIndex == 0)
            BullPlayerBox(p2Name, p2Throw, isMyIndex = myIndex == 1)
        }

        Spacer(Modifier.weight(1f))

        if (!bothThrown) {
            if (myThrow == null) {
                Text("ВАШ БРОСОК", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BullButton("МИМО", Color.Gray, Modifier.weight(1f)) { onThrow(0) }
                    BullButton("ЗЕЛЁНЫЙ\n(25)", Color(0xFF4CAF50), Modifier.weight(1f)) { onThrow(25) }
                    BullButton("КРАСНЫЙ\n(50)", Color(0xFFF44336), Modifier.weight(1f)) { onThrow(50) }
                }
            } else {
                Text("ОЖИДАНИЕ БРОСКА СОПЕРНИКА...", color = GoldAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(color = GoldAccent)
            }
        } else {
            if (isTie) {
                Text("НИЧЬЯ! НУЖЕН ПЕРЕБРОС", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 16.dp))
                BullButton("ПЕРЕБРОС", Accent, Modifier.fillMaxWidth().height(60.dp)) { onReThrow() }
            } else if (winnerIndex != null) {
                val winnerName = if (winnerIndex == 0) p1Name else p2Name
                Text("Победитель: $winnerName", color = GoldAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 16.dp))
                Text("Игра начнется автоматически...", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
        
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun BullPlayerBox(name: String, throwValue: Int?, isMyIndex: Boolean) {
    val label = when (throwValue) {
        0 -> "МИМО"
        25 -> "ЗЕЛЁНЫЙ"
        50 -> "КРАСНЫЙ"
        else -> "ЖДЕМ..."
    }
    val color = when (throwValue) {
        0 -> Color.Gray
        25 -> Color(0xFF4CAF50)
        50 -> Color(0xFFF44336)
        else -> TileBg
    }

    Column(
        modifier = Modifier.width(140.dp).clip(RoundedCornerShape(12.dp)).background(TileBgDark).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(name, color = if (isMyIndex) Accent else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier.size(80.dp).clip(CircleShape).background(if (throwValue != null) color else TileBg),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = if (throwValue != null) Color.White else Color.White.copy(alpha = 0.5f), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun BullButton(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.height(80.dp).clip(RoundedCornerShape(12.dp)).background(color).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PrevScoreBlock(label: String, value: Int?, isActive: Boolean, alignment: Alignment.Horizontal) {
    val nameColor = if (isActive) Accent else Color.White.copy(alpha = 0.45f)
    val valueColor = if (isActive) Color.White else Color.White.copy(alpha = 0.55f)
    Column(modifier = Modifier.width(80.dp), horizontalAlignment = alignment) {
        Text(label, color = nameColor, fontSize = 13.sp)
        Text(if (value != null) "$value" else "—", color = valueColor, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PlayersHeader501(game: Game501, onlinePlayerIndex: Int) {
    val activeTeam = game.currentPlayer?.teamIndex ?: -1
    
    val leftIdx = if (onlinePlayerIndex == 1) 1 else 0
    val rightIdx = if (onlinePlayerIndex == 1) 0 else 1
    
    val teamLeft = game.playersOfTeam(leftIdx)
    val teamRight = game.playersOfTeam(rightIdx)
    
    val legsLeft = teamLeft.firstOrNull()?.legsInCurrentSet ?: 0
    val legsRight = teamRight.firstOrNull()?.legsInCurrentSet ?: 0
    val setsLeft = teamLeft.firstOrNull()?.setsWon ?: 0
    val setsRight = teamRight.firstOrNull()?.setsWon ?: 0

    Column(modifier = Modifier.fillMaxWidth().background(Color(0xFF16202C)).padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PlayerScoreCol(teamLeft.joinToString("/") { it.name }, if (game.isPairGame) teamLeft.minOfOrNull { it.score } ?: 0 else teamLeft.firstOrNull()?.score ?: 0, teamLeft.firstOrNull()?.let { Game501Logic.matchPpr(it) } ?: 0.0, if (game.isPairGame) teamLeft.sumOf { it.legDarts } else teamLeft.firstOrNull()?.legDarts ?: 0, activeTeam == leftIdx, Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("СЕТ", color = Color(0xFF99AABB), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("$setsLeft : $setsRight", color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text("ЛЕГ", color = Color(0xFF99AABB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("$legsLeft : $legsRight", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            }
            PlayerScoreCol(teamRight.joinToString("/") { it.name }, if (game.isPairGame) teamRight.minOfOrNull { it.score } ?: 0 else teamRight.firstOrNull()?.score ?: 0, teamRight.firstOrNull()?.let { Game501Logic.matchPpr(it) } ?: 0.0, if (game.isPairGame) teamRight.sumOf { it.legDarts } else teamRight.firstOrNull()?.legDarts ?: 0, activeTeam == rightIdx, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PlayerScoreCol(name: String, score: Int, ppr: Double, legDarts: Int, isActive: Boolean, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, color = if (isActive) Accent else Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$score", color = if (isActive) GoldAccent else Color.White, fontSize = 78.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("ср. ${String.format(Locale.US, "%.1f", ppr)}", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp)
        Spacer(Modifier.height(1.dp))
        Text("🎯 $legDarts", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TopBar501(
    game: Game501, 
    onBack: () -> Unit,
    isOnlineGame: Boolean,
    isChatExpanded: Boolean,
    unreadCount: Int,
    onToggleChat: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF1A2332)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(game.modeLabel, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        
        if (isOnlineGame && !isChatExpanded) {
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(TileBgDark)
                    .clickable { onToggleChat() },
                contentAlignment = Alignment.Center
            ) {
                Text("💬", fontSize = 20.sp)
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp).clip(CircleShape).background(Color.Red),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (unreadCount > 9) "9+" else unreadCount.toString(), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Box(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(TileBg).clickable { onBack() }.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) { Text("← Назад", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun CheckoutHintOverlay(score: Int, paths: List<CheckoutPath>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 340.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DarkBg)
            .border(1.dp, Accent, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "ПОДСКАЗКА: ОСТАТОК $score",
            color = Accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        paths.forEachIndexed { index, path ->
            val throwsText = path.throws.joinToString("  •  ") { throwItem ->
                val prefix = if (throwItem.multiplier == 2) "D" else if (throwItem.multiplier == 3) "T" else "S"
                if (throwItem.sector == 25 && throwItem.multiplier == 2) "BULL" else "$prefix${throwItem.sector}"
            }
            Text(
                if (paths.size > 1) "${if (index == 0) "Основной" else path.label}: $throwsText" else throwsText,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun QuickButtonsWithLeg(sums: List<Int>, enabled: Boolean, legEnabled: Boolean, onQuick: (Int) -> Unit, onLeg: () -> Unit) {
    val rows = sums.chunked(6)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp)) {
        rows.forEachIndexed { rowIdx, row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { sum ->
                    Box(modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(TileBg).clickable(enabled = enabled) { onQuick(sum) }, contentAlignment = Alignment.Center) { Text("$sum", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                }
                if (rowIdx == rows.lastIndex) {
                    val freeSlots = 6 - row.size
                    if (freeSlots > 1) repeat(freeSlots - 1) { Spacer(Modifier.weight(1f)) }
                    Box(modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(if (legEnabled) ErrorColor else ErrorColor.copy(alpha = 0.4f)).clickable(enabled = legEnabled) { onLeg() }, contentAlignment = Alignment.Center) { Text("ЛЕГ", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun BigActionButton(label: String, enabled: Boolean, color: Color, textColor: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier = modifier.height(60.dp).clip(RoundedCornerShape(10.dp)).background(if (enabled) color else color.copy(alpha = 0.4f)).clickable(enabled = enabled) { onClick() }, contentAlignment = Alignment.Center) { Text(label, color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Keyboard501(
    enabled: Boolean, canUndo: Boolean, isOnlineGame: Boolean,
    onDigit: (String) -> Unit, onBackspace: () -> Unit, onClear: () -> Unit, onUndo: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { DigitKey("1", enabled, onDigit, Modifier.weight(1f)); DigitKey("2", enabled, onDigit, Modifier.weight(1f)); DigitKey("3", enabled, onDigit, Modifier.weight(1f)) }
        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { DigitKey("4", enabled, onDigit, Modifier.weight(1f)); DigitKey("5", enabled, onDigit, Modifier.weight(1f)); DigitKey("6", enabled, onDigit, Modifier.weight(1f)) }
        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { DigitKey("7", enabled, onDigit, Modifier.weight(1f)); DigitKey("8", enabled, onDigit, Modifier.weight(1f)); DigitKey("9", enabled, onDigit, Modifier.weight(1f)) }
        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (isOnlineGame) {
                Box(modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(10.dp)).background(if (canUndo) PaleYellow else PaleYellow.copy(alpha = 0.35f)).clickable(enabled = canUndo) { onUndo() }, contentAlignment = Alignment.Center) { Text("↶", color = PaleYellowText, fontSize = 34.sp, fontWeight = FontWeight.Black) }
            } else {
                Box(modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(10.dp)).background(TileBgDark).clickable(enabled = enabled) { onClear() }, contentAlignment = Alignment.Center) { Text("C", color = ErrorColor, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            }
            DigitKey("0", enabled, onDigit, Modifier.weight(1f))
            Box(modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(10.dp)).background(TileBgDark).clickable(enabled = enabled) { onBackspace() }, contentAlignment = Alignment.Center) { Text("⌫", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        }
        if (!isOnlineGame) {
            Spacer(Modifier.height(5.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(10.dp)).background(if (canUndo) PaleYellow else PaleYellow.copy(alpha = 0.35f)).clickable(enabled = canUndo) { onUndo() }, contentAlignment = Alignment.Center) { Text("↶", color = PaleYellowText, fontSize = 34.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun DigitKey(digit: String, enabled: Boolean, onDigit: (String) -> Unit, modifier: Modifier) {
    Box(modifier = modifier.height(54.dp).clip(RoundedCornerShape(10.dp)).background(TileBg).clickable(enabled = enabled) { onDigit(digit) }, contentAlignment = Alignment.Center) { Text(digit, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun StatLine501(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(value, color = GoldAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WinDialog501(game: Game501, onUndo: () -> Unit, onContinue: () -> Unit) {
    val winnerTeam = game.winnerIndex
    val winnerName = if (winnerTeam != null) game.playersOfTeam(winnerTeam).joinToString("/") { it.name } else "—"
    val winner = if (winnerTeam != null) game.playersOfTeam(winnerTeam).firstOrNull() else null
    val ppr = winner?.let { Game501Logic.matchPpr(it) } ?: 0.0
    val dbl = winner?.let { Game501Logic.doublesAccuracy(it) } ?: 0.0
    AlertDialog(
        onDismissRequest = { },
        confirmButton = { TextButton(onClick = onContinue) { Text("Продолжить", color = Accent) } },
        dismissButton = { TextButton(onClick = onUndo) { Text("↶ Отменить", color = ErrorColor) } },
        title = { Text("ПОБЕДА В МАТЧЕ!", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(winnerName, color = GoldAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Сеты: ${winner?.setsWon ?: 0} из ${game.setsPerMatch}", color = Color.White, fontSize = 14.sp)
                Text("Средний набор: ${String.format(Locale.US, "%.2f", ppr)}", color = Color.White, fontSize = 14.sp)
                Text("Точность удвоений: ${String.format(Locale.US, "%.1f%%", dbl)}", color = Color.White, fontSize = 14.sp)
            }
        }
    )
}

private fun pluralDarts501(n: Int): String {
    val mod10 = n % 10; val mod100 = n % 100
    return when { mod100 in 11..19 -> "дротиков"; mod10 == 1 -> "дротик"; mod10 in 2..4 -> "дротика"; else -> "дротиков" }
}

@Composable
private fun CelebrationRecordBlock501(title: String, value: String, prevValue: String, scale: Float) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(GoldAccent.copy(alpha = 0.15f)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🎉  ✨  🎊", fontSize = 22.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(title, color = GoldAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, textAlign = TextAlign.Center, modifier = Modifier.scale(scale))
        Spacer(Modifier.height(8.dp))
        Text(value, color = GoldAccent, fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text("прошлый: $prevValue", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AlmostRecordBlock501(text: String, bestValue: String) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.10f)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("💪 Почти рекорд", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text("рекорд: $bestValue", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FirstResultBlock501() {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TileBg.copy(alpha = 0.7f)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Твой результат сохранён", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(2.dp))
        Text("Рекорд появится со следующей игры", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}
