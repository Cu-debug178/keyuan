package cn.edu.haust.campusassistant.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.core.database.openSnapshots
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.feature.study.StudyRepository

/**
 * Jetpack Glance 1.1 桌面小组件（API 26–37 通用，不含任何 Build.VERSION 判断）：
 * 展示充电桩空闲概览 + 今日正在上/下一节课，点击直接打开主应用。
 */
class CampusGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.IO) {
            val db = openSnapshots(context)
            val prefs = AppPrefs(context).preferences.first()
            CampusWidgetStateBuilder.build(
                stationsJson = db.load("stations"),
                coursesJson = db.load(StudyRepository.KEY_COURSES),
                anchorWeek = prefs.weekAnchorWeek,
                anchorMondayIso = prefs.weekAnchorMonday,
            )
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)

        provideContent {
            WidgetCard(snapshot = snapshot, launchIntent = launchIntent)
        }
    }

    @Composable
    private fun WidgetCard(snapshot: CampusWidgetSnapshot, launchIntent: Intent) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(CCColor.Card))
                .cornerRadius(20.dp)
                .padding(14.dp)
                .clickable(actionStartActivity(launchIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "校园充电",
                        style = TextStyle(
                            color = ColorProvider(CCColor.Grey),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Text(
                        text = snapshot.chargerHeadline,
                        style = TextStyle(
                            color = ColorProvider(
                                if (snapshot.hasFreePorts) CCColor.AvailableText else CCColor.ChargingText,
                            ),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = snapshot.chargerSubtext,
                        style = TextStyle(
                            color = ColorProvider(CCColor.Grey),
                            fontSize = 11.sp,
                        ),
                    )
                }
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = "刷新",
                    modifier = GlanceModifier
                        .background(ColorProvider(CCColor.IrisTint))
                        .cornerRadius(12.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .clickable(actionRunCallback<RefreshCampusWidgetAction>()),
                    style = TextStyle(
                        color = ColorProvider(CCColor.Iris),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }

            Spacer(GlanceModifier.height(10.dp))

            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(CCColor.Ground))
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = snapshot.classTag,
                    style = TextStyle(
                        color = ColorProvider(CCColor.Iris),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = snapshot.classTitle,
                    style = TextStyle(
                        color = ColorProvider(CCColor.Ink),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = snapshot.classMeta,
                    style = TextStyle(
                        color = ColorProvider(CCColor.Grey),
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            runCatching {
                val manager = GlanceAppWidgetManager(context)
                val ids = manager.getGlanceIds(CampusGlanceWidget::class.java)
                val widget = CampusGlanceWidget()
                ids.forEach { widget.update(context, it) }
                AcademicWidgets.refreshAll(context)
            }
        }
    }
}

class RefreshCampusWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        CampusGlanceWidget().update(context, glanceId)
    }
}

class CampusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CampusGlanceWidget()
}
