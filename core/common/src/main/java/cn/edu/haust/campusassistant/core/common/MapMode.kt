package cn.edu.haust.campusassistant.core.common

import kotlin.math.*

data class MapSelection(val amap:Boolean,val selected:String?,val onlyFree:Boolean) {
    fun resolve(key:Boolean,network:Boolean,failed:Boolean)=copy(amap=amap&&key&&network&&!failed)
}

// Kaiyuan GeoJSON is in WGS84. Keep the provider's original GCJ-02 for AMap.
fun campusPoint(lon:Double,lat:Double):Pair<Double,Double> {
    val x=lon-105;val y=lat-35
    fun waves(p:Double,q:Double,a:Double,b:Double)=(a*sin(p*PI)+b*sin(q*PI))*2/3
    val shared=waves(6*x,2*x,20.0,20.0)
    val dy=-100+2*x+3*y+.2*y*y+.1*x*y+.2*sqrt(abs(x))+shared+waves(y,y/3,20.0,40.0)+waves(y/12,y/30,160.0,320.0)
    val dx=300+x+2*y+.1*x*x+.1*x*y+.1*sqrt(abs(x))+shared+waves(x,x/3,20.0,40.0)+waves(x/12,x/30,150.0,300.0)
    val radians=Math.toRadians(lat)
    val e=.006693421622965943
    val m=1-e*sin(radians).pow(2)
    val r=6378245/sqrt(m)
    return lon-Math.toDegrees(dx/r/cos(radians)) to lat-Math.toDegrees(dy*m/r/(1-e))
}
