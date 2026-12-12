package com.example

import com.example.data.model.MediaType
import com.example.data.network.AdBlockEngine
import com.example.data.network.MediaSniffer
import com.example.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaVaultUnitTest {

    @Test
    fun `detects all major video and audio formats`() {
        val videoUrls = listOf(
            "https://cdn.example.com/clips/sample.mp4",
            "https://cdn.example.com/clips/movie.mkv?token=123",
            "https://cdn.example.com/clips/stream.webm",
            "https://cdn.example.com/clips/legacy.flv"
        )
        videoUrls.forEach { url ->
            val detected = MediaSniffer.detectFromUrl(url)
            assertNotNull("Expected detection for $url", detected)
            assertEquals(MediaType.VIDEO, detected?.mediaType)
        }

        val audioUrls = listOf(
            "https://cdn.example.com/music/song.mp3",
            "https://cdn.example.com/music/podcast.m4a",
            "https://cdn.example.com/music/track.wav",
            "https://cdn.example.com/music/lossless.flac",
            "https://cdn.example.com/music/voice.ogg"
        )
        audioUrls.forEach { url ->
            val detected = MediaSniffer.detectFromUrl(url)
            assertNotNull("Expected detection for $url", detected)
            assertEquals(MediaType.AUDIO, detected?.mediaType)
        }

        assertNull(MediaSniffer.detectFromUrl("https://example.com/index.html"))
    }

    @Test
    fun `adblock engine blocks ad hosts and allows normal media hosts`() {
        assertTrue(AdBlockEngine.isAdUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(AdBlockEngine.isAdUrl("https://ads.doubleclick.net/pixel"))
        assertFalse(AdBlockEngine.isAdUrl("https://archive.org/download/sample/video.mp4"))
    }

    @Test
    fun `format utils formats durations and file sizes accurately`() {
        assertEquals("00:30", FormatUtils.formatDuration(30_000L))
        assertEquals("1:00:30", FormatUtils.formatDuration(3_630_000L))
        assertEquals("1.0 MB", FormatUtils.formatBytes(1024L * 1024L))
        assertEquals("my_video.mp4", FormatUtils.sanitizeFileName("my:video", "mp4"))
    }

    @Test
    fun `normalizeStreamUrl removes chunk range parameters from videoplayback links`() {
        val chunkUrl = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=18&mime=video%2Fmp4&range=0-65535&rn=2&rbuf=1024"
        val normalized = MediaSniffer.normalizeStreamUrl(chunkUrl)
        assertFalse(normalized.contains("range="))
        assertFalse(normalized.contains("rn="))
        assertFalse(normalized.contains("rbuf="))
        assertTrue(normalized.contains("itag=18"))

        val detected = MediaSniffer.detectFromUrl(chunkUrl, pageTitle = "Nature Clip - YouTube")
        assertNotNull(detected)
        assertEquals(MediaType.VIDEO, detected?.mediaType)
        assertEquals("mp4", detected?.extension)
        assertEquals("360p MP4 (Video+Audio)", detected?.qualityLabel)
        assertEquals("Nature Clip", detected?.title)
    }

    @Test
    fun `extractMediaFromHtml extracts real video and audio streams from webpage markup`() {
        val html = """
            <html>
              <head>
                <title>Test Watch Page - YouTube</title>
                <meta property="og:video" content="https://cdn.example.com/media/hero.mp4" />
                <meta property="og:audio" content="https://cdn.example.com/media/theme.mp3" />
              </head>
              <body>
                <video controls>
                  <source src="/assets/intro.webm" type="video/webm" />
                </video>
                <a href="https://archive.org/download/song/podcast.m4a">Download M4A</a>
                <script>
                  var ytInitialPlayerResponse = {
                    "videoDetails": {"title": "Mountain Sunrise"},
                    "streamingData": {
                      "formats": [
                        {"itag": 22, "qualityLabel": "720p", "url": "https://rr2.example.com/videoplayback?itag=22&mime=video%2Fmp4"}
                      ],
                      "adaptiveFormats": [
                        {"itag": 140, "bitrate": 128000, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://rr2.example.com/videoplayback?itag=140&mime=audio%2Fmp4"}
                      ]
                    }
                  };
                </script>
              </body>
            </html>
        """.trimIndent()

        val extracted = MediaSniffer.extractMediaFromHtml(
            html = html,
            baseUrl = "https://example.com/watch?v=123",
            pageTitle = "Test Watch Page"
        )

        val urls = extracted.map { it.url }
        assertTrue(urls.contains("https://cdn.example.com/media/hero.mp4"))
        assertTrue(urls.contains("https://cdn.example.com/media/theme.mp3"))
        assertTrue(urls.contains("https://example.com/assets/intro.webm"))
        assertTrue(urls.contains("https://archive.org/download/song/podcast.m4a"))

        val hd720 = extracted.firstOrNull { it.url.contains("itag=22") }
        assertNotNull(hd720)
        assertEquals("Mountain Sunrise", hd720?.title)
        assertEquals("720p", hd720?.qualityLabel)
        assertEquals(MediaType.VIDEO, hd720?.mediaType)

        val audio128 = extracted.firstOrNull { it.url.contains("itag=140") }
        assertNotNull(audio128)
        assertEquals("Mountain Sunrise", audio128?.title)
        assertEquals("128kbps", audio128?.qualityLabel)
        assertEquals(MediaType.AUDIO, audio128?.mediaType)
    }

    @Test
    fun `rejects encrypted UMP SABR and silent video-only DASH streams while keeping muxed and audio`() {
        val umpUrl = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&ump=1&sabr=1&mime=video%2Fmp4"
        assertTrue(MediaSniffer.isUnplayableChunkOrControlUrl(umpUrl))
        assertNull(MediaSniffer.detectFromUrl(umpUrl))

        val silentDashVideo = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=137&mime=video%2Fmp4"
        assertTrue(MediaSniffer.isUnplayableChunkOrControlUrl(silentDashVideo))
        assertNull(MediaSniffer.detectFromUrl(silentDashVideo))

        val muxedVideo = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=18&mime=video%2Fmp4"
        assertFalse(MediaSniffer.isUnplayableChunkOrControlUrl(muxedVideo))
        assertNotNull(MediaSniffer.detectFromUrl(muxedVideo))

        val audioStream = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=140&mime=audio%2Fmp4"
        assertFalse(MediaSniffer.isUnplayableChunkOrControlUrl(audioStream))
        val detectedAudio = MediaSniffer.detectFromUrl(audioStream)
        assertNotNull(detectedAudio)
        assertEquals(MediaType.AUDIO, detectedAudio?.mediaType)
    }

    @Test
    fun `extractYouTubeVideoId extracts IDs from watch mobile shorts and youtu_be links`() {
        assertEquals("dQw4w9WgXcQ", MediaSniffer.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", MediaSniffer.extractYouTubeVideoId("https://m.youtube.com/watch?si=abc&v=dQw4w9WgXcQ&t=10"))
        assertEquals("dQw4w9WgXcQ", MediaSniffer.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?si=xyz"))
        assertEquals("dQw4w9WgXcQ", MediaSniffer.extractYouTubeVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertNull(MediaSniffer.extractYouTubeVideoId("https://archive.org/details/movies"))
    }

    @Test
    fun `tryBuildPlayableCandidateUrl sanitizes muxed and audio videoplayback URLs while blocking silent video DASH`() {
        val umpAudio = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=140&mime=audio%2Fmp4&ump=1&sabr=1&range=0-65535&clen=4194304"
        val sanitizedAudio = MediaSniffer.tryBuildPlayableCandidateUrl(umpAudio)
        assertNotNull(sanitizedAudio)
        assertFalse(sanitizedAudio!!.contains("ump=1"))
        assertFalse(sanitizedAudio.contains("sabr=1"))
        assertFalse(sanitizedAudio.contains("range="))

        val silentDash = "https://rr1---sn.googlevideo.com/videoplayback?expire=9999&itag=137&mime=video%2Fmp4&ump=1&sabr=1"
        assertNull(MediaSniffer.tryBuildPlayableCandidateUrl(silentDash))

        val iosStream = "https://rr1---sn.googlevideo.com/videoplayback?c=IOS&itag=18"
        assertTrue(MediaSniffer.userAgentForUrl(iosStream).contains("iOS"))
        assertFalse(MediaSniffer.shouldSendReferer(iosStream))
    }

    @Test
    fun `withAudioExtractionFallback adds M4A AAC audio option when only muxed video is detected`() {
        val videoOnlyList = listOf(
            com.example.data.model.DetectedMedia(
                url = "https://cdn.example.com/music/clip.mp4",
                title = "Live Song",
                mimeType = "video/mp4",
                mediaType = MediaType.VIDEO,
                extension = "mp4",
                contentLengthBytes = 8_000_000L,
                qualityLabel = "360p MP4"
            )
        )
        val enriched = MediaSniffer.withAudioExtractionFallback(videoOnlyList)
        assertEquals(2, enriched.size)
        val audioOption = enriched.firstOrNull { it.mediaType == MediaType.AUDIO }
        assertNotNull(audioOption)
        assertEquals("m4a", audioOption?.extension)
        assertTrue(audioOption?.extractAudioFromVideo == true)
    }

    @Test
    fun `parsePlayerJsonStreams pairs adaptive 1080p mp4 with best m4a audio`() {
        val json = """
            {
              "videoDetails": { "title": "Full HD Nature" },
              "streamingData": {
                "formats": [
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4", "qualityLabel": "360p", "contentLength": "3000000" }
                ],
                "adaptiveFormats": [
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=137&mime=video%2Fmp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "25000000" },
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000, "contentLength": "4000000" }
                ]
              }
            }
        """.trimIndent()
        val parsed = MediaSniffer.parsePlayerJsonStreams(json, "https://m.youtube.com/watch?v=test1234567", "Fallback")
        val hdMuxed = parsed.firstOrNull { it.qualityLabel.contains("1080p") && it.muxAudioUrl.isNotBlank() }
        assertNotNull(hdMuxed)
        assertEquals(29_000_000L, hdMuxed?.contentLengthBytes)
        assertTrue(hdMuxed?.muxAudioUrl?.contains("itag=140") == true)
    }

    @Test
    fun `vault pin hashing and bilingual strings work deterministically`() {
        val hashA = com.example.data.prefs.PreferencesRepository.hashPin("4589")
        val hashB = com.example.data.prefs.PreferencesRepository.hashPin("4589")
        val hashC = com.example.data.prefs.PreferencesRepository.hashPin("1234")
        assertEquals(hashA, hashB)
        assertTrue(hashA.length == 64)
        assertFalse(hashA == hashC)

        assertEquals("Home", com.example.util.stringsForLanguage("en").navHome)
        assertEquals("হোম", com.example.util.stringsForLanguage("bn").navHome)
        assertTrue(MediaSniffer.hasUmpOrControlParams("https://rr1---sn.googlevideo.com/videoplayback?ump=1&itag=137"))
        assertFalse(MediaSniffer.hasUmpOrControlParams("https://rr1---sn.googlevideo.com/videoplayback?itag=137&mime=video%2Fmp4"))
    }

    @Test
    fun `parsePlayerJsonStreams extracts 4K 2160p and 2K 1440p adaptive streams`() {
        val json = """
            {
              "videoDetails": { "title": "Ultra HD Scenic" },
              "streamingData": {
                "adaptiveFormats": [
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=313&mime=video%2Fwebm", "mimeType": "video/webm; codecs=\"vp9\"", "height": 2160, "qualityLabel": "2160p", "contentLength": "240000000" },
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=400&mime=video%2Fmp4", "mimeType": "video/mp4; codecs=\"av01.0.12M.08\"", "height": 1440, "qualityLabel": "1440p", "contentLength": "110000000" },
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=137&mime=video%2Fmp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "60000000" },
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000, "contentLength": "4000000" },
                  { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=251&mime=audio%2Fwebm", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 160000, "contentLength": "5000000" }
                ]
              }
            }
        """.trimIndent()
        val parsed = MediaSniffer.parsePlayerJsonStreams(json, "https://m.youtube.com/watch?v=uhd4k123456", "Fallback")
        val uhd4k = parsed.firstOrNull { it.qualityLabel.contains("2160p") }
        val qhd2k = parsed.firstOrNull { it.qualityLabel.contains("1440p") }
        assertNotNull(uhd4k)
        assertNotNull(qhd2k)
        assertEquals("webm", uhd4k?.extension)
        assertTrue(uhd4k?.muxAudioUrl?.contains("itag=251") == true)
        assertEquals("mp4", qhd2k?.extension)
        assertTrue(qhd2k?.muxAudioUrl?.contains("itag=140") == true)
    }

    @Test
    fun `detects TikTok and Likee video streams and resolves social referers`() {
        val tikTokCdn = "https://v16-webapp-prime.us.tiktok.com/video/tos/useast2a/abc/?mime_type=video_mp4&qs=0"
        val detectedTikTok = MediaSniffer.detectFromUrl(tikTokCdn)
        assertNotNull(detectedTikTok)
        assertEquals(MediaType.VIDEO, detectedTikTok?.mediaType)
        assertEquals("mp4", detectedTikTok?.extension)
        assertEquals("https://www.tiktok.com/", MediaSniffer.effectiveRefererForUrl(tikTokCdn, ""))
        assertEquals("https://likee.video/", MediaSniffer.effectiveRefererForUrl("https://video.like.video/na/123.mp4", ""))

        val socialHtml = """
            <html><head><title>Dance Clip</title></head><body>
              <script>{"playAddr":"https:\/\/v16-webapp.tiktokcdn.com\/clip\/item.mp4","video_url":"https://video.like.video/clip.mp4"}</script>
            </body></html>
        """.trimIndent()
        val extracted = MediaSniffer.extractMediaFromHtml(socialHtml, "https://www.tiktok.com/@user/video/1", "Dance Clip")
        assertTrue(extracted.any { it.url.contains("tiktokcdn.com") })
        assertTrue(extracted.any { it.url.contains("like.video") })
    }

    @Test
    fun `playlist navigator scopes by media type and handles sequential and shuffle navigation`() {
        val v1 = com.example.data.local.DownloadItemEntity(id = 1L, title = "V1", fileName = "v1.mp4", sourceUrl = "u1", mimeType = "video/mp4", mediaType = MediaType.VIDEO.name)
        val a1 = com.example.data.local.DownloadItemEntity(id = 2L, title = "A1", fileName = "a1.m4a", sourceUrl = "u2", mimeType = "audio/mp4", mediaType = MediaType.AUDIO.name)
        val v2 = com.example.data.local.DownloadItemEntity(id = 3L, title = "V2", fileName = "v2.mp4", sourceUrl = "u3", mimeType = "video/mp4", mediaType = MediaType.VIDEO.name)
        val a2 = com.example.data.local.DownloadItemEntity(id = 4L, title = "A2", fileName = "a2.mp3", sourceUrl = "u4", mimeType = "audio/mpeg", mediaType = MediaType.AUDIO.name)
        val all = listOf(v1, a1, v2, a2)

        val audioPlaylist = com.example.ui.player.PlaylistNavigator.scopedPlaylist(all, MediaType.AUDIO)
        assertEquals(listOf(2L, 4L), audioPlaylist.map { it.id })
        assertFalse(com.example.ui.player.PlaylistNavigator.canGoPrevious(audioPlaylist, 2L, shuffle = false))
        assertTrue(com.example.ui.player.PlaylistNavigator.canGoNext(audioPlaylist, 2L, shuffle = false))
        assertEquals(4L, com.example.ui.player.PlaylistNavigator.nextItemId(audioPlaylist, 2L, shuffle = false))
        assertEquals(2L, com.example.ui.player.PlaylistNavigator.previousItemId(audioPlaylist, 4L, shuffle = false, history = emptyList()))

        // Shuffle mode returns another item from playlist and respects history on previous
        assertTrue(com.example.ui.player.PlaylistNavigator.canGoPrevious(audioPlaylist, 2L, shuffle = true))
        assertEquals(4L, com.example.ui.player.PlaylistNavigator.nextItemId(audioPlaylist, 2L, shuffle = true))
        assertEquals(2L, com.example.ui.player.PlaylistNavigator.previousItemId(audioPlaylist, 4L, shuffle = true, history = listOf(2L)))
    }

    @Test
    fun `metadata parser extracts clean title artist and LRC lyrics lines`() {
        val (title, artist) = com.example.ui.player.MediaMetadataParser.parseTitleAndSubtitle(
            rawTitle = "Tor Hasite | তোর হাসিতে | Imran Mahmudul & Jodi | Imran New Bangla Song",
            metadataArtist = null,
            extension = "m4a",
            mediaType = MediaType.AUDIO
        )
        assertEquals("Tor Hasite", title)
        assertEquals("Imran Mahmudul & Jodi", artist)

        val lrc = """
            [ar:Imran Mahmudul]
            [00:12.50]First lyric line
            [01:05.00]Second lyric line
        """.trimIndent()
        val lines = com.example.ui.player.MediaMetadataParser.parseLrcOrPlainLyrics(lrc)
        assertEquals(2, lines.size)
        assertEquals(12_500L, lines[0].timestampMs)
        assertEquals("First lyric line", lines[0].text)
        assertEquals(65_000L, lines[1].timestampMs)

        assertEquals("1.0x", com.example.ui.player.formatSpeedLabel(1.0f))
        assertEquals("1.25x", com.example.ui.player.formatSpeedLabel(1.25f))
        assertEquals(5, com.example.ui.player.VideoQualityOption.standardOptions.size)
    }

    @Test
    fun `detects all expanded video audio and manifest formats`() {
        val extraVideos = listOf(
            "https://cdn.example.com/v/clip.mov",
            "https://cdn.example.com/v/clip.avi",
            "https://cdn.example.com/v/clip.3gp",
            "https://cdn.example.com/v/clip.wmv",
            "https://cdn.example.com/v/clip.ts",
            "https://cdn.example.com/v/clip.ogv",
            "https://cdn.example.com/v/playlist.m3u8",
            "https://cdn.example.com/v/manifest.mpd"
        )
        extraVideos.forEach { url ->
            val detected = MediaSniffer.detectFromUrl(url)
            assertNotNull("Expected detection for $url", detected)
            assertEquals(MediaType.VIDEO, detected?.mediaType)
        }

        val extraAudios = listOf(
            "https://cdn.example.com/a/song.aac",
            "https://cdn.example.com/a/voice.opus",
            "https://cdn.example.com/a/track.wma",
            "https://cdn.example.com/a/stream.weba",
            "https://cdn.example.com/a/memo.amr",
            "https://cdn.example.com/a/studio.aiff",
            "https://cdn.example.com/a/book.m4b"
        )
        extraAudios.forEach { url ->
            val detected = MediaSniffer.detectFromUrl(url)
            assertNotNull("Expected detection for $url", detected)
            assertEquals(MediaType.AUDIO, detected?.mediaType)
        }
    }

    @Test
    fun `cookiesForUrl suppresses browser cookies on native YouTube clients to prevent CDN 403`() {
        val iosUrl = "https://rr1---sn.googlevideo.com/videoplayback?c=IOS&itag=140&mime=audio%2Fmp4"
        val androidVrUrl = "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140&mime=audio%2Fmp4"
        assertFalse(MediaSniffer.shouldSendReferer(iosUrl))
        assertFalse(MediaSniffer.shouldSendReferer(androidVrUrl))
        assertNull(MediaSniffer.cookiesForUrl(iosUrl, "https://m.youtube.com/watch?v=abc"))
        assertNull(MediaSniffer.cookiesForUrl(androidVrUrl, "https://www.youtube.com/watch?v=abc"))
    }

    @Test
    fun `parsePlayerJsonStreams surfaces MP4 and WebM options across resolutions`() {
        val json = """
            {
              "videoDetails": { "title": "Multi Container Test" },
              "streamingData": {
                "adaptiveFormats": [
                  { "url": "https://rr1.example.com/videoplayback?itag=248&mime=video%2Fwebm", "mimeType": "video/webm; codecs=\"vp9\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "35000000" },
                  { "url": "https://rr1.example.com/videoplayback?itag=137&mime=video%2Fmp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "45000000" },
                  { "url": "https://rr1.example.com/videoplayback?itag=160&mime=video%2Fmp4", "mimeType": "video/mp4; codecs=\"avc1.4d400c\"", "height": 144, "qualityLabel": "144p", "contentLength": "2000000" },
                  { "url": "https://rr1.example.com/videoplayback?itag=140&mime=audio%2Fmp4", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000, "contentLength": "3000000" },
                  { "url": "https://rr1.example.com/videoplayback?itag=251&mime=audio%2Fwebm", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 160000, "contentLength": "4000000" }
                ]
              }
            }
        """.trimIndent()
        val parsed = MediaSniffer.parsePlayerJsonStreams(json, "https://www.youtube.com/watch?v=xyz", "Fallback")
        assertTrue(parsed.any { it.extension == "mp4" && it.qualityLabel.contains("1080p") })
        assertTrue(parsed.any { it.extension == "webm" && it.qualityLabel.contains("1080p") })
        assertTrue(parsed.any { it.extension == "mp4" && it.qualityLabel.contains("144p") })
        assertTrue(parsed.any { it.mediaType == MediaType.AUDIO && it.extension == "m4a" })
        assertTrue(parsed.any { it.mediaType == MediaType.AUDIO && it.extension == "weba" })
    }

    @Test
    fun `tryBuildPlayableCandidateUrl blocks UMP web adaptive chunks while allowing progressive MP4 and native streams`() {
        val mwebUmpAdaptiveAudio = "https://rr1---sn.googlevideo.com/videoplayback?c=MWEB&itag=251&mime=audio%2Fwebm&ump=1&sabr=1&clen=41500000"
        val webUmpAdaptiveAudio = "https://rr1---sn.googlevideo.com/videoplayback?c=WEB&itag=140&mime=audio%2Fmp4&ump=1&sabr=1&clen=12000000"
        assertNull(MediaSniffer.tryBuildPlayableCandidateUrl(mwebUmpAdaptiveAudio))
        assertNull(MediaSniffer.tryBuildPlayableCandidateUrl(webUmpAdaptiveAudio))

        val mwebProgressiveMp4 = "https://rr1---sn.googlevideo.com/videoplayback?c=MWEB&itag=18&mime=video%2Fmp4&ump=1&sabr=1&clen=22000000"
        assertNotNull(MediaSniffer.tryBuildPlayableCandidateUrl(mwebProgressiveMp4))

        val iosAudio = "https://rr1---sn.googlevideo.com/videoplayback?c=IOS&itag=140&mime=audio%2Fmp4&clen=5000000"
        val androidAudio = "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID&itag=140&mime=audio%2Fmp4&clen=5000000"
        assertNotNull(MediaSniffer.tryBuildPlayableCandidateUrl(iosAudio))
        assertNotNull(MediaSniffer.tryBuildPlayableCandidateUrl(androidAudio))
    }

    @Test
    fun `withAudioExtractionFallback never selects silent adaptive video-only stream and surfaces paired M4A directly`() {
        val pairedOnly = listOf(
            com.example.data.model.DetectedMedia(
                url = "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR&itag=137&mime=video%2Fmp4",
                title = "HD Video",
                mimeType = "video/mp4",
                mediaType = MediaType.VIDEO,
                extension = "mp4",
                contentLengthBytes = 40_000_000L,
                qualityLabel = "1080p • Full HD (MP4)",
                muxAudioUrl = "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140&mime=audio%2Fmp4"
            )
        )
        val enriched = MediaSniffer.withAudioExtractionFallback(pairedOnly)
        val audioOption = enriched.firstOrNull { it.mediaType == MediaType.AUDIO }
        assertNotNull(audioOption)
        assertEquals("m4a", audioOption?.extension)
        assertFalse(audioOption?.extractAudioFromVideo == true)
        assertTrue(audioOption?.url?.contains("itag=140") == true)
    }
}
