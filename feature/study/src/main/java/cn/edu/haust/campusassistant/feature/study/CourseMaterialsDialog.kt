package cn.edu.haust.campusassistant.feature.study

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCShimmerBox
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class MaterialFolder(val id: String, val enc: String, val title: String)

@Composable
internal fun CourseMaterialsDialog(
    course: ChaoxingCourse,
    repository: StudyRepository,
    onLogin: () -> Unit,
    onOpenOfficialPage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    var folders by remember(course) { mutableStateOf(listOf(MaterialFolder("", "", course.courseName))) }
    val folder = folders.last()
    var revision by remember { mutableIntStateOf(0) }
    var result by remember(folder, revision) { mutableStateOf<ChaoxingCourseMaterialsResult?>(null) }
    var downloading by remember { mutableStateOf("") }
    var queued by remember { mutableStateOf<ChaoxingCourseMaterialItem?>(null) }
    fun download(item: ChaoxingCourseMaterialItem) {
        if (downloading.isNotBlank()) return
        downloading = item.dataId
        scope.launch {
            try {
                val saved = repository.downloadCourseMaterial(context, course, item)
                haptics.success()
                Toast.makeText(context, "已保存 " + saved.fileName, Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                haptics.error()
                Toast.makeText(context, "保存失败，请检查网络与存储权限", Toast.LENGTH_SHORT).show()
            } finally {
                downloading = ""
            }
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val item = queued
        queued = null
        if (granted && item != null) download(item)
    }
    fun back() {
        haptics.light()
        if (folders.size > 1) folders = folders.dropLast(1) else onDismiss()
    }

    LaunchedEffect(folder, revision) { result = repository.courseMaterials(course, folder.id, folder.enc) }

    CCModal(
        title = folder.title,
        subtitle = if (folders.size > 1) "${course.courseName} · 课程资料" else "课程资料与课件下载",
        onClose = ::back,
        maxHeightFraction = 0.88f,
        headerExtra = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (folders.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCThemeColor.chip)
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) { back() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("上级", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(CCThemeColor.irisTint)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            revision++
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("刷新", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CCThemeColor.iris)
                }
            }
        },
    ) { _ ->
        BackHandler(folders.size > 1, ::back)

        // 面包屑导航（进入子目录时显示，支持逐层跳回）
        if (folders.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                folders.forEachIndexed { idx, node ->
                    val current = idx == folders.lastIndex
                    if (idx > 0) {
                        Text("›", fontSize = 12.sp, color = grey, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (current) CCThemeColor.irisTint else CCThemeColor.chip)
                            .clickablePressable(enabled = !current, targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                haptics.light()
                                folders = folders.take(idx + 1)
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = node.title,
                            fontSize = 11.5.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                            color = if (current) CCThemeColor.iris else grey,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val data = result
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 180.dp, max = 460.dp),
        ) {
            when {
                data == null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(4) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CCThemeColor.chip)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CCShimmerBox(modifier = Modifier.size(width = 38.dp, height = 26.dp), shape = RoundedCornerShape(8.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    CCShimmerBox(modifier = Modifier.fillMaxWidth(0.72f).height(14.dp))
                                    CCShimmerBox(modifier = Modifier.fillMaxWidth(0.42f).height(10.dp))
                                }
                            }
                        }
                    }
                }
                data.authRequired -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CCThemeColor.chip)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("学习通登录已过期", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink)
                        Text("重新登录学习通账号后可查看并下载课程资料。", fontSize = 12.5.sp, color = grey)
                        CCPrimaryButton(
                            text = "登录后查看",
                            fullWidth = false,
                            onClick = {
                                haptics.light()
                                onLogin()
                            },
                        )
                    }
                }
                data.error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CCThemeColor.faultBg)
                            .padding(14.dp),
                    ) {
                        Text(data.error, fontSize = 13.sp, color = CCThemeColor.faultText)
                    }
                }
                data.items.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(CCIcons.Folder, contentDescription = null, tint = grey, modifier = Modifier.size(30.dp))
                        Text("这个文件夹暂无资料", fontSize = 13.5.sp, color = grey)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(data.items, key = { it.kind + ":" + it.dataId }) { item ->
                            val isFolder = item.kind == "folder"
                            val isDownloading = downloading == item.dataId
                            val badgeBg = if (isFolder) {
                                if (dark) Color(0x2BF59E0B) else Color(0x24F59E0B)
                            } else {
                                CCThemeColor.irisTint
                            }
                            val badgeFg = if (isFolder) {
                                if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
                            } else {
                                CCThemeColor.iris
                            }
                            val badgeText = if (isFolder) {
                                "DIR"
                            } else {
                                item.ext.trim().removePrefix(".").uppercase().ifBlank { "FILE" }.take(4)
                            }
                            val subText = if (isFolder) {
                                "文件夹 · 点击打开"
                            } else {
                                listOf(item.ext, item.sizeText, item.dateText).filter(String::isNotBlank).joinToString(" · ")
                                    .ifBlank { "课程文件" }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CCThemeColor.chip)
                                    .border(1.dp, CCThemeColor.hairline, RoundedCornerShape(14.dp))
                                    .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                                        haptics.light()
                                        if (isFolder) {
                                            folders = folders + MaterialFolder(item.dataId, item.folderEnc, item.name)
                                        } else if (item.previewUrl.isNotEmpty()) {
                                            onOpenOfficialPage(item.previewUrl)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 38.dp, height = 26.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isFolder) {
                                        Icon(CCIcons.Folder, contentDescription = null, tint = badgeFg, modifier = Modifier.size(15.dp))
                                    } else {
                                        Text(
                                            text = badgeText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subText,
                                        fontSize = 11.5.sp,
                                        color = grey,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isFolder) {
                                    Icon(CCIcons.Arrow, contentDescription = null, tint = grey.copy(alpha = 0.65f), modifier = Modifier.size(14.dp))
                                } else {
                                    val btnEnabled = downloading.isBlank()
                                    val pillShape = RoundedCornerShape(CCRadius.Full)
                                    Box(
                                        modifier = Modifier
                                            .clip(pillShape)
                                            .background(if (isDownloading) CCThemeColor.iris else CCThemeColor.irisTint, pillShape)
                                            .border(1.dp, CCThemeColor.iris.copy(alpha = 0.25f), pillShape)
                                            .clickablePressable(enabled = btnEnabled, targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                                haptics.light()
                                                if (CampusMedia.needsWritePermission(context)) {
                                                    queued = item
                                                    permissions.launch(CampusMedia.LEGACY_STORAGE_PERMISSION)
                                                } else {
                                                    download(item)
                                                }
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = if (isDownloading) "保存中…" else "下载",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDownloading) {
                                                if (dark) CCDarkColor.BrandInk else Color.White
                                            } else {
                                                CCThemeColor.iris
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        CCSecondaryButton(
            text = "在学习通打开",
            onClick = {
                haptics.light()
                onOpenOfficialPage(ChaoxingParser.courseMaterialsUrl(course, folder.id, folder.enc))
            },
        )
    }
}
