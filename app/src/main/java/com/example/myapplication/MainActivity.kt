package com.example.myapplication

import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.random.Random

// === Экран приложения ===
sealed class Screen {
    object Menu : Screen()
    data class Game(val level: Difficulty) : Screen()
    data class Result(val isWin: Boolean, val level: Difficulty) : Screen()
}

// === Уровни сложности ===
enum class Difficulty(val pairs: Int, val attempts: Int) {
    EASY(6, 10),
    MEDIUM(8, 8),
    HARD(10, 6)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var isDarkTheme by remember { mutableStateOf(false) }

            MaterialTheme(
                colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme()
            ) {
                AppScreen(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { isDarkTheme = !isDarkTheme }
                )
            }
        }
    }
}

// === Главный контейнер экранов ===
@Composable
fun AppScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Menu) }

    when (val screen = currentScreen) {
        is Screen.Menu -> MenuScreen(
            onStart = { level -> currentScreen = Screen.Game(level) },
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme
        )
        is Screen.Game -> GameScreen(
            level = screen.level,
            onBack = { currentScreen = Screen.Menu },
            onFinish = { isWin -> currentScreen = Screen.Result(isWin, screen.level) }
        )
        is Screen.Result -> ResultScreen(
            isWin = screen.isWin,
            level = screen.level,
            onRestart = { currentScreen = Screen.Game(screen.level) },
            onMenu = { currentScreen = Screen.Menu },
            onIncreaseDifficulty = { nextLevel -> currentScreen = Screen.Game(nextLevel) }
        )

    }
}

// === Меню с выбором уровня ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    onStart: (Difficulty) -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showDropdown by remember { mutableStateOf(false) }
    var selectedLevel by remember { mutableStateOf(Difficulty.EASY) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Верхняя панель с кнопкой темы
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onToggleTheme) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Filled.Brightness7 else Icons.Filled.Brightness4,
                        contentDescription = "Toggle theme",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text("ЧИСЕЛКИ", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text("найди пары и десятки", fontSize = 20.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.onBackground)

            Spacer(modifier = Modifier.height(32.dp))

            Text("Выберите уровень:", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
            Spacer(modifier = Modifier.height(16.dp))

            Button(onClick = { showDropdown = !showDropdown }, modifier = Modifier.fillMaxWidth()) {
                Text("Сменить сложность (текущая: ${selectedLevel.name})")
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (showDropdown) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = "${selectedLevel.name} (пары: ${selectedLevel.pairs}, попытки: ${selectedLevel.attempts})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Уровень сложности") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        Difficulty.values().forEach { level ->
                            DropdownMenuItem(
                                text = { Text("${level.name} (пары: ${level.pairs}, попытки: ${level.attempts})") },
                                onClick = {
                                    selectedLevel = level
                                    expanded = false
                                    showDropdown = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Button(onClick = { onStart(selectedLevel) }, modifier = Modifier.fillMaxWidth()) {
                Text("Начать игру")
            }
        }
    }
}

// === Игровой экран ===
@Composable
fun GameScreen(level: Difficulty, onBack: () -> Unit, onFinish: (Boolean) -> Unit) {
    val context = LocalContext.current
    val mediaPlayerState = remember { mutableStateOf<MediaPlayer?>(null) }
    val scope = rememberCoroutineScope()

    var numbers by remember { mutableStateOf(generateNumbers(level.pairs)) }
    var flipped by remember { mutableStateOf(MutableList(numbers.size) { false }) }
    var selectedIndices by remember { mutableStateOf(listOf<Int>()) }
    var isCheckingPair by remember { mutableStateOf(false) } // блокировка кликов

    val colors = MaterialTheme.colorScheme
    var cardColors by remember { mutableStateOf(MutableList(numbers.size) { colors.primary }) }

    var score by remember { mutableStateOf(0) }
    var attemptsLeft by remember { mutableStateOf(level.attempts) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Верхняя панель
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(onClick = onBack) { Text("В меню") }
                Text(
                    "Очки: $score | Попытки: $attemptsLeft",
                    fontSize = 18.sp,
                    color = colors.onBackground
                )
            }

            Spacer(Modifier.height(8.dp))

            // Игровое поле
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val cols = 4
                val rows = (numbers.size + cols - 1) / cols
                val cardSize = minOf(maxWidth / cols, maxHeight / rows) - 8.dp

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    numbers.chunked(cols).forEachIndexed { rowIndex, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEachIndexed { colIndex, number ->
                                val index = rowIndex * cols + colIndex
                                if (number != null) {
                                    FlipCard(
                                        number = number,
                                        isFlipped = flipped[index],
                                        color = cardColors[index],
                                        size = cardSize,
                                        onClick = {
                                            if (flipped[index] || isCheckingPair) return@FlipCard
                                            flipped = flipped.toMutableList().apply { this[index] = true }
                                            if (!selectedIndices.contains(index)) {
                                                selectedIndices = selectedIndices + index
                                            }

                                            if (selectedIndices.size == 2) {
                                                isCheckingPair = true // блокируем клики
                                                scope.launch {
                                                    val (i1, i2) = selectedIndices
                                                    val v1 = numbers[i1]!!
                                                    val v2 = numbers[i2]!!

                                                    if (v1 + v2 == 10) {
                                                        cardColors = cardColors.toMutableList().apply {
                                                            this[i1] = Color(0xFF4CAF50)
                                                            this[i2] = Color(0xFF4CAF50)
                                                        }
                                                        playSound(context, R.raw.correct, mediaPlayerState)
                                                        kotlinx.coroutines.delay(800)
                                                        numbers = numbers.toMutableList().apply {
                                                            this[i1] = null
                                                            this[i2] = null
                                                        }
                                                        score += 10
                                                    } else {
                                                        cardColors = cardColors.toMutableList().apply {
                                                            this[i1] = colors.error
                                                            this[i2] = colors.error
                                                        }
                                                        playSound(context, R.raw.wrong, mediaPlayerState)
                                                        kotlinx.coroutines.delay(800)
                                                        flipped = flipped.toMutableList().apply {
                                                            this[i1] = false
                                                            this[i2] = false
                                                        }
                                                        cardColors = cardColors.toMutableList().apply {
                                                            this[i1] = colors.primary
                                                            this[i2] = colors.primary
                                                        }
                                                        attemptsLeft--
                                                    }

                                                    selectedIndices = emptyList()
                                                    isCheckingPair = false // снимаем блокировку

                                                    if (attemptsLeft <= 0) onFinish(false)
                                                    if (numbers.all { it == null }) onFinish(true)
                                                }
                                            }
                                        }
                                    )
                                } else {
                                    Box(modifier = Modifier.size(cardSize))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
// === Генерация чисел для игры ===
fun generateNumbers(pairsCount: Int): List<Int?> {
    val pairs = mutableListOf<Pair<Int, Int>>()
    val random = Random(System.currentTimeMillis())
    repeat(pairsCount) {
        val first = random.nextInt(1, 9)
        val second = 10 - first
        pairs.add(first to second)
    }
    return pairs.flatMap { listOf(it.first, it.second) }.shuffled()
}

// === Экран результата ===
@Composable
fun ResultScreen(
    isWin: Boolean,
    level: Difficulty,
    onRestart: () -> Unit,
    onMenu: () -> Unit,
    onIncreaseDifficulty: (Difficulty) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (isWin) "🎉 Победа!" else "😢 Попытки закончились!",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = if (isWin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Кнопка "Играть снова"
            Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
                Text("Играть снова (${level.name})")
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Новая кнопка "Следующий уровень"
            if (isWin) {
                val nextLevel = when (level) {
                    Difficulty.EASY -> Difficulty.MEDIUM
                    Difficulty.MEDIUM -> Difficulty.HARD
                    Difficulty.HARD -> Difficulty.HARD // если уже HARD, остаёмся на HARD
                }
                Button(
                    onClick = { onIncreaseDifficulty(nextLevel) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Следующий уровень (${nextLevel.name})")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Кнопка "В меню"
            Button(onClick = onMenu, modifier = Modifier.fillMaxWidth()) {
                Text("В меню")
            }
        }
    }
}

@Composable
fun FlipCard(number: Int, isFlipped: Boolean, color: Color, size: Dp, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(400)
    )
    val density = LocalDensity.current.density

    Box(
        modifier = Modifier
            .size(size)
            .clickable { onClick() }
            .graphicsLayer(
                rotationY = rotation,
                cameraDistance = 8f * density * 1000f
            ),
        contentAlignment = Alignment.Center
    ) {
        // Рубашка
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                .graphicsLayer { alpha = if (rotation <= 90f) 1f else 0f }
        )
        // Лицевая сторона
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(color, RoundedCornerShape(8.dp))
                .graphicsLayer {
                    alpha = if (rotation > 90f) 1f else 0f
                    rotationY = 180f
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number.toString(),
                fontSize = (size.value / 3).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

// === Воспроизведение звука ===
fun playSound(context: android.content.Context, resId: Int, mediaPlayerState: MutableState<MediaPlayer?>) {
    mediaPlayerState.value?.release()
    mediaPlayerState.value = MediaPlayer.create(context, resId)
    mediaPlayerState.value?.start()
}
