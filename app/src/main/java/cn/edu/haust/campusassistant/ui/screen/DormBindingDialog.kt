package cn.edu.haust.campusassistant.ui.screen

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.AirconAuthRequired
import cn.edu.haust.campusassistant.AirconElectricityRepository
import cn.edu.haust.campusassistant.AirconRoom
import cn.edu.haust.campusassistant.DormPowerRepository
import cn.edu.haust.campusassistant.PowerLoginRequired
import cn.edu.haust.campusassistant.PowerRoom
import cn.edu.haust.campusassistant.RoomOption
import cn.edu.haust.campusassistant.core.design.component.CCDialog
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun openCampusCompanion(context: Context) {
    val open = context.packageManager.getLaunchIntentForPackage("com.lantu.MobileCampus.haust")
    if (open == null) Toast.makeText(context, "未检测到「我i科大」，请先安装后重试", Toast.LENGTH_SHORT).show()
    else runCatching { context.startActivity(open) }
}

@Composable
internal fun AirconBindingDialog(
    repository: AirconElectricityRepository,
    loginEpoch: Int,
    onLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val scope = rememberCoroutineScope()
    val current by repository.state.collectAsState()
    val area = remember(current.room) { RoomOption(current.room?.areaId ?: "1", current.room?.campus ?: "河南科技大学") }
    var building by remember(current.room) {
        mutableStateOf(
            current.room?.takeIf { it.buildId.isNotBlank() }?.let { RoomOption(it.buildId, it.buildName) },
        )
    }
    var level by remember(current.room) {
        mutableStateOf(
            current.room?.takeIf { it.levelId.isNotBlank() }?.let { RoomOption(it.levelId, it.levelId) },
        )
    }
    var room by remember(current.room) {
        mutableStateOf(
            current.room?.takeIf { it.roomVerify.isNotBlank() }?.let { RoomOption(it.roomVerify, it.roomName) },
        )
    }
    var buildingRev by remember { mutableIntStateOf(0) }
    var levelRev by remember { mutableIntStateOf(0) }
    var roomRev by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveIssue by remember { mutableStateOf("") }

    suspend fun fetch(stage: String, bId: String = "", lId: String = ""): BindingOptions =
        try { BindingOptions(repository.listRooms(stage, area.id, bId, lId), busy = false) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) { BindingOptions(busy = false, auth = e is AirconAuthRequired, error = e.message) }

    val buildings by key(buildingRev, loginEpoch) {
        produceState(BindingOptions()) { value = fetch("buildings") }
    }
    val selectedBuilding = buildings.items.firstOrNull { it.id == building?.id }
    val levels by key(levelRev, loginEpoch, selectedBuilding?.id) {
        produceState(BindingOptions()) {
            val b = selectedBuilding
            value = if (b == null) BindingOptions(busy = false) else fetch("levels", bId = b.id)
        }
    }
    val selectedLevel = levels.items.firstOrNull { it.id == level?.id }
        ?: levels.items.singleOrNull()
    val rooms by key(roomRev, loginEpoch, selectedBuilding?.id, selectedLevel?.id) {
        produceState(BindingOptions()) {
            val b = selectedBuilding
            val l = selectedLevel
            value = if (b == null || l == null) BindingOptions(busy = false) else fetch("rooms", bId = b.id, lId = l.id)
        }
    }
    val selectedRoom = rooms.items.firstOrNull { it.id == room?.id }
    val stages = listOf(buildings, levels, rooms)
    val failedStage = stages.indexOfFirst { it.error != null }
    val problem = stages.getOrNull(failedStage)
    val auth = problem?.auth == true || current.authNeeded

    CCModal(
        title = if (current.room == null) "绑定宿舍" else "更改绑定宿舍",
        subtitle = "仅用于查询空调剩余电量；绑定后可在首页查看",
        onClose = onDismiss,
    ) { requestDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // DormBinding.tsx:70-78：空调专用电表说明条。
            Text(
                "空调专用电表：仅管宿舍空调供电，与日常照明/插座电表分开计费、需分别绑定。",
                color = grey,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            RoomPicker(
                label = "校区／园区",
                options = BindingOptions(listOf(area), busy = false),
                picked = area,
                enabled = false,
                select = {},
            )
            RoomPicker("楼栋", buildings, selectedBuilding) { building = it; level = null; room = null }
            RoomPicker(
                label = "楼层",
                options = levels,
                picked = selectedLevel,
                enabled = !saving && levels.items.size > 1,
            ) { level = it; room = null }
            RoomPicker("房间", rooms, selectedRoom) { room = it }
            problem?.error?.let {
                Text(it, color = CCColor.HueRose, fontSize = 12.5.sp)
            }
            if (auth) {
                CCGlassButton(
                    onClick = { onLogin() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Sm,
                    text = "登录教务并保存密码",
                    block = true,
                )
            }
            if (problem != null) {
                CCGlassButton(
                    onClick = {
                        when (failedStage) {
                            0 -> buildingRev++
                            1 -> levelRev++
                            2 -> roomRev++
                        }
                    },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Sm,
                    text = "重新加载",
                    block = true,
                )
            }
            if (saveIssue.isNotBlank()) {
                Text(saveIssue, color = CCColor.HueRose, fontSize = 12.5.sp)
            }
            current.room?.let { bound ->
                Text("当前绑定：${bound.roomName.ifBlank { bound.label }}", color = grey, fontSize = 12.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CCGlassButton(
                        onClick = { scope.launch { repository.refresh() } },
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Sm,
                        text = "刷新电量",
                        modifier = Modifier.weight(1f),
                    )
                    CCGlassButton(
                        onClick = {
                            scope.launch {
                                repository.unlink()
                                building = null; level = null; room = null
                            }
                        },
                        variant = CCGlassVariant.Danger,
                        size = CCGlassSize.Sm,
                        text = "解除绑定",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            CCGlassButton(
                onClick = { openCampusCompanion(context) },
                variant = CCGlassVariant.Clear,
                size = CCGlassSize.Sm,
                text = "打开「我i科大」充值电费",
                block = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    text = "取消",
                    modifier = Modifier.weight(1f),
                )
                CCGlassButton(
                    onClick = {
                        val b = selectedBuilding ?: return@CCGlassButton
                        val l = selectedLevel ?: return@CCGlassButton
                        val r = selectedRoom ?: return@CCGlassButton
                        val nextRoom = AirconRoom(
                            campus = area.name,
                            areaId = area.id,
                            buildId = b.id,
                            buildName = b.name,
                            levelId = l.id,
                            roomVerify = r.id,
                            roomName = r.name,
                        )
                        scope.launch {
                            saving = true
                            saveIssue = ""
                            try {
                                repository.bind(nextRoom)
                                requestDismiss()
                            } catch (_: Exception) {
                                saveIssue = "宿舍未保存，请重试。"
                            } finally {
                                saving = false
                            }
                        }
                    },
                    variant = CCGlassVariant.Primary,
                    size = CCGlassSize.Md,
                    text = if (saving) "保存中…" else "保存宿舍",
                    pending = saving,
                    enabled = !saving && !buildings.busy && !levels.busy && !rooms.busy &&
                        selectedBuilding != null && selectedLevel != null && selectedRoom != null,
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@Composable
internal fun AirconServiceDialog(close: () -> Unit) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    CCDialog(onClose = close) { requestDismiss ->
        Text(
            text = "空调电费",
            color = ink,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "请在「我i科大」查看宿舍空调剩余电量或充值。",
            color = grey,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CCGlassButton(
                onClick = { requestDismiss() },
                variant = CCGlassVariant.Secondary,
                size = CCGlassSize.Md,
                text = "关闭",
                modifier = Modifier.weight(1f),
            )
            CCGlassButton(
                onClick = { openCampusCompanion(context) },
                variant = CCGlassVariant.Primary,
                size = CCGlassSize.Md,
                text = "打开「我i科大」",
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

private data class BindingOptions(
    val items: List<RoomOption> = emptyList(),
    val busy: Boolean = true,
    val auth: Boolean = false,
    val error: String? = null,
)

@Composable
fun DormBindingDialog(
    repository: DormPowerRepository,
    loginEpoch: Int,
    onLogin: () -> Unit,
    onDismiss: () -> Unit,
    schoolLoggedIn: Boolean = false,
    onAuthorizeDorm: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val scope = rememberCoroutineScope()
    val current by repository.state.collectAsState()
    var area by remember { mutableStateOf(current.room?.area) }
    var building by remember { mutableStateOf(current.room?.building) }
    var room by remember { mutableStateOf(current.room?.room) }
    var areaRev by remember { mutableIntStateOf(0) }
    var buildingRev by remember { mutableIntStateOf(0) }
    var roomRev by remember { mutableIntStateOf(0) }
    var handledAreaRev by remember { mutableIntStateOf(0) }
    var handledBuildingRev by remember { mutableIntStateOf(0) }
    var handledRoomRev by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var saveIssue by remember { mutableStateOf("") }
    suspend fun fetch(key: String, a: String = "-1", b: String = "-1", force: Boolean): BindingOptions =
        try { BindingOptions(repository.list(key, a, b, force = force), busy = false) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) { BindingOptions(busy = false, auth = e is PowerLoginRequired, error = e.message) }

    val areas by key(areaRev, loginEpoch) {
        produceState(BindingOptions()) {
            val force = areaRev != handledAreaRev
            handledAreaRev = areaRev
            value = fetch("area", force = force)
        }
    }
    val selectedArea = areas.items.firstOrNull { it.id == area?.id }
    val buildings by key(buildingRev, loginEpoch, selectedArea?.id) {
        produceState(BindingOptions()) {
            val force = buildingRev != handledBuildingRev
            handledBuildingRev = buildingRev
            value = if (selectedArea == null) BindingOptions(busy = false)
                else fetch("build", selectedArea.id, force = force)
        }
    }
    val selectedBuilding = buildings.items.firstOrNull { it.id == building?.id }
    val rooms by key(roomRev, loginEpoch, selectedArea?.id, selectedBuilding?.id) {
        produceState(BindingOptions()) {
            val force = roomRev != handledRoomRev
            handledRoomRev = roomRev
            value = if (selectedArea == null || selectedBuilding == null) BindingOptions(busy = false)
                else fetch("room", selectedArea.id, selectedBuilding.id, force)
        }
    }
    val selectedRoom = rooms.items.firstOrNull { it.id == room?.id }
    val stages = listOf(areas, buildings, rooms)
    val failedStage = stages.indexOfFirst { it.error != null }
    val problem = stages.getOrNull(failedStage)
    val auth = problem?.auth == true || current.authNeeded

    CCModal(
        title = if (current.room == null) "绑定宿舍电费房间" else "更改宿舍电费房间",
        subtitle = "仅用于查询照明电费；绑定后可在首页下滑卡片查看",
        onClose = onDismiss,
    ) { requestDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // DormElecBinding.tsx:86-96：照明电表说明条。
            Text(
                "宿舍照明电表：管日常照明与桌边插座用电，与空调专用电表分开计费、需分别绑定。",
                color = grey,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            RoomPicker("园区（乾园 / 西苑 / 嘉园 / 菁园）", areas, selectedArea) { area = it; building = null; room = null }
            RoomPicker("楼栋", buildings, selectedBuilding) { building = it; room = null }
            RoomPicker("房间", rooms, selectedRoom) { room = it }
            problem?.error?.let {
                val authMessage = if (auth && schoolLoggedIn) {
                    "教务已登录，但统一支付平台（宿舍电费）会话未就绪。点击下方完成一次授权即可加载园区。"
                } else it
                Text(authMessage, color = CCColor.HueRose, fontSize = 12.5.sp)
            }
            if (auth) {
                CCGlassButton(
                    onClick = { if (schoolLoggedIn && onAuthorizeDorm != null) onAuthorizeDorm() else onLogin() },
                    variant = if (schoolLoggedIn && onAuthorizeDorm != null) CCGlassVariant.Primary else CCGlassVariant.Secondary,
                    size = CCGlassSize.Sm,
                    text = if (schoolLoggedIn && onAuthorizeDorm != null) "授权支付平台" else "去登录教务",
                    block = true,
                )
            }
            if (problem != null) {
                CCGlassButton(
                    onClick = {
                        when (failedStage) {
                            0 -> areaRev++
                            1 -> buildingRev++
                            2 -> roomRev++
                        }
                    },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Sm,
                    text = "重新加载",
                    block = true,
                )
            }
            if (saveIssue.isNotBlank()) {
                Text(saveIssue, color = CCColor.HueRose, fontSize = 12.5.sp)
            }
            current.room?.let { bound ->
                Text("当前绑定：${bound.label}", color = grey, fontSize = 12.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CCGlassButton(
                        onClick = { repository.refresh() },
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Sm,
                        text = "刷新电量",
                        modifier = Modifier.weight(1f),
                    )
                    CCGlassButton(
                        onClick = {
                            repository.unlink()
                            area = null; building = null; room = null
                        },
                        variant = CCGlassVariant.Danger,
                        size = CCGlassSize.Sm,
                        text = "解除绑定",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            CCGlassButton(
                onClick = { openCampusCompanion(context) },
                variant = CCGlassVariant.Clear,
                size = CCGlassSize.Sm,
                text = "打开「我i科大」充值宿舍电费",
                block = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    text = "取消",
                    modifier = Modifier.weight(1f),
                )
                CCGlassButton(
                    onClick = {
                        val selected = PowerRoom(
                            selectedArea ?: return@CCGlassButton,
                            selectedBuilding ?: return@CCGlassButton,
                            selectedRoom ?: return@CCGlassButton,
                        )
                        scope.launch {
                            saving = true
                            try {
                                repository.bind(selected)
                                requestDismiss()
                            } catch (_: Exception) {
                                saveIssue = "宿舍未保存，请重试。"
                            } finally {
                                saving = false
                            }
                        }
                    },
                    variant = CCGlassVariant.Primary,
                    size = CCGlassSize.Md,
                    text = if (saving) "保存中…" else "保存宿舍",
                    pending = saving,
                    enabled = !saving && stages.none { it.busy } &&
                        selectedArea != null && selectedBuilding != null && selectedRoom != null,
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@Composable
private fun RoomPicker(
    label: String,
    options: BindingOptions,
    picked: RoomOption?,
    enabled: Boolean = options.items.isNotEmpty(),
    select: (RoomOption) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = grey, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Box {
            CCGlassButton(
                onClick = { open = true },
                variant = CCGlassVariant.Secondary,
                size = CCGlassSize.Md,
                block = true,
                enabled = enabled && options.items.isNotEmpty(),
                text = picked?.name ?: if (options.busy) "正在加载…" else "选择$label",
            )
            DropdownMenu(open, { open = false }, Modifier.heightIn(max = 260.dp)) {
                options.items.forEach { option ->
                    DropdownMenuItem(text = { Text(option.name) }, onClick = { select(option); open = false })
                }
            }
        }
    }
}