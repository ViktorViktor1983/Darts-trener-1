package com.lodkin.dartstrainer.ui.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lodkin.dartstrainer.data.Friend
import com.lodkin.dartstrainer.data.online.FriendStatus
import com.lodkin.dartstrainer.data.online.OnlineNetworkManager
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBg
import com.lodkin.dartstrainer.theme.TileBgDark
import kotlinx.coroutines.delay

// ── ОБЩИЕ ХЕЛПЕРЫ СТАТУСОВ (используются и в лобби) ──

fun friendStatusRank(status: FriendStatus?): Int = when (status) {
    FriendStatus.ONLINE -> 0
    FriendStatus.PLAYING -> 1
    else -> 2
}

fun friendStatusColor(status: FriendStatus?): Color = when (status) {
    FriendStatus.ONLINE -> Color(0xFF4CAF50)
    FriendStatus.PLAYING -> Color(0xFF2196F3)
    else -> Color(0xFF9E9E9E)
}

fun friendStatusLabel(status: FriendStatus?): String = when (status) {
    FriendStatus.ONLINE -> "в сети"
    FriendStatus.PLAYING -> "играет"
    else -> "неактивен"
}

@Composable
fun FriendStatusDot(status: FriendStatus?, size: Dp = 12.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(friendStatusColor(status))
    )
}

/**
 * Диалог списка друзей на главном экране:
 * сортировка зелёные → синие → серые, видно 5 строк, дальше скролл.
 * Клик по другу — приглашение в игру.
 */
@Composable
fun FriendsListDialog(
    friends: List<Friend>,
    onDismiss: () -> Unit,
    onFriendClick: (Friend) -> Unit
) {
    var statuses by remember { mutableStateOf<Map<String, FriendStatus>>(emptyMap()) }

    // Пока диалог открыт — обновляем статусы каждые 15 секунд
    LaunchedEffect(friends) {
        while (true) {
            if (friends.isNotEmpty()) {
                statuses = OnlineNetworkManager.getFriendPresences(friends.map { it.nickname })
            }
            delay(15_000L)
        }
    }

    val sortedFriends = remember(friends, statuses) {
        friends.sortedWith(
            compareBy({ friendStatusRank(statuses[it.nickname]) }, { it.nickname.lowercase() })
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(TileBgDark)
                .padding(16.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "👥 Друзья",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(TileBg)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "🟢 в сети   🔵 играет   ⚪ неактивен",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(12.dp))

                if (friends.isEmpty()) {
                    Text(
                        "Список друзей пуст.\nДобавить друга можно в разделе «Играть онлайн» → «Играть с другом».",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 5 * 64.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sortedFriends, key = { it.nickname }) { friend ->
                            val status = statuses[friend.nickname]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TileBg)
                                    .clickable { onFriendClick(friend) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FriendStatusDot(status)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        friend.nickname,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (friend.note.isNotBlank()) {
                                        Text(
                                            friend.note,
                                            color = Color.White.copy(alpha = 0.55f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    friendStatusLabel(status),
                                    color = friendStatusColor(status).copy(alpha = 0.9f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Нажми на друга, чтобы пригласить его в игру",
                        color = GoldAccent.copy(alpha = 0.8f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
