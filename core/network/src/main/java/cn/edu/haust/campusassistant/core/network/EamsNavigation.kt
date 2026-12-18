package cn.edu.haust.campusassistant.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Recognizes the VPN launch page separately from a CAS sign-in page. */
object EamsNavigation {
    private val vpnHosts = setOf("vpn.haust.edu.cn", "webvpn.haust.edu.cn")
    private val eamsHosts = setOf("jwgl-haust-edu-cn-s.haust.edu.cn", "jwgl.haust.edu.cn")

    fun isVpnShortcut(raw: String): Boolean = raw.toHttpUrlOrNull()?.let {
        CampusDomainGuard.isAllowedUrl(it) && it.port == 443 && it.host in vpnHosts &&
            it.encodedPath.trimEnd('/').equals("/portal/shortcut.html", ignoreCase = true)
    } == true

    fun isEamsPage(raw: String): Boolean = raw.toHttpUrlOrNull()?.let {
        CampusDomainGuard.isAllowedUrl(it) && it.port == 443 && it.host in eamsHosts &&
            it.encodedPath.startsWith("/eams/", ignoreCase = true)
    } == true

    /** Called only on the official VPN shortcut page. Never submit credentials here. */
    const val openShortcutScript = """
        (() => {
          if (!['vpn.haust.edu.cn','webvpn.haust.edu.cn'].includes(location.hostname) ||
              location.protocol !== 'https:' || location.pathname.replace(/\/+$/, '') !== '/portal/shortcut.html') return 'none';
          const visible = el => el.getClientRects().length > 0;
          if ([...document.querySelectorAll('input[type=password]')].some(visible)) return 'login';
          const candidates = [...document.querySelectorAll('a[href], button, [role=button]')].filter(visible);
          for (const el of candidates) {
            const href = el.getAttribute('href');
            if (!href) continue;
            try {
              const url = new URL(href, location.href);
              if (url.protocol === 'https:' && !url.port && !url.username && !url.password &&
                  ['jwgl-haust-edu-cn-s.haust.edu.cn','jwgl.haust.edu.cn'].includes(url.hostname) &&
                  url.pathname.startsWith('/eams/')) {
                location.assign(url.href);
                return 'clicked';
              }
            } catch (_) {}
          }
          const item = candidates.find(el => /^(?:教务管理系统|教务系统|教务管理|本科教务(?:系统)?|新版教务系统)$/
              .test((el.innerText || el.textContent || '').replace(/\s+/g, '')));
          if (!item) return 'none';
          if (item.tagName === 'A') item.target = '_self';
          item.click();
          return 'clicked';
        })()
    """
}

