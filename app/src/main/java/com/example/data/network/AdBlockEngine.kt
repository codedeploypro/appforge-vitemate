package com.example.data.network

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI

object AdBlockEngine {
    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "ads.pubmatic.com",
        "adnxs.com",
        "rubiconproject.com",
        "openx.net",
        "criteo.com",
        "outbrain.com",
        "taboola.com",
        "scorecardresearch.com",
        "quantserve.com",
        "moatads.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "facebook.net",
        "connect.facebook.net",
        "analytics.tiktok.com",
        "ads.twitter.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "mgid.com",
        "revcontent.com",
        "adsterra.com",
        "a-ads.com",
        "bidswitch.net",
        "casalemedia.com",
        "indexww.com",
        "smartadserver.com",
        "yieldmo.com",
        "zemanta.com",
        "sharethrough.com",
        "chartbeat.com",
        "hotjar.com",
        "mixpanel.com",
        "amplitude.com",
        "appsflyer.com",
        "branch.io",
        "adjust.com"
    )

    private val adPathKeywords = listOf(
        "/pagead/",
        "/ads/",
        "/adserver/",
        "/ad_banner",
        "/popunder",
        "doubleclick",
        "googlesyndication"
    )

    fun isAdUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false

        if (blockedHosts.any { blocked -> host == blocked || host.endsWith(".$blocked") }) {
            return true
        }
        val lowerUrl = url.lowercase()
        return adPathKeywords.any { lowerUrl.contains(it) }
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
    }
}
