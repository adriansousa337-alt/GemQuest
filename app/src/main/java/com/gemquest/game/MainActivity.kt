package com.gemquest.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

private val gems = listOf("💎", "🔥", "💧", "🌿", "⚡", "🔮")
private val navy = Color(0xFF090D20)
private val panel = Color(0xFF171F3D)
private val gold = Color(0xFFFFD36A)
private val muted = Color(0xFF9EACD2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GemQuestGame() }
    }
}

@Composable
fun GemQuestGame() {
    var board by remember { mutableStateOf(newBoard()) }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var moves by remember { mutableIntStateOf(25) }
    var level by remember { mutableIntStateOf(1) }
    var message by remember { mutableStateOf("Combine 3 elementos iguais para liberar magia!") }
    var comboPopup by remember { mutableStateOf("") }
    var showScreen by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { showScreen = true }
    LaunchedEffect(comboPopup) {
        if (comboPopup.isNotEmpty()) {
            delay(1050)
            comboPopup = ""
        }
    }

    fun restart() {
        board = newBoard()
        selected = null
        score = 0
        moves = 25
        message = "Combine 3 elementos iguais para liberar magia!"
        comboPopup = ""
    }

    fun move(fromR: Int, fromC: Int, toR: Int, toC: Int) {
        if (moves <= 0 || toR !in 0..7 || toC !in 0..7) return
        if (kotlin.math.abs(fromR - toR) + kotlin.math.abs(fromC - toC) != 1) return
        val swapped = board.map { it.toMutableList() }.toMutableList()
        val tmp = swapped[fromR][fromC]
        swapped[fromR][fromC] = swapped[toR][toC]
        swapped[toR][toC] = tmp
        val risingGems = findMatchedGemSymbols(swapped)
        val result = clearMatches(swapped)
        if (result.second > 0) {
            board = result.first
            score += result.second * 100
            moves--
            comboPopup = "${risingGems.ifEmpty { listOf("✨") }.joinToString(" ")}   +${result.second * 100} PONTOS"
            message = "✨ Combinação mágica! +${result.second * 100} pontos"
            if (score >= level * 1500) {
                level++
                message = "🏆 Fase ${level - 1} concluída! Você avançou!"
            }
        } else {
            message = "Essa troca não formou combinação. Tente outra!"
        }
        selected = null
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color(0xFFFF3D9A), Color(0xFF713BFF), Color(0xFF123BCE), Color(0xFF07152F))
            )
        )
    ) {
        AnimatedVisibility(visible = showScreen && !started, enter = fadeIn(tween(650)) + slideInVertically(initialOffsetY = { it / 12 }, animationSpec = tween(650))) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("✨  💎  🔥", fontSize = 42.sp)
                Spacer(Modifier.height(20.dp))
                Text("GEM QUEST", color = Color(0xFFFFE45E), fontSize = 38.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("A LENDA DOS ELEMENTOS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Spacer(Modifier.height(16.dp))
                Text("Uma aventura mágica espera por você!", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(34.dp))
                Button(
                    onClick = { started = true; restart() },
                    modifier = Modifier.fillMaxWidth().height(62.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD83D)),
                    shape = RoundedCornerShape(22.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 10.dp)
                ) { Text("▶  JOGAR", color = Color(0xFF32145F), fontSize = 20.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.height(14.dp))
                Text("DESLIZE AS PEDRAS • COMBINE 3 • GANHE PONTOS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
        AnimatedVisibility(visible = showScreen && started, enter = fadeIn(tween(650)) + slideInVertically(initialOffsetY = { it / 12 }, animationSpec = tween(650))) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("GEM QUEST", color = gold, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("A LENDAS DOS ELEMENTOS", color = Color(0xFFB8C5F0), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Box(
                    Modifier.background(Color(0x22FFD36A), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("✦ MODO AVENTURA", color = gold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                StatCard("FASE", level.toString(), "🏆", Modifier.weight(1f))
                StatCard("PONTOS", score.toString(), "⭐", Modifier.weight(1.25f))
                StatCard("JOGADAS", moves.toString(), "⚡", Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))

            Row(
                Modifier.fillMaxWidth().background(Color(0xFF202B50), RoundedCornerShape(14.dp))
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("✧", color = gold, fontSize = 20.sp)
                Spacer(Modifier.width(9.dp))
                Text(
                    message,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(13.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("TABULEIRO MÁGICO", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("8 × 8", color = muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))

            Box(contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF27365F), Color(0xFF111A36))),
                        RoundedCornerShape(22.dp)
                    )
                    .padding(7.dp)
            ) {
                board.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEachIndexed { c, gem ->
                            val isSelected = selected == (r to c)
                            val scale by animateFloatAsState(if (isSelected) 1.08f else 1f, label = "gemScale")
                            var dragOffset by remember { mutableStateOf(Offset.Zero) }
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).scale(scale)
                                    .pointerInput(r, c) {
                                        detectDragGestures(
                                            onDragEnd = {
                                                val dx = dragOffset.x
                                                val dy = dragOffset.y
                                                if (kotlin.math.abs(dx) > 18f || kotlin.math.abs(dy) > 18f) {
                                                    if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                                        move(r, c, r, c + if (dx > 0) 1 else -1)
                                                    } else {
                                                        move(r, c, r + if (dy > 0) 1 else -1, c)
                                                    }
                                                }
                                                dragOffset = Offset.Zero
                                            },
                                            onDragCancel = { dragOffset = Offset.Zero },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount
                                            }
                                        )
                                    }
                                    .padding(1.dp)
                                    .shadow(if (isSelected) 8.dp else 1.dp, RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) Brush.linearGradient(listOf(Color(0xFFFFEBA8), gold))
                                        else Brush.linearGradient(listOf(Color(0xFF34436D), Color(0xFF202B4D))),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selected = r to c },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(gem, fontSize = 23.sp)
                            }
                        }
                    }
                    if (r != 7) Spacer(Modifier.height(4.dp))
                }
            }
            if (comboPopup.isNotEmpty()) {
                Text(comboPopup, color = Color(0xFFFFF2A6), fontSize = 17.sp, fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
                        .shadow(10.dp, RoundedCornerShape(18.dp))
                        .background(Color(0xEE27365F), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp))
            }
            }

            Spacer(Modifier.height(11.dp))
            Text(
                "DESLIZE UMA PEDRA PARA CIMA, BAIXO OU PARA OS LADOS",
                color = muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(1f))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { selected = null },
                    modifier = Modifier.weight(0.85f).height(52.dp),
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, Color(0xFF7182B6)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("LIMPAR", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { restart() },
                    modifier = Modifier.weight(1.4f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = gold),
                    shape = RoundedCornerShape(15.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp)
                ) {
                    Text("↻  NOVO JOGO", color = Color(0xFF28213B), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(7.dp))
        }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, symbol: String, modifier: Modifier) {
    Column(
        modifier.shadow(5.dp, RoundedCornerShape(15.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF29365F), panel)), RoundedCornerShape(15.dp))
            .padding(vertical = 10.dp, horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(symbol, fontSize = 11.sp)
            Spacer(Modifier.width(4.dp))
            Text(label, color = muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        }
        Spacer(Modifier.height(3.dp))
        val animatedValue by animateIntAsState(value.toIntOrNull() ?: 0, animationSpec = tween(420), label = "statValue")
        androidx.compose.animation.AnimatedContent(targetState = value, label = "statText") { shown ->
            Text(shown, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

private fun newBoard(): List<List<String>> = List(8) { List(8) { gems.random() } }

private fun findMatchedGemSymbols(input: MutableList<MutableList<String>>): List<String> {
    val found = linkedSetOf<String>()
    for (r in 0..7) for (c in 0..7) {
        val gem = input[r][c]
        if (c <= 5 && input[r][c + 1] == gem && input[r][c + 2] == gem) found.add(gem)
        if (r <= 5 && input[r + 1][c] == gem && input[r + 2][c] == gem) found.add(gem)
    }
    return found.toList()
}

private fun clearMatches(input: MutableList<MutableList<String>>): Pair<List<List<String>>, Int> {
    val b = input.map { it.toMutableList() }.toMutableList()
    var total = 0
    var changed: Boolean
    do {
        val remove = mutableSetOf<Pair<Int, Int>>()
        for (r in 0..7) for (c in 0..7) {
            val g = b[r][c]
            if (c <= 5 && b[r][c + 1] == g && b[r][c + 2] == g) {
                var k = c
                while (k < 8 && b[r][k] == g) { remove.add(r to k); k++ }
            }
            if (r <= 5 && b[r + 1][c] == g && b[r + 2][c] == g) {
                var k = r
                while (k < 8 && b[k][c] == g) { remove.add(k to c); k++ }
            }
        }
        changed = remove.isNotEmpty()
        if (changed) {
            total += remove.size
            for (c in 0..7) {
                val remaining = (0..7).map { b[it][c] }
                    .filterIndexed { index, _ -> (index to c) !in remove }
                val filled = List(8 - remaining.size) { gems.random() } + remaining
                for (r in 0..7) b[r][c] = filled[r]
            }
        }
    } while (changed)
    return b to total
}
