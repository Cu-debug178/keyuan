package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.R

/**
 * 科小喵应用图标（v0.3.5 起「我的 / 支持 / 更新」改用参考端真实图标图片）。
 *
 * 资源：`res/drawable-nodpi/ic_kexiaomiao_logo.png`，直接复制自参考端
 * `apps/web/src/assets/app-icon.png`（192×192 RGBA），与 `mipmap-xxxhdpi/ic_launcher.png`
 * 的 MD5 完全一致（`b3e58ff5e006e594a914ca134e4a0682`）；不使用 `mipmap/ic_launcher`
 * 是因为 adaptive icon 在不同 OEM 上可能被套上蒙层或裁切。
 *
 * 数值全部照抄 `apps/web/src/pages/profile-system.css`：
 * - Profile 身份卡 `.pf-app-icon-img-wrap`：54×54、圆角 14、底色 `--pf-field`、
 *   `box-shadow: 0 4px 14px rgba(15,23,42,.14), inset 0 0 0 .5px rgba(255,255,255,.25)`；
 * - 支持页 QR 占位 `.pf-qr-placeholder-icon`：52×52、圆角 14、
 *   `box-shadow: 0 6px 16px rgba(15,23,42,.12)`；
 * - 更新页 `.pf-upd-app-icon`：82×82、圆角 22、
 *   `box-shadow: 0 16px 36px rgba(9,12,42,.52), 0 0 0 1px rgba(255,255,255,.28)`。
 *
 * 图片统一 `ContentScale.Crop`（等价于 CSS `object-fit: cover`）。
 */
internal object AppLogoSpec {
    val IdentitySize = 54.dp
    val IdentityRadius = 14.dp
    val IdentityShadowElevation = 4.dp
    val IdentityShadowColor = Color(0x240F172A)      // rgba(15,23,42,.14)
    val IdentityRing = Color(0x40FFFFFF)             // rgba(255,255,255,.25)
    val IdentityRingWidth = 0.5.dp

    val SupportSize = 52.dp
    val SupportRadius = 14.dp
    val SupportShadowElevation = 6.dp
    val SupportShadowColor = Color(0x1F0F172A)       // rgba(15,23,42,.12)

    val UpdateSize = 82.dp
    val UpdateRadius = 22.dp
    val UpdateShadowElevation = 16.dp
    val UpdateShadowColor = Color(0x85090C2A)        // rgba(9,12,42,.52)
    val UpdateRing = Color(0x47FFFFFF)               // rgba(255,255,255,.28)
    val UpdateRingWidth = 1.dp
}

/**
 * 真实应用图标（不裁内容，圆角由容器裁切）。
 *
 * @param background 参考端容器底色（Profile 身份卡为 `--pf-field`，其余透明）
 * @param ringColor 非空时叠加 1px / 0.5px 高光描边（Profile 为内高光，更新页为外环）
 */
@Composable
internal fun KexiaomiaoAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = AppLogoSpec.IdentitySize,
    radius: Dp = AppLogoSpec.IdentityRadius,
    shadowElevation: Dp = 0.dp,
    shadowColor: Color = Color.Transparent,
    background: Color = Color.Transparent,
    ringColor: Color? = null,
    ringWidth: Dp = 0.dp,
    contentDescription: String? = "科小喵应用图标",
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(background)
            .then(
                if (ringColor != null && ringWidth > 0.dp) {
                    Modifier.border(ringWidth, ringColor, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_kexiaomiao_logo),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
