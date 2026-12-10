package com.lodkin.dartstrainer.ui.online

import androidx.compose.animation.core.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lodkin.dartstrainer.data.Friend
import com.lodkin.dartstrainer.data.FriendsStorage
import com.lodkin.dartstrainer.data.online.FriendStatus
import com.lodkin.dartstrainer.data.online.OnlineInvite
import com.lodkin.dartstrainer.data.online.OnlineNetworkManager
import com.lodkin.dartstrainer.data.training.DartsNorms
import com.lodkin.dartstrainer.theme.Accent
import com.lodkin.dartstrainer.theme.DarkBg
import com.lodkin.dartstrainer.theme.ErrorColor
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBg
import com.lodkin.dartstrainer.theme.TileBgDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private enum class SearchPhase { NONE, SETUP, SEARCHING, RESULT }
private enum class NicknameCheckStatus { IDLE, CHECKING, FREE, TAKEN, ERROR }

@Composable
fun OnlineLobbyScreen(
    onBack: () -> Unit,
    onStartGame: (is501: Boolean, level: Int, legs: Int, sets: Int, opponentName: String?, saveToTraining: Boolean, onlineMatchId: String?, isCreator: Boolean) -> Unit,
    initialFriendInvite: String? = null,
    onInitialFriendInviteHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("online_prefs", android.content.Context.MODE_PRIVATE) }

    var nickname by remember { mutableStateOf(prefs.getString("nickname", "") ?: "") }
    var password by remember { mutableStateOf(prefs.getString("password", "") ?: "") }
    var selectedLevel by remember { mutableStateOf(prefs.getInt("level", 1)) }
    var is501 by remember { mutableStateOf(prefs.getBoolean("is501", true)) }
    var legs by remember { mutableStateOf(prefs.getInt("legs", 3)) }
    var sets by remember { mutableStateOf(prefs.getInt("sets", 1)) }
    var saveToTraining by remember { mutableStateOf(prefs.getBoolean("save_to_training", false)) }
    var showCheckoutHints by remember { mutableStateOf(prefs.getBoolean("show_checkout_hints", false)) }
    var vkProfileLink by remember { mutableStateOf(prefs.getString("vk_profile_link", "") ?: "") }
    var maxProfileLink by remember { mutableStateOf(prefs.getString("max_profile_link", "") ?: "") }
    var dontAskForProfileLinks by remember {
        mutableStateOf(
            prefs.getBoolean("dont_ask_profile_links", false) ||
                    vkProfileLink.isNotBlank() || maxProfileLink.isNotBlank()
        )
    }
    var showProfileLinksDialog by remember { mutableStateOf(false) }

    // НАСТРОЙКИ ПРИГЛАШЕНИЙ
    var allowGlobalInvites by remember { mutableStateOf(prefs.getBoolean("allow_global_invites", true)) }
    var allowPrivateInvites by remember { mutableStateOf(prefs.getBoolean("allow_private_invites", true)) }
    var showInviteSettingsDialog by remember { mutableStateOf(false) }

    // ФУНКЦИЯ ПРОВЕРКИ НИКА С ИСКЛЮЧЕНИЕМ ДЛЯ admin_viktor
    fun isNicknameAllowed(name: String): Boolean {
        val lowerName = name.lowercase()
        if (lowerName == "admin_viktor") return true
        
        val checkName = lowerName.replace("_", "")
        return !checkName.contains("adm") && !checkName.contains("адм")
    }

    // ПРИНУДИТЕЛЬНО ОТКРЫВАЕМ ОКНО ВВОДА, ЕСЛИ НИК ПУСТОЙ ИЛИ ЗАПРЕЩЕННЫЙ
    var showNicknameDialog by remember { mutableStateOf(nickname.isBlank() || !isNicknameAllowed(nickname)) }

    LaunchedEffect(nickname) {
        if (nickname.isNotBlank() && !prefs.getBoolean("dont_ask_profile_links", false)) {
            showProfileLinksDialog = true
        }
    }
    
    var showLevelDialog by remember { mutableStateOf(false) }
    var showFriendDialog by remember { mutableStateOf(false) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    
    var searchPhase by remember { mutableStateOf(SearchPhase.NONE) }
    var searchLevels by remember { mutableStateOf<Set<Int>>(emptySet()) }
    
    var currentMatchId by remember { mutableStateOf<String?>(null) }
    var isFriendSearch by remember { mutableStateOf(false) }
    var targetOpponent by remember { mutableStateOf<String?>(null) }
    var incomingInvite by remember { mutableStateOf<OnlineInvite?>(null) }
    var showExpiredDialog by remember { mutableStateOf(false) }
    var inviteErrorMsg by remember { mutableStateOf<String?>(null) }
    var showSupportBanner by remember { mutableStateOf(false) }

    // Список друзей
    var friendsList by remember { mutableStateOf(FriendsStorage.getFriends(context)) }

    LaunchedEffect(nickname, password, selectedLevel, is501, legs, sets, saveToTraining, showCheckoutHints, allowGlobalInvites, allowPrivateInvites) {
        prefs.edit()
            .putString("nickname", nickname)
            .putString("password", password)
            .putInt("level", selectedLevel)
            .putBoolean("is501", is501)
            .putInt("legs", legs)
            .putInt("sets", sets)
            .putBoolean("save_to_training", saveToTraining)
            .putBoolean("show_checkout_hints", showCheckoutHints)
            .putBoolean("allow_global_invites", allowGlobalInvites)
            .putBoolean("allow_private_invites", allowPrivateInvites)
            .apply()
            
        // Обновляем настройки на сервере, если ник и пароль уже заданы
        if (nickname.isNotBlank() && password.isNotBlank()) {
            scope.launch {
                OnlineNetworkManager.registerPlayer(nickname, selectedLevel, password, allowGlobalInvites, allowPrivateInvites)
            }
        }
    }

    LaunchedEffect(nickname, searchPhase, allowGlobalInvites, allowPrivateInvites) {
        if (nickname.isBlank() || searchPhase != SearchPhase.NONE) return@LaunchedEffect
        if (!allowGlobalInvites && !allowPrivateInvites) return@LaunchedEffect
        
        while (true) {
            delay(3000L)
            val invite = OnlineNetworkManager.checkIncomingInvite(nickname)
            if (invite != null) {
                // Проверка: если пришло глобальное, а мы их выключили - удаляем
                if (invite.inviteType == "global" && !allowGlobalInvites) {
                    OnlineNetworkManager.deleteInvite(invite.id)
                    continue
                }
                // Проверка: если пришло личное, а мы их выключили - удаляем
                if (invite.inviteType == "private" && !allowPrivateInvites) {
                    OnlineNetworkManager.deleteInvite(invite.id)
                    continue
                }
                
                if (incomingInvite != null) {
                    OnlineNetworkManager.deleteInvite(invite.id)
                } else {
                    incomingInvite = invite
                    break
                }
            }
        }
    }

    // АВТО-ПРИГЛАШЕНИЕ ДРУГА, ВЫБРАННОГО НА ГЛАВНОМ ЭКРАНЕ
    LaunchedEffect(initialFriendInvite, nickname, password) {
        val target = initialFriendInvite?.trim() ?: return@LaunchedEffect
        if (target.isBlank()) return@LaunchedEffect
        // Ждём, пока профиль будет настроен через диалог ника
        if (nickname.isBlank() || password.isBlank() || !isNicknameAllowed(nickname)) return@LaunchedEffect

        val regError = OnlineNetworkManager.registerPlayer(nickname, selectedLevel, password, allowGlobalInvites, allowPrivateInvites)
        if (regError != null) {
            inviteErrorMsg = regError
            onInitialFriendInviteHandled()
            return@LaunchedEffect
        }

        val mId = OnlineNetworkManager.sendSingleInvite(nickname, target)
        if (mId != null) {
            currentMatchId = mId
            isFriendSearch = true
            targetOpponent = target
            searchPhase = SearchPhase.SEARCHING
            showSupportBanner = true
        } else {
            inviteErrorMsg = "Игрок «$target» выключил личные приглашения или не найден"
        }
        onInitialFriendInviteHandled()
    }

    LaunchedEffect(currentMatchId) {
        val mId = currentMatchId ?: return@LaunchedEffect
        while (true) {
            delay(2000L)
            val acceptedBy = OnlineNetworkManager.checkIfMatchAccepted(mId)
            if (acceptedBy != null) {
                currentMatchId = null
                targetOpponent = null
                searchPhase = SearchPhase.NONE
                onStartGame(is501, selectedLevel, legs, sets, acceptedBy, saveToTraining, mId, true)
                break
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(DarkBg).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(TileBgDark).clickable { onBack() }.padding(horizontal = 16.dp, vertical = 10.dp)) { Text("← Назад", color = Accent, fontSize = 15.sp) }
            Spacer(Modifier.weight(1f))
            
            // КНОПКА НАСТРОЙКИ ПРИГЛАШЕНИЙ
            val inviteBtnColor = when {
                allowGlobalInvites && allowPrivateInvites -> Color(0xFF4CAF50) // Зеленый
                allowGlobalInvites || allowPrivateInvites -> Color(0xFFFFC107) // Желтый
                else -> Color(0xFFF44336) // Красный
            }
            
            Box(
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(inviteBtnColor).clickable { showInviteSettingsDialog = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔔", fontSize = 16.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("Настройка приглашений", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(Modifier.width(12.dp))
            Text("Онлайн-игра", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
        }

        Spacer(Modifier.height(20.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("ВАШ ПРОФИЛЬ", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TileBg).padding(16.dp)) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().clickable { showNicknameDialog = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Никнейм:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(if (nickname.isBlank()) "Задать ✏️" else nickname, color = if (nickname.isBlank() || !isNicknameAllowed(nickname)) GoldAccent else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth().clickable { showNicknameDialog = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Пароль:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(if (password.isBlank()) "Не задан ✏️" else "••••••", color = if (password.isBlank()) GoldAccent else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Без пароля нельзя восстановить ник после сброса телефона.", color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth().clickable { showLevelDialog = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Уровень:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(DartsNorms.getLevelName(selectedLevel) + " (PPR " + getPprRange(selectedLevel) + ") ▼", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Text("НАСТРОЙКИ МАТЧА", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TileBgDark).padding(16.dp)) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (is501) Accent else TileBg).clickable { is501 = true }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text("501", color = if (is501) DarkBg else Color.White, fontWeight = FontWeight.Bold) }
                        Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (!is501) Accent else TileBg).clickable { is501 = false }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text("Крикет", color = if (!is501) DarkBg else Color.White, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberPicker("СЕТЫ", sets, { sets = it }, Modifier.weight(1f))
                        NumberPicker("ЛЕГИ", legs, { legs = it }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (saveToTraining) Accent else TileBgDark)
                                .clickable { saveToTraining = !saveToTraining },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Сохранять в тренировку",
                                color = if (saveToTraining) DarkBg else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (showCheckoutHints) Accent else TileBgDark)
                                .clickable { showCheckoutHints = !showCheckoutHints },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Показывать подсказки",
                                color = if (showCheckoutHints) DarkBg else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(if (nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) GoldAccent else TileBg).clickable(enabled = nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) { searchLevels = setOf(selectedLevel); searchPhase = SearchPhase.SETUP }, contentAlignment = Alignment.Center) {
            Text("🔍 НАЙТИ СОПЕРНИКА", color = if (nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) DarkBg else Color.White.copy(alpha = 0.5f), fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }

        Spacer(Modifier.height(12.dp))

        Box(modifier = Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF26A69A)).clickable(enabled = nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) { showFriendDialog = true }, contentAlignment = Alignment.Center) {
            Text("👥 Играть с другом", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showProfileLinksDialog) {
        AlertDialog(
            onDismissRequest = { showProfileLinksDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    dontAskForProfileLinks = dontAskForProfileLinks ||
                        vkProfileLink.isNotBlank() || maxProfileLink.isNotBlank()
                    prefs.edit()
                        .putString("vk_profile_link", vkProfileLink.trim())
                        .putString("max_profile_link", maxProfileLink.trim())
                        .putBoolean("dont_ask_profile_links", dontAskForProfileLinks)
                        .apply()
                    showProfileLinksDialog = false
                }) { Text("Сохранить", color = Accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showProfileLinksDialog = false }) {
                    Text("Отмена", color = Color.White.copy(alpha = 0.65f))
                }
            },
            title = { Text("Ссылки для голосовой связи", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "По желанию добавь ссылки на свои профили. Чтобы скопировать ссылку, " +
                                "открой профиль в VK или MAX и выбери «Поделиться» или «Скопировать ссылку».",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = vkProfileLink,
                        onValueChange = {
                            vkProfileLink = it
                            if (it.isNotBlank()) dontAskForProfileLinks = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Ссылка на страницу VK") },
                        placeholder = { Text("https://vk.com/...") }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = maxProfileLink,
                        onValueChange = {
                            maxProfileLink = it
                            if (it.isNotBlank()) dontAskForProfileLinks = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Ссылка на страницу MAX") },
                        placeholder = { Text("Ссылка на профиль MAX") }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { dontAskForProfileLinks = !dontAskForProfileLinks },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = dontAskForProfileLinks,
                            onCheckedChange = { dontAskForProfileLinks = it }
                        )
                        Text("Больше не показывать", color = Color.White, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Ссылки сохраняются только на этом телефоне и не отправляются при входе или поиске. " +
                                "Они будут переданы сопернику только если ты сам отправишь ему запрос на связь.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            },
            containerColor = TileBgDark
        )
    }

    // --- ОКНО НАСТРОЕК ПРИГЛАШЕНИЙ ---
    if (showInviteSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showInviteSettingsDialog = false },
            confirmButton = {
                TextButton(onClick = { showInviteSettingsDialog = false }) {
                    Text("Готово", color = Accent, fontWeight = FontWeight.Bold)
                }
            },
            title = { Text("Настройки приглашений", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Эти настройки влияют только на приглашения, пока приложение открыто. Это не Push-уведомления.", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                    Spacer(Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth().clickable { allowGlobalInvites = !allowGlobalInvites }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Общий поиск", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Приглашения от всех игроков через кнопку «Найти соперника»", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                        }
                        Switch(checked = allowGlobalInvites, onCheckedChange = { allowGlobalInvites = it }, colors = SwitchDefaults.colors(checkedThumbColor = Accent, checkedTrackColor = Accent.copy(alpha = 0.5f)))
                    }
                    
                    Spacer(Modifier.height(8.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth().clickable { allowPrivateInvites = !allowPrivateInvites }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Личные приглашения", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Приглашения от игроков, которые ввели ваш ник вручную", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                        }
                        Switch(checked = allowPrivateInvites, onCheckedChange = { allowPrivateInvites = it }, colors = SwitchDefaults.colors(checkedThumbColor = Accent, checkedTrackColor = Accent.copy(alpha = 0.5f)))
                    }
                }
            }
        )
    }

    // --- НОВЫЙ 2-ШАГОВЫЙ ДИАЛОГ ВВОДА ПРОФИЛЯ ---
    if (showNicknameDialog) {
        var inputNick by remember { mutableStateOf(nickname) }
        var inputPassword by remember { mutableStateOf(password) }
        var checkStatus by remember { mutableStateOf(NicknameCheckStatus.IDLE) }
        var errorMsg by remember { mutableStateOf("") }
        var isProcessing by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { 
                if (nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) {
                    showNicknameDialog = false 
                }
            },
            confirmButton = {
                if (checkStatus == NicknameCheckStatus.IDLE || checkStatus == NicknameCheckStatus.ERROR) {
                    TextButton(
                        enabled = inputNick.isNotBlank() && !isProcessing,
                        onClick = {
                            val trimmed = inputNick.trim().replace(" ", "_")
                            if (!isNicknameAllowed(trimmed)) {
                                errorMsg = "Никнейм содержит запрещенные буквы (adm/адм)"
                                checkStatus = NicknameCheckStatus.ERROR
                            } else {
                                scope.launch {
                                    isProcessing = true
                                    errorMsg = ""
                                    checkStatus = NicknameCheckStatus.CHECKING
                                    val exists = OnlineNetworkManager.checkNicknameExists(trimmed)
                                    checkStatus = if (exists) NicknameCheckStatus.TAKEN else NicknameCheckStatus.FREE
                                    isProcessing = false
                                }
                            }
                        }
                    ) {
                        if (isProcessing || checkStatus == NicknameCheckStatus.CHECKING) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent)
                        } else {
                            Text("Проверить", color = Accent, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val isTaken = checkStatus == NicknameCheckStatus.TAKEN
                    val actionLabel = if (isTaken) "Войти" else "Зарегистрироваться"
                    
                    TextButton(
                        enabled = inputPassword.isNotBlank() && !isProcessing,
                        onClick = {
                            scope.launch {
                                isProcessing = true
                                errorMsg = ""
                                val trimmed = inputNick.trim().replace(" ", "_")
                                val regError = OnlineNetworkManager.registerPlayer(trimmed, selectedLevel, inputPassword.trim(), allowGlobalInvites, allowPrivateInvites)
                                if (regError != null) {
                                    errorMsg = regError
                                    isProcessing = false
                                } else {
                                    nickname = trimmed
                                    password = inputPassword.trim()
                                    showNicknameDialog = false
                                }
                            }
                        }
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent)
                        } else {
                            Text(actionLabel, color = Accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            dismissButton = {
                if (nickname.isNotBlank() && isNicknameAllowed(nickname) && password.isNotBlank()) {
                    TextButton(onClick = { showNicknameDialog = false }) { 
                        Text("Отмена", color = Color.White.copy(alpha = 0.6f)) 
                    }
                }
            },
            title = { Text("Ваш профиль в онлайне", color = Color.White) },
            text = {
                Column {
                    Text("Придумайте уникальное имя.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    
                    OutlinedTextField(
                        value = inputNick,
                        onValueChange = { 
                            if (it.length <= 15) { 
                                inputNick = it
                                errorMsg = ""
                                checkStatus = NicknameCheckStatus.IDLE
                            } 
                        },
                        singleLine = true,
                        enabled = checkStatus == NicknameCheckStatus.IDLE || checkStatus == NicknameCheckStatus.ERROR,
                        placeholder = { Text("Например: Vitya_501", color = TileBg) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Accent, unfocusedBorderColor = TileBg, cursorColor = Accent
                        )
                    )

                    if (checkStatus == NicknameCheckStatus.FREE) {
                        Spacer(Modifier.height(8.dp))
                        Text("✅ Никнейм свободен. Придумайте пароль.", color = Color(0xFF81C784), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else if (checkStatus == NicknameCheckStatus.TAKEN) {
                        Spacer(Modifier.height(8.dp))
                        Text("❌ Никнейм занят. Введите пароль, чтобы войти.", color = ErrorColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    if (checkStatus == NicknameCheckStatus.FREE || checkStatus == NicknameCheckStatus.TAKEN) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = inputPassword,
                            onValueChange = { inputPassword = it; errorMsg = "" },
                            singleLine = true,
                            placeholder = { Text("Введите пароль", color = TileBg) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedBorderColor = Accent, unfocusedBorderColor = TileBg, cursorColor = Accent
                            )
                        )
                    }

                    if (errorMsg.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorMsg, color = ErrorColor, fontSize = 12.sp)
                    }
                }
            }
        )
    }

    if (showLevelDialog) {
        AlertDialog(
            onDismissRequest = { showLevelDialog = false }, confirmButton = { TextButton(onClick = { showLevelDialog = false }) { Text("OK", color = Accent) } }, title = { Text("Выберите ваш уровень", color = Color.White) },
            text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { for (i in 1..16) { val isSelected = selectedLevel == i; Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (isSelected) Accent.copy(alpha = 0.2f) else Color.Transparent).clickable { selectedLevel = i }.padding(vertical = 10.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(DartsNorms.getLevelName(i), color = if (isSelected) Accent else Color.White, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f)); Text("PPR ${getPprRange(i)}", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp) } } } }
        )
    }

    // --- ДИАЛОГ ИГРЫ С ДРУГОМ ---
    if (showFriendDialog) {
        var friendInput by remember { mutableStateOf("") }
        var isConnecting by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf("") }
        var isDropdownExpanded by remember { mutableStateOf(false) }

        // Статусы друзей: обновляем, пока открыт диалог
        var friendStatuses by remember { mutableStateOf<Map<String, FriendStatus>>(emptyMap()) }
        LaunchedEffect(Unit) {
            while (true) {
                if (friendsList.isNotEmpty()) {
                    friendStatuses = OnlineNetworkManager.getFriendPresences(friendsList.map { it.nickname })
                }
                delay(15_000L)
            }
        }
        val sortedFriends = remember(friendsList, friendStatuses) {
            friendsList.sortedWith(
                compareBy({ friendStatusRank(friendStatuses[it.nickname]) }, { it.nickname.lowercase() })
            )
        }

        val sendInvite = { target: String ->
            if (target.isNotBlank() && !isConnecting) {
                scope.launch {
                    isConnecting = true
                    errorMsg = ""
                    val regError = OnlineNetworkManager.registerPlayer(nickname, selectedLevel, password, allowGlobalInvites, allowPrivateInvites)
                    if (regError != null) { errorMsg = regError; isConnecting = false; return@launch }
                    
                    val mId = OnlineNetworkManager.sendSingleInvite(nickname, target.trim())
                    isConnecting = false
                    
                    if (mId != null) {
                        currentMatchId = mId
                        isFriendSearch = true
                        targetOpponent = target.trim()
                        showFriendDialog = false
                        searchPhase = SearchPhase.SEARCHING
                        showSupportBanner = true
                    } else {
                        errorMsg = "Игрок выключил личные приглашения или не найден"
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!isConnecting) showFriendDialog = false },
            confirmButton = {
                TextButton(
                    enabled = friendInput.isNotBlank() && !isConnecting,
                    onClick = { sendInvite(friendInput) }
                ) { 
                    if (isConnecting) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Accent) 
                    else Text("Пригласить", color = Accent) 
                }
            },
            dismissButton = { TextButton(onClick = { showFriendDialog = false }, enabled = !isConnecting) { Text("Отмена", color = Color.White.copy(alpha = 0.6f)) } },
            title = { Text("Играть с другом", color = Color.White) },
            text = {
                Column {
                    Text("Введите никнейм или выберите из списка:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = friendInput, onValueChange = { friendInput = it },
                            singleLine = true, placeholder = { Text("Никнейм друга", color = TileBg) },
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent, unfocusedBorderColor = TileBg, cursorColor = Accent)
                        )
                        Spacer(Modifier.width(8.dp))
                        
                        Box {
                            TextButton(onClick = { isDropdownExpanded = true }) {
                                Text("Список друзей", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(
                                expanded = isDropdownExpanded,
                                onDismissRequest = { isDropdownExpanded = false },
                                modifier = Modifier.background(TileBgDark)
                            ) {
                                Text("Мои друзья", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                Divider(color = TileBg)
                                if (friendsList.isEmpty()) {
                                    Text("Список пуст", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                                } else {
                                    sortedFriends.forEach { friend ->
                                        DropdownMenuItem(
                                            text = { 
                                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    FriendStatusDot(friendStatuses[friend.nickname], size = 10.dp)
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(friend.nickname, color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(92.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(friend.note, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                    IconButton(onClick = { 
                                                        val updated = friendsList - friend
                                                        FriendsStorage.saveFriends(context, updated)
                                                        friendsList = updated
                                                    }) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = ErrorColor)
                                                    }
                                                }
                                            },
                                            onClick = {
                                                friendInput = friend.nickname
                                                isDropdownExpanded = false
                                                sendInvite(friend.nickname)
                                            }
                                        )
                                    }
                                }
                                Divider(color = TileBg)
                                DropdownMenuItem(
                                    text = { Text("+ Добавить друга", color = GoldAccent, fontSize = 12.sp) },
                                    onClick = { isDropdownExpanded = false; showAddFriendDialog = true }
                                )
                            }
                        }
                    }

                    if (errorMsg.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorMsg, color = Color.Red, fontSize = 12.sp)
                    }
                }
            }
        )
    }

    // --- ДИАЛОГ ДОБАВЛЕНИЯ ДРУГА ---
    if (showAddFriendDialog) {
        var newNick by remember { mutableStateOf("") }
        var newNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddFriendDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    if (newNick.isNotBlank()) {
                        val updated = friendsList + Friend(newNick.trim(), newNote.trim())
                        FriendsStorage.saveFriends(context, updated)
                        friendsList = updated
                        showAddFriendDialog = false
                    }
                }) { Text("Сохранить", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { showAddFriendDialog = false }) { Text("Отмена", color = Color.White.copy(alpha = 0.6f)) } },
            title = { Text("Новый друг", color = Color.White) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newNick, onValueChange = { newNick = it },
                        label = { Text("Никнейм", color = Accent) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent, unfocusedBorderColor = TileBg)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newNote, onValueChange = { newNote = it },
                        label = { Text("Заметка", color = Accent) },
                        singleLine = true,
                        placeholder = { Text("Например: Вася с работы", color = TileBg) },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent, unfocusedBorderColor = TileBg)
                    )
                }
            }
        )
    }

    // --- ОСТАЛЬНЫЕ ДИАЛОГИ ---
    if (searchPhase == SearchPhase.SETUP) {
        var isConnecting by remember { mutableStateOf(false) }
        var connectionError by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { if (!isConnecting) searchPhase = SearchPhase.NONE }) {
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(TileBgDark).padding(20.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Настройка поиска", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    
                    Text("Выберите уровни для поиска:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    
                    val levels = 1..16
                    levels.chunked(4).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { lvl ->
                                val isSelected = searchLevels.contains(lvl)
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (isSelected) Accent else TileBg).clickable(enabled = !isConnecting) { searchLevels = if (isSelected) searchLevels - lvl else searchLevels + lvl }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(DartsNorms.getLevelName(lvl).take(8), color = if (isSelected) DarkBg else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(getPprRange(lvl), color = if (isSelected) DarkBg.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.5f), fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    Spacer(Modifier.height(24.dp))

                    Box(
                        modifier = Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(if (searchLevels.isNotEmpty() && !isConnecting) Accent else TileBg)
                            .clickable(enabled = searchLevels.isNotEmpty() && !isConnecting) {
                                scope.launch {
                                    isConnecting = true
                                    connectionError = false
                                    errorMsg = ""
                                    
                                    val regError = OnlineNetworkManager.registerPlayer(nickname, selectedLevel, password, allowGlobalInvites, allowPrivateInvites)
                                    if (regError != null) { isConnecting = false; connectionError = true; errorMsg = regError; return@launch }
                                    
                                    // Ищем только тех, кто разрешил общие приглашения
                                    val opponents = OnlineNetworkManager.findMatchingOpponents(nickname, searchLevels.toList(), isGlobal = true)
                                    if (opponents.isEmpty()) { isConnecting = false; connectionError = true; errorMsg = "Никого не найдено (или все выключили приглашения)"; return@launch }
                                    
                                    val mId = UUID.randomUUID().toString()
                                    val success = OnlineNetworkManager.sendBroadcastInvites(nickname, opponents, mId)
                                    isConnecting = false
                                    
                                    if (success) {
                                        currentMatchId = mId
                                        isFriendSearch = false
                                        targetOpponent = "Все игроки (${opponents.size})"
                                        searchPhase = SearchPhase.SEARCHING
                                        showSupportBanner = true
                                    } else {
                                        connectionError = true; errorMsg = "Ошибка отправки приглашений"
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isConnecting) { CircularProgressIndicator(color = DarkBg, modifier = Modifier.size(24.dp)) } else { Text("НАЙТИ И ПРИГЛАСИТЬ ВСЕХ", color = if (searchLevels.isNotEmpty()) DarkBg else Color.White.copy(alpha = 0.5f), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    }

                    if (connectionError) { Spacer(Modifier.height(8.dp)); Text(errorMsg, color = Color.Red, fontSize = 12.sp, textAlign = TextAlign.Center) }
                    
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { searchPhase = SearchPhase.NONE; onStartGame(is501, selectedLevel, legs, sets, null, saveToTraining, null, false) }, enabled = !isConnecting) { Text("Играть с ботом", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp) }
                }
            }
        }
    }

    if (searchPhase == SearchPhase.SEARCHING && targetOpponent != null) {
        // Пока ждём ответа на приглашение, системная кнопка «Назад» заблокирована
        BackHandler(enabled = true) { }
        val oppName = targetOpponent ?: ""
        WaitingForAcceptDialog(
            opponentName = oppName,
            isFriend = isFriendSearch,
            timeSeconds = 30,
            onTimeout = { 
                val mId = currentMatchId
                if (mId != null) { scope.launch { OnlineNetworkManager.cancelMatchSearch(mId) } }
                currentMatchId = null; targetOpponent = null; searchPhase = SearchPhase.RESULT 
            },
            onCancel = { 
                val mId = currentMatchId
                if (mId != null) { scope.launch { OnlineNetworkManager.cancelMatchSearch(mId) } }
                currentMatchId = null; targetOpponent = null; searchPhase = SearchPhase.NONE 
            }
        )
    }

    if (searchPhase == SearchPhase.RESULT) {
        AlertDialog(
            onDismissRequest = { searchPhase = SearchPhase.NONE }, confirmButton = {}, title = { Text("Соперник не ответил", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) },
            text = { Column { Text("Игрок не принял приглашение вовремя. Что будем делать?", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp); Spacer(Modifier.height(20.dp)); Box(modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(Accent).clickable { searchPhase = SearchPhase.SETUP }, contentAlignment = Alignment.Center) { Text("Искать снова", color = DarkBg, fontSize = 15.sp, fontWeight = FontWeight.Bold) }; Spacer(Modifier.height(8.dp)); Box(modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(GoldAccent.copy(alpha = 0.2f)).clickable { searchPhase = SearchPhase.NONE; onStartGame(is501, selectedLevel, legs, sets, null, saveToTraining, null, false) }, contentAlignment = Alignment.Center) { Text("Играть с ботом", color = GoldAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold) } } }
        )
    }

    if (incomingInvite != null) {
        val inv = incomingInvite
        if (inv != null) {
            AlertDialog(
                onDismissRequest = { },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch { 
                            val success = OnlineNetworkManager.acceptInvite(inv.id, inv.matchId)
                            if (success) {
                                incomingInvite = null
                                onStartGame(is501, selectedLevel, legs, sets, inv.fromUser, saveToTraining, inv.matchId, false)
                            } else {
                                incomingInvite = null
                                showExpiredDialog = true
                            }
                        }
                    }) { Text("ПРИНЯТЬ", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                },
                dismissButton = {
                    Column {
                        TextButton(onClick = { 
                            scope.launch { OnlineNetworkManager.deleteInvite(inv.id) }
                            incomingInvite = null 
                        }) { Text("ОТКЛОНИТЬ", color = Color.White.copy(alpha = 0.6f)) }
                        
                        TextButton(onClick = { 
                            scope.launch { OnlineNetworkManager.deleteInvite(inv.id) }
                            incomingInvite = null 
                            showInviteSettingsDialog = true
                        }) { Text("Отключить приглашения", color = ErrorColor, fontSize = 12.sp) }
                    }
                },
                title = { Text("Вас приглашают!", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("Игрок:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                        Text(inv.fromUser, color = GoldAccent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Text("хочет сыграть с вами матч.", color = Color.White, fontSize = 14.sp)
                    }
                }
            )
        }
    }

    if (showExpiredDialog) {
        AlertDialog(
            onDismissRequest = { showExpiredDialog = false },
            confirmButton = { TextButton(onClick = { showExpiredDialog = false }) { Text("OK", color = Accent) } },
            title = { Text("Устарело", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Это приглашение больше недействительно. Скорее всего, игрок уже нашел другого соперника.", color = Color.White.copy(alpha = 0.7f)) }
        )
    }

    // ОШИБКА АВТО-ПРИГЛАШЕНИЯ С ГЛАВНОГО ЭКРАНА
    if (inviteErrorMsg != null) {
        AlertDialog(
            onDismissRequest = { inviteErrorMsg = null },
            confirmButton = { TextButton(onClick = { inviteErrorMsg = null }) { Text("OK", color = Accent) } },
            title = { Text("Не удалось пригласить", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text(inviteErrorMsg ?: "", color = Color.White.copy(alpha = 0.7f)) }
        )
    }

    // БАННЕР ПОДДЕРЖКИ ПРОЕКТА — всплывает при отправке приглашения, закрывается крестиком
    if (showSupportBanner) {
        SupportBanner(onClose = { showSupportBanner = false })
    }
}

@Composable
private fun WaitingForAcceptDialog(opponentName: String, isFriend: Boolean, timeSeconds: Int, onTimeout: () -> Unit, onCancel: () -> Unit) {
    var secondsLeft by remember { mutableStateOf(timeSeconds) }
    LaunchedEffect(Unit) { while (secondsLeft > 0) { delay(1000L); secondsLeft -= 1 }; onTimeout() }
    // Обычный overlay, а не Dialog: поверх должны рисоваться баннер поддержки и остальной UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).clip(RoundedCornerShape(24.dp)).background(TileBgDark).padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = GoldAccent, modifier = Modifier.size(60.dp), strokeWidth = 4.dp)
                Spacer(Modifier.height(20.dp))
                Text("Ожидаем ответа...", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                
                val msg = if (isFriend) "Мы отправили приглашение игроку $opponentName" else "Мы отправили приглашения всем подходящим игрокам ($opponentName)"
                Text(msg, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, textAlign = TextAlign.Center)
                
                Spacer(Modifier.height(8.dp))
                Text("Осталось: $secondsLeft сек", color = GoldAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(24.dp))
                TextButton(onClick = onCancel) { Text("Отменить", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun NumberPicker(label: String, value: Int, onValueChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TileBg).clickable { expanded = true }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("$value", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("▼", color = Accent, fontSize = 10.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(DarkBg)) {
            (1..10).forEach { n -> DropdownMenuItem(text = { Text("$n", color = if (n == value) Accent else Color.White, fontWeight = if (n == value) FontWeight.Bold else FontWeight.Normal) }, onClick = { onValueChange(n); expanded = false }) }
        }
    }
}

private fun getPprRange(level: Int): String {
    return when (level) {
        1 -> "22-26"; 2 -> "28-32"; 3 -> "33-37"; 4 -> "38-42"; 5 -> "43-47"; 6 -> "48-52"; 7 -> "53-57"; 8 -> "58-62"; 9 -> "63-67"; 10 -> "68-72"; 11 -> "73-77"; 12 -> "78-82"; 13 -> "83-87"; 14 -> "88-92"; 15 -> "93-97"; 16 -> "98+"; else -> "?"
    }
}
