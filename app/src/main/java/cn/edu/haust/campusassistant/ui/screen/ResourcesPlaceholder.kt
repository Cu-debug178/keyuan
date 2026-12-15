package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * v0.3.5「资料」tab 占位页。
 *
 * 批次 2 先把五栏底栏/路由落稳；批次 3 会用 `:feature:hekehui` 的河科汇资料库
 * （`HekehuiHub`）替换这里。占位只显示标题，不显示假数据。
 */
@Composable
fun ResourcesPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("资料 · 河科汇")
    }
}
