# Release 混淆规则（APP-03：app/build.gradle.kts 的 release.proguardFiles 引用本文件，缺失会导致 assembleRelease 失败）。
# 当前 release 构建 isMinifyEnabled = false，本文件暂为空占位；
# 将来开启混淆时，再按需补充 OkHttp / kotlinx.serialization / AMap / MapLibre 的 keep 规则。
