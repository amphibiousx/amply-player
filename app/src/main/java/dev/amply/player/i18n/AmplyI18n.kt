package dev.amply.player.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AmplyLanguageMode {
    SYSTEM,
    RU,
    EN
}

@Immutable
interface AmplyStrings {
    val languageCode: String
    // Common
    val back: String
    val cancel: String
    val create: String
    val save: String
    val retry: String
    val clear: String
    val listen: String
    val guest: String
    val stats: String
    val settings: String
    val openAccount: String
    val trackActions: String
    val follow: String
    val unfollow: String
    val followersLabel: String
    val tracksLabel: String
    val secondsShort: String
    // Library / Home
    val yourLibrary: String
    val albumChip: String
    val createAlbumDesc: String
    val sectionRecent: String
    val sectionFavorites: String
    val sectionPlaylists: String
    val sectionAlbums: String
    val sectionFollowing: String
    val sectionUploads: String
    val backToLibrary: String
    val goToSearch: String
    val createPlus: String
    val createPlaylist: String
    val createAlbum: String
    val findAlbum: String
    val findArtist: String
    val newAlbumTitle: String
    val newPlaylistTitle: String
    val nameLabel: String
    val descOptionalLabel: String
    val emptyRecentPreview: String
    val emptyRecentTitle: String
    val emptyRecentSub: String
    val emptyFavoritesPreview: String
    val emptyFavoritesTitle: String
    val emptyFavoritesSub: String
    val emptyPlaylistsPreview: String
    val emptyPlaylistsTitle: String
    val emptyPlaylistsSub: String
    val emptyAlbumsPreview: String
    val emptyAlbumsTitle: String
    val emptyAlbumsSub: String
    val emptyAlbumsGuestSub: String
    val emptyFollowingPreview: String
    val emptyFollowingTitle: String
    val emptyFollowingSub: String
    val emptyUploadsPreview: String
    val emptyUploadsTitle: String
    val emptyUploadsSub: String
    val emptyUploadsGuestSub: String
    val emptyUploadsExpiredSub: String
    val playlistTitleFallback: String
    val playlistNotFound: String
    val playlistNotFoundSub: String
    val playlistEmpty: String
    val playlistEmptySub: String
    val playlistLoading: String
    val playlistLoadingSub: String
    val playlistSearchPlaceholder: String
    val playlistSearchEmptyTitle: String
    val playlistSearchEmptySub: String
    val albumSearchPlaceholder: String
    val albumEmpty: String
    val albumEmptySub: String
    val albumLoading: String
    val albumNotFound: String
    val addToAlbum: String
    val albumNameLabel: String
    val pickerNoAlbums: String
    val removeFromThisPlaylist: String
    val removeFromThisAlbum: String
    val albumTitleFallback: String
    val backToAlbums: String
    val syncFromAccount: String
    val readOnlyBannerTitle: String
    val readOnlyRetry: String
    // Search
    val searchTitle: String
    val searchPlaceholder: String
    val clearSearch: String
    val clearAll: String
    val searchFilterTracks: String
    val searchFilterArtists: String
    val searchFilterPlaylists: String
    val searchEmptyTitle: String
    val searchEmptySub: String
    val searchQuickTags: String
    val searchRecentQueries: String
    val searchRecentArtists: String
    val searchNoArtists: String
    val searchNoPlaylists: String
    // Settings
    val settingsTitle: String
    val tabCustomization: String
    val tabAudio: String
    val tabOther: String
    val colorTheme: String
    val systemColorsTitle: String
    val systemColorsSub: String
    val darkThemeSection: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val languageSection: String
    val languageSystem: String
    val languageRu: String
    val languageEn: String
    val languageActiveLabel: String
    val audioQualitySection: String
    val highQualityTitle: String
    val highQualitySub: String
    val gaplessTitle: String
    val gaplessSub: String
    val crossfadeTitle: String
    val crossfadeSub: String
    val crossfadeSheetSub: String
    val trackDelayTitle: String
    val trackDelaySub: String
    val trackDelaySheetSub: String
    val transitionOffLabel: String
    val transitionTurnOff: String
    val doneLabel: String
    val feedbackSection: String
    val hapticScrubTitle: String
    val hapticScrubSub: String
    val aboutSection: String
    val officialSourcesSection: String
    val sourceGithubSub: String
    val sourceTelegramSub: String
    // Account
    val accountTitle: String
    val sessionExpiredTitle: String
    val sessionExpiredDefault: String
    val relogin: String
    val reloginBrowser: String
    val reloginRowSub: String
    val checkingSession: String
    val outboxWaitingTitle: String
    val retryNow: String
    val outboxLikes: String
    val outboxFollows: String
    val outboxPlaylists: String
    val signInTitle: String
    val loadingProfile: String
    val signInPromo: String
    val signInBrowser: String
    val checkingSessionBtn: String
    val editProfile: String
    val shareProfile: String
    val onlineLikesTitle: String
    val onlineLikesOnSub: String
    val onlineLikesOffSub: String
    val refreshFromSc: String
    val syncingLabel: String
    val refreshFromScSub: String
    val signOut: String
    val profileSheetTitle: String
    val profileSavedLocally: String
    val profileExpiredLocalNote: String
    val choosePhoto: String
    val cancelPhoto: String
    val resetPhoto: String
    val displayNameLabel: String
    val firstNameLabel: String
    val lastNameLabel: String
    val cityLabel: String
    val bioLabel: String
    val artistProfileTitle: String
    // Additional UI parity keys
    val collapse: String
    val actions: String
    val share: String
    val delete: String
    val close: String
    val refresh: String
    val hide: String
    val understood: String
    val exitBackToast: String
    val navHome: String
    val navSearch: String
    val likeLabel: String
    val addToFavorites: String
    val removeFromFavorites: String
    val pauseLabel: String
    val playLabel: String
    val previousLabel: String
    val nextLabel: String
    val availableOffline: String
    val followingSingle: String
    val nowPlaying: String
    val nothingPlaying: String
    val shuffleOnDesc: String
    val shuffleOffDesc: String
    val repeatOffDesc: String
    val repeatOnceDesc: String
    val repeatInfiniteDesc: String
    val artistProfileSc: String
    val addToPlaylist: String
    val downloading: String
    val downloaded: String
    val download: String
    val allSettingsAndCustomization: String
    val playlistNameLabel: String
    val createAndAdd: String
    val pickerNoPlaylists: String
    val alreadyAdded: String
    val playlistActionsDesc: String
    val albumActionsDesc: String
    val deletePlaylistAction: String
    val deleteAlbumAction: String
    val deleteCollectionConfirmSub: String
    val backToPlayer: String
    val loadingArtistProfile: String
    val failedLoadProfile: String
    val followingState: String
    val artistNoUploads: String
    val artistNoPlaylists: String
    val artistNoReposts: String
    val artistNoLikes: String
    val artistLikesHidden: String
    val loadMore: String
    val loadingData: String
    val checkAgain: String
    val artistTabTracks: String
    val artistTabPlaylists: String
    val artistTabReposts: String
    val artistTabLikes: String
    val trackUnavailableLabel: String
    val trackGeoBlockedLabel: String
    val trackPreviewOnlyLabel: String
    val trackUnavailableTapError: String
    val searchLoadMoreError: String
    val onboardingTitle: String
    val onboardingPara1: String
    val onboardingPara2: String
    val onboardingPara3: String
    val onboardingPara4: String
    val onboardingAcceptCheck: String
    val onboardingAcceptBtn: String
    val onboardingInviteTitle: String
    val onboardingInviteSub: String
    val onboardingSignIn: String
    val onboardingGuest: String
    val authClearingSession: String
    val authPageError: String
    val linkPromptTitle: String
    val linkPromptBody: String
    val openSettingsBtn: String
    val laterBtn: String
    val transferTitle: String
    val transferDefaultBody: String
    val periodWeek: String
    val periodMonth: String
    val periodYear: String
    val periodAll: String
    val statsOtherGenre: String
    val statsUnknownArtist: String
    val statsEmptyTitle: String
    val statsEmptySub: String
    val statsPeriodEmpty: String
    val statsGenreHeader: String
    val statsPeriodEmptyDot: String
    val statsTopArtists: String
    val statsCalcInfoTitle: String
    val statsCalcRuleVerified: String
    val statsCalcRuleThreshold: String
    val statsCalcRuleExcluded: String
    val statsCollapse: String
    val statsTrackFallback: String
    val statsListenedLabel: String
    val toastNoDownloadStream: String
    val toastOutboxSynced: String
    val toastDownloadNoPermission: String
    val toastDownloadErrorFallback: String
    val renameAction: String
    val renamePlaylistTitle: String
    val renameAlbumTitle: String
    val addLabel: String
    val sharePreviewTitle: String
    val playlistSharePrefix: String
    val albumSharePrefix: String
    val checkingSessionShort: String
    val cloudNotSynced: String
    val noToken: String
    val openInBrowser: String
    val guestSignInDesc: String
    val monochromeOledTitle: String
    val monochromeOledSub: String
    val playbackSourceError: String
    val playbackTryAgain: String
    val playbackUnavailableStream: String
    val playbackInvalidStreamUrl: String
    val playbackPlayerNotReady: String
    val playbackPlayerError: String
    val playbackNetworkError: String
    val networkHostUnreachable: String
    val networkTimeoutError: String
    val searchCheckInternet: String
    val syncLikes: String
    val syncPlaylists: String
    val syncAlbums: String
    val syncUploads: String
    val syncFollowing: String
    val syncLocalOnly: String
    val syncErrorWord: String
    val syncInProgress: String
    val transferNotFound: String
    val transferInvalidJson: String
    val clearHistoryDesc: String
    val clearHistoryConfirmTitle: String
    val clearHistoryConfirmSub: String
    val sortDesc: String
    val sortTitle: String
    val sortDirectionTitle: String
    val sortOptionDateAdded: String
    val sortOptionTitle: String
    val sortOptionArtist: String
    val sortOptionDuration: String
    val sortDirNewestFirst: String
    val sortDirReverse: String
    val sortDirAscAlpha: String
    val sortDirDescAlpha: String
    val sortDirLongestFirst: String
    val sortDirShortestFirst: String
    val downloadAllLabel: String
    val cancelDownloadDesc: String
    val shuffleLabel: String
    val batchDownloadAllAlready: String
    val batchDownloadCancelled: String
    fun batchDownloadProgress(done: Int, total: Int): String =
        if (languageCode == "ru") "Загружено $done из $total" else "Downloaded $done of $total"
    fun batchDownloadFinished(done: Int, total: Int, failed: Int): String =
        if (languageCode == "ru") {
            if (failed > 0) "Скачано $done из $total (ошибок: $failed)" else "Скачано $done из $total"
        } else {
            if (failed > 0) "Downloaded $done of $total ($failed failed)" else "Downloaded $done of $total"
        }
    fun formatTrackCount(count: Int): String = if (languageCode == "ru") {
        val mod100 = count % 100
        val mod10 = count % 10
        val word = when {
            mod100 in 11..14 -> "треков"
            mod10 == 1 -> "трек"
            mod10 in 2..4 -> "трека"
            else -> "треков"
        }
        "$count $word"
    } else {
        if (count == 1) "1 track" else "$count tracks"
    }

    fun formatFollowersFull(count: Int): String {
        val locale = if (languageCode == "ru") Locale("ru") else Locale.US
        val decimalSuffix = if (languageCode == "ru") ",0" else ".0"
        return when {
            count >= 1_000_000 -> {
                val m = String.format(locale, "%.1f", count / 1_000_000f).removeSuffix(decimalSuffix)
                if (languageCode == "ru") "${m}M подписчиков" else "${m}M followers"
            }
            count >= 1_000 -> {
                val k = String.format(locale, "%.1f", count / 1_000f).removeSuffix(decimalSuffix)
                if (languageCode == "ru") "${k}K подписчиков" else "${k}K followers"
            }
            languageCode == "ru" -> {
                val mod100 = count % 100
                val mod10 = count % 10
                val word = when {
                    mod100 in 11..14 -> "подписчиков"
                    mod10 == 1 -> "подписчик"
                    mod10 in 2..4 -> "подписчика"
                    else -> "подписчиков"
                }
                "$count $word"
            }
            else -> if (count == 1) "1 follower" else "$count followers"
        }
    }

    fun formatFollowersCompact(count: Int): String {
        val locale = if (languageCode == "ru") Locale("ru") else Locale.US
        val decimalSuffix = if (languageCode == "ru") ",0" else ".0"
        return when {
            count >= 1_000_000 -> String.format(locale, "%.1f", count / 1_000_000f).removeSuffix(decimalSuffix) + "M"
            count >= 1_000 -> String.format(locale, "%.1f", count / 1_000f).removeSuffix(decimalSuffix) + "K"
            else -> count.toString()
        }
    }

    fun openSectionDesc(title: String): String =
        if (languageCode == "ru") "Открыть $title" else "Open $title"

    fun resolvedLanguageName(): String =
        if (languageCode == "ru") "Русский" else "English"

    fun playlistFoundLabel(found: Int, total: Int): String =
        if (languageCode == "ru") "Найдено: $found из $total" else "Found: $found of $total"

    fun searchResultsLabel(count: Int): String =
        if (languageCode == "ru") "Найдено: $count" else "Results: $count"

    fun deleteCollectionConfirmTitle(title: String): String =
        if (languageCode == "ru") "Удалить «$title»?" else "Delete \"$title\"?"

    fun statsAllArtists(count: Int): String =
        if (languageCode == "ru") "Все ($count)" else "All ($count)"

    fun statsArtistPlays(plays: Int): String =
        if (languageCode == "ru") "Прослушиваний: $plays" else "Plays: $plays"

    fun statsPlaysCount(n: Int): String = if (languageCode == "ru") {
        val mod100 = n % 100
        val mod10 = n % 10
        val word = when {
            mod100 in 11..14 -> "воспроизведений"
            mod10 == 1 -> "воспроизведение"
            mod10 in 2..4 -> "воспроизведения"
            else -> "воспроизведений"
        }
        "$n $word"
    } else {
        if (n == 1) "1 play" else "$n plays"
    }

    fun statsMinutesLabel(n: Int): String = if (languageCode == "ru") {
        val mod100 = n % 100
        val mod10 = n % 10
        when {
            mod100 in 11..14 -> "Минут прослушано"
            mod10 == 1 -> "Минута прослушана"
            mod10 in 2..4 -> "Минуты прослушано"
            else -> "Минут прослушано"
        }
    } else {
        if (n == 1) "Minute listened" else "Minutes listened"
    }

    fun statsHoursLabel(): String =
        if (languageCode == "ru") "Часов прослушано" else "Hours listened"

    fun statsTracksLabel(n: Int): String = if (languageCode == "ru") {
        val mod100 = n % 100
        val mod10 = n % 10
        when {
            mod100 in 11..14 -> "Треков прослушано"
            mod10 == 1 -> "Трек прослушан"
            mod10 in 2..4 -> "Трека прослушано"
            else -> "Треков прослушано"
        }
    } else {
        if (n == 1) "Track listened" else "Tracks listened"
    }

    fun statsDurationShort(hours: Long, remMin: Long): String = if (languageCode == "ru") {
        when {
            hours <= 0L -> "${remMin}м"
            remMin == 0L -> "${hours}ч"
            else -> "${hours}ч ${remMin}м"
        }
    } else {
        when {
            hours <= 0L -> "${remMin}m"
            remMin == 0L -> "${hours}h"
            else -> "${hours}h ${remMin}m"
        }
    }

    fun authErrorDetail(code: Int, desc: String, failedUrl: String): String =
        if (languageCode == "ru") {
            "Ошибка $code (${desc.ifBlank { "сбой подключения" }}) на $failedUrl"
        } else {
            "Error $code (${desc.ifBlank { "connection error" }}) at $failedUrl"
        }

    fun authHttpError(status: Int, failedUrl: String): String =
        if (languageCode == "ru") "HTTP $status на $failedUrl" else "HTTP $status at $failedUrl"

    fun toastOutboxRemaining(count: Int): String =
        if (languageCode == "ru") "Осталось в очереди: $count" else "Remaining in queue: $count"

    fun toastDownloadFailed(reason: String): String =
        if (languageCode == "ru") "Ошибка скачивания: $reason" else "Download failed: $reason"

    fun searchNoResultsFor(query: String): String =
        if (languageCode == "ru") "Ничего не найдено по запросу «$query»" else "No results for \"$query\""

    fun searchError(reason: String): String =
        if (languageCode == "ru") "Ошибка поиска: $reason" else "Search error: $reason"

    fun playbackRecoverFailed(statusTag: String, reason: String): String =
        if (languageCode == "ru") "Не удалось восстановить поток ($statusTag): $reason"
        else "Could not recover stream ($statusTag): $reason"

    fun playbackStreamFailed(statusTag: String, reason: String): String =
        if (languageCode == "ru") "Ошибка воспроизведения ($statusTag): $reason"
        else "Playback error ($statusTag): $reason"

    fun playbackTrackStartFailed(reason: String): String =
        if (languageCode == "ru") "Не удалось запустить трек: $reason"
        else "Could not start track: $reason"

    fun playbackStreamUnavailableFor(title: String): String =
        if (languageCode == "ru") "Поток для «$title» недоступен."
        else "Stream for \"$title\" is unavailable."

    fun playbackStreamLoadFailed(reason: String): String =
        if (languageCode == "ru") "Не удалось загрузить поток: $reason"
        else "Could not load stream: $reason"

    fun playbackSwitchFailed(reason: String): String =
        if (languageCode == "ru") "Ошибка переключения трека: $reason"
        else "Track switch error: $reason"

    fun transferImportedCount(count: Int): String =
        if (languageCode == "ru") "Импортировано треков: $count"
        else "Imported tracks: $count"

    fun transferImportFailed(reason: String): String =
        if (languageCode == "ru") "Ошибка импорта: $reason"
        else "Import failed: $reason"

    fun transferRestoredJson(count: Int): String =
        if (languageCode == "ru") "Восстановлено из JSON: $count треков"
        else "Restored from JSON: $count tracks"

    fun importScTitle(count: Int): String =
        if (languageCode == "ru") "Импорт SoundCloud ($count)"
        else "SoundCloud Import ($count)"

    fun statsShareSummary(mins: Long, runs: Int, topArtist: String, topGenre: String): String =
        if (languageCode == "ru") {
            "Моя статистика в Amply: $mins мин, запусков $runs, топ-артист: $topArtist, жанр: $topGenre."
        } else {
            "My Amply stats: $mins min, $runs plays, top artist: $topArtist, genre: $topGenre."
        }
}

object RuAmplyStrings : AmplyStrings {
    override val languageCode = "ru"
    override val back = "Назад"
    override val cancel = "Отмена"
    override val create = "Создать"
    override val save = "Сохранить"
    override val retry = "Повторить"
    override val clear = "Очистить"
    override val listen = "Слушать"
    override val guest = "Гость"
    override val stats = "Статистика"
    override val settings = "Настройки"
    override val openAccount = "Открыть аккаунт"
    override val trackActions = "Действия с треком"
    override val follow = "Подписаться"
    override val unfollow = "Отписаться"
    override val followersLabel = "Подписчики"
    override val tracksLabel = "Треки"
    override val secondsShort = "с"
    override val yourLibrary = "Твоя медиатека"
    override val albumChip = "Альбом"
    override val createAlbumDesc = "Создать альбом"
    override val sectionRecent = "Недавно звучало"
    override val sectionFavorites = "Избранное"
    override val sectionPlaylists = "Плейлисты"
    override val sectionAlbums = "Альбомы"
    override val sectionFollowing = "Подписки"
    override val sectionUploads = "Загрузки"
    override val backToLibrary = "Назад в медиатеку"
    override val goToSearch = "Перейти к поиску"
    override val createPlus = "+ Создать"
    override val createPlaylist = "Создать плейлист"
    override val createAlbum = "Создать альбом"
    override val findAlbum = "Найти альбом"
    override val findArtist = "Найти артиста"
    override val newAlbumTitle = "Новый альбом"
    override val newPlaylistTitle = "Новый плейлист"
    override val nameLabel = "Название"
    override val descOptionalLabel = "Описание (необязательно)"
    override val emptyRecentPreview = "Пока пусто. Включи первый трек — история появится здесь."
    override val emptyRecentTitle = "Пока пусто"
    override val emptyRecentSub = "Включи первый трек — история появится здесь."
    override val emptyFavoritesPreview = "Добавляй любимые треки сердечком."
    override val emptyFavoritesTitle = "Нет избранных треков"
    override val emptyFavoritesSub = "Добавляй любимые треки сердечком."
    override val emptyPlaylistsPreview = "Собери свой первый плейлист."
    override val emptyPlaylistsTitle = "Плейлистов пока нет"
    override val emptyPlaylistsSub = "Собери свой первый плейлист."
    override val emptyAlbumsPreview = "Пока нет созданных или сохранённых альбомов."
    override val emptyAlbumsTitle = "Альбомов пока нет"
    override val emptyAlbumsSub = "Пока нет созданных или сохранённых альбомов."
    override val emptyAlbumsGuestSub = "Пока нет созданных или сохранённых альбомов."
    override val emptyFollowingPreview = "Подпишись на артиста, чтобы он появился здесь."
    override val emptyFollowingTitle = "Подписок пока нет"
    override val emptyFollowingSub = "Подпишись на артиста, чтобы он появился здесь."
    override val emptyUploadsPreview = "У вас пока нет скачанных треков."
    override val emptyUploadsTitle = "Загрузок пока нет"
    override val emptyUploadsSub = "У вас пока нет скачанных треков."
    override val emptyUploadsGuestSub = "У вас пока нет скачанных треков."
    override val emptyUploadsExpiredSub = "У вас пока нет скачанных треков."
    override val playlistTitleFallback = "Плейлист"
    override val playlistNotFound = "Плейлист не найден"
    override val playlistNotFoundSub = "Попробуй вернуться в раздел «Плейлисты»."
    override val playlistEmpty = "Плейлист пока пуст"
    override val playlistEmptySub = "Добавь треки через ⋮ или долгое нажатие на любой трек."
    override val playlistLoading = "Треки загружаются"
    override val playlistLoadingSub = "Если треки не появились, проверь соединение."
    override val playlistSearchPlaceholder = "Поиск в плейлисте…"
    override val playlistSearchEmptyTitle = "Ничего не найдено"
    override val playlistSearchEmptySub = "Попробуй другое название трека или имя артиста."
    override val albumSearchPlaceholder = "Поиск в альбоме…"
    override val albumEmpty = "Альбом пока пуст"
    override val albumEmptySub = "Добавь треки через ⋮ или долгое нажатие на любой трек."
    override val albumLoading = "Треки альбома загружаются"
    override val albumNotFound = "Альбом не найден"
    override val addToAlbum = "Добавить в альбом"
    override val albumNameLabel = "Название альбома"
    override val pickerNoAlbums = "Альбомов пока нет — создай первый выше."
    override val removeFromThisPlaylist = "Убрать из этого плейлиста"
    override val removeFromThisAlbum = "Убрать из этого альбома"
    override val albumTitleFallback = "Альбом"
    override val backToAlbums = "Попробуй вернуться в раздел «Альбомы»."
    override val syncFromAccount = "Открыть аккаунт"
    override val readOnlyBannerTitle = "Режим только чтения"
    override val readOnlyRetry = "Попробовать снова"
    override val searchTitle = "Поиск"
    override val searchPlaceholder = "Треки, исполнители или альбомы…"
    override val clearSearch = "Очистить"
    override val clearAll = "Очистить всё"
    override val searchFilterTracks = "Треки"
    override val searchFilterArtists = "Исполнители"
    override val searchFilterPlaylists = "Плейлисты"
    override val searchEmptyTitle = "Найди любимую музыку"
    override val searchEmptySub = "Введи название трека, имя артиста или выбери жанр ниже."
    override val searchQuickTags = "Быстрые теги"
    override val searchRecentQueries = "Недавние запросы"
    override val searchRecentArtists = "Недавние артисты"
    override val searchNoArtists = "Подходящих артистов не найдено."
    override val searchNoPlaylists = "Подходящих плейлистов и альбомов не найдено."
    override val settingsTitle = "Настройки"
    override val tabCustomization = "Кастомизация"
    override val tabAudio = "Звук"
    override val tabOther = "Прочее"
    override val colorTheme = "Цветовая тема"
    override val systemColorsTitle = "Системные цвета"
    override val systemColorsSub = "Material You на основе обоев"
    override val darkThemeSection = "Тёмная тема"
    override val themeSystem = "Системная"
    override val themeLight = "Светлая"
    override val themeDark = "Тёмная"
    override val languageSection = "Язык"
    override val languageSystem = "Системный"
    override val languageRu = "Русский"
    override val languageEn = "English"
    override val languageActiveLabel = "Сейчас"
    override val audioQualitySection = "Качество и переходы"
    override val highQualityTitle = "Высокое качество потока"
    override val highQualitySub = "Максимальный доступный битрейт"
    override val gaplessTitle = "Без пауз"
    override val gaplessSub = "Переход без тишины между треками"
    override val crossfadeTitle = "Кроссфейд"
    override val crossfadeSub = "Плавное наложение треков"
    override val crossfadeSheetSub = "Длительность плавного перехода"
    override val trackDelayTitle = "Пауза между треками"
    override val trackDelaySub = "Тишина перед следующим треком"
    override val trackDelaySheetSub = "Длительность паузы тишины"
    override val transitionOffLabel = "Выкл"
    override val transitionTurnOff = "Выключить"
    override val doneLabel = "Готово"
    override val feedbackSection = "Отклик"
    override val hapticScrubTitle = "Точечный хаптик"
    override val hapticScrubSub = "Виброотклик при перемотке и смене"
    override val aboutSection = "О приложении"
    override val officialSourcesSection = "Официальные источники"
    override val sourceGithubSub = "Релизы"
    override val sourceTelegramSub = "Канал"
    override val accountTitle = "Аккаунт"
    override val sessionExpiredTitle = "Сессия SoundCloud истекла"
    override val sessionExpiredDefault = "Изменения не сохраняются на серверах SoundCloud — перезайдите для автоматической синхронизации лайков, подписок и плейлистов."
    override val relogin = "Перезайти"
    override val reloginBrowser = "Перезайти в браузере"
    override val reloginRowSub = "Обновить сессию или сменить аккаунт"
    override val checkingSession = "Проверка новой сессии SoundCloud…"
    override val outboxWaitingTitle = "Ждут синхронизации с SoundCloud"
    override val retryNow = "Повторить сейчас"
    override val outboxLikes = "лайки"
    override val outboxFollows = "подписки"
    override val outboxPlaylists = "плейлисты"
    override val signInTitle = "Вход в SoundCloud"
    override val loadingProfile = "Загрузка профиля…"
    override val signInPromo = "Подключи аккаунт через браузер, чтобы синхронизировать избранное, плейлисты и подписки."
    override val signInBrowser = "Войти через браузер"
    override val checkingSessionBtn = "Проверка сессии…"
    override val editProfile = "Изменить профиль"
    override val shareProfile = "Поделиться профилем"
    override val onlineLikesTitle = "Онлайн избранное"
    override val onlineLikesOnSub = "Лайки синхронизируются с SoundCloud"
    override val onlineLikesOffSub = "Только локальное сохранение на устройстве"
    override val refreshFromSc = "Обновить из SoundCloud"
    override val syncingLabel = "Синхронизация…"
    override val refreshFromScSub = "Синхронизировать профиль и медиатеку"
    override val signOut = "Выйти"
    override val profileSheetTitle = "Профиль"
    override val profileSavedLocally = "Сохраняется локально в Amply"
    override val profileExpiredLocalNote = "Локальный профиль сохраняется на устройстве; изменения библиотеки ждут перевхода в SoundCloud."
    override val choosePhoto = "Выбрать фото"
    override val cancelPhoto = "Отменить выбор"
    override val resetPhoto = "Сбросить фото"
    override val displayNameLabel = "Отображаемое имя"
    override val firstNameLabel = "Имя"
    override val lastNameLabel = "Фамилия"
    override val cityLabel = "Город"
    override val bioLabel = "О себе"
    override val artistProfileTitle = "Профиль артиста"
    override val collapse = "Свернуть"
    override val actions = "Действия"
    override val share = "Поделиться"
    override val delete = "Удалить"
    override val close = "Закрыть"
    override val refresh = "Обновить"
    override val hide = "Скрыть"
    override val understood = "Понятно"
    override val exitBackToast = "Нажмите ещё раз для выхода"
    override val navHome = "Главная"
    override val navSearch = "Поиск"
    override val likeLabel = "Нравится"
    override val addToFavorites = "В избранное"
    override val removeFromFavorites = "Убрать из избранного"
    override val pauseLabel = "Пауза"
    override val playLabel = "Воспроизвести"
    override val previousLabel = "Предыдущий"
    override val nextLabel = "Следующий"
    override val availableOffline = "Доступно офлайн"
    override val followingSingle = "Подписка"
    override val nowPlaying = "Сейчас играет"
    override val nothingPlaying = "Ничего не играет"
    override val shuffleOnDesc = "Случайный порядок: включён"
    override val shuffleOffDesc = "Случайный порядок: выключен"
    override val repeatOffDesc = "Повтор: выключен"
    override val repeatOnceDesc = "Повтор: 1 дополнительный раз"
    override val repeatInfiniteDesc = "Повтор: бесконечно"
    override val artistProfileSc = "Профиль артиста (SoundCloud)"
    override val addToPlaylist = "Добавить в плейлист"
    override val downloading = "Скачивание..."
    override val downloaded = "Скачано"
    override val download = "Скачать"
    override val allSettingsAndCustomization = "Все настройки и кастомизация"
    override val playlistNameLabel = "Название плейлиста"
    override val createAndAdd = "Создать и добавить"
    override val pickerNoPlaylists = "Плейлистов пока нет — создай первый выше."
    override val alreadyAdded = "Уже добавлен"
    override val playlistActionsDesc = "Действия с плейлистом"
    override val albumActionsDesc = "Действия с альбомом"
    override val deletePlaylistAction = "Удалить плейлист"
    override val deleteAlbumAction = "Удалить альбом"
    override val deleteCollectionConfirmSub = "Коллекция будет удалена локально. Текущее воспроизведение не прервётся."
    override val backToPlayer = "Назад в плеер"
    override val loadingArtistProfile = "Загружаю профиль артиста..."
    override val failedLoadProfile = "Не удалось загрузить профиль"
    override val followingState = "Вы подписаны"
    override val artistNoUploads = "Загруженные треки не найдены."
    override val artistNoPlaylists = "У артиста пока нет открытых плейлистов."
    override val artistNoReposts = "Репостов пока нет."
    override val artistNoLikes = "Лайкнутые треки не найдены."
    override val artistLikesHidden = "Артист скрыл свои лайки."
    override val loadMore = "Загрузить ещё"
    override val loadingData = "Загружаю данные..."
    override val checkAgain = "Проверить снова"
    override val artistTabTracks = "Треки"
    override val artistTabPlaylists = "Плейлисты"
    override val artistTabReposts = "Репосты"
    override val artistTabLikes = "Лайки"
    override val trackUnavailableLabel = "Недоступно"
    override val trackGeoBlockedLabel = "Недоступно в регионе"
    override val trackPreviewOnlyLabel = "Только превью"
    override val trackUnavailableTapError = "Этот трек сейчас недоступен для воспроизведения."
    override val searchLoadMoreError = "Не удалось догрузить результаты"
    override val onboardingTitle = "Перед стартом"
    override val onboardingPara1 = "Amply — экспериментальный сторонний клиент SoundCloud с открытым исходным кодом, созданный в стиле Material Design. Проект не связан с SoundCloud, не одобрен им и создан исключительно для более удобного прослушивания музыки."
    override val onboardingPara2 = "Вся музыка, обложки и метаданные принадлежат их авторам и правообладателям на SoundCloud. Amply не присваивает контент и лишь воспроизводит то, что доступно через сервис. Используя приложение, вы также соглашаетесь соблюдать правила SoundCloud."
    override val onboardingPara3 = "Всё происходит локально: ваши данные, авторизация и медиатека остаются только на вашем устройстве. Автор ничего не собирает и не хранит на сторонних серверах. Приложение предоставляется «как есть», без гарантий; разработчик не несёт ответственности за сбои, потерю данных или изменения в работе аккаунта SoundCloud."
    override val onboardingPara4 = "Amply бесплатен и распространяется под лицензией GPL-3.0. Исходный код открыт: вы можете изучать, изменять и использовать его в своих проектах с соблюдением условий лицензии."
    override val onboardingAcceptCheck = "Я прочитал(а) и согласен(на) с условиями"
    override val onboardingAcceptBtn = "Согласиться и продолжить"
    override val onboardingInviteTitle = "Для удобства войдите в аккаунт"
    override val onboardingInviteSub = "Синхронизируйте избранное, плейлисты и подписки с SoundCloud"
    override val onboardingSignIn = "Войти в аккаунт"
    override val onboardingGuest = "Продолжить как гость"
    override val authClearingSession = "Очистка предыдущей сессии…"
    override val authPageError = "Ошибка страницы входа"
    override val linkPromptTitle = "Открывать ссылки в Amply"
    override val linkPromptBody = "Чтобы ссылки SoundCloud открывались в Amply, включи «Открывать по умолчанию» для приложения в настройках Android."
    override val openSettingsBtn = "Открыть настройки"
    override val laterBtn = "Позже"
    override val transferTitle = "Перенос и импорт"
    override val transferDefaultBody = "Используйте поиск SoundCloud или настройки для экспорта треков."
    override val periodWeek = "Неделя"
    override val periodMonth = "Месяц"
    override val periodYear = "Год"
    override val periodAll = "За всё время"
    override val statsOtherGenre = "Другое"
    override val statsUnknownArtist = "Неизвестный артист"
    override val statsEmptyTitle = "История пока пуста"
    override val statsEmptySub = "Включите любой трек, и статистика начнёт собираться"
    override val statsPeriodEmpty = "За выбранный период прослушиваний пока нет"
    override val statsGenreHeader = "Жанр"
    override val statsPeriodEmptyDot = "За выбранный период пока нет прослушиваний."
    override val statsTopArtists = "Самые прослушиваемые исполнители"
    override val statsCalcInfoTitle = "Как считается рейтинг"
    override val statsCalcRuleVerified = "Подтверждённые прослушивания — не клики и скипы"
    override val statsCalcRuleThreshold = "Порог: 30 сек воспроизведения (для треков короче 30 сек — 80% или до конца)"
    override val statsCalcRuleExcluded = "Паузы и перемотки назад не учитываются"
    override val statsCollapse = "Свернуть"
    override val statsTrackFallback = "Трек"
    override val statsListenedLabel = "Прослушано"
    override val toastNoDownloadStream = "Для этого трека нет доступного потока для скачивания"
    override val toastOutboxSynced = "Очередь синхронизирована"
    override val toastDownloadNoPermission = "Нет разрешения на сохранение в Загрузки"
    override val toastDownloadErrorFallback = "неизвестная ошибка"
    override val renameAction = "Переименовать"
    override val renamePlaylistTitle = "Переименовать плейлист"
    override val renameAlbumTitle = "Переименовать альбом"
    override val addLabel = "Добавить"
    override val sharePreviewTitle = "Предпросмотр"
    override val playlistSharePrefix = "Плейлист"
    override val albumSharePrefix = "Альбом"
    override val checkingSessionShort = "Проверка сессии SoundCloud…"
    override val cloudNotSynced = "Облако не синхронизировано"
    override val noToken = "Нет токена"
    override val openInBrowser = "Открыть в браузере"
    override val guestSignInDesc = "Гость — войти в аккаунт"
    override val monochromeOledTitle = "Монохром (OLED)"
    override val monochromeOledSub = "Строгий чёрно-серый тон без цветов обоев"
    override val playbackSourceError = "ошибка источника"
    override val playbackTryAgain = "попробуйте снова"
    override val playbackUnavailableStream = "недоступный поток"
    override val playbackInvalidStreamUrl = "Получена некорректная ссылка на поток."
    override val playbackPlayerNotReady = "Плеер не успел подключиться — попробуйте ещё раз."
    override val playbackPlayerError = "ошибка плеера"
    override val playbackNetworkError = "ошибка сети"
    override val networkHostUnreachable = "Нет связи с SoundCloud — проверь интернет или DNS"
    override val networkTimeoutError = "SoundCloud не отвечает — попробуй ещё раз"
    override val searchCheckInternet = "проверь интернет"
    override val syncLikes = "лайки"
    override val syncPlaylists = "плейлисты"
    override val syncAlbums = "альбомы"
    override val syncUploads = "загрузки"
    override val syncFollowing = "подписки"
    override val syncLocalOnly = "локально"
    override val syncErrorWord = "ошибка"
    override val syncInProgress = "Синхронизация медиатеки SoundCloud…"
    override val transferNotFound = "По ссылке треки не найдены."
    override val transferInvalidJson = "Некорректный JSON-формат."
    override val clearHistoryDesc = "Очистить историю"
    override val clearHistoryConfirmTitle = "Очистить историю прослушиваний?"
    override val clearHistoryConfirmSub = "Список «Недавно звучало» будет очищен. Статистика прослушиваний сохранится."
    override val sortDesc = "Сортировать"
    override val sortTitle = "Сортировка"
    override val sortDirectionTitle = "Порядок"
    override val sortOptionDateAdded = "По дате добавления"
    override val sortOptionTitle = "По названию"
    override val sortOptionArtist = "По исполнителю"
    override val sortOptionDuration = "По длительности"
    override val sortDirNewestFirst = "Сначала новые"
    override val sortDirReverse = "Обратный"
    override val sortDirAscAlpha = "А → Я"
    override val sortDirDescAlpha = "Я → А"
    override val sortDirLongestFirst = "Длиннее"
    override val sortDirShortestFirst = "Короче"
    override val downloadAllLabel = "Скачать всё"
    override val cancelDownloadDesc = "Отменить загрузку"
    override val shuffleLabel = "Перемешать"
    override val batchDownloadAllAlready = "Все треки уже скачаны"
    override val batchDownloadCancelled = "Загрузка отменена"
}

object EnAmplyStrings : AmplyStrings {
    override val languageCode = "en"
    override val back = "Back"
    override val cancel = "Cancel"
    override val create = "Create"
    override val save = "Save"
    override val retry = "Retry"
    override val clear = "Clear"
    override val listen = "Play"
    override val guest = "Guest"
    override val stats = "Stats"
    override val settings = "Settings"
    override val openAccount = "Open account"
    override val trackActions = "Track actions"
    override val follow = "Follow"
    override val unfollow = "Unfollow"
    override val followersLabel = "Followers"
    override val tracksLabel = "Tracks"
    override val secondsShort = "s"
    override val yourLibrary = "Your library"
    override val albumChip = "Album"
    override val createAlbumDesc = "Create album"
    override val sectionRecent = "Recently played"
    override val sectionFavorites = "Your likes"
    override val sectionPlaylists = "Playlists"
    override val sectionAlbums = "Albums"
    override val sectionFollowing = "Following"
    override val sectionUploads = "Your uploads"
    override val backToLibrary = "Back to library"
    override val goToSearch = "Go to search"
    override val createPlus = "+ Create"
    override val createPlaylist = "Create playlist"
    override val createAlbum = "Create album"
    override val findAlbum = "Find album"
    override val findArtist = "Find artist"
    override val newAlbumTitle = "New album"
    override val newPlaylistTitle = "New playlist"
    override val nameLabel = "Name"
    override val descOptionalLabel = "Description (optional)"
    override val emptyRecentPreview = "Nothing here yet. Play your first track to build history."
    override val emptyRecentTitle = "Nothing here yet"
    override val emptyRecentSub = "Play your first track to build history."
    override val emptyFavoritesPreview = "Tap the heart to save favorite tracks."
    override val emptyFavoritesTitle = "No liked tracks"
    override val emptyFavoritesSub = "Tap the heart to save favorite tracks."
    override val emptyPlaylistsPreview = "Build your first playlist."
    override val emptyPlaylistsTitle = "No playlists yet"
    override val emptyPlaylistsSub = "Build your first playlist."
    override val emptyAlbumsPreview = "No created or saved albums yet."
    override val emptyAlbumsTitle = "No albums yet"
    override val emptyAlbumsSub = "No created or saved albums yet."
    override val emptyAlbumsGuestSub = "No created or saved albums yet."
    override val emptyFollowingPreview = "Follow an artist to see them here."
    override val emptyFollowingTitle = "Not following anyone yet"
    override val emptyFollowingSub = "Follow an artist to see them here."
    override val emptyUploadsPreview = "You don't have any downloaded tracks yet."
    override val emptyUploadsTitle = "No downloads yet"
    override val emptyUploadsSub = "You don't have any downloaded tracks yet."
    override val emptyUploadsGuestSub = "You don't have any downloaded tracks yet."
    override val emptyUploadsExpiredSub = "You don't have any downloaded tracks yet."
    override val playlistTitleFallback = "Playlist"
    override val playlistNotFound = "Playlist not found"
    override val playlistNotFoundSub = "Try returning to Playlists."
    override val playlistEmpty = "Playlist is empty"
    override val playlistEmptySub = "Add tracks via ⋮ or long-press on any track."
    override val playlistLoading = "Loading tracks"
    override val playlistLoadingSub = "If tracks do not appear, check your connection."
    override val playlistSearchPlaceholder = "Search in playlist…"
    override val playlistSearchEmptyTitle = "No matches found"
    override val playlistSearchEmptySub = "Try a different track title or artist name."
    override val albumSearchPlaceholder = "Search in album…"
    override val albumEmpty = "Album is empty"
    override val albumEmptySub = "Add tracks via ⋮ or long-press on any track."
    override val albumLoading = "Loading album tracks"
    override val albumNotFound = "Album not found"
    override val addToAlbum = "Add to album"
    override val albumNameLabel = "Album name"
    override val pickerNoAlbums = "No albums yet — create your first one above."
    override val removeFromThisPlaylist = "Remove from this playlist"
    override val removeFromThisAlbum = "Remove from this album"
    override val albumTitleFallback = "Album"
    override val backToAlbums = "Try returning to Albums."
    override val syncFromAccount = "Open account"
    override val readOnlyBannerTitle = "Read-only mode"
    override val readOnlyRetry = "Try again"
    override val searchTitle = "Search"
    override val searchPlaceholder = "Tracks, artists or albums…"
    override val clearSearch = "Clear"
    override val clearAll = "Clear all"
    override val searchFilterTracks = "Tracks"
    override val searchFilterArtists = "Artists"
    override val searchFilterPlaylists = "Playlists"
    override val searchEmptyTitle = "Find your next track"
    override val searchEmptySub = "Enter a track title, artist name, or pick a quick genre below."
    override val searchQuickTags = "Quick tags"
    override val searchRecentQueries = "Recent searches"
    override val searchRecentArtists = "Recent artists"
    override val searchNoArtists = "No matching artists found."
    override val searchNoPlaylists = "No matching playlists or albums found."
    override val settingsTitle = "Settings"
    override val tabCustomization = "Appearance"
    override val tabAudio = "Audio"
    override val tabOther = "Other"
    override val colorTheme = "Color theme"
    override val systemColorsTitle = "System colors"
    override val systemColorsSub = "Material You from wallpaper"
    override val darkThemeSection = "Theme mode"
    override val themeSystem = "System"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val languageSection = "Language"
    override val languageSystem = "System"
    override val languageRu = "Русский"
    override val languageEn = "English"
    override val languageActiveLabel = "Active"
    override val audioQualitySection = "Quality & transitions"
    override val highQualityTitle = "High stream quality"
    override val highQualitySub = "Highest available bitrate"
    override val gaplessTitle = "Gapless playback"
    override val gaplessSub = "Transitions with no silence gap"
    override val crossfadeTitle = "Crossfade"
    override val crossfadeSub = "Smooth blend between tracks"
    override val crossfadeSheetSub = "Smooth fade duration"
    override val trackDelayTitle = "Pause between tracks"
    override val trackDelaySub = "Silence before the next track"
    override val trackDelaySheetSub = "Silence pause duration"
    override val transitionOffLabel = "Off"
    override val transitionTurnOff = "Turn off"
    override val doneLabel = "Done"
    override val feedbackSection = "Feedback"
    override val hapticScrubTitle = "Precision haptics"
    override val hapticScrubSub = "Haptics on scrubbing and skips"
    override val aboutSection = "About"
    override val officialSourcesSection = "Official sources"
    override val sourceGithubSub = "Releases"
    override val sourceTelegramSub = "Channel"
    override val accountTitle = "Account"
    override val sessionExpiredTitle = "SoundCloud session expired"
    override val sessionExpiredDefault = "Changes are not saved to SoundCloud — sign in again to sync likes, following, and playlists."
    override val relogin = "Sign in again"
    override val reloginBrowser = "Sign in again in browser"
    override val reloginRowSub = "Refresh session or switch account"
    override val checkingSession = "Verifying new SoundCloud session…"
    override val outboxWaitingTitle = "Waiting to sync with SoundCloud"
    override val retryNow = "Retry now"
    override val outboxLikes = "likes"
    override val outboxFollows = "following"
    override val outboxPlaylists = "playlists"
    override val signInTitle = "Sign in to SoundCloud"
    override val loadingProfile = "Loading profile…"
    override val signInPromo = "Connect your account via browser to sync likes, playlists, albums, and following."
    override val signInBrowser = "Sign in via browser"
    override val checkingSessionBtn = "Checking session…"
    override val editProfile = "Edit profile"
    override val shareProfile = "Share profile"
    override val onlineLikesTitle = "Online likes"
    override val onlineLikesOnSub = "Likes sync with SoundCloud"
    override val onlineLikesOffSub = "Local only on this device"
    override val refreshFromSc = "Refresh from SoundCloud"
    override val syncingLabel = "Syncing…"
    override val refreshFromScSub = "Sync profile and library"
    override val signOut = "Sign out"
    override val profileSheetTitle = "Profile"
    override val profileSavedLocally = "Saved locally in Amply"
    override val profileExpiredLocalNote = "Local profile saves on device; library changes wait for SoundCloud sign-in."
    override val choosePhoto = "Choose photo"
    override val cancelPhoto = "Cancel selection"
    override val resetPhoto = "Reset photo"
    override val displayNameLabel = "Display name"
    override val firstNameLabel = "First name"
    override val lastNameLabel = "Last name"
    override val cityLabel = "City"
    override val bioLabel = "Bio"
    override val artistProfileTitle = "Artist profile"
    override val collapse = "Collapse"
    override val actions = "Actions"
    override val share = "Share"
    override val delete = "Delete"
    override val close = "Close"
    override val refresh = "Refresh"
    override val hide = "Hide"
    override val understood = "Got it"
    override val exitBackToast = "Press back again to exit"
    override val navHome = "Home"
    override val navSearch = "Search"
    override val likeLabel = "Like"
    override val addToFavorites = "Add to likes"
    override val removeFromFavorites = "Remove from likes"
    override val pauseLabel = "Pause"
    override val playLabel = "Play"
    override val previousLabel = "Previous"
    override val nextLabel = "Next"
    override val availableOffline = "Available offline"
    override val followingSingle = "Following"
    override val nowPlaying = "Now playing"
    override val nothingPlaying = "Nothing playing"
    override val shuffleOnDesc = "Shuffle: on"
    override val shuffleOffDesc = "Shuffle: off"
    override val repeatOffDesc = "Repeat: off"
    override val repeatOnceDesc = "Repeat: once more"
    override val repeatInfiniteDesc = "Repeat: infinite"
    override val artistProfileSc = "Artist profile (SoundCloud)"
    override val addToPlaylist = "Add to playlist"
    override val downloading = "Downloading..."
    override val downloaded = "Downloaded"
    override val download = "Download"
    override val allSettingsAndCustomization = "All settings and appearance"
    override val playlistNameLabel = "Playlist name"
    override val createAndAdd = "Create and add"
    override val pickerNoPlaylists = "No playlists yet — create your first one above."
    override val alreadyAdded = "Already added"
    override val playlistActionsDesc = "Playlist actions"
    override val albumActionsDesc = "Album actions"
    override val deletePlaylistAction = "Delete playlist"
    override val deleteAlbumAction = "Delete album"
    override val deleteCollectionConfirmSub = "This collection will be removed locally. Current playback will not be interrupted."
    override val backToPlayer = "Back to player"
    override val loadingArtistProfile = "Loading artist profile…"
    override val failedLoadProfile = "Failed to load profile"
    override val followingState = "Following"
    override val artistNoUploads = "No uploaded tracks found."
    override val artistNoPlaylists = "This artist has no public playlists yet."
    override val artistNoReposts = "No reposts yet."
    override val artistNoLikes = "No liked tracks yet."
    override val artistLikesHidden = "This artist's likes are private."
    override val loadMore = "Load more"
    override val loadingData = "Loading data…"
    override val checkAgain = "Check again"
    override val artistTabTracks = "Tracks"
    override val artistTabPlaylists = "Playlists"
    override val artistTabReposts = "Reposts"
    override val artistTabLikes = "Likes"
    override val trackUnavailableLabel = "Unavailable"
    override val trackGeoBlockedLabel = "Region restricted"
    override val trackPreviewOnlyLabel = "Preview only"
    override val trackUnavailableTapError = "This track is currently unavailable for playback."
    override val searchLoadMoreError = "Couldn't load more results"
    override val onboardingTitle = "Before you start"
    override val onboardingPara1 = "Amply is an experimental open-source third-party SoundCloud client crafted in Material Design. This project is not affiliated with or endorsed by SoundCloud and exists purely for a smoother listening experience."
    override val onboardingPara2 = "All music, artwork, and metadata belong to their respective creators and rights holders on SoundCloud. Amply does not claim ownership and simply plays what is available through the service. By using the app, you also agree to follow SoundCloud's rules."
    override val onboardingPara3 = "Everything stays local: your data, sign-in, and library remain only on your device. Nothing is collected or stored on third-party servers. The app is provided \"as is\" without warranties; the developer is not responsible for outages, data loss, or changes to your SoundCloud account."
    override val onboardingPara4 = "Amply is free and distributed under the GPL-3.0 license. The source code is open for you to inspect, modify, and use in your own projects under the license terms."
    override val onboardingAcceptCheck = "I have read and agree to the terms"
    override val onboardingAcceptBtn = "Accept and continue"
    override val onboardingInviteTitle = "Sign in for a better experience"
    override val onboardingInviteSub = "Sync your likes, playlists, and following with SoundCloud"
    override val onboardingSignIn = "Sign in"
    override val onboardingGuest = "Continue as guest"
    override val authClearingSession = "Clearing previous session…"
    override val authPageError = "Sign-in page error"
    override val linkPromptTitle = "Open links in Amply"
    override val linkPromptBody = "To open SoundCloud links in Amply, enable \"Open by default\" for the app in Android settings."
    override val openSettingsBtn = "Open settings"
    override val laterBtn = "Later"
    override val transferTitle = "Transfer & import"
    override val transferDefaultBody = "Use SoundCloud search or settings to import tracks."
    override val periodWeek = "Week"
    override val periodMonth = "Month"
    override val periodYear = "Year"
    override val periodAll = "All time"
    override val statsOtherGenre = "Other"
    override val statsUnknownArtist = "Unknown artist"
    override val statsEmptyTitle = "No listening history yet"
    override val statsEmptySub = "Play any track to start tracking your stats"
    override val statsPeriodEmpty = "No plays recorded for this period yet"
    override val statsGenreHeader = "Genre"
    override val statsPeriodEmptyDot = "No plays recorded for this period yet."
    override val statsTopArtists = "Top artists"
    override val statsCalcInfoTitle = "How ranking is calculated"
    override val statsCalcRuleVerified = "Verified listens — not taps or skips"
    override val statsCalcRuleThreshold = "Threshold: 30s played (for shorter tracks — 80% or end)"
    override val statsCalcRuleExcluded = "Pauses and seeking backward are excluded"
    override val statsCollapse = "Show less"
    override val statsTrackFallback = "Track"
    override val statsListenedLabel = "Listened"
    override val toastNoDownloadStream = "No downloadable stream is available for this track"
    override val toastOutboxSynced = "Sync queue finished"
    override val toastDownloadNoPermission = "Permission denied for saving to Downloads"
    override val toastDownloadErrorFallback = "unknown error"
    override val renameAction = "Rename"
    override val renamePlaylistTitle = "Rename playlist"
    override val renameAlbumTitle = "Rename album"
    override val addLabel = "Add"
    override val sharePreviewTitle = "Share preview"
    override val playlistSharePrefix = "Playlist"
    override val albumSharePrefix = "Album"
    override val checkingSessionShort = "Checking SoundCloud session…"
    override val cloudNotSynced = "Cloud not synced"
    override val noToken = "No token"
    override val openInBrowser = "Open in browser"
    override val guestSignInDesc = "Guest — sign in"
    override val monochromeOledTitle = "Monochrome (OLED)"
    override val monochromeOledSub = "Pure black & neutral grays without wallpaper colors"
    override val playbackSourceError = "source error"
    override val playbackTryAgain = "please try again"
    override val playbackUnavailableStream = "unavailable stream"
    override val playbackInvalidStreamUrl = "Received an invalid stream URL."
    override val playbackPlayerNotReady = "Player failed to connect in time — please try again."
    override val playbackPlayerError = "player error"
    override val playbackNetworkError = "network error"
    override val networkHostUnreachable = "Can't reach SoundCloud — check your internet or DNS"
    override val networkTimeoutError = "SoundCloud timed out — try again"
    override val searchCheckInternet = "check your connection"
    override val syncLikes = "likes"
    override val syncPlaylists = "playlists"
    override val syncAlbums = "albums"
    override val syncUploads = "uploads"
    override val syncFollowing = "following"
    override val syncLocalOnly = "local only"
    override val syncErrorWord = "error"
    override val syncInProgress = "Syncing SoundCloud library…"
    override val transferNotFound = "No tracks found for this link."
    override val transferInvalidJson = "Invalid JSON format."
    override val clearHistoryDesc = "Clear history"
    override val clearHistoryConfirmTitle = "Clear listening history?"
    override val clearHistoryConfirmSub = "Your \"Recently played\" list will be cleared. Listening stats will be kept."
    override val sortDesc = "Sort"
    override val sortTitle = "Sort by"
    override val sortDirectionTitle = "Order"
    override val sortOptionDateAdded = "Date added"
    override val sortOptionTitle = "Title"
    override val sortOptionArtist = "Artist"
    override val sortOptionDuration = "Duration"
    override val sortDirNewestFirst = "Newest first"
    override val sortDirReverse = "Reverse"
    override val sortDirAscAlpha = "A → Z"
    override val sortDirDescAlpha = "Z → A"
    override val sortDirLongestFirst = "Longest first"
    override val sortDirShortestFirst = "Shortest first"
    override val downloadAllLabel = "Download all"
    override val cancelDownloadDesc = "Cancel download"
    override val shuffleLabel = "Shuffle"
    override val batchDownloadAllAlready = "All tracks are already downloaded"
    override val batchDownloadCancelled = "Download cancelled"
}

fun resolveAmplyStrings(mode: AmplyLanguageMode, locale: Locale = Locale.getDefault()): AmplyStrings =
    when (mode) {
        AmplyLanguageMode.RU -> RuAmplyStrings
        AmplyLanguageMode.EN -> EnAmplyStrings
        AmplyLanguageMode.SYSTEM -> {
            if (locale.language.lowercase(Locale.ROOT).startsWith("ru")) RuAmplyStrings else EnAmplyStrings
        }
    }

val LocalAmplyStrings = staticCompositionLocalOf<AmplyStrings> { RuAmplyStrings }
