package cn.edu.haust.campusassistant.feature.study

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.capability.CampusMedia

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
                Toast.makeText(context, "已保存 " + saved.fileName, Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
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
    fun back() { if (folders.size > 1) folders = folders.dropLast(1) else onDismiss() }

    LaunchedEffect(folder, revision) { result = repository.courseMaterials(course, folder.id, folder.enc) }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(folders.size > 1, ::back)
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(::back) { Text(if (folders.size > 1) "返回" else "关闭") }
                    Text(folder.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    TextButton({ revision++ }) { Text("刷新") }
                }
                val data = result
                when {
                    data == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    data.authRequired -> Button(onLogin) { Text("登录后查看") }
                    data.error != null -> Text(data.error, Modifier.padding(12.dp))
                    data.items.isEmpty() -> Text("这个文件夹暂无资料", Modifier.padding(12.dp))
                    else -> LazyColumn(Modifier.weight(1f)) {
                        items(data.items, key = { it.kind + ":" + it.dataId }) { item ->
                            ListItem(
                                headlineContent = { Text(item.name) },
                                supportingContent = { Text(if (item.kind == "folder") "文件夹"
                                    else listOf(item.ext, item.sizeText, item.dateText).filter(String::isNotBlank).joinToString(" · ")) },
                                trailingContent = {
                                    if (item.kind == "folder") Text("›")
                                    else TextButton({
                                        if (CampusMedia.needsWritePermission(context)) {
                                            queued = item
                                            permissions.launch(CampusMedia.LEGACY_STORAGE_PERMISSION)
                                        } else download(item)
                                    }, enabled = downloading.isBlank()) {
                                        Text(if (downloading == item.dataId) "保存中…" else "下载")
                                    }
                                },
                                modifier = Modifier.clickable {
                                    if (item.kind == "folder") folders = folders + MaterialFolder(item.dataId, item.folderEnc, item.name)
                                    else if (item.previewUrl.isNotEmpty()) onOpenOfficialPage(item.previewUrl)
                                },
                            )
                        }
                    }
                }
                TextButton({ onOpenOfficialPage(ChaoxingParser.courseMaterialsUrl(course, folder.id, folder.enc)) }) {
                    Text("在学习通打开")
                }
            }
        }
    }
}
