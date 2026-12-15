package cn.edu.haust.campusassistant.core.common

import org.junit.Test
import org.junit.Assert.*
class MapFallbackTest {
    @Test fun selectionAndFilterSurvive() {
        val state=MapSelection(true,"cdz|乾园7号楼|",true)
        val vector=state.copy(amap=false)
        assertEquals(vector,state.resolve(false,true,false))
        assertEquals(vector,state.resolve(true,false,false))
        assertEquals(vector,state.resolve(true,true,true))
        assertEquals(state,state.resolve(true,true,false))
    }
    @Test fun qianyuan7() {
        val (x,y)=campusPoint(112.42862,34.601672)
        val metres=distanceMeters(y,x,34.60237,112.421984)
        assertTrue("offset=$metres",metres < 100)
    }
}
