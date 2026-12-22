package com.dmusic.app.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import com.dmusic.app.core.vault.AppLanguage

data class TranslationLanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
)

object TranslationLanguages {
    val ALL: List<TranslationLanguageOption> = listOf(
        TranslationLanguageOption("id", "Indonesian", "Bahasa Indonesia"),
        TranslationLanguageOption("en", "English", "English"),
        TranslationLanguageOption("ja", "Japanese", "日本語"),
        TranslationLanguageOption("ko", "Korean", "한국어"),
        TranslationLanguageOption("zh-CN", "Chinese (Simplified)", "简体中文"),
        TranslationLanguageOption("zh-TW", "Chinese (Traditional)", "繁體中文"),
        TranslationLanguageOption("ms", "Malay", "Bahasa Melayu"),
        TranslationLanguageOption("jv", "Javanese", "Basa Jawa"),
        TranslationLanguageOption("su", "Sundanese", "Basa Sunda"),
        TranslationLanguageOption("ar", "Arabic", "العربية"),
        TranslationLanguageOption("es", "Spanish", "Español"),
        TranslationLanguageOption("fr", "French", "Français"),
        TranslationLanguageOption("de", "German", "Deutsch"),
        TranslationLanguageOption("it", "Italian", "Italiano"),
        TranslationLanguageOption("pt", "Portuguese", "Português"),
        TranslationLanguageOption("ru", "Russian", "Русский"),
        TranslationLanguageOption("th", "Thai", "ไทย"),
        TranslationLanguageOption("vi", "Vietnamese", "Tiếng Việt"),
        TranslationLanguageOption("tl", "Filipino / Tagalog", "Filipino"),
        TranslationLanguageOption("hi", "Hindi", "हिन्दी"),
        TranslationLanguageOption("tr", "Turkish", "Türkçe"),
        TranslationLanguageOption("nl", "Dutch", "Nederlands"),
        TranslationLanguageOption("pl", "Polish", "Polski"),
        TranslationLanguageOption("sv", "Swedish", "Svenska"),
        TranslationLanguageOption("uk", "Ukrainian", "Українська"),
        TranslationLanguageOption("fa", "Persian", "فارسی"),
        TranslationLanguageOption("ur", "Urdu", "اردو"),
        TranslationLanguageOption("bn", "Bengali", "বাংলা"),
        TranslationLanguageOption("ta", "Tamil", "தமிழ்"),
        TranslationLanguageOption("el", "Greek", "Ελληνικά"),
        TranslationLanguageOption("iw", "Hebrew", "עברית"),
        TranslationLanguageOption("cs", "Czech", "Čeština"),
        TranslationLanguageOption("ro", "Romanian", "Română"),
        TranslationLanguageOption("hu", "Hungarian", "Magyar"),
        TranslationLanguageOption("fi", "Finnish", "Suomi"),
        TranslationLanguageOption("no", "Norwegian", "Norsk"),
        TranslationLanguageOption("da", "Danish", "Dansk"),
        TranslationLanguageOption("my", "Burmese", "မြန်မာ"),
    )

    fun labelFor(code: String): String =
        ALL.firstOrNull { it.code.equals(code, ignoreCase = true) }?.let { "${it.nativeName} (${it.code.uppercase()})" }
            ?: code.uppercase()

    fun shortCode(code: String): String = code.uppercase()
}

data class AppStrings(
    val home: String,
    val explore: String,
    val search: String,
    val library: String,
    val settings: String,
    val searchHint: String,
    val offlineMode: String,
    val offlineDownloads: String,
    val listeningStats: String,
    val themesTitle: String,
    val karaokeMode: String,
    val fullScreenLyrics: String,
    val sleepTimer: String,
    val customDuration: String,
    val stopAtClockTime: String,
    val appearance: String,
    val playback: String,
    val soundEq: String,
    val lyrics: String,
    val language: String,
    val connections: String,
    val signInGoogle: String,
    val signOut: String,
    val downloadOffline: String,
    val playNext: String,
    val addToQueue: String,
    val playAll: String,
    val shuffle: String,
)

object AppLocalization {
    fun timeGreeting(hour24: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.Indonesia -> when (hour24) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..17 -> "Selamat sore"
            else -> "Selamat malam"
        }
        AppLanguage.Japanese -> when (hour24) {
            in 4..10 -> "おはようございます"
            in 11..17 -> "こんにちは"
            else -> "こんばんは"
        }
        AppLanguage.Korean -> when (hour24) {
            in 4..11 -> "좋은 아침이에요"
            in 12..17 -> "좋은 오후예요"
            else -> "좋은 저녁이에요"
        }
        AppLanguage.Spanish -> when (hour24) {
            in 5..11 -> "Buenos días"
            in 12..18 -> "Buenas tardes"
            else -> "Buenas noches"
        }
        AppLanguage.English -> when (hour24) {
            in 4..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun forLanguage(lang: AppLanguage): AppStrings = when (lang) {
        AppLanguage.Indonesia -> AppStrings(
            home = "Beranda",
            explore = "Jelajah",
            search = "Cari",
            library = "Koleksi",
            settings = "Setelan",
            searchHint = "Cari lagu, artis, album...",
            offlineMode = "Mode Offline",
            offlineDownloads = "Musik Offline",
            listeningStats = "Statistik D'Music",
            themesTitle = "Galeri Tema D'Music",
            karaokeMode = "Lirik Karaoke",
            fullScreenLyrics = "Lirik Layar Penuh",
            sleepTimer = "Timer Tidur",
            customDuration = "Durasi Kustom",
            stopAtClockTime = "Selesai Jam",
            appearance = "Tampilan, Font & Tema",
            playback = "Pemutaran",
            soundEq = "Suara & 10-Band EQ",
            lyrics = "Lirik, Font & Terjemahan",
            language = "Bahasa & Wilayah",
            connections = "Akun, Jam & Scrobble",
            signInGoogle = "Masuk dengan Google",
            signOut = "Keluar",
            downloadOffline = "Unduh offline",
            playNext = "Putar berikutnya",
            addToQueue = "Tambah ke antrean",
            playAll = "Putar",
            shuffle = "Acak",
        )
        AppLanguage.Japanese -> AppStrings(
            home = "ホーム",
            explore = "探索",
            search = "検索",
            library = "ライブラリ",
            settings = "設定",
            searchHint = "曲・アーティスト・アルバムを検索...",
            offlineMode = "オフラインモード",
            offlineDownloads = "オフライン保存",
            listeningStats = "D'Music 再生統計",
            themesTitle = "D'Music テーマギャラリー",
            karaokeMode = "カラオケ歌詞",
            fullScreenLyrics = "全画面カラオケ",
            sleepTimer = "スリープタイマー",
            customDuration = "カスタム時間",
            stopAtClockTime = "終了時刻を指定",
            appearance = "外観・フォント・テーマ",
            playback = "再生",
            soundEq = "音質・10バンドEQ",
            lyrics = "歌詞・翻訳",
            language = "言語と地域",
            connections = "アカウント・Jam",
            signInGoogle = "Googleでログイン",
            signOut = "ログアウト",
            downloadOffline = "オフライン保存",
            playNext = "次に再生",
            addToQueue = "キューに追加",
            playAll = "再生",
            shuffle = "シャッフル",
        )
        AppLanguage.Korean -> AppStrings(
            home = "홈",
            explore = "둘러보기",
            search = "검색",
            library = "보관함",
            settings = "설정",
            searchHint = "노래, 아티스트, 앨범 검색...",
            offlineMode = "오프라인 모드",
            offlineDownloads = "오프라인 음악",
            listeningStats = "D'Music 감상 통계",
            themesTitle = "D'Music 테마 갤러리",
            karaokeMode = "노래방 가사",
            fullScreenLyrics = "전체 화면 가사",
            sleepTimer = "취침 타이머",
            customDuration = "사용자 지정 시간",
            stopAtClockTime = "종료 시각 설정",
            appearance = "테마 · 글꼴 · 디자인",
            playback = "재생",
            soundEq = "사운드 & 10밴드 EQ",
            lyrics = "가사 · 번역",
            language = "언어 및 지역",
            connections = "계정 · Jam · 스크로블",
            signInGoogle = "Google 로그인",
            signOut = "로그아웃",
            downloadOffline = "오프라인 저장",
            playNext = "다음 재생",
            addToQueue = "재생목록에 추가",
            playAll = "재생",
            shuffle = "셔플",
        )
        AppLanguage.Spanish -> AppStrings(
            home = "Inicio",
            explore = "Explorar",
            search = "Buscar",
            library = "Biblioteca",
            settings = "Ajustes",
            searchHint = "Buscar canciones, artistas, álbumes...",
            offlineMode = "Modo sin conexión",
            offlineDownloads = "Música offline",
            listeningStats = "Estadísticas D'Music",
            themesTitle = "Galería de temas D'Music",
            karaokeMode = "Letras Karaoke",
            fullScreenLyrics = "Pantalla completa",
            sleepTimer = "Temporizador",
            customDuration = "Duración personalizada",
            stopAtClockTime = "Detener a las",
            appearance = "Apariencia, Fuentes y Temas",
            playback = "Reproducción",
            soundEq = "Sonido y EQ 10 bandas",
            lyrics = "Letras y Traducción",
            language = "Idioma y Región",
            connections = "Cuenta, Jam y Scrobble",
            signInGoogle = "Iniciar sesión con Google",
            signOut = "Cerrar sesión",
            downloadOffline = "Descargar offline",
            playNext = "Reproducir siguiente",
            addToQueue = "Añadir a la cola",
            playAll = "Reproducir",
            shuffle = "Aleatorio",
        )
        AppLanguage.English -> AppStrings(
            home = "Home",
            explore = "Explore",
            search = "Search",
            library = "Library",
            settings = "Settings",
            searchHint = "Search songs, artists, albums...",
            offlineMode = "Offline Mode",
            offlineDownloads = "Offline Music",
            listeningStats = "D'Music Stats",
            themesTitle = "D'Music Theme Gallery",
            karaokeMode = "Karaoke Lyrics",
            fullScreenLyrics = "Full-Screen Karaoke",
            sleepTimer = "Sleep Timer",
            customDuration = "Custom Duration",
            stopAtClockTime = "Stop at Time",
            appearance = "Appearance, Fonts & Themes",
            playback = "Playback",
            soundEq = "Sound & 10-Band EQ",
            lyrics = "Lyrics, Fonts & Translation",
            language = "Language & Region",
            connections = "Account, Jam & Scrobble",
            signInGoogle = "Sign in with Google",
            signOut = "Sign out",
            downloadOffline = "Download offline",
            playNext = "Play next",
            addToQueue = "Add to queue",
            playAll = "Play",
            shuffle = "Shuffle",
        )
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppLocalization.forLanguage(AppLanguage.Indonesia) }
