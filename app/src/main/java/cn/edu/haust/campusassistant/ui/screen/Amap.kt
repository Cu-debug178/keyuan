package cn.edu.haust.campusassistant.ui.screen

import android.content.*
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import cn.edu.haust.campusassistant.*
import cn.edu.haust.campusassistant.core.model.*
import cn.edu.haust.campusassistant.core.common.*
import cn.edu.haust.campusassistant.core.design.token.*
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.*
import com.amap.api.maps.model.*

val amapRenderer:CampusMapRenderer = object:CampusMapRenderer {
    @Composable override fun Render(sites:List<Station>,selected:String?,onSelect:(String)->Unit,fail:()->Unit,campusId:String) {
        val context=LocalContext.current
        val owner=LocalLifecycleOwner.current
        var loaded by remember { mutableStateOf(false) }
        // 高德相机：开元 / 西苑各自的校区中心与缩放（`CampusGeoBounds.of`）
        val geo = cn.edu.haust.campusassistant.ui.screen.home.CampusGeoBounds.of(campusId)
        val view=remember {
            runCatching {
                MapsInitializer.updatePrivacyShow(context,true,true)
                MapsInitializer.updatePrivacyAgree(context,true)
                TextureMapView(context).apply {
                    onCreate(null)
                    map.moveCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(geo.centerLat, geo.centerLng),
                            if (campusId == "xiyuan") 16.4f else 15f,
                        ),
                    )
                    map.setOnMapLoadedListener { loaded=true }
                    map.setOnMarkerClickListener { onSelect(it.snippet); true }
                    if(context.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==0) map.isMyLocationEnabled=true
                }
            }.getOrNull()
        }
        LaunchedEffect(view) { if(view!=null) delay(9000); if(!loaded) fail() }
        if(view==null) return
        DisposableEffect(owner,view) {
            val observer=LifecycleEventObserver { _,e ->
                when(e) {
                    Lifecycle.Event.ON_RESUME->view.onResume()
                    Lifecycle.Event.ON_PAUSE->view.onPause()
                    else->Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer); view.onPause(); view.onDestroy() }
        }
        AndroidView(factory={view},modifier=Modifier.fillMaxSize())
        LaunchedEffect(view,sites,selected) {
            view.map.clear()
            sites.forEach { s ->
                val pos=LatLng(s.latitude!!,s.longitude!!)
                val marker=view.map.addMarker(MarkerOptions().position(pos).title(s.name+" · 空闲 "+s.freePorts).snippet(s.key))
                if(s.key==selected) marker?.showInfoWindow()
            }
        }
    }
}
