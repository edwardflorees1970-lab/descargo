package com.descargo.app.ui

import androidx.compose.ui.graphics.Color

/** Social networks shown as shortcuts. [home] opens in the in-app browser. */
data class Site(val name: String, val home: String, val color: Color, val needsLogin: Boolean = false)

val SOCIAL_SITES = listOf(
    Site("YouTube", "https://m.youtube.com", Color(0xFFFF3B30)),
    Site("TikTok", "https://www.tiktok.com", Color(0xFF25F4EE)),
    Site("Facebook", "https://m.facebook.com/watch", Color(0xFF1877F2)),
    Site("Instagram", "https://www.instagram.com", Color(0xFFD62976), needsLogin = true),
    Site("X", "https://x.com", Color(0xFF9AA0A6), needsLogin = true),
    Site("Telegram", "https://t.me/s/europa_press", Color(0xFF29A9EB)),
    Site("Pinterest", "https://www.pinterest.com", Color(0xFFE60023)),
    Site("Threads", "https://www.threads.com", Color(0xFF8E8E93)),
    Site("Reddit", "https://www.reddit.com", Color(0xFFFF4500), needsLogin = true),
    Site("Twitch", "https://m.twitch.tv", Color(0xFF9146FF)),
    Site("Vimeo", "https://vimeo.com/watch", Color(0xFF1AB7EA), needsLogin = true),
    Site("Dailymotion", "https://www.dailymotion.com", Color(0xFF3D7BF7)),
    Site("SoundCloud", "https://m.soundcloud.com", Color(0xFFFF5500)),
    Site("Spotify", "https://open.spotify.com", Color(0xFF1DB954)),
    Site("Snapchat", "https://www.snapchat.com/spotlight", Color(0xFFFFE600)),
    Site("Kwai", "https://www.kwai.com", Color(0xFFFF7A00)),
    Site("Bilibili", "https://m.bilibili.tv", Color(0xFF00A1D6)),
    Site("LinkedIn", "https://www.linkedin.com", Color(0xFF0A66C2), needsLogin = true),
    Site("Tumblr", "https://www.tumblr.com", Color(0xFF6A7BA2)),
)

/** Hosts whose links are worth offering from the clipboard (yt-dlp knows them). */
val SUPPORTED_HOSTS = listOf(
    "youtube.com", "youtu.be", "tiktok.com", "facebook.com", "fb.watch", "instagram.com", "x.com",
    "twitter.com", "t.me", "telegram.me", "pinterest.", "pin.it", "threads.net", "threads.com", "reddit.com",
    "redd.it", "twitch.tv", "vimeo.com", "dailymotion.com", "dai.ly", "soundcloud.com", "snapchat.com",
    "kwai.com", "bilibili.", "linkedin.com", "tumblr.com", "vk.com", "vkvideo.ru", "ok.ru", "rumble.com",
    "bandcamp.com", "mixcloud.com", "open.spotify.com", "spotify.link", "spoti.fi", "likee.video", "streamable.com", "9gag.com", "imgur.com",
)
