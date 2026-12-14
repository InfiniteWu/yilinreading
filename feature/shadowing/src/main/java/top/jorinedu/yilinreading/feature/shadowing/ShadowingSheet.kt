package top.jorinedu.yilinreading.feature.shadowing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jorinedu.yilinreading.core.designsystem.YilinDimens
import top.jorinedu.yilinreading.core.model.ScoreResult
import top.jorinedu.yilinreading.core.model.ScoreWord

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShadowingSheet(
    state: ShadowingUiState,
    onClose: () -> Unit,
    onToggleRecord: () -> Unit,
    onPlayOriginal: () -> Unit,
    onPlayMine: () -> Unit,
    onCompare: () -> Unit,
    onScore: () -> Unit,
) {
    if (!state.visible) return

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YilinDimens.PagePadding)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("跟读", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("收起") }
            }
            // 当前句的学习内容成组（亲近原则）：句子与音素条放在同一容器里。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.lineText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                PhonemeStrip(state.phonemes)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPlayOriginal,
                    enabled = state.playing == ShadowingPlayback.None && !state.isRecording,
                ) { Text("原音") }
                Button(
                    onClick = onToggleRecord,
                    enabled = state.playing == ShadowingPlayback.None,
                ) { Text(if (state.isRecording) "停止" else "录音") }
                OutlinedButton(
                    onClick = onPlayMine,
                    enabled = state.hasRecording && state.playing == ShadowingPlayback.None && !state.isRecording,
                ) { Text("我的") }
                OutlinedButton(
                    onClick = onCompare,
                    enabled = state.hasRecording && state.playing == ShadowingPlayback.None && !state.isRecording,
                ) { Text("对比") }
            }

            if (state.isRecording) {
                LinearProgressIndicator(
                    progress = { state.amplitude.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = onScore,
                enabled = state.hasRecording && !state.scoring && !state.isRecording,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.scoring) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (state.scoring) "评测中…" else "AI 智能分析")
            }

            state.score?.let { ScoreResultView(it) }
        }
    }
}

/**
 * 跟读面板的音素条，对齐网页版 `.sp-standard`：浅绿底容器、按词分组的半透明 chip、
 * 词间 `·` 分隔。音素数组中的 "|" 只是词边界，不参与渲染。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhonemeStrip(phonemes: List<String>) {
    val groups = remember(phonemes) { PhonemeGroups.split(phonemes) }
    val stripBackground = Color(0xFFC8E6D9)
    if (groups.isEmpty()) {
        Text(
            text = "（本句暂无音素表）",
            fontSize = 13.sp,
            color = Color(0xFF676D70),
            modifier = Modifier
                .fillMaxWidth()
                .background(stripBackground, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
        )
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(stripBackground, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            groups.forEachIndexed { index, group ->
                if (index > 0) {
                    Text(
                        text = "·",
                        fontSize = 12.sp,
                        color = Color(0xFF6F8F84),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    group.forEach { phone ->
                        Text(
                            text = phone,
                            fontFamily = FontFamily.Serif,
                            fontSize = 16.sp,
                            letterSpacing = 0.5.sp,
                            color = Color(0xFF221F1B),
                            modifier = Modifier.padding(horizontal = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreResultView(result: ScoreResult) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = result.total.toInt().toString(),
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(6.dp))
            Text("分", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        result.accuracy?.let { DimRow("发音", it) }
        result.fluency?.let { DimRow("流利度", it) }
        result.integrity?.let { DimRow("完整度", it) }
        result.rhythm?.let { DimRow("节奏", it) }

        if (result.words.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                result.words.forEach { word -> WordChip(word) }
            }
        }

        if (result.liaison.isNotEmpty()) {
            Text(
                text = "连读：${result.liaison.take(6).joinToString("  ")}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (result.plosion.isNotEmpty()) {
            Text(
                text = "爆破：${result.plosion.take(6).joinToString("  ")}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = adviceText(result),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DimRow(label: String, value: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, modifier = Modifier.size(width = 56.dp, height = 18.dp))
        LinearProgressIndicator(
            progress = { (value / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.weight(1f).height(6.dp),
        )
        Spacer(Modifier.size(8.dp))
        Text(value.toInt().toString(), fontSize = 12.sp)
    }
}

@Composable
private fun WordChip(word: ScoreWord) {
    val score = word.score
    val color = when {
        score == null -> MaterialTheme.colorScheme.surfaceVariant
        score >= 80.0 -> Color(0xFF2F7D6E).copy(alpha = 0.18f)
        score >= 60.0 -> Color(0xFFB4553F).copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val textColor = when {
        score == null -> MaterialTheme.colorScheme.onSurfaceVariant
        score >= 60.0 -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.error
    }
    Text(
        text = if (score == null) word.text else "${word.text} ${score.toInt()}",
        fontSize = 12.sp,
        color = textColor,
        modifier = Modifier
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .background(color)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}
