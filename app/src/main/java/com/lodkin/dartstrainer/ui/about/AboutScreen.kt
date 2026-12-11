package com.lodkin.dartstrainer.ui.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lodkin.dartstrainer.theme.Accent
import com.lodkin.dartstrainer.theme.GoldAccent
import com.lodkin.dartstrainer.theme.TileBg
import com.lodkin.dartstrainer.theme.TileBgDark

/**
 * Экран «О программе».
 *
 * Один длинный скроллируемый экран с раскрывающимися карточками.
 * Каждый раздел — отдельная карточка, при тапе раскрывается текст.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1117))
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ── Верхняя панель ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(TileBgDark)
                    .clickable { onBack() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    "← Назад",
                    color = Accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "О программе",
                color = GoldAccent,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            "Здесь простым языком рассказано, как устроено приложение, " +
                    "что и зачем мы делаем. Если что-то непонятно — загляни сюда.",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        Spacer(Modifier.height(20.dp))

        // ── Разделы ──
        ExpandableCard(
            icon = "📊",
            title = "Статистика",
            content = { StatisticsContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "🎯",
            title = "Уровень и рекорды",
            content = { LevelAndRecordsContent() }
        )
        ExpandableCard(
            icon = "📋",
            title = "Сдача нормативов (Экзамен)",
            content = { NormativesContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "🤖",
            title = "Боты",
            content = { BotsContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "🌐",
            title = "Онлайн-игра 501",
            content = { OnlineContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "🏋️",
            title = "Тренировка",
            content = { TrainingContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "🚧",
            title = "Скоро в первом обновлении",
            content = { ComingSoonContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "💡",
            title = "Полезные фишки",
            content = { FeaturesContent() }
        )
        Spacer(Modifier.height(10.dp))
        ExpandableCard(
            icon = "ℹ️",
            title = "О программе",
            content = { AboutContent() }
        )

        Spacer(Modifier.height(24.dp))
    }
}

// ============================================================
// Раскрывающаяся карточка
// ============================================================

@Composable
private fun ExpandableCard(
    icon: String,
    title: String,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TileBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (expanded) "▲" else "▼",
                color = Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(200)) + expandVertically(tween(200)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TileBgDark)
                    .padding(16.dp)
            ) {
                content()
            }
        }
    }
}

// ============================================================
// Разделы
// ============================================================

@Composable
private fun StatisticsContent() {
    Text(
        "Две отдельные статистики",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В приложении две статистики, которые не смешиваются между собой. " +
                "Одна — для тренировок (это влияет на уровень и программу). " +
                "Вторая — для свободной игры «Просто поиграть» (это просто для информации)."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Цвета в статистике",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Программа оценивает твои результаты относительно твоего текущего уровня. " +
                "Если показатель выше нормы для твоего уровня — он загорается зелёным. " +
                "Если в норме — жёлтым. Если ниже нормы — красным."
    )
    Spacer(Modifier.height(4.dp))
    Bullet("Красные (проблемные) показатели всегда находятся в самом верху списка, чтобы ты сразу видел, над чем работать.")
    Bullet("Серые показатели — это те, по которым пока мало данных для анализа.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Проблемные сектора",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "После 5 пройденных Кругосветок программа начинает анализировать, " +
                "в какие конкретные сектора ты попадаешь хуже всего. Если процент " +
                "попаданий в сектор на 25% ниже твоего среднего — он подсвечивается " +
                "жёлтым, а если на 50% ниже — красным. Теперь ты знаешь, какой сектор " +
                "нужно подтянуть."
    )
}

@Composable
private fun LevelAndRecordsContent() {
    Text(
        "16 уровней",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Уровень идёт от Новичка (1) до Легенды (16). Каждый уровень — это " +
                "примерная планка по среднему набору очков и точности. " +
                "Уровни ориентируются на спортивные разряды: I разряд, КМС, МС и так далее — " +
                "но это ориентир для тренировки, а не официальное присвоение."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Как определяется уровень",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В самом начале ты сам выбираешь свой уровень (ориентируясь на средний набор). " +
                "Дальше уровень пересчитывается на экзамене. Если на экзамене ты играешь лучше, " +
                "программа повышает твой уровень. Если хуже — уровень сохраняется (защита от случайного провала)."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Рекорды",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В каждом упражнении и в каждой игре у тебя есть личный рекорд. " +
                "Если побил — покажем салют. Если был близок (не хватило до 10%) — " +
                "скажем «почти рекорд». Рекорды не влияют на уровень — это отдельная " +
                "радость и мотивация."
    )
}

@Composable
private fun NormativesContent() {
    Text(
        "Что это такое",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Экзамен — это проверка твоего реального уровня. Программа предлагает сдать его, " +
                "когда ты накопил достаточно статистики по всем упражнениям. " +
                "Это 5 дисциплин, которые проверяют разные навыки."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Из чего состоит экзамен",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("501 против бота — до 3 побед.")
    Bullet("Крикет против бота — до 3 побед.")
    Bullet("Сектор 20 — 30 дротиков.")
    Bullet("Большой раунд — 21 сектор.")
    Bullet("Набор очков — 10 подходов.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Как считается результат",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Программа считает твой уровень по двум комплексам. Сначала высчитывается " +
                "средний уровень по играм (501 и Крикет). Затем средний уровень по " +
                "нормативам (Сектор 20, Большой раунд, Набор). После этого берется " +
                "среднее между двумя комплексами. Все дроби округляются по правилам математики."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Защита от понижения",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Дартс — игра дисперсионная. Один плохой день не должен рушить твой прогресс. " +
                "Поэтому если ты сдал экзамен хуже своего уровня, программа оставляет " +
                "уровень прежним. Но если ты сдашь плохо ДВА РАЗА ПОДРЯД — уровень " +
                "понизится на 1. Это честно: значит, это не случайность, а стабильный спад."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Что происходит после",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("Если ты сдал лучше — уровень повышается.")
    Bullet("Если уровень не изменился — он подтверждён.")
    Bullet("После любого экзамена статистика обнуляется, и начинается новый период.")
    Bullet("Рекорды и закрытые чекауты сохраняются всегда.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Можно не спешить",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Сдавать нормативы не обязательно сразу после напоминания. " +
                "Можно продолжать тренироваться — плашка «Пора сдать нормативы» " +
                "будет висеть и напомнит, когда будешь готов. " +
                "Если прервёшь сдачу — прогресс сохранится, и можно будет продолжить."
    )
}

@Composable
private fun BotsContent() {
    Text(
        "16 уровней сложности",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Каждый бот — от Новичка до Легенды — со своим характером, " +
                "силой и стилем. В списке видно примерный набор и точность удвоений."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Бот играет как живой",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("Форма дня — сегодня может лететь, завтра не идёт.")
    Bullet("Серии — внутри партии может поймать волну или посыпаться.")
    Bullet("Усталость — играй долго, точность падает.")
    Bullet("Нервничает в концовке — когда у тебя остаток маленький, мажет в даблы.")
    Bullet("Думает перед броском — если дротиков не хватит, не тратит зря, оставляет удобный остаток.")
    Bullet("Любимые удвоения — у каждого уровня свой вкус.")
    Bullet("Честно разыгрывает Bull перед партией.")
}

@Composable
private fun OnlineContent() {
    Text(
        "Живой матч 501",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Сыграй в 501 с реальным соперником на другом телефоне. Перед матчем " +
                "разыграйте Bull, чтобы определить, кто начинает. Очки и ход синхронизируются " +
                "между устройствами через интернет."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Найди соперника и оставайся на связи",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("Ищи соперника в общем поиске или отправляй приглашение другу по нику.")
    Bullet("Настраивай, кто может приглашать тебя: все игроки, только друзья или никто.")
    Bullet("Общайся в чате прямо во время матча.")
    Bullet("Если ход не отправился из-за связи, приложение покажет состояние синхронизации и повторит отправку.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Позвонить по VK или MAX",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Если хочешь поговорить с соперником голосом во время матча — добавь в профиль ссылки " +
                "на свои страницы VK и MAX. Твои ссылки никто не видит: они остаются скрытыми, " +
                "пока ты сам не пригласишь соперника на голосовой звонок или не примешь его " +
                "приглашение. Отправить приглашение на звонок можно прямо из чата матча."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Статусы игроков",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Приложение показывает, кто из игроков сейчас в сети: зелёный кружок — приложение открыто, " +
                "синий — игрок играет онлайн-матч, серый — неактивен. Статусы видны в списке друзей " +
                "на главном экране и в разделе «Играть с другом», активные игроки всегда наверху."
    )
    Spacer(Modifier.height(4.dp))
    Paragraph(
        "Как это работает: пока приложение открыто, оно раз в 45 секунд отправляет на сервер " +
                "небольшой сигнал «я в сети» — сердцебиение. Если сигналов нет дольше двух минут, " +
                "игрок считается неактивным. Передаются только время и отметка «в игре / не в игре» — " +
                "никаких личных данных."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Играй честно и уверенно",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("До завершения лега можно запросить отмену последнего хода; соперник решает, принять запрос или отклонить.")
    Bullet("Подсказки по чекауту показывают возможные пути закрытия, пока ход соперника.")
    Bullet("Результат онлайн-матча можно сохранить в тренировочную статистику или в свободную игру.")

    Spacer(Modifier.height(14.dp))
    Paragraph("Для сетевой игры нужен интернет. Сейчас в онлайне доступен 501; онлайн-крикет появится в первом обновлении.")
}

@Composable
private fun TrainingContent() {
    Text(
        "Два режима тренировки",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Bullet("По времени — программа на день, под твой уровень и слабое место.")
    Bullet("Свободная — без времени. Ты сам выбираешь, что делать (или доверяешь выбор рулетке). " +
            "Заканчиваешь когда хочешь, без обязательств.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Формат игр с ботом",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Перед тренировочной игрой 501 или крикетом можно выбрать, сколько легов нужно " +
                "выиграть в сете и сколько сетов — в матче. Каждый фактически завершённый " +
                "лег записывается в тренировочную статистику отдельно."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Умные упражнения на слабые сектора",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Если программа видит, что у тебя проваливается конкретный сектор " +
                "(например, D7 или T19), в ближайшую тренировку она автоматически " +
                "добавит точечное упражнение для его отработки."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Отработка проблемных секторов",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В свободной тренировке есть отдельный режим «Проблемные сектора». " +
                "Там собраны твои самые слабые цели (до 9 штук). Ты можешь выбрать любую из них " +
                "и отработать ее. Важно: результаты этой отработки НЕ идут в общую статистику. " +
                "Это чистая практика для повышения навыка."
    )
}

@Composable
private fun ComingSoonContent() {
    Paragraph(
        "Часть тренировочных блоков уже встроена в структуру тренировки, но пока работает " +
                "как заглушка. Полноценный запуск — в первом обновлении:"
    )
    Spacer(Modifier.height(6.dp))
    Bullet("Умная разминка — короткие упражнения на разогрев мышц и разминку с дротиками, подбираются автоматически, чтобы не надоедать.")
    Bullet("Психология — упражнения на концентрацию и психологию закрытия, чтобы справляться с волнением в концовке.")
    Bullet("Силовые упражнения — тренер подберёт их под твой инвентарь: спросит, есть ли гантели или резинка, и не придётся искать замену на ходу.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Онлайн-крикет",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В первом обновлении также планируется полноценный онлайн-крикет — матчи " +
                "с реальным соперником, так же как сейчас в онлайн-501."
    )
}

@Composable
private fun FeaturesContent() {
    Text(
        "Свободная тренировка — когда нет настроения",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Бывает, что зашёл потренироваться, но состояние не то. " +
                "Свободная тренировка — специально для таких моментов. " +
                "Там есть переключатель: «Рулетка» (выбирает случайное упражнение) " +
                "или «Выбрать самому» (список всех игр, чтобы выбрать нужную). " +
                "Программа запоминает твой выбор, и при следующем входе оставляет его."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Быстрые кнопки учатся под тебя",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "На экране 501 есть кнопки с частыми суммами. Приложение запоминает, " +
                "какие суммы ты вводишь чаще всего. После каждых 3 партий набор " +
                "перестраивается под тебя, а суммы располагаются по возрастанию. " +
                "Чем больше играешь, тем удобнее становится."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Возобновление тренировки",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Если во время тренировки пришлось отвлечься — вернуться можно в течение " +
                "3 часов. Программа предложит продолжить с того же места. " +
                "Через 3 часа — тренировка закроется, а результаты, что успел сделать, " +
                "уйдут в статистику."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Разыгрыш Bull",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Перед партией 501 или Крикета — честный розыгрыш Bull. " +
                "Ты бросаешь, бот бросает, кто ближе — тот и начинает. При равенстве — переброс. " +
                "Работает и в свободной игре, и в тренировке."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Отложить тренировку",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Если начал тренировку, но срочно нужно уйти — можно нажать «Отложить». " +
                "Программа запомнит, где ты остановился, и предложит продолжить при " +
                "следующем входе. Действует 3 часа."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Кубок закрытых чекаутов",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "В приложении есть таблица закрытых чекаутов — все чекауты от 2 до 170 в одной сетке. " +
                "Видно, какие чекауты ты уже закрывал и сколько раз. Чекауты из тренировочных партий 501 " +
                "и из онлайн-матчей засчитываются автоматически. Чем больше закрытий на числе — " +
                "тем ярче и «дороже» клетка."
    )
    Spacer(Modifier.height(4.dp))
    Paragraph(
        "Это не просто коллекция. В психологии закрытия важно знать, что этот чекаут ты уже " +
                "закрывал — и не один раз. Тогда в следующий раз закрыть его легче. Цель — собрать " +
                "все чекауты из таблицы."
    )
    Spacer(Modifier.height(4.dp))
    Bullet("Открыть: «Тренировка» → «Мой прогресс» → кнопка 🏆, или из «Подробной статистики» — кнопка 🏆 справа вверху.")
}

@Composable
private fun AboutContent() {
    Text(
        "Darts Trainer",
        color = GoldAccent,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(4.dp))
    Paragraph("Персональный тренер по дартсу. Версия 1.0.")

    Spacer(Modifier.height(14.dp))

    Text(
        "Автор",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(4.dp))
    Paragraph("Виктор Лодкин")

    Spacer(Modifier.height(14.dp))

    Text(
        "Хранение данных",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Тренировочная и свободная статистика, настройки и друзья хранятся на телефоне. " +
            "Для онлайн-501 приложению нужен интернет: сервер помогает найти соперника, " +
            "передать приглашение, синхронизировать ходы и доставить сообщения чата. " +
            "Если выбран учёт онлайн-матча в тренировке, его тренировочный результат " +
            "сохраняется в локальную базу телефона."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Второе приложение",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "У автора есть ещё одно приложение — Darts Checkout. " +
                "Это справочник чекаутов (все возможные закрытия от 2 до 170). " +
                "Darts Trainer — самостоятельное приложение, но использует ту же логику чекаутов " +
                "внутри себя."
    )

    Spacer(Modifier.height(14.dp))

    Text(
        "Спасибо!",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph(
        "Спасибо, что пользуешься приложением. Если найдёшь баг или захочешь " +
                "что-то добавить — напиши автору. Каждый отзыв помогает сделать " +
                "Darts Trainer лучше. Приятной игры! 🎯"
    )

    Spacer(Modifier.height(14.dp))
    Text(
        "Связь с автором",
        color = GoldAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    Paragraph("ВКонтакте: vk.ru/hvastun1")
}

// ============================================================
// Хелперы
// ============================================================

@Composable
private fun Paragraph(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
}

@Composable
private fun Bullet(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("•", color = Accent, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
