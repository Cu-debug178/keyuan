package cn.edu.haust.campusassistant.ui.screen

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.DormPowerRepository
import cn.edu.haust.campusassistant.PowerRoom
import cn.edu.haust.campusassistant.PowerLoginRequired
import cn.edu.haust.campusassistant.RoomOption

internal fun openCampusCompanion(context: Context) {
    val open = context.packageManager.getLaunchIntentForPackage("com.lantu.MobileCampus.haust")
    if (open == null) Toast.makeText(context, "未检测到「我i科大」，请先安装后重试", Toast.LENGTH_SHORT).show()
    else runCatching { context.startActivity(open) }
}

@Composable
internal fun AirconServiceDialog(close: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest = close, title = { Text("空调电费") },
        text = { Text("请在「我i科大」查看宿舍空调剩余电量或充值。") },
        confirmButton = { Button({ openCampusCompanion(context) }) { Text("打开「我i科大」") } },
        dismissButton = { TextButton(close) { Text("关闭") } })
}

private data class BindingOptions(
    val items: List<RoomOption> = emptyList(),
    val busy: Boolean = true,
    val auth: Boolean = false,
    val error: String? = null,
)

@Composable
fun DormBindingDialog(repository: DormPowerRepository, loginEpoch: Int, onLogin: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by repository.state.collectAsState()
    var area by remember { mutableStateOf(current.room?.area) }
    var building by remember { mutableStateOf(current.room?.building) }
    var room by remember { mutableStateOf(current.room?.room) }
    var revision by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveIssue by remember { mutableStateOf("") }
    suspend fun fetch(key: String, a: String = "-1", b: String = "-1"): BindingOptions =
        try { BindingOptions(repository.list(key, a, b), busy = false) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) { BindingOptions(busy = false, auth = e is PowerLoginRequired, error = e.message) }

    val areas by produceState(BindingOptions(), revision, loginEpoch) { value = fetch("area") }
    val buildings by produceState(BindingOptions(), Triple(revision, loginEpoch, area?.id)) {
        val selected = area
        value = if (selected == null) BindingOptions(busy = false) else fetch("build", selected.id)
    }
    val rooms by produceState(BindingOptions(), listOf(revision, loginEpoch, area?.id, building?.id)) {
        val selectedArea = area
        val selectedBuilding = building
        value = if (selectedArea == null || selectedBuilding == null) BindingOptions(busy = false)
            else fetch("room", selectedArea.id, selectedBuilding.id)
    }
    val problem = listOf(areas, buildings, rooms).firstOrNull { it.error != null }
    val auth = problem?.auth == true || current.authNeeded
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (current.room == null) "绑定宿舍电费房间" else "更改宿舍电费房间") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoomPicker("校区／园区", areas, area) { area = it; building = null; room = null }
                RoomPicker("楼栋", buildings, building) { building = it; room = null }
                RoomPicker("房间", rooms, room) { room = it }
                problem?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (auth) TextButton(onLogin) { Text("登录统一支付平台") }
                else if (problem != null) TextButton({ revision++ }) { Text("重试") }
                if (saveIssue.isNotBlank()) Text(saveIssue, color = MaterialTheme.colorScheme.error)
                current.room?.let {
                    Text("当前绑定 " + it.label)
                    Row {
                        TextButton({ scope.launch { repository.refresh() } }) { Text("刷新电量") }
                        TextButton({ scope.launch { repository.unlink(); area = null; building = null; room = null } }) { Text("解除绑定") }
                    }
                }
                TextButton({ openCampusCompanion(context) }) { Text("打开「我i科大」充值宿舍电费") }
            }
        },
        confirmButton = {
            Button({
                val selected = PowerRoom(area ?: return@Button, building ?: return@Button, room ?: return@Button)
                scope.launch {
                    saving = true
                    try { repository.bind(selected); onDismiss() }
                    catch (_: Exception) { saveIssue = "宿舍未保存，请重试。" }
                    finally { saving = false }
                }
            }, enabled = !saving && area != null && building != null && room != null) { Text(if (saving) "保存中…" else "保存绑定") }
        },
        dismissButton = { TextButton(onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RoomPicker(label: String, options: BindingOptions, picked: RoomOption?, select: (RoomOption) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton({ open = true }, Modifier.fillMaxWidth(), enabled = options.items.isNotEmpty()) {
                Text(picked?.name ?: if (options.busy) "正在加载…" else "选择" + label)
            }
            DropdownMenu(open, { open = false }, Modifier.heightIn(max = 260.dp)) {
                options.items.forEach { option ->
                    DropdownMenuItem(text = { Text(option.name) }, onClick = { select(option); open = false })
                }
            }
        }
    }
}
