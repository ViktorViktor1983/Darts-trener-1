package com.lodkin.dartstrainer.ui.online

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lodkin.dartstrainer.data.SupportInfo

// Палитра баннера: белая карточка, чёрный текст, жёлтый «Т-Банк», синий номер
private val BannerYellow = Color(0xFFF2A900)
private val BannerBlue = Color(0xFF1565C0)
private val BannerCaption = Color(0xFF555555)

/**
 * Всплывающий баннер поддержки проекта в верхней части экрана.
 * Появляется при отправке приглашения; закрывается крестиком.
 * Нажатие на номер Т-Банка копирует его в буфер обмена.
 */
@Composable
fun SupportBanner(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Поддержать проект",
                    color = Color.Black,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE0E0E0))
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            BannerParagraph(SupportInfo.TEXT_1)
            Spacer(Modifier.height(6.dp))
            BannerParagraph(SupportInfo.TEXT_2)
            Spacer(Modifier.height(6.dp))
            BannerParagraph(SupportInfo.TEXT_3)
            Spacer(Modifier.height(6.dp))
            BannerParagraph(SupportInfo.TEXT_4)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF2F2F2))
                    .clickable {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Номер Т-Банка", SupportInfo.PHONE))
                        Toast.makeText(context, "Номер скопирован", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = BannerYellow, fontWeight = FontWeight.Bold)) {
                                append("Т-Банк")
                            }
                            append(" · нажмите, чтобы скопировать")
                        },
                        color = BannerCaption,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        SupportInfo.PHONE_DISPLAY,
                        color = BannerBlue,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/** Чёрный текст абзаца, слово «Т-Банк» внутри подсвечивается жёлтым. */
@Composable
private fun BannerParagraph(text: String) {
    val annotated = buildAnnotatedString {
        val key = "Т-Банк"
        var start = 0
        while (true) {
            val idx = text.indexOf(key, start)
            if (idx < 0) {
                append(text.substring(start))
                break
            }
            append(text.substring(start, idx))
            withStyle(SpanStyle(color = BannerYellow, fontWeight = FontWeight.Bold)) { append(key) }
            start = idx + key.length
        }
    }
    Text(
        annotated,
        color = Color.Black,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
}
