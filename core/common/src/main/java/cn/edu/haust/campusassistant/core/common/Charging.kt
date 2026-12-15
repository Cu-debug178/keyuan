package cn.edu.haust.campusassistant.core.common

import kotlin.math.*
fun portLabel(id:String) = id
fun elapsedCopy(minutes:Int) = "已充 "+minutes/60+" 小时 "+minutes%60+" 分钟（预计最多充 12 小时）"
fun distanceMeters(lat:Double,lon:Double,targetLat:Double,targetLon:Double):Double {
    fun rad(d: Double)=Math.toRadians(d)
    val a = sin(rad(targetLat-lat)/2).pow(2)+cos(rad(lat))*cos(rad(targetLat))*sin(rad(targetLon-lon)/2).pow(2)
    return 12742000*asin(sqrt(a.coerceIn(0.0,1.0)))
}
