package top.jorinedu.yilinreading.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import top.jorinedu.yilinreading.core.designsystem.InfoCard
import top.jorinedu.yilinreading.core.designsystem.YilinDimens
import top.jorinedu.yilinreading.core.model.BookUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onUnitClick: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    val title = when (state) {
        is HomeUiState.Ready -> state.book.title
        else -> "单元目录"
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                HomeUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                is HomeUiState.Error -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(YilinDimens.CardGap),
                ) {
                    Text("加载失败：${state.message}", color = MaterialTheme.colorScheme.error)
                    Button(onClick = onRetry) { Text("重试") }
                }

                is HomeUiState.Ready -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        horizontal = YilinDimens.PagePadding,
                        vertical = YilinDimens.PagePadding,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(YilinDimens.CardGap),
                    verticalArrangement = Arrangement.spacedBy(YilinDimens.CardGap),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.units, key = { it.no }) { unit ->
                        UnitCard(unit = unit, onClick = { onUnitClick(unit.no) })
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitCard(unit: BookUnit, onClick: () -> Unit) {
    InfoCard(onClick = onClick, borderColor = MaterialTheme.colorScheme.primary) {
        Text(
            text = "Unit ${unit.no}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = unit.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (unit.titleCn.isNotBlank()) {
            Text(
                text = unit.titleCn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "${unit.parts.size} 个板块 · ${unit.words.size} 个生词",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
