package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.feature.hekehui.HekehuiDocWebDialog
import cn.edu.haust.campusassistant.feature.hekehui.HekehuiHub
import cn.edu.haust.campusassistant.feature.hekehui.HekehuiRepository
import cn.edu.haust.campusassistant.util.ExternalLinks

/**
 * v0.3.5「资料」tab —— 对齐参考端 `App.tsx:2521-2533`：
 * `PageHeader(资料 / 河科汇 · 9 大学科资料库、AI 专区与 GPA 计算)` + `HekehuiHub`。
 *
 * 负责把应用层能力注入 `HekehuiHub`：
 * - `onOpenExternal` → [ExternalLinks.open]（白名单校验）；
 * - `onOpenInApp` → [HekehuiDocWebDialog]；
 * - `onToast` → 外层 Snackbar banner；
 * - `onTrack` → 批次 6 接 DAU（当前空实现）。
 */
@Composable
fun HekehuiResourcesScreen(
    repository: HekehuiRepository,
    onToast: (String) -> Unit,
    onTrack: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var docUrl by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var syncing by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            CCPageHeader(
                title = "资料",
                subtitle = "河科汇 · 9 大学科资料库、AI 专区与 GPA 计算",
                onRefresh = { refreshTrigger += 1 },
                refreshBusy = syncing,
            )
            HekehuiHub(
                repository = repository,
                modifier = Modifier.weight(1f).fillMaxSize().padding(top = 4.dp),
                onToast = onToast,
                onOpenExternal = { url -> ExternalLinks.open(context, url) },
                onTrack = onTrack,
                onOpenInApp = { url, title, type -> docUrl = Triple(url, title, type) },
                refreshTrigger = refreshTrigger,
                onSyncingChange = { syncing = it },
            )
        }
    }

    docUrl?.let { (url, title, type) ->
        HekehuiDocWebDialog(
            url = url,
            title = title,
            fileType = type,
            onDismiss = { docUrl = null },
            onToast = onToast,
        )
    }
}
