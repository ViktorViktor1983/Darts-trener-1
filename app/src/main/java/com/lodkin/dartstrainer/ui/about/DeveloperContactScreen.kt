package com.lodkin.dartstrainer.ui.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lodkin.dartstrainer.data.SupportInfo
import com.lodkin.dartstrainer.theme.Accent
import com.lodkin.dartstrainer.theme.DarkBg
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBg
import com.lodkin.dartstrainer.theme.TileBgDark

private const val VK_PROFILE_URL = "https://vk.ru/id479229339"
private const val MAX_PROFILE_URL = "https://max.ru/u/f9LHodD0cOI6i7-7XFyaT7j2KVQHkBAj6fePs4dng5lkaq-teqM3SE-1Ajw"

@Composable
fun DeveloperContactScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "← Назад",
                color = Accent,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(TileBgDark)
                    .clickable { onBack() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Связь с разработчиком",
                color = GoldAccent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Нашли ошибку или неудобство?")
        Spacer(Modifier.height(8.dp))
        BodyText(
            "Напишите, что произошло. Укажите, что вы делали, что ожидали увидеть и что получилось, " +
                    "а также шаги, по которым можно повторить проблему. Скриншот очень поможет. " +
                    "Перед отправкой убедитесь, что на нём не видны пароль и другие личные данные."
        )

        Spacer(Modifier.height(14.dp))
        ProfileLinkCard("Написать во ВКонтакте", "Открыть страницу VK", VK_PROFILE_URL) {
            runCatching { uriHandler.openUri(VK_PROFILE_URL) }
                .onFailure { showOpenLinkError(context) }
        }
        Spacer(Modifier.height(8.dp))
        ProfileLinkCard("Написать в MAX", "Открыть страницу MAX", MAX_PROFILE_URL) {
            runCatching { uriHandler.openUri(MAX_PROFILE_URL) }
                .onFailure { showOpenLinkError(context) }
        }

        Spacer(Modifier.height(24.dp))
        SectionTitle("Поддержать проект")
        Spacer(Modifier.height(8.dp))
        BodyText(
            "Darts Trainer — бесплатное приложение без рекламы: все тренировки, статистика " +
                    "и онлайн-игры доступны каждому."
        )
        Spacer(Modifier.height(6.dp))
        BodyText(
            "Но онлайн-часть живёт на сервере — он хранит игроков, друзей, приглашения и матчи, " +
                    "и я ежемесячно оплачиваю его сам. Для меня важно, чтобы проект жил и развивался."
        )
        Spacer(Modifier.height(6.dp))
        BodyText(
            "Если есть желание и возможность — можешь поддержать его переводом на Т-Банк " +
                    "по номеру ниже. Это добровольно: без поддержки работает всё то же самое. " +
                    "Даже 30–50 ₽ помогают серверу оставаться на плаву. Спасибо!"
        )
        Spacer(Modifier.height(12.dp))

        val clipboard = remember(context) {
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(TileBg)
                .clickable {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Номер Т-Банка", SupportInfo.PHONE))
                    Toast.makeText(context, "Номер скопирован", Toast.LENGTH_SHORT).show()
                }
                .padding(14.dp)
        ) {
            Text("Т-Банк · перевод по номеру телефона", color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                SupportInfo.PHONE_DISPLAY,
                color = Accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            )
            Spacer(Modifier.height(4.dp))
            Text("Нажмите, чтобы скопировать номер", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ProfileLinkCard(title: String, action: String, url: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TileBg)
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(action, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(url, color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = GoldAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun BodyText(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp, lineHeight = 19.sp)
}

private fun showOpenLinkError(context: Context) {
    Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
}
