package com.example.ui

import com.example.data.JiexiRepository
import com.example.model.EpisodeItem
import java.net.URLEncoder
import org.json.JSONObject
import org.json.JSONTokener

data class ExtractedPlatformEpisodes(
  val episodes: List<EpisodeItem>,
  val currentIndex: Int,
  val cleanShowTitle: String,
)

object PlatformEpisodeExtractor {

  private val genericTitles =
    setOf(
      "腾讯视频",
      "爱奇艺",
      "优酷",
      "优酷视频",
      "哔哩哔哩",
      "bilibili",
      "b站",
      "芒果tv",
      "央视网",
      "cctv",
      "lx解析播放",
      "lx解析播放器",
      "解析播放器",
      "首页",
      "搜索",
      "视频",
      "在线观看",
      "高清在线观看",
      "中国领先的在线视频媒体平台",
      "全网视频",
      "正片",
    )

  fun buildExtractJs(): String =
    """
    (function() {
      var curUrl = location.href;
      var curLower = curUrl.toLowerCase();
      var rawTitle = document.title || '';
      var domTitle = '';
      try {
        var og = document.querySelector('meta[property="og:title"], meta[name="twitter:title"]');
        if (og && og.content) domTitle = og.content.trim();
        if (!domTitle) {
          var tEl = document.querySelector('h1, [class*="video-title"], [class*="detail-title"], [class*="program-title"], [class*="title-text"], .mod_title');
          if (tEl) domTitle = (tEl.innerText || tEl.textContent || '').trim();
        }
      } catch(e) {}

      var results = [];
      var seen = {};

      function absUrl(u) {
        if (!u) return '';
        try { return new URL(u, location.href).href; } catch(e) { return ''; }
      }

      function cleanLabel(txt, fallbackIdx) {
        var t = (txt || '').replace(/[\r\n\t]+/g, ' ').replace(/(VIP|限免|独播|抢先|超前|付费|会员|免费|更新|正片|HD|4K)/gi, ' ').replace(/\s+/g, ' ').trim();
        if (!t) return '第' + String(fallbackIdx + 1).padStart(2, '0') + '集';
        if (t.length > 18) t = t.slice(0, 18);
        return t;
      }

      function addEp(label, href) {
        var full = absUrl(href);
        if (!full || (!full.startsWith('http://') && !full.startsWith('https://'))) return;
        var norm = full.split('#')[0];
        var low = norm.toLowerCase();
        if (low.indexOf('vip.qq.com') >= 0 || low.indexOf('login') >= 0 || low.indexOf('trailer') >= 0) return;
        if (seen[norm]) return;
        seen[norm] = true;
        results.push({ title: cleanLabel(label, results.length), url: norm });
      }

      // 1. Bilibili SPA state (multi-part videos & bangumi episodes)
      try {
        var st = window.__INITIAL_STATE__;
        if (st && curLower.indexOf('bilibili.com') >= 0) {
          if (st.epList && st.epList.length > 1) {
            for (var i = 0; i < st.epList.length; i++) {
              var ep = st.epList[i];
              var epUrl = ep.link || (ep.id ? 'https://www.bilibili.com/bangumi/play/ep' + ep.id : '');
              var epLbl = ep.titleFormat || ep.longTitle || ep.title || '';
              if (ep.badge && ep.badge.indexOf('预告') >= 0) continue;
              addEp(epLbl, epUrl);
            }
          } else if (st.videoData && st.videoData.pages && st.videoData.pages.length > 1 && st.bvid) {
            for (var j = 0; j < st.videoData.pages.length; j++) {
              var pg = st.videoData.pages[j];
              addEp(pg.part || ('P' + pg.page), 'https://www.bilibili.com/video/' + st.bvid + '?p=' + pg.page);
            }
          }
        }
      } catch(e) {}

      // 2. Platform-specific DOM extraction (desktop + mobile pages)
      if (results.length < 2) {
        if (curLower.indexOf('v.qq.com') >= 0) {
          var cidMatch = curUrl.match(/\/cover\/([a-zA-Z0-9]+)/) || curUrl.match(/[?&]cid=([a-zA-Z0-9]+)/);
          if (cidMatch) {
            var cid = cidMatch[1];
            var qqLinks = document.querySelectorAll('a[href*="/x/cover/' + cid + '/"], a[href*="cid=' + cid + '"]');
            for (var q = 0; q < qqLinks.length; q++) {
              var a = qqLinks[q];
              addEp(a.getAttribute('title') || a.innerText || a.textContent, a.getAttribute('href'));
            }
          }
          if (results.length < 2) {
            var mqLinks = document.querySelectorAll('.mod_episode a, [class*="episode"] a, [class*="ep-item"] a, [data-vid]');
            for (var mq = 0; mq < mqLinks.length; mq++) {
              var ma = mqLinks[mq];
              var href = ma.getAttribute('href') || (ma.getAttribute('data-vid') && cidMatch ? ('https://v.qq.com/x/cover/' + cidMatch[1] + '/' + ma.getAttribute('data-vid') + '.html') : '');
              if (href) addEp(ma.getAttribute('title') || ma.innerText || ma.textContent, href);
            }
          }
        } else if (curLower.indexOf('mgtv.com') >= 0) {
          var mgMatch = curUrl.match(/\/b\/(\d+)/);
          if (mgMatch) {
            var mgCid = mgMatch[1];
            var mgLinks = document.querySelectorAll('a[href*="/b/' + mgCid + '/"]');
            for (var m = 0; m < mgLinks.length; m++) {
              var mgA = mgLinks[m];
              addEp(mgA.getAttribute('title') || mgA.innerText || mgA.textContent, mgA.getAttribute('href'));
            }
          }
        } else if (curLower.indexOf('iqiyi.com') >= 0) {
          var iqSel = '.episode-item a, .qy-episode-num a, .album-list a, [class*="episode"] a[href*="iqiyi.com/v_"], [class*="album"] a[href*="iqiyi.com/v_"]';
          var iqLinks = document.querySelectorAll(iqSel);
          for (var iq = 0; iq < iqLinks.length; iq++) {
            var ia = iqLinks[iq];
            addEp(ia.getAttribute('title') || ia.innerText || ia.textContent, ia.getAttribute('href'));
          }
        } else if (curLower.indexOf('youku.com') >= 0) {
          var ykSel = '.anthology-content a, [class*="episode"] a[href*="v_show"], [class*="anthology"] a[href*="v_show"], [class*="anthology"] a[href*="/video/"]';
          var ykLinks = document.querySelectorAll(ykSel);
          for (var y = 0; y < ykLinks.length; y++) {
            var ya = ykLinks[y];
            addEp(ya.getAttribute('title') || ya.innerText || ya.textContent, ya.getAttribute('href'));
          }
        } else if (curLower.indexOf('cctv.com') >= 0) {
          var ccLinks = document.querySelectorAll('[class*="episode"] a[href*="tv.cctv.com"], .playlist a[href*="tv.cctv.com"]');
          for (var c = 0; c < ccLinks.length; c++) {
            var ca = ccLinks[c];
            addEp(ca.getAttribute('title') || ca.innerText || ca.textContent, ca.getAttribute('href'));
          }
        }
      }

      // 3. Generic fallback: common playlist/episode container links
      if (results.length < 2) {
        var genLinks = document.querySelectorAll('[class*="episode"] a, [class*="playlist"] a, [class*="anthology"] a, [class*="ep-list"] a');
        for (var g = 0; g < genLinks.length; g++) {
          if (results.length >= 120) break;
          var ga = genLinks[g];
          var txt = (ga.innerText || ga.textContent || '').trim();
          if (txt.length > 0 && txt.length <= 16) {
            addEp(txt, ga.getAttribute('href'));
          }
        }
      }

      // Find current episode index (exact URL match first, then path match only when query doesn't distinguish episodes)
      var curNorm = curUrl.split('#')[0];
      var curIdx = -1;
      for (var k = 0; k < results.length; k++) {
        if (results[k].url === curNorm) {
          curIdx = k;
          break;
        }
      }
      if (curIdx < 0) {
        var curHasEpQuery = /[?&](p|vid|episode|ep)=/i.test(curNorm);
        if (!curHasEpQuery) {
          var curBase = curNorm.split('?')[0];
          for (var k2 = 0; k2 < results.length; k2++) {
            if (results[k2].url.split('?')[0] === curBase) {
              curIdx = k2;
              break;
            }
          }
        } else {
          var pMatch = curNorm.match(/[?&](p|vid)=([^&]+)/i);
          if (pMatch) {
            var needle = pMatch[1].toLowerCase() + '=' + pMatch[2];
            for (var k3 = 0; k3 < results.length; k3++) {
              if (results[k3].url.toLowerCase().indexOf(needle) >= 0) {
                curIdx = k3;
                break;
              }
            }
          }
        }
      }

      return JSON.stringify({
        pageTitle: rawTitle,
        domTitle: domTitle,
        currentIndex: curIdx,
        episodes: results.slice(0, 150)
      });
    })();
    """.trimIndent()

  fun parseEvaluateResult(
    rawEvalResult: String?,
    fallbackUrl: String,
    fallbackTitle: String,
    searchQuery: String = "",
  ): ExtractedPlatformEpisodes {
    val parsedJson =
      runCatching {
        if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") return@runCatching null
        val decoded = JSONTokener(rawEvalResult).nextValue()
        when (decoded) {
          is String -> JSONObject(decoded)
          is JSONObject -> decoded
          else -> null
        }
      }.getOrNull()

    val domTitle = cleanDramaName(parsedJson?.optString("domTitle").orEmpty())
    val pageTitle = cleanDramaName(parsedJson?.optString("pageTitle").orEmpty())
    val cleanFallback = cleanDramaName(fallbackTitle)
    val cleanQuery = cleanDramaName(searchQuery)

    val cleanShow =
      listOf(domTitle, pageTitle, cleanFallback, cleanQuery)
        .firstOrNull { it.isNotBlank() && !isGenericTitle(it) }
        .orEmpty()
        .ifBlank { "LX解析播放" }

    val epsArr = parsedJson?.optJSONArray("episodes")
    val built = mutableListOf<EpisodeItem>()
    if (epsArr != null) {
      for (i in 0 until epsArr.length()) {
        val obj = epsArr.optJSONObject(i) ?: continue
        val epUrl = obj.optString("url").trim()
        if (epUrl.isBlank()) continue
        val epTitle =
          obj.optString("title").trim().ifBlank { "第${(i + 1).toString().padStart(2, '0')}集" }
        built.add(
          EpisodeItem(
            index = built.size,
            title = epTitle,
            streamUrl = "",
            webPlayUrl = toLxUrl(epUrl),
          )
        )
      }
    }

    if (built.isEmpty()) {
      return ExtractedPlatformEpisodes(
        episodes =
          listOf(
            EpisodeItem(
              index = 0,
              title = "第01集",
              streamUrl = "",
              webPlayUrl = toLxUrl(fallbackUrl),
            )
          ),
        currentIndex = 0,
        cleanShowTitle = cleanShow,
      )
    }

    val rawIdx = parsedJson?.optInt("currentIndex", -1) ?: -1
    val safeIdx = if (rawIdx in built.indices) rawIdx else 0
    return ExtractedPlatformEpisodes(
      episodes = built,
      currentIndex = safeIdx,
      cleanShowTitle = cleanShow,
    )
  }

  fun isGenericTitle(raw: String): Boolean {
    val trimmed = raw.trim()
    val norm = trimmed.lowercase().replace(Regex("[\\s·\\-_|]+"), "")
    if (norm.length < 2) return true
    if (norm in genericTitles.map { it.lowercase().replace(Regex("[\\s·\\-_|]+"), "") }) {
      return true
    }
    // Reject pure numbers, episode tokens ("01", "第01集", "ep1", "p2"), and parser line tags ("lx-4k", "zx-1080")
    if (Regex("^\\d{1,6}$").matches(norm)) return true
    if (Regex("^(第?\\d{1,4}[集期话]?|ep\\d{1,4}|p\\d{1,3})$", RegexOption.IGNORE_CASE).matches(norm)) {
      return true
    }
    if (Regex("^[a-z0-9]{1,5}(4k|1080|720|hd)$", RegexOption.IGNORE_CASE).matches(norm)) {
      return true
    }
    return norm.contains("中国领先的在线视频") ||
      norm.contains("正在加载") ||
      norm.contains("在线人数") ||
      norm.startsWith("about:blank")
  }

  fun cleanDramaName(raw: String): String {
    var s =
      raw
        .trim()
        .replace(Regex("^(腾讯视频|爱奇艺|优酷视频|优酷|哔哩哔哩|bilibili|B站|芒果TV|央视网|CCTV)\\s*[-_|·：:]+\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[-_|·：:]+\\s*(腾讯视频|爱奇艺|优酷视频|优酷|哔哩哔哩|bilibili|B站|芒果TV|央视网|CCTV|高清在线观看|在线观看|全集|中国领先的在线视频.*).*$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[-_\\s]+\\d{1,4}([-_\\s]+(1080p|720p|4k|高清|超清|蓝光).*)?$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("第\\s*[0-9一二三四五六七八九十百零]+\\s*[集期话]"), "")
        .replace(Regex("\\bEP\\s*\\d+\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[《》【】\\[\\]()（）]"), " ")
        .replace(Regex("(高清|蓝光|超清|完整版|未删减版|正片|全集|电视剧|电影|综艺|动漫)$"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (s.length > 24) s = s.take(24).trim()
    return if (isGenericTitle(s)) "" else s
  }

  fun extractInnerPlatformUrl(webPlayUrl: String): String? {
    val trimmed = webPlayUrl.trim()
    if (trimmed.isBlank()) return null
    if (!trimmed.startsWith(JiexiRepository.LX_PARSER_PREFIX)) {
      return trimmed.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }
    return runCatching {
      val encoded = trimmed.substringAfter(JiexiRepository.LX_PARSER_PREFIX).substringBefore('&')
      java.net.URLDecoder.decode(encoded, "UTF-8")
        .trim()
        .takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }.getOrNull()
  }

  private fun toLxUrl(url: String): String =
    if (url.startsWith(JiexiRepository.LX_PARSER_PREFIX)) url
    else "${JiexiRepository.LX_PARSER_PREFIX}${URLEncoder.encode(url, "UTF-8")}"
}
