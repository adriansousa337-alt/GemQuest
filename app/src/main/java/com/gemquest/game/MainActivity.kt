package com.gemquest.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

private val gems = listOf("💎", "🔥", "💧", "🌿", "⚡", "🔮")
private val bg = Color(0xFF10152E)
private val panel = Color(0xFF20294B)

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
    var message by remember { mutableStateOf("Combine 3 ou mais elementos!") }

    fun restart() {
        board = newBoard(); selected = null; score = 0; moves = 25
        message = "Combine 3 ou mais elementos!"
    }

    fun tap(r: Int, c: Int) {
        if (moves <= 0) return
        val old = selected
        if (old == null) { selected = r to c; return }
        if (old == (r to c)) { selected = null; return }
        if (kotlin.math.abs(old.first-r) + kotlin.math.abs(old.second-c) != 1) {
            selected = r to c; return
        }
        val swapped = board.map { it.toMutableList() }.toMutableList()
        val tmp = swapped[r][c]; swapped[r][c] = swapped[old.first][old.second]; swapped[old.first][old.second] = tmp
        val result = clearMatches(swapped)
        if (result.second > 0) {
            board = result.first
            score += result.second * 100
            moves--
            message = "Boa! +${result.second * 100} pontos"
            if (score >= level * 1500) { level++; message = "Fase ${level-1} concluída! Próxima fase!" }
        } else {
            message = "Ainda não! Tente outra combinação."
        }
        selected = null
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF202B58), bg)))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("✨ GEM QUEST ✨", color = Color(0xFFFFD76A), fontSize = 29.sp, fontWeight = FontWeight.Black)
            Text("A aventura dos elementos mágicos", color = Color(0xFFCFD8FF), fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("FASE", "$level", Modifier.weight(1f))
                StatCard("PONTOS", "$score", Modifier.weight(1f))
                StatCard("JOGADAS", "$moves", Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            Text(message, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().background(Color(0xAA0A1028), RoundedCornerShape(18.dp)).padding(7.dp)) {
                board.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEachIndexed { c, gem ->
                            val isSelected = selected == (r to c)
                            Box(
                                Modifier.weight(1f).aspectRatio(1f)
                                    .background(if (isSelected) Color(0xFFFFD76A) else panel, RoundedCornerShape(10.dp))
                                    .clickable { tap(r,c) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(gem, fontSize = 25.sp)
                            }
                        }
                    }
                    if (r != 7) Spacer(Modifier.height(4.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Toque em uma peça e depois em uma vizinha para trocar.", color = Color(0xFFCFD8FF), fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Button(onClick = { restart() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC94A)), modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Text("NOVO JOGO", color = Color(0xFF25203A), fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(panel, RoundedCornerShape(14.dp)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFF9EABD9), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private fun newBoard(): List<List<String>> = List(8) { List(8) { gems.random() } }

private fun clearMatches(input: MutableList<MutableList<String>>): Pair<List<List<String>>, Int> {
    val b = input.map { it.toMutableList() }.toMutableList()
    var total = 0
    var changed: Boolean
    do {
        val remove = mutableSetOf<Pair<Int,Int>>()
        for (r in 0..7) for (c in 0..7) {
            val g = b[r][c]
            if (c <= 5 && b[r][c+1] == g && b[r][c+2] == g) {
                var k = c; while (k < 8 && b[r][k] == g) { remove.add(r to k); k++ }
            }
            if (r <= 5 && b[r+1][c] == g && b[r+2][c] == g) {
                var k = r; while (k < 8 && b[k][c] == g) { remove.add(k to c); k++ }
            }
        }
        changed = remove.isNotEmpty()
        if (changed) {
            total += remove.size
            for (c in 0..7) {
                val remaining = (0..7).map { b[it][c] }.filterIndexed { index, _ -> (index to c) !in remove }
                val filled = List(8 - remaining.size) { gems.random() } + remaining
                for (r in 0..7) b[r][c] = filled[r]
            }
        }
    } while (changed)
    return b to total
}
