package com.example.util

import androidx.compose.runtime.staticCompositionLocalOf

data class UiStrings(
    val navHome: String,
    val navDownloads: String,
    val navFiles: String,
    val navMe: String,
    val heroTitle: String,
    val heroSubtitle: String,
    val pasteLinkDownload: String,
    val popularSites: String,
    val addSite: String,
    val clipboardFoundTitle: String,
    val clipboardAnalyzeBtn: String,
    val downloadProgress: String,
    val downloadManager: String,
    val filterAll: String,
    val filterVideo: String,
    val filterAudio: String,
    val filterVault: String,
    val settingsTitle: String,
    val languageLabel: String,
    val vaultTitle: String,
    val privacyPolicyTitle: String
)

val EnglishStrings = UiStrings(
    navHome = "Home",
    navDownloads = "Downloads",
    navFiles = "Files",
    navMe = "Me",
    heroTitle = "HD Video &\nMusic Downloader",
    heroSubtitle = "Download your favorite videos and music easily!",
    pasteLinkDownload = "Paste Link & Download",
    popularSites = "Popular Sites",
    addSite = "Add Site",
    clipboardFoundTitle = "Media Link Detected in Clipboard",
    clipboardAnalyzeBtn = "Analyze & Download",
    downloadProgress = "Download Progress",
    downloadManager = "Download Manager",
    filterAll = "All",
    filterVideo = "Video",
    filterAudio = "Audio",
    filterVault = "Vault",
    settingsTitle = "Me",
    languageLabel = "App Language",
    vaultTitle = "Private Vault (PIN Lock)",
    privacyPolicyTitle = "Privacy, Terms & Copyright"
)

val BanglaStrings = UiStrings(
    navHome = "হোম",
    navDownloads = "ডাউনলোড",
    navFiles = "ফাইল",
    navMe = "আমি",
    heroTitle = "HD ভিডিও ও মিউজিক ডাউনলোডার",
    heroSubtitle = "অ্যাড-ব্লক ব্রাউজারে ভিডিও দেখুন বা যেকোনো লিংক পেস্ট করে 1080p HD ভিডিও ও অডিও নামান।",
    pasteLinkDownload = "লিংক পেস্ট ও ডাউনলোড",
    popularSites = "জনপ্রিয় সাইটসমূহ",
    addSite = "সাইট যোগ",
    clipboardFoundTitle = "ক্লিপবোর্ডে মিডিয়া লিংক পাওয়া গেছে",
    clipboardAnalyzeBtn = "যাচাই ও ডাউনলোড",
    downloadProgress = "ডাউনলোড চলছে",
    downloadManager = "ডাউনলোড ম্যানেজার",
    filterAll = "সব",
    filterVideo = "ভিডিও",
    filterAudio = "অডিও",
    filterVault = "ভল্ট",
    settingsTitle = "আমি ও সেটিংস",
    languageLabel = "অ্যাপের ভাষা",
    vaultTitle = "প্রাইভেট ভল্ট (PIN লক)",
    privacyPolicyTitle = "প্রাইভেসি ও কপিরাইট নীতিমালা"
)

val LocalUiStrings = staticCompositionLocalOf { EnglishStrings }

fun stringsForLanguage(code: String): UiStrings =
    if (code.equals("bn", ignoreCase = true)) BanglaStrings else EnglishStrings
