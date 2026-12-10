package com.lodkin.dartstrainer.ui.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lodkin.dartstrainer.theme.Accent
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBgDark

data class ChatMessage(
    val id: String,
    val senderName: String,
    val text: String,
    val isMyMessage: Boolean = false,
    val isSystem: Boolean = false,
    val actionUrl: String? = null
)

@Composable
fun OnlineChatOverlay(
    modifier: Modifier = Modifier,
    isExpanded: Boolean,
    messages: List<ChatMessage>,
    unreadCount: Int,
    onSendMessage: (String) -> Unit,
    onClose: () -> Unit,
    onExpand: () -> Unit,
    onOpenLink: (String) -> Unit = {},
    voiceInvitePlatforms: List<String> = emptyList(),
    onVoiceInvite: (String) -> Unit = {}
) {
    if (!isExpanded) {
        // Компактный вид (когда чат свернут)
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(TileBgDark)
                .clickable { onExpand() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val recentMessages = messages.takeLast(3)

                if (recentMessages.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    recentMessages.forEachIndexed { index, msg ->
                        val isLast = index == recentMessages.lastIndex
                        val actionUrl = msg.actionUrl

                        if (msg.isSystem) {
                            Text(
                                msg.text,
                                color = Color.Gray,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp
                            )
                        } else if (actionUrl != null) {
                            Text(
                                "${msg.senderName}: ${msg.text}",
                                color = Color(0xFF1565C0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = if (isLast) Int.MAX_VALUE else 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp,
                                modifier = Modifier.clickable { onOpenLink(actionUrl) }
                            )
                        } else {
                            Text(
                                buildAnnotatedString {
                                    withStyle(style = SpanStyle(
                                        color = if (msg.isMyMessage) Accent else GoldAccent,
                                        fontWeight = FontWeight.Bold
                                    )) {
                                        append("${msg.senderName}: ")
                                    }
                                    append(msg.text)
                                },
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = if (isLast) Int.MAX_VALUE else 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp
                            )
                        }
                    }
                    }
                } else {
                    Text("Нет сообщений", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
                }

                if (voiceInvitePlatforms.isNotEmpty()) {
                    VoiceInviteActions(platforms = voiceInvitePlatforms, onInvite = onVoiceInvite)
                }
            }
            
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Red),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$unreadCount", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        // Развернутый вид
        val listState = rememberLazyListState()
        var inputText by remember { mutableStateOf("") }

        LaunchedEffect(messages.size) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.size - 1)
            }
        }

        // Увеличили высоту до 480.dp, чтобы уменьшить черное поле
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(480.dp) 
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFF5F5F5))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Шапка чата
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFE0E0E0))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Чат",
                        color = Color.Black,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )

                    // Большой и заметный крестик
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFCCCCCC))
                            .clickable { onClose() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = Color.Black, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Кнопки голосовой связи — под шапкой, чтобы не вытеснять крестик
                if (voiceInvitePlatforms.isNotEmpty()) {
                    VoiceInviteActions(
                        platforms = voiceInvitePlatforms,
                        onInvite = onVoiceInvite,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                // Лента сообщений
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(messages) { msg ->
                        if (msg.isSystem) {
                            Text(
                                msg.text,
                                color = Color.Gray,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        } else {
                            val actionUrl = msg.actionUrl
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (msg.isMyMessage) Arrangement.End else Arrangement.Start
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 280.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (msg.isMyMessage) Accent else Color.White)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    if (!msg.isMyMessage) {
                                        Text(
                                            msg.senderName,
                                            color = Color(0xFFE65100),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (actionUrl != null) {
                                        Text(
                                            msg.text,
                                            color = Color(0xFF1565C0),
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { onOpenLink(actionUrl) }
                                        )
                                    } else {
                                        Text(
                                            msg.text,
                                            color = if (msg.isMyMessage) Color.White else Color.Black,
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Поле ввода
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFF0F0F0))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        textStyle = TextStyle(color = Color.Black, fontSize = 15.sp),
                        decorationBox = { innerTextField ->
                            if (inputText.isEmpty()) {
                                Text("Сообщение...", color = Color.Gray, fontSize = 15.sp)
                            }
                            innerTextField()
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (inputText.isNotBlank()) Accent else Color(0xFFCCCCCC))
                            .clickable(enabled = inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("➤", color = if (inputText.isNotBlank()) Color.White else Color.Gray, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceInviteActions(
    platforms: List<String>,
    onInvite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        platforms.forEach { platform ->
            val label = if (platform == "vk") "Пригласить VK" else "Пригласить MAX"
            Text(
                label,
                color = Color(0xFF1565C0),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onInvite(platform) }.padding(vertical = 4.dp)
            )
        }
    }
}
