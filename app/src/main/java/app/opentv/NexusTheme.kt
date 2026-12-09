package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Nexus Play — tokens visuais premium (esboço aprovado, branch layout/premium-v3).
 *
 * Antes cada tela Nexus definia o seu próprio dourado local (0xFFE5C465) e o tema
 * base do OpenTV era azul (0xFF7C93FF). Estes tokens são a única fonte de verdade
 * do visual Nexus: preto + dourado, superfícies arredondadas, pílulas douradas.
 * Só aparência — nenhuma lógica, dado ou fluxo muda aqui.
 */
object NexusTheme {
    val Gold = Color(0xFFE5C465)
    val GoldLight = Color(0xFFF6CD6B)
    val GoldDeep = Color(0xFFC98F1F)
    val GoldGradient = Brush.horizontalGradient(listOf(GoldLight, Gold))
    val GoldSoft = Color(0xFFE5C465).copy(alpha = 0.13f)
    val Background = Color(0xFF050506)
    val Surface = Color(0xFF121214)
    val Surface2 = Color(0xFF1A1A1E)
    val Surface3 = Color(0xFF232329)
    val Panel = Color(0xFF171717)
    val Panel2 = Color(0xFF151515)
    val Text = Color(0xFFF7F5F0)
    val Muted = Color(0xFFA9A69E)
    val Faint = Color(0xFF74726C)
    val Line = Color.White.copy(alpha = 0.08f)
    val LineStrong = Color.White.copy(alpha = 0.16f)
    val SelectedBg = Color(0xFF332A16)
    val CardBg = Color(0xFF202020)
    val LogoBg = Color(0xFF1E1E22) // fundo escuro atrás dos logos (nunca branco)
}

private val PillShape = RoundedCornerShape(999.dp)
private val CardShape = RoundedCornerShape(14.dp)

/** Pílula dourada principal do esboço: "Assistir", "2 telas", etc. */
@Composable
fun NexusGoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier.height(46.dp)
            .clip(PillShape)
            .background(if (enabled) Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold)) else Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF3A3A3A))))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leading?.invoke()
            Text(text, color = if (enabled) Color(0xFF1A1305) else Color.Gray, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
    }
}

/** Botão fantasma do esboço: "Minha Lista", "Replay" — borda clara, texto branco. */
@Composable
fun NexusGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    circular: Boolean = false,
) {
    if (circular) {
        OutlinedButton(
            onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp),
            shape = RoundedCornerShape(50), contentPadding = PaddingValues(0.dp),
            border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) { Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
    } else {
        OutlinedButton(
            onClick = onClick, enabled = enabled, modifier = modifier.height(46.dp),
            shape = PillShape, contentPadding = PaddingValues(horizontal = 24.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
    }
}

/** Título de fileira do esboço: texto forte + "›" dourado + "Ver todos ›" à direita. */
@Composable
fun NexusSectionHeader(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = NexusTheme.Text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp)
        Text(" ›", color = NexusTheme.Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        if (onSeeAll != null) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSeeAll, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("Ver todos  ›", color = NexusTheme.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Estado vazio de uma fileira: a seção continua visível, com convite para agir. */
@Composable
fun NexusEmptyRail(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(NexusTheme.Surface)
            .border(1.dp, NexusTheme.Line, CardShape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(message, color = NexusTheme.Muted, fontSize = 14.sp)
        OutlinedButton(onClick = onAction, shape = PillShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NexusTheme.Gold)) {
            Text(actionLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

/** Barra fina de retomada. O histórico guarda só positionMs (sem duração), por isso
 *  a barra marca o tempo já assistido (até 60 min = cheia) e o texto mostra o tempo
 *  exato — não é uma porcentagem real de progresso. */
@Composable
fun NexusResumeBar(positionMs: Long, modifier: Modifier = Modifier) {
    val fraction = (positionMs.toFloat() / (60 * 60 * 1000f)).coerceIn(0.04f, 1f)
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(99.dp))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold)), RoundedCornerShape(99.dp)))
    }
}

fun formatElapsed(positionMs: Long): String {
    val totalSeconds = (positionMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) "%dh%02d".format(minutes / 60, minutes % 60)
    else "%d:%02d".format(minutes, seconds)
}

/** Capa 2:3 do esboço: cantos 12dp, borda dourada quando selecionada, botão "+" no canto. */
@Composable
fun NexusPosterCard(
    item: NexusCatalog.Item,
    onOpen: (NexusCatalog.Item) -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: ((NexusCatalog.Item) -> Unit)? = null,
    selected: Boolean = false,
    showTitle: Boolean = true,
) {
    Column(modifier.clickable { onOpen(item) }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp)).background(NexusTheme.CardBg)
                .then(if (selected) Modifier.border(2.dp, NexusTheme.Gold, RoundedCornerShape(12.dp)) else Modifier.border(1.dp, NexusTheme.Line, RoundedCornerShape(12.dp))),
        ) {
            AsyncImage(model = item.logoUrl, contentDescription = homeTitle(item),
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), startY = 300f)))
            Text(
                homeTitle(item).uppercase(), color = Color.White, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, lineHeight = 15.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
            if (onToggleFavorite != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isFavorite) Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold)) else Brush.linearGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.45f))))
                        .clickable { onToggleFavorite(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (isFavorite) "✓" else "+", color = if (isFavorite) Color(0xFF1A1305) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (showTitle) {
            Text(homeTitle(item), color = NexusTheme.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

/** Cartão horizontal "Continue assistindo" do esboço: capa, título, tempo assistido,
 *  botão de play e barra de retomada. */
@Composable
fun NexusContinueCard(
    item: NexusCatalog.Item,
    positionMs: Long,
    subtitle: String,
    onOpen: (NexusCatalog.Item) -> Unit,
    modifier: Modifier = Modifier,
    thumbHeight: Dp = 104.dp,
) {
    Box(
        modifier.fillMaxWidth().clip(CardShape).background(NexusTheme.Surface)
            .border(1.dp, NexusTheme.Line, CardShape).clickable { onOpen(item) },
    ) {
        Row(Modifier.fillMaxWidth().padding(end = 52.dp)) {
            Box(Modifier.width(110.dp).height(thumbHeight).background(NexusTheme.CardBg)) {
                // Fit sobre fundo escuro: o logo/capa aparece inteiro, sem o
                // fundo branco da imagem tomando o cartão inteiro.
                AsyncImage(model = item.logoUrl, contentDescription = homeTitle(item),
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(homeTitle(item), color = NexusTheme.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = NexusTheme.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Assistido ${formatElapsed(positionMs)} • Retomar", color = NexusTheme.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(34.dp)
                .clip(RoundedCornerShape(50)).border(1.6.dp, NexusTheme.Gold.copy(alpha = 0.75f), RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, "Continuar assistindo", tint = NexusTheme.Gold, modifier = Modifier.size(18.dp))
        }
        NexusResumeBar(positionMs, Modifier.align(Alignment.BottomStart))
    }
}

/** Navegação superior em pílulas do esboço (horizontal): só uma aba ativa, dourada. */
@Composable
fun NexusTopNav(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // LazyRow: se não couber na largura, rola — nenhuma pílula fica cortada ao meio.
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items(tabs.size) { index ->
            val name = tabs[index]
            val active = selected == index
            Box(
                Modifier.clip(PillShape)
                    .then(if (active) Modifier.background(Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold))) else Modifier)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(name, color = if (active) Color(0xFF171106) else Color(0xFFD9D6CF),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Navegação inferior do esboço (vertical): ícones + rótulos, aba ativa dourada. */
@Composable
fun NexusBottomNav(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = listOf(Icons.Filled.Home, Icons.Filled.LiveTv, Icons.Filled.Movie, Icons.Filled.VideoLibrary, Icons.Filled.DateRange, Icons.Filled.Settings)
    Row(
        modifier.fillMaxWidth().background(Color(0xFF08080A).copy(alpha = 0.96f)).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEachIndexed { index, name ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onSelect(index) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(icons[index], name, tint = if (selected == index) NexusTheme.Gold else Color(0xFF8F8C85), modifier = Modifier.size(22.dp))
                Text(name, color = if (selected == index) NexusTheme.Gold else Color(0xFF8F8C85), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
