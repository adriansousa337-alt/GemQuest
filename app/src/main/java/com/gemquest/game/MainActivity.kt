package com.gemquest.game

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val gems = listOf("💎", "🔥", "💧", "🌿", "⚡", "🔮")
private val gold = Color(0xFFFFD83D)
private val pale = Color(0xFFE7E9FF)
private val panel = Color(0xDD20234F)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GemQuestGame() }
    }
}

@Composable
fun GemQuestGame() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("gemquest_save", Context.MODE_PRIVATE) }
    val audio = remember { GameAudio(context) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, audio) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> audio.onForeground()
                Lifecycle.Event.ON_STOP -> audio.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audio.release()
        }
    }
    var screen by remember { mutableStateOf("home") }
    var board by remember { mutableStateOf(loadSavedBoard(prefs.getString("board", null))) }
    var score by remember { mutableIntStateOf(prefs.getInt("run_score", 0)) }
    var moves by remember { mutableIntStateOf(prefs.getInt("run_moves", 25)) }
    var level by remember { mutableIntStateOf(prefs.getInt("level", 1)) }
    var coins by remember { mutableIntStateOf(prefs.getInt("coins", 0)) }
    var lives by remember { mutableIntStateOf(prefs.getInt("lives", 5)) }
    var best by remember { mutableIntStateOf(prefs.getInt("best", 0)) }
    var collected by remember { mutableIntStateOf(prefs.getInt("run_collected", 0)) }
    var comboCount by remember { mutableIntStateOf(prefs.getInt("run_combos", 0)) }
    var specialCount by remember { mutableIntStateOf(prefs.getInt("run_specials", 0)) }
    var unlocked by remember { mutableIntStateOf(prefs.getInt("unlocked", 1)) }
    var hammer by remember { mutableIntStateOf(prefs.getInt("hammer", 3)) }
    var shuffle by remember { mutableIntStateOf(prefs.getInt("shuffle", 3)) }
    var rainbow by remember { mutableIntStateOf(prefs.getInt("rainbow", 1)) }
    var musicOn by remember { mutableStateOf(prefs.getBoolean("music", true)) }
    var effectsOn by remember { mutableStateOf(prefs.getBoolean("effects", true)) }
    var largeText by remember { mutableStateOf(prefs.getBoolean("large_text", false)) }
    var highContrast by remember { mutableStateOf(prefs.getBoolean("high_contrast", false)) }
    var reduceMotion by remember { mutableStateOf(prefs.getBoolean("reduce_motion", false)) }
    var hintPair by remember { mutableStateOf<Pair<Pair<Int,Int>,Pair<Int,Int>>?>(null) }
    var message by remember { mutableStateOf("Combine 3 elementos iguais para liberar magia!") }
    var popup by remember { mutableStateOf("") }
    SideEffect {
        audio.setMusicEnabled(musicOn)
        audio.setEffectsEnabled(effectsOn)
        audio.setScene(if (popup.contains("CONCLUÍDA")) "victory" else if (screen == "game") "game" else "menu")
    }
    var dailyClaimed by remember { mutableStateOf(prefs.getString("daily", "") == todayKey()) }
    var selected by remember { mutableStateOf<Pair<Int,Int>?>(null) }
    var activePower by remember { mutableStateOf("") }
    var invalidSwapInProgress by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }
    var levelFinished by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(!prefs.getBoolean("tutorial_seen", false)) }
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("audio_tuned_v3", false)) {
            prefs.edit().putBoolean("effects", true).putBoolean("audio_tuned_v3", true).apply()
            effectsOn = true
            audio.setEffectsEnabled(true)
        }
    }

    fun save() {
        prefs.edit().putInt("level",level).putInt("coins",coins).putInt("lives",lives)
            .putInt("best",best).putInt("unlocked",unlocked).putInt("hammer",hammer)
            .putInt("shuffle",shuffle).putInt("rainbow",rainbow).putBoolean("music",musicOn).putBoolean("effects",effectsOn).putBoolean("large_text",largeText).putBoolean("high_contrast",highContrast).putBoolean("reduce_motion",reduceMotion).putString("board",board.joinToString("|"){row->row.joinToString(",")}).putInt("run_score",score).putInt("run_moves",moves).putInt("run_collected",collected).putInt("run_combos",comboCount).putInt("run_specials",specialCount).putBoolean("in_progress",screen=="game" && !levelFinished).apply()
    }
    fun goalIsComplete():Boolean = when { level%10==0 -> score>=targetFor(level); level%5==0 -> collected>=collectGoal(level); level%7==0 -> comboCount>=2; level%9==0 -> specialCount>=1; else -> score>=targetFor(level) }
    fun goalText(n:Int):String = when { n%10==0 -> "DESAFIO DO GUARDIÃO! Alcance ${targetFor(n)} pontos"; n%5==0 -> "Colete ${collectGoal(n)} cristais ${collectGemForLevel(n)}"; n%7==0 -> "Faça 2 cascatas mágicas"; n%9==0 -> "Crie uma pedra especial"; else -> "Alcance ${targetFor(n)} pontos" }
    fun startLevel(n:Int) {
        level=n; score=0; collected=0; comboCount=0; specialCount=0; moves=when { n%10==0 -> 30; n%5==0 -> 24; else -> (25-((n-1)/20).coerceAtMost(5)) }; board=newBoard(); selected=null; hintPair=null; activePower=""; levelFinished=false; popup=""
        message=goalText(n)+" para concluir a fase!"
        screen="game"; save()
    }
    fun finishLevel() {
        if(levelFinished) return
        levelFinished=true
        if(goalIsComplete()) {
            val stars=if(score>=targetFor(level)*2) 3 else if(score>=targetFor(level)*1.4) 2 else 1
            val reward=(60+stars*20)*(if(level%10==0) 2 else 1)
            val oldStars=prefs.getInt("stars_$level",0)
            if(stars>oldStars) prefs.edit().putInt("stars_$level",stars).apply()
            coins+=reward; unlocked=maxOf(unlocked,level+1)
            audio.play("win")
            popup="🏆 FASE CONCLUÍDA!  $stars ⭐  +$reward 🪙"
            message="Você avançou! Recompensa: $reward moedas."
        } else {
            lives=(lives-1).coerceAtLeast(0)
            if(lives<5) prefs.edit().putLong("life_stamp",System.currentTimeMillis()).apply()
            audio.play("lose")
            popup="💔 FIM DOS MOVIMENTOS"
            message="Não foi dessa vez. Tente novamente!"
        }
        save()
    }
    suspend fun animateResult(result: Match3Engine.Result) {
        if (result.animationFrames.isEmpty()) {
            board = result.board
            return
        }
        for (frame in result.animationFrames) {
            board = frame
            delay(if (reduceMotion) 18 else 78)
        }
        board = result.board
    }

    fun makeMove(fr:Int,fc:Int,tr:Int,tc:Int) {
        if(levelFinished || moves<=0 || invalidSwapInProgress || isResolving ||
            fr !in 0..7 || fc !in 0..7 || tr !in 0..7 || tc !in 0..7 ||
            abs(fr-tr)+abs(fc-tc)!=1) return
        val original=board
        val result=Match3Engine.swap(original,fr,fc,tr,tc)
        if(result.valid && result.points>0) {
            isResolving=true
            val preview=original.map { it.toMutableList() }.toMutableList()
            val temp=preview[fr][fc]; preview[fr][fc]=preview[tr][tc]; preview[tr][tc]=temp
            board=preview.map { it.toList() }
            selected=null
            audio.play("swap")
            scope.launch {
                delay(if(reduceMotion) 1 else 115)
                animateResult(result)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if(level%5==0 && level%10!=0) collected += (result.collected[collectGemForLevel(level)] ?: 0)
                if(result.cascades>1) comboCount += result.cascades-1
                if(result.specialCreated!=null) specialCount++
                if (result.specialCreated != null) audio.play("special")
                else if (result.cascades > 1) audio.play("cascade")
                else audio.play("match")
                val gained=result.points
                score+=gained; coins+=maxOf(1,result.removed/2); moves--
                message=when {
                    result.specialCreated=="🌈" -> "BOMBA DE COR! Limpa todas as pedras da mesma cor!"
                    result.specialCreated?.endsWith("~B")==true -> "EXPLOSÃO EM ÁREA! Especial em L/T criado!"
                    result.specialCreated?.endsWith("~H")==true || result.specialCreated?.endsWith("~V")==true -> "RAIO ELEMENTAL! Linha ou coluna especial criada!"
                    result.cascades>1 -> "MEGA CASCATA x${result.cascades}! +$gained pontos!"
                    else -> "Combinação mágica! +$gained pontos!"
                }
                popup=if(result.cascades>1) "🔥 CASCATA x${result.cascades}  +$gained" else "✨ +$gained PONTOS   🪙"
                if(score>best) best=score
                save()
                isResolving=false
                if(goalIsComplete() || moves<=0) finishLevel()
            }
        } else {
            invalidSwapInProgress=true
            val preview=original.map { it.toMutableList() }.toMutableList()
            val temp=preview[fr][fc]; preview[fr][fc]=preview[tr][tc]; preview[tr][tc]=temp
            board=preview.map { it.toList() }
            message="Essa troca não combinou. Tente outra — nenhuma jogada foi perdida."
            scope.launch {
                delay(if(reduceMotion) 50 else 190)
                board=original
                invalidSwapInProgress=false
            }
        }
        selected=null
    }
    fun useHammerAt(r:Int,c:Int) {
        if(levelFinished || isResolving || activePower!="hammer" || hammer<=0 || moves<=0) return
        val result=Match3Engine.useHammer(board,r,c)
        if(!result.valid) return
        isResolving=true
        hammer--; activePower=""; selected=null
        scope.launch {
            animateResult(result)
            if(level%5==0 && level%10!=0) collected += (result.collected[collectGemForLevel(level)] ?: 0)
            if(result.cascades>1) comboCount += result.cascades-1
            audio.play("special")
            score+=result.points; coins+=maxOf(1,result.removed/3); moves--
            message="Martelo mágico! Área destruída: +${result.points} pontos!"
            popup="🔨 +${result.points} PONTOS!"
            if(score>best) best=score
            save()
            isResolving=false
            if(goalIsComplete() || moves<=0) finishLevel()
        }
    }
    fun usePower(power:String) {
        if(levelFinished || moves<=0 || isResolving) return
        when(power) {
            "hammer" -> if(hammer>0) { activePower="hammer"; message="Toque na pedra que deseja destruir com o martelo." } else message="Sem martelos. Ganhe mais na loja!"
            "shuffle" -> if(shuffle>0) {
                isResolving=true; shuffle--; moves--; activePower=""
                val shuffled=Match3Engine.shuffle()
                scope.launch { delay(if(reduceMotion) 1 else 140); board=shuffled; message="Tabuleiro reorganizado!"; save(); isResolving=false; if(goalIsComplete() || moves<=0) finishLevel() }
            } else message="Sem embaralhamentos!"
            "rainbow" -> if(rainbow>0) {
                val result=Match3Engine.useRainbow(board)
                isResolving=true; rainbow--; activePower=""
                scope.launch {
                    animateResult(result)
                    if(level%5==0 && level%10!=0) collected += (result.collected[collectGemForLevel(level)] ?: 0)
                    if(result.cascades>1) comboCount += result.cascades-1
                    score+=result.points; coins+=maxOf(1,result.removed/3); moves--
                    audio.play("special")
                    message="BOMBA ARCO-ÍRIS! Todas as pedras da cor dominante foram removidas."
                    popup="🌈 +${result.points} PONTOS!"
                    if(score>best) best=score
                    save(); isResolving=false
                    if(goalIsComplete() || moves<=0) finishLevel()
                }
            } else message="Sem pedras arco-íris!"
        }
    }

    LaunchedEffect(popup) { if(popup.isNotEmpty()){delay(1600);popup=""} }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            if (lives < 5) {
                val now = System.currentTimeMillis()
                val last = prefs.getLong("life_stamp", now)
                val gained = ((now - last).coerceAtLeast(0L) / 1_200_000L).toInt()
                if (gained > 0) {
                    lives = minOf(5, lives + gained)
                    val remainder = (now - last) % 1_200_000L
                    if (lives < 5) prefs.edit().putLong("life_stamp", now - remainder).apply()
                    else prefs.edit().remove("life_stamp").apply()
                    save()
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(chapterPalette(level)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.13f),Color.Transparent)),radius=size.width*.72f,center=Offset(size.width*.78f,size.height*.12f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFF8C74FF).copy(alpha=.16f),Color.Transparent)),radius=size.width*.62f,center=Offset(size.width*.08f,size.height*.72f))
        }
        when(screen) {
            "home" -> Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal=20.dp, vertical=16.dp),
                horizontalAlignment=Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Text("✦ REINO ELEMENTAL",color=Color(0xFFE7DFFF),fontSize=11.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp)
                    Text("⚙",color=Color.White,fontSize=23.sp,modifier=Modifier.clickable { screen="settings" }.padding(8.dp))
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().shadow(18.dp,RoundedCornerShape(30.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF123D56),Color(0xFF176B70),Color(0xFF344B78))),RoundedCornerShape(30.dp))
                        .padding(vertical=26.dp,horizontal=18.dp),
                    contentAlignment=Alignment.Center
                ) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            GemVisual("💎", false, Modifier.size(44.dp))
                            GemVisual("🔥", false, Modifier.size(44.dp))
                            GemVisual("🌿", false, Modifier.size(44.dp))
                        }
                        Text("GEM QUEST",color=Color(0xFFFFE5A0),fontSize=38.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp)
                        Text("A LENDA DOS ELEMENTOS",color=Color.White,fontSize=12.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=2.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Uma aventura mágica começa com uma combinação.",color=Color.White.copy(alpha=.9f),fontSize=12.sp,textAlign=TextAlign.Center)
                        Spacer(Modifier.height(18.dp))
                        Button(onClick={if(prefs.getBoolean("in_progress",false)){screen="game"}else startLevel(unlocked)},modifier=Modifier.fillMaxWidth().height(58.dp),
                            shape=RoundedCornerShape(20.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFD84D)),
                            elevation=ButtonDefaults.buttonElevation(defaultElevation=8.dp)) {
                            Text(if(prefs.getBoolean("in_progress",false)) "▶  RETOMAR A AVENTURA" else "▶  COMEÇAR A AVENTURA",color=Color(0xFF35115F),fontSize=16.sp,fontWeight=FontWeight.Black,letterSpacing=1.sp)
                        }
                        Text("FASE $unlocked  •  TOQUE PARA JOGAR",color=Color.White.copy(alpha=.9f),fontSize=10.sp,fontWeight=FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    HomeStat("🪙","$coins","MOEDAS",Modifier.weight(1f))
                    HomeStat("❤️","$lives","VIDAS",Modifier.weight(1f))
                    HomeStat("🏆","$best","RECORDE",Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    HomeTile("🗺️","MAPA","Explore as fases",Modifier.weight(1f)){screen="map"}
                    HomeTile("🎁","DIÁRIO","Ganhe moedas",Modifier.weight(1f)){screen="daily"}
                    HomeTile("🏆","TROFÉUS","Seus recordes",Modifier.weight(1f)){screen="rank"}
                }
                Spacer(Modifier.height(9.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    HomeTile("🛍️","LOJA MÁGICA","Compre poderes",Modifier.weight(1f)){screen="shop"}
                    HomeTile("📖","CAPÍTULOS","10 mundos mágicos",Modifier.weight(1f)){screen="map"}
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().background(Color(0xAA102B40),RoundedCornerShape(18.dp)).padding(horizontal=14.dp,vertical=8.dp),
                    horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Column {
                        Text("ÁUDIO DO JOGO",color=Color.White,fontSize=11.sp,fontWeight=FontWeight.Black)
                        Text("Personalize sua experiência",color=pale,fontSize=10.sp)
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("♫",color=gold,fontSize=16.sp)
                        Switch(checked=musicOn,onCheckedChange={musicOn=it;audio.setMusicEnabled(it);save()})
                        Text("♪",color=gold,fontSize=16.sp)
                        Switch(checked=effectsOn,onCheckedChange={effectsOn=it;audio.setEffectsEnabled(it);save()})
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("NOVAS FASES • PODERES • COMBINAÇÕES MÁGICAS",color=Color.White.copy(alpha=.75f),fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
            }
            "settings" -> Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Header("⚙ CONFIGURAÇÕES","Ajuste o jogo ao seu estilo")
                Spacer(Modifier.height(20.dp))
                SettingRow("Música de fundo","Trilha original do GemQuest",musicOn){musicOn=it;audio.setMusicEnabled(it);save()}
                SettingRow("Efeitos sonoros","Combinações, poderes e vitórias",effectsOn){effectsOn=it;audio.setEffectsEnabled(it);save()}
                Spacer(Modifier.height(18.dp))
                SettingRow("Texto maior","Aumenta a leitura das peças",largeText){largeText=it;save()}
                SettingRow("Alto contraste","Destaca melhor as pedras",highContrast){highContrast=it;save()}
                SettingRow("Reduzir movimento","Animações mais discretas",reduceMotion){reduceMotion=it;save()}
                Spacer(Modifier.height(10.dp))
                Text("As tentativas inválidas não gastam jogadas.",color=Color.White,fontSize=13.sp,textAlign=TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                BigButton("VOLTAR AO MENU",{screen="home"})
            }
            "map" -> Column(Modifier.fillMaxSize().statusBarsPadding().padding(18.dp).verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
                Header("🗺️ MAPA DE FASES","Fases desbloqueadas: $unlocked")
                Spacer(Modifier.height(8.dp))
                Text("CAPÍTULO ${((unlocked-1)/20)+1}  •  ${chapterName(unlocked)}",color=gold,fontSize=13.sp,fontWeight=FontWeight.Black,letterSpacing=1.sp)
                Spacer(Modifier.height(16.dp))
                for(row in 0..99) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    for(col in 1..3) {
                        val n=row*3+col
                        if(n<=300) {
                            val open=n<=unlocked
                            Box(Modifier.weight(1f).padding(4.dp).height(60.dp).shadow(if(open) 7.dp else 0.dp,CircleShape).background(if(open) Brush.linearGradient(listOf(chapterPalette(n)[1],Color(0xFFFFD66B),chapterPalette(n)[2])) else Brush.linearGradient(listOf(Color(0x884A6578),Color(0x88324459))),CircleShape).clickable(enabled=open){startLevel(n)},contentAlignment=Alignment.Center) {
                                Column(horizontalAlignment=Alignment.CenterHorizontally) { if(open && prefs.getInt("stars_$n",0)>0) Text("⭐".repeat(prefs.getInt("stars_$n",0)),fontSize=9.sp); Text(if(open) "$n" else "🔒",color=if(open)Color(0xFF251B48) else Color.White,fontWeight=FontWeight.Black,textAlign=TextAlign.Center,fontSize=14.sp) }
                            }
                        } else Spacer(Modifier.weight(1f).padding(4.dp).height(60.dp))
                    }
                }
                Spacer(Modifier.weight(1f)); BigButton("VOLTAR",{screen="home"})
            }
            "daily" -> Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Header("🎁 DESAFIO DIÁRIO","Uma recompensa por dia")
                Spacer(Modifier.height(25.dp))
                Text("Colete sua recompensa diária!",color=Color.White,fontSize=18.sp)
                Text("🪙 100 MOEDAS",color=gold,fontSize=28.sp,fontWeight=FontWeight.Black)
                Spacer(Modifier.height(18.dp))
                BigButton(if(dailyClaimed)"JÁ COLETADA" else "COLETAR RECOMPENSA",{
                    if(!dailyClaimed){coins+=100;dailyClaimed=true;prefs.edit().putString("daily",todayKey()).apply();save()}
                },if(dailyClaimed)Color.Gray else gold)
                Spacer(Modifier.height(10.dp)); BigButton("VOLTAR",{screen="home"})
            }
            "shop" -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Header("🛍️ LOJA MÁGICA","Troque moedas por poderes para sua aventura")
                Spacer(Modifier.height(10.dp))
                Text("SEU SALDO  🪙 $coins",color=gold,fontSize=20.sp,fontWeight=FontWeight.Black)
                Spacer(Modifier.height(16.dp))
                ShopOffer("🔨","Martelo arcano","Remove uma área de pedras",80,hammer){if(coins>=80){coins-=80;hammer++;save();audio.play("special")}else popup="Moedas insuficientes"}
                ShopOffer("🔀","Redemoinho","Embaralha o tabuleiro",65,shuffle){if(coins>=65){coins-=65;shuffle++;save();audio.play("special")}else popup="Moedas insuficientes"}
                ShopOffer("🌈","Orbe prismático","Destrói todas as pedras da cor dominante",140,rainbow){if(coins>=140){coins-=140;rainbow++;save();audio.play("win")}else popup="Moedas insuficientes"}
                Spacer(Modifier.height(14.dp))
                Text("Ganhe moedas concluindo fases e coletando recompensas diárias.",color=pale,fontSize=12.sp,textAlign=TextAlign.Center)
                Spacer(Modifier.height(12.dp)); BigButton("VOLTAR AO MENU",{screen="home"})
            }
            "rank" -> Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Header("🏆 RECORDES","Ranking local deste aparelho")
                Text("🥇",fontSize=54.sp); Text("MELHOR PONTUAÇÃO",color=pale,fontWeight=FontWeight.Bold)
                Text(best.toString(),color=gold,fontSize=42.sp,fontWeight=FontWeight.Black)
                Text("Fase desbloqueada: $unlocked",color=Color.White)
                Spacer(Modifier.height(20.dp)); BigButton("VOLTAR",{screen="home"})
            }
            "game" -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=12.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Column { Text("GEM QUEST",color=gold,fontSize=24.sp,fontWeight=FontWeight.Black);Text("FASE $level  •  ${chapterName(level)}",color=Color.White,fontSize=11.sp,fontWeight=FontWeight.Bold) }
                    Text("🪙 $coins   ❤️ $lives",color=Color.White,fontWeight=FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Stat("PONTOS",score.toString(),Modifier.weight(1f));Stat("META",when { level%10==0 -> score.toString()+"/"+targetFor(level); level%5==0 -> "$collected/${collectGoal(level)} ${collectGemForLevel(level)}"; level%7==0 -> "$comboCount/2 🔥"; level%9==0 -> "$specialCount/1 ✨"; else -> score.toString()+"/"+targetFor(level) },Modifier.weight(1f));Stat("JOGADAS",moves.toString(),Modifier.weight(1f))
                }
                if(level%10==0) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF652D53),Color(0xFF2C275E))),RoundedCornerShape(15.dp)).padding(10.dp)) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            Text("🐉 GUARDIÃO DO CAPÍTULO",color=Color(0xFFFFDFA0),fontSize=11.sp,fontWeight=FontWeight.Black)
                            Text("${(100-(score*100/targetFor(level)).coerceIn(0,100))}% VIDA",color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(9.dp).background(Color(0xFF271D40),CircleShape)) {
                            Box(Modifier.fillMaxWidth((1f-score.toFloat()/targetFor(level)).coerceIn(0f,1f)).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFFFF795B),Color(0xFFFFD05B))),CircleShape))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(message,color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center) {
                    Text("💡 DICA",color=gold,fontWeight=FontWeight.Black,modifier=Modifier.background(Color(0xAA20234F),RoundedCornerShape(14.dp)).clickable {
                        hintPair=Match3Engine.findHint(board)
                        if(hintPair!=null){popup="DICA: mova a pedra destacada";Unit}
                        else {board=Match3Engine.shuffle();popup="Tabuleiro reorganizado"}
                        scope.launch { delay(2200); hintPair=null }
                    }.padding(horizontal=18.dp,vertical=8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Box(contentAlignment=Alignment.TopCenter) {
                    Column(Modifier.fillMaxWidth().shadow(12.dp,RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xEE172D55),Color(0xEE30265E),Color(0xEE153B59))),RoundedCornerShape(18.dp)).padding(5.dp)) {
                        board.forEachIndexed { r,row ->
                            Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                                row.forEachIndexed { c,gem ->
                                    val chosen=selected==(r to c) || hintPair?.first==(r to c) || hintPair?.second==(r to c)
                                    val special=gem.contains("~") || gem=="🌈"
                                    val dropOffset = remember { androidx.compose.animation.core.Animatable(0f) }
                                    var tileInitialized by remember { mutableStateOf(false) }
                                    LaunchedEffect(gem) {
                                        if (tileInitialized && gem.isNotEmpty() && gem != "✨") {
                                            dropOffset.snapTo(-30f)
                                            dropOffset.animateTo(0f, animationSpec=tween(if(reduceMotion) 1 else 210))
                                        } else {
                                            dropOffset.snapTo(0f)
                                            tileInitialized=true
                                        }
                                    }
                                    val scale by animateFloatAsState(if(chosen)1.13f else if(special)1.09f else 1f,
                                        animationSpec=if(reduceMotion) tween(1) else spring(dampingRatio=Spring.DampingRatioMediumBouncy,stiffness=Spring.StiffnessMediumLow),label="gem")
                                    val tileTint by androidx.compose.animation.animateColorAsState(
                                        if(chosen) Color(0xFFFFE5A0) else if(special) Color(0xFF73568F) else if(highContrast) Color(0xFF101010) else Color(0xFF24465A),
                                        animationSpec=tween(180),label="gemTint"
                                    )
                                    var drag by remember{mutableStateOf(Offset.Zero)}
                                    Box(Modifier.weight(1f).aspectRatio(1f).scale(scale)
                                        .graphicsLayer {
                                            translationX=drag.x; translationY=drag.y + dropOffset.value
                                            val moving=if(drag!=Offset.Zero) 1.12f else 1f
                                            scaleX=moving; scaleY=moving
                                        }
                                        .pointerInput(r,c) {
                                            detectDragGestures(onDragEnd={
                                                val dx=drag.x;val dy=drag.y
                                                if(abs(dx)>size.width/3 || abs(dy)>size.height/3) {
                                                    if(abs(dx)>abs(dy))makeMove(r,c,r,c+if(dx>0)1 else -1)
                                                    else makeMove(r,c,r+if(dy>0)1 else -1,c)
                                                }
                                                drag=Offset.Zero
                                            },onDragCancel={drag=Offset.Zero},onDrag={change,amount->change.consume();drag+=amount})
                                        }
                                        .animateContentSize()
                                        .shadow(if(chosen || special) 8.dp else 2.dp,RoundedCornerShape(10.dp))
                                        .background(Brush.linearGradient(listOf(tileTint.copy(alpha=.98f),tileTint.copy(alpha=.66f))),RoundedCornerShape(10.dp))
                                        .clickable{
                                            if(isResolving || invalidSwapInProgress) Unit
                                            else if(activePower=="hammer") useHammerAt(r,c)
                                            else {
                                                val from=selected
                                                if(from!=null && (abs(from.first-r)+abs(from.second-c)==1)) makeMove(from.first,from.second,r,c)
                                                else { selected=r to c; Unit }
                                            }
                                        },contentAlignment=Alignment.Center) {
                                            AnimatedContent(
                                                targetState=gem,
                                                transitionSpec={
                                                    (androidx.compose.animation.fadeIn(tween(150)) + scaleIn(initialScale=.72f))
                                                        .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale=.78f))
                                                },
                                                label="gem-change"
                                            ) { face ->
                                                GemVisual(Match3Engine.display(face), largeText, Modifier.fillMaxSize().padding(3.dp), face.contains("~") || face == "🌈", originalTile = face)
                                            }
                                        }
                                }
                            }
                            if(r<7)Spacer(Modifier.height(3.dp))
                        }
                    }
                    if(popup.isNotEmpty()) {
                        Text(popup,color=Color(0xFFFFF3A6),fontSize=14.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center,modifier=Modifier.padding(5.dp).background(Color(0xEE25285C),RoundedCornerShape(16.dp)).padding(10.dp))
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text("DESLIZE OU TOQUE EM DUAS PEDRAS VIZINHAS  •  ERROS NÃO GASTAM JOGADAS",color=pale,fontSize=9.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Power("🔨","MARTELO",hammer,Modifier.weight(1f)){usePower("hammer")}
                    Power("🔀","MISTURAR",shuffle,Modifier.weight(1f)){usePower("shuffle")}
                    Power("🌈","ARCO-ÍRIS",rainbow,Modifier.weight(1f)){usePower("rainbow")}
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={screen="home";activePower="";selected=null;save()},modifier=Modifier.weight(1f)){Text("⌂ MENU")}
                    Button(onClick={startLevel(level)},modifier=Modifier.weight(1.3f),colors=ButtonDefaults.buttonColors(containerColor=gold)){Text("↻ RECOMEÇAR",color=Color(0xFF32145F),fontWeight=FontWeight.Black)}
                }
                if(levelFinished) {
                    Spacer(Modifier.height(8.dp))
                    AnimatedVisibility(
                        visible = levelFinished,
                        enter = fadeIn(tween(220)) + scaleIn(initialScale = .92f)
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFF1B5262), Color(0xFF172D4A))),
                                    RoundedCornerShape(20.dp)
                                ).padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                if(goalIsComplete()) "✦ FASE CONCLUÍDA ✦" else "FIM DAS JOGADAS",
                                color = gold, fontSize = 19.sp, fontWeight = FontWeight.Black
                            )
                            if(goalIsComplete()) {
                                Text("⭐  ⭐  ⭐", color = gold, fontSize = 23.sp)
                                Text("Você desbloqueou a fase ${unlocked}!", color = Color.White, fontSize = 12.sp)
                            } else {
                                Text("Sua aventura continua. Tente outra estratégia!", color = pale, fontSize = 12.sp)
                            }
                            Text("PONTUAÇÃO  $score   •   MOEDAS  $coins", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            BigButton(
                                if(goalIsComplete()) "PRÓXIMA FASE  ➜" else "TENTAR NOVAMENTE",
                                { if(goalIsComplete()) startLevel(unlocked) else startLevel(level) }
                            )
                        }
                    }
                }
            }
        }
    }
    if(showTutorial) {
        AlertDialog(
            onDismissRequest = { showTutorial=false; prefs.edit().putBoolean("tutorial_seen",true).apply() },
            title = { Text("Bem-vindo ao GemQuest!") },
            text = { Text("Deslize uma pedra para trocar de lugar e alinhe 3 ou mais elementos iguais. Quatro criam um raio, cinco criam uma bomba de cor e formatos em L ou T criam uma explosão. Use DICA quando ficar sem ideias. As vidas voltam com o tempo.") },
            confirmButton = {
                TextButton(onClick={showTutorial=false;prefs.edit().putBoolean("tutorial_seen",true).apply()}) {
                    Text("ENTENDI")
                }
            }
        )
    }
}


@Composable @Composable
private fun GemVisual(
    face: String,
    largeText: Boolean,
    modifier: Modifier = Modifier,
    isSpecial: Boolean = false,
    originalTile: String = face
) {
    if (face.isBlank()) { Spacer(modifier); return }
    val gem = originalTile.substringBefore("~")
    val specialKind = originalTile.substringAfter("~", "")
    val base = when (gem) {
        "💎" -> Color(0xFF35DDF5)
        "🔥" -> Color(0xFFFF7048)
        "💧" -> Color(0xFF438CFF)
        "🌿" -> Color(0xFF62D66F)
        "⚡" -> Color(0xFFFFD23F)
        "🔮" -> Color(0xFFB47AFF)
        "🌈" -> Color(0xFFFF78D1)
        else -> Color(0xFF8CD8E8)
    }
    val rune = when {
        specialKind == "H" || specialKind == "V" -> "ϟ"
        specialKind == "B" -> "✹"
        gem == "💎" -> "✦"
        gem == "🔥" -> "♨"
        gem == "💧" -> "●"
        gem == "🌿" -> "❧"
        gem == "⚡" -> "ϟ"
        gem == "🔮" -> "✧"
        gem == "🌈" -> "✺"
        else -> "✧"
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(1.dp)) {
            val w = size.width
            val h = size.height
            val shape = Path().apply {
                when (gem) {
                    "🔥" -> {
                        moveTo(w*.50f,h*.035f)
                        cubicTo(w*.63f,h*.22f,w*.94f,h*.37f,w*.82f,h*.68f)
                        cubicTo(w*.75f,h*.94f,w*.60f,h*.99f,w*.43f,h*.95f)
                        cubicTo(w*.12f,h*.88f,w*.07f,h*.62f,w*.25f,h*.39f)
                        cubicTo(w*.27f,h*.57f,w*.42f,h*.54f,w*.40f,h*.32f)
                        cubicTo(w*.48f,h*.23f,w*.47f,h*.13f,w*.50f,h*.035f)
                        close()
                    }
                    "💧" -> {
                        moveTo(w*.50f,h*.025f)
                        cubicTo(w*.64f,h*.26f,w*.91f,h*.53f,w*.84f,h*.75f)
                        cubicTo(w*.77f,h*.96f,w*.63f,h*.99f,w*.50f,h*.99f)
                        cubicTo(w*.29f,h*.99f,w*.12f,h*.84f,w*.15f,h*.65f)
                        cubicTo(w*.17f,h*.46f,w*.37f,h*.19f,w*.50f,h*.025f)
                        close()
                    }
                    "🌿" -> {
                        moveTo(w*.50f,h*.035f)
                        cubicTo(w*.94f,h*.16f,w*.97f,h*.63f,w*.52f,h*.96f)
                        cubicTo(w*.08f,h*.81f,w*.03f,h*.28f,w*.50f,h*.035f)
                        close()
                    }
                    "⚡" -> {
                        moveTo(w*.59f,h*.02f); lineTo(w*.20f,h*.56f)
                        lineTo(w*.45f,h*.56f); lineTo(w*.34f,h*.98f)
                        lineTo(w*.84f,h*.35f); lineTo(w*.56f,h*.38f); close()
                    }
                    "🔮", "🌈" -> {
                        moveTo(w*.50f,h*.035f)
                        cubicTo(w*.78f,h*.035f,w*.96f,h*.24f,w*.96f,h*.50f)
                        cubicTo(w*.96f,h*.77f,w*.76f,h*.965f,w*.50f,h*.965f)
                        cubicTo(w*.23f,h*.965f,w*.04f,h*.77f,w*.04f,h*.50f)
                        cubicTo(w*.04f,h*.24f,w*.22f,h*.035f,w*.50f,h*.035f)
                        close()
                    }
                    else -> {
                        moveTo(w*.50f,h*.025f); lineTo(w*.88f,h*.24f)
                        lineTo(w*.97f,h*.50f); lineTo(w*.50f,h*.975f)
                        lineTo(w*.035f,h*.50f); lineTo(w*.13f,h*.24f); close()
                    }
                }
            }
            drawCircle(base.copy(alpha = .28f), radius = w*.48f)
            drawPath(
                shape,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha=.98f), base.copy(alpha=.98f),
                        Color(base.red*.48f, base.green*.48f, base.blue*.62f, 1f))
                )
            )
            val topFacet = Path().apply {
                moveTo(w*.14f,h*.24f); lineTo(w*.50f,h*.075f)
                lineTo(w*.86f,h*.24f); lineTo(w*.50f,h*.42f); close()
            }
            drawPath(topFacet, Color.White.copy(alpha=.42f))
            val leftFacet = Path().apply {
                moveTo(w*.14f,h*.24f); lineTo(w*.50f,h*.42f)
                lineTo(w*.50f,h*.94f); lineTo(w*.08f,h*.50f); close()
            }
            drawPath(leftFacet, Color.White.copy(alpha=.13f))
            val rightFacet = Path().apply {
                moveTo(w*.86f,h*.24f); lineTo(w*.50f,h*.42f)
                lineTo(w*.50f,h*.94f); lineTo(w*.94f,h*.50f); close()
            }
            drawPath(rightFacet, Color.Black.copy(alpha=.10f))
            drawPath(shape, Color.White.copy(alpha=.54f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width=w*.025f))
            drawLine(Color.White.copy(alpha=.92f), Offset(w*.22f,h*.25f),
                Offset(w*.39f,h*.17f), strokeWidth=w*.055f)
            drawCircle(Color.White.copy(alpha=.52f), radius=w*.035f, center=Offset(w*.72f,h*.29f))
            if (gem == "🌈") {
                drawCircle(Color(0xFFFFE47A), radius=w*.13f, center=Offset(w*.5f,h*.5f))
                drawCircle(Color.White.copy(alpha=.85f), radius=w*.055f, center=Offset(w*.5f,h*.5f))
            }
            if (isSpecial) {
                drawCircle(Color(0xFFFFE38A).copy(alpha=.9f), radius=w*.49f,
                    style=androidx.compose.ui.graphics.drawscope.Stroke(width=w*.045f))
            }
        }
        Text(
            rune,
            color = Color.White.copy(alpha=.96f),
            fontSize = if (largeText) 20.sp else 15.sp,
            fontWeight = FontWeight.Black
        )
        if (isSpecial) {
            Box(Modifier.fillMaxSize().padding(1.dp), contentAlignment=Alignment.TopEnd) {
                Box(Modifier.size(if (largeText) 13.dp else 11.dp)
                    .background(Color(0xFFFFE38A), CircleShape), contentAlignment=Alignment.Center) {
                    Text("✦", color=Color(0xFF52316F), fontSize=8.sp, fontWeight=FontWeight.Black)
                }
            }
        }
    }
}

@Composable private fun ShopOffer(icon:String,title:String,description:String,price:Int,owned:Int,onBuy:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp).shadow(6.dp,RoundedCornerShape(18.dp))
        .background(Brush.linearGradient(listOf(Color(0xEE263C70),Color(0xEE3E356F))),RoundedCornerShape(18.dp)).padding(12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(icon,fontSize=34.sp,modifier=Modifier.padding(end=12.dp))
        Column(Modifier.weight(1f)) {
            Text(title,color=Color.White,fontWeight=FontWeight.Black,fontSize=14.sp)
            Text(description,color=pale,fontSize=10.sp)
            Text("Você tem: $owned",color=Color(0xFFFFE39A),fontSize=10.sp,fontWeight=FontWeight.Bold)
        }
        Button(onClick=onBuy,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFD65B)),shape=RoundedCornerShape(13.dp)) {
            Text("🪙 $price",color=Color(0xFF30204D),fontWeight=FontWeight.Black)
        }
    }
}
@Composable private fun HomeStat(icon:String,value:String,label:String,modifier:Modifier) {
    Column(modifier.background(Color(0xAA171B48),RoundedCornerShape(17.dp)).padding(vertical=12.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Text(icon,fontSize=20.sp)
        Text(value,color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Black,maxLines=1)
        Text(label,color=pale,fontSize=8.sp,fontWeight=FontWeight.Bold)
    }
}
@Composable private fun HomeTile(icon:String,title:String,subtitle:String,modifier:Modifier,action:()->Unit) {
    Column(modifier.height(100.dp).background(Brush.linearGradient(listOf(Color(0xDD24536A),Color(0xDD122D45))),RoundedCornerShape(18.dp))
        .clickable{action()}.padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Text(icon,fontSize=23.sp)
        Text(title,color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Black)
        Text(subtitle,color=pale,fontSize=8.sp)
    }
}
@Composable private fun SettingRow(title:String,subtitle:String,enabled:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=8.dp).background(panel,RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(title,color=Color.White,fontWeight=FontWeight.Bold)
            Text(subtitle,color=pale,fontSize=10.sp)
        }
        Switch(checked=enabled,onCheckedChange=onChange)
    }
}
@Composable private fun Header(title:String,subtitle:String) {
    Text(title,color=gold,fontSize=25.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
    Text(subtitle,color=Color.White,fontSize=13.sp)
}
@Composable private fun BigButton(label:String,action:()->Unit,color:Color=gold) {
    Button(onClick=action,modifier=Modifier.fillMaxWidth().height(52.dp),shape=RoundedCornerShape(17.dp),colors=ButtonDefaults.buttonColors(containerColor=color)) {
        Text(label,color=Color(0xFF28154F),fontWeight=FontWeight.Black,fontSize=14.sp)
    }
}
@Composable private fun Stat(label:String,value:String,modifier:Modifier) {
    Column(modifier.background(panel,RoundedCornerShape(12.dp)).padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(label,color=pale,fontSize=9.sp,fontWeight=FontWeight.Bold)
        Text(value,color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Black)
    }
}
@Composable private fun Power(icon:String,label:String,count:Int,modifier:Modifier,action:()->Unit) {
    Button(onClick=action,modifier=modifier.height(56.dp),contentPadding=PaddingValues(2.dp),shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xDD242956))) {
        Column(horizontalAlignment=Alignment.CenterHorizontally){Text("$icon $count",fontSize=15.sp);Text(label,fontSize=8.sp,fontWeight=FontWeight.Black,color=Color.White)}
    }
}

private fun collectGemForLevel(level: Int): String = gems[((level / 5) - 1).coerceAtLeast(0) % gems.size]
private fun chapterName(level: Int): String = when (((level - 1) / 20) % 10) {
    0 -> "Bosque Encantado"
    1 -> "Cavernas de Cristal"
    2 -> "Reino das Chamas"
    3 -> "Abismo Oceânico"
    4 -> "Céu das Tempestades"
    5 -> "Jardins Lunares"
    6 -> "Montanhas Rúnicas"
    7 -> "Templo Dourado"
    8 -> "Terra das Sombras"
    else -> "Castelo Celestial"
}
private fun chapterPalette(level: Int): List<Color> {
    val chapter = ((level - 1) / 20) % 10
    val variation = ((level - 1) % 20) / 5
    val worlds = listOf(
        listOf(0xFF102D3B,0xFF155B55,0xFF102A46,0xFF091A31),
        listOf(0xFF182C58,0xFF345A8C,0xFF34275F,0xFF101A3B),
        listOf(0xFF54233C,0xFF9A493B,0xFF4A244E,0xFF1C1838),
        listOf(0xFF0A4963,0xFF167F91,0xFF164D79,0xFF0A2448),
        listOf(0xFF27356C,0xFF526FB0,0xFF373E83,0xFF151C46),
        listOf(0xFF3D285E,0xFF80528D,0xFF354B78,0xFF171E43),
        listOf(0xFF343D58,0xFF657B91,0xFF3B5274,0xFF171F39),
        listOf(0xFF654B24,0xFFB17A35,0xFF72513E,0xFF281D39),
        listOf(0xFF241E48,0xFF573B76,0xFF382B67,0xFF10152F),
        listOf(0xFF1E4166,0xFF5C83B0,0xFF594F91,0xFF151B43)
    )
    val base = worlds[chapter]
    val shifts = listOf(
        listOf(0x00000000,0x00000000,0x00000000,0x00000000),
        listOf(0x000B0A10,0x00140A00,0x00070C12,0x00000008),
        listOf(0x00000C12,0x00001A08,0x000B0614,0x0000000D),
        listOf(0x00100A00,0x00000B18,0x00120A00,0x000A0010)
    )
    return base.mapIndexed { index, color ->
        val c = Color(color.toLong())
        val tint = when (variation) {
            1 -> if (index % 2 == 0) Color(0xFF2A315B) else Color(0xFF1C5B69)
            2 -> if (index % 2 == 0) Color(0xFF4B2D66) else Color(0xFF183F5A)
            else -> Color.Transparent
        }
        if (variation == 0 || variation == 3) c else androidx.compose.ui.graphics.lerp(c, tint, if (variation == 1) .10f else .16f)
    }
}
private fun targetFor(level:Int)=800+(level-1)*100+((level-1)/10)*250
private fun collectGoal(level:Int)=10+level/5
private fun todayKey()=SimpleDateFormat("yyyyMMdd",Locale.US).format(Date())
private fun newBoard():List<List<String>> = Match3Engine.newBoard()
private fun loadSavedBoard(encoded: String?): List<List<String>> {
    if (encoded.isNullOrBlank()) return Match3Engine.newBoard()
    return runCatching {
        val rows = encoded.split("|").map { row -> row.split(",") }
        if (rows.size == 8 && rows.all { it.size == 8 } && rows.flatten().all { it in gems || it == "🌈" || it.endsWith("~H") || it.endsWith("~V") || it.endsWith("~B") }) rows else Match3Engine.newBoard()
    }.getOrElse { Match3Engine.newBoard() }
}
/*
private fun legacyNewBoard():List<List<String>> {
    repeat(300) {
        val candidate=MutableList(8){MutableList(8){""}}
        for(r in 0..7) for(c in 0..7) {
            val choices=gems.filter { g ->
                !(c>=2 && candidate[r][c-1]==g && candidate[r][c-2]==g) &&
                !(r>=2 && candidate[r-1][c]==g && candidate[r-2][c]==g)
            }
            candidate[r][c]=choices.random()
        }
        if(hasPossibleMove(candidate)) return candidate.map{it.toList()}
    }
    return List(8){r->List(8){c->gems[(r+c)%gems.size]}}
}
private fun containsMatch(b:List<List<String>>):Boolean {
    for(r in 0..7) for(c in 0..7) {
        val g=b[r][c]
        if(c<=5 && b[r][c+1]==g && b[r][c+2]==g) return true
        if(r<=5 && b[r+1][c]==g && b[r+2][c]==g) return true
    }
    return false
}
private fun hasPossibleMove(b:List<List<String>>):Boolean {
    for(r in 0..7) for(c in 0..7) {
        if(c<7) {
            val copy=b.map{it.toMutableList()}.toMutableList()
            val t=copy[r][c];copy[r][c]=copy[r][c+1];copy[r][c+1]=t
            if(containsMatch(copy)) return true
        }
        if(r<7) {
            val copy=b.map{it.toMutableList()}.toMutableList()
            val t=copy[r][c];copy[r][c]=copy[r+1][c];copy[r+1][c]=t
            if(containsMatch(copy)) return true
        }
    }
    return false
}
private fun clearMatches(input:MutableList<MutableList<String>>):Pair<List<List<String>>,Int> {
    val b=input.map{it.toMutableList()}.toMutableList();var total=0;var changed:Boolean
    var cascade=1
    do {
        val remove=mutableSetOf<Pair<Int,Int>>()
        for(r in 0..7)for(c in 0..7) {
            val g=b[r][c]
            if(c<=5&&b[r][c+1]==g&&b[r][c+2]==g){var k=c;while(k<8&&b[r][k]==g){remove.add(r to k);k++}}
            if(r<=5&&b[r+1][c]==g&&b[r+2][c]==g){var k=r;while(k<8&&b[k][c]==g){remove.add(k to c);k++}}
        }
        changed=remove.isNotEmpty()
        if(changed) {
            total+=remove.size*cascade
            cascade++
            for(c in 0..7) {
                val remain=(0..7).map{b[it][c]}.filterIndexed{idx,_->(idx to c) !in remove}
                val fill=List(8-remain.size){gems.random()}+remain
                for(r in 0..7)b[r][c]=fill[r]
            }
        }
    }while(changed)
    if(!hasPossibleMove(b)) {
        val fresh=newBoard()
        for(r in 0..7) for(c in 0..7) b[r][c]=fresh[r][c]
    }
    return b to total
}
*/
