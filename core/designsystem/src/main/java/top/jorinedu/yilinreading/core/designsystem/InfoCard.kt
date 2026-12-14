package top.jorinedu.yilinreading.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 选书页与单元目录共用的信息卡片：
 * 固定高度 + 统一圆角/内边距/间距，保证跨页面一致的对齐与节奏（CARP）。
 *
 * 内容由调用方按顺序填入；把状态/统计类内容放到末尾并用 Spacer(weight(1f))
 * 推到底部，即可形成「身份信息在上、操作状态在下」的亲近分组。
 */
@Composable
fun InfoCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = YilinDimens.CardHeight,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = borderColor?.let { BorderStroke(1.5.dp, it) },
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(YilinDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}
