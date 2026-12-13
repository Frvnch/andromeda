package dev.couchplay.shared.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.couchplay.shared.model.ContentCategory

@Immutable
interface AppStrings {
    val isFrench: Boolean
    // Navigation
    val navHome: String
    val navDiscover: String
    val navMovies: String
    val navTvSeries: String
    val navAnime: String
    val navDocumentary: String
    val navLiveSports: String
    val navLibrary: String
    val navSearch: String
    val navSettings: String
    // Categories
    val catMovies: String
    val catTvSeries: String
    val catAnime: String
    val catDocumentary: String
    val catLiveSports: String
    val catAnimation: String
    // Onboarding
    val onboardingPrefsTitle: String
    val onboardingPrefsSubtitle: String
    val contentLanguageLabel: String
    val uiLanguageLabel: String
    val whatDoYouWantToSee: String
    val whatDoYouWantToSeeHint: String
    val continueBtn: String
    // Home
    val heroPlay: String
    val heroDetails: String
    val heroTrailer: String
    val rowContinueWatching: String
    val rowSimklRecs: String
    val rowReshuffle: String
    val rowUpcomingAiring: String
    val rowLiveSportsNow: String
    val badgeNewSeason: String
    // Discover
    val discoverEyebrow: String
    val discoverHeading: String
    val discoverSubtitle: String
    val discoverAll: String
    val discoverMovies: String
    val discoverTvShows: String
    val discoverNetworks: String
    val discoverFilterGenre: String
    val discoverAllGenres: String
    val sortMostPopular: String
    val sortTopRated: String
    val sortTrending: String
    val sortNewest: String
    val sortTitleAz: String
    val discoverStreamingNetworks: String
    val discoverFilmStudios: String
    val brandNetworkEyebrow: String
    val brandStudioEyebrow: String
    val moreBtn: String
    val backBtn: String
    val retryBtn: String
    val loadMoreBtn: String
    val launchFindingStreams: String
    val launchSelectingQuality: String
    val launchBufferingVideo: String
    val launchNoStreamsError: String
    val launchFailedError: String
    val librarySortRecentlyAdded: String
    val librarySortPlaylistOrder: String
    val librarySortSoonest: String
    val librarySortRating: String
    val librarySortNewest: String
    val librarySortTitleAz: String
    // Live Sports
    val sportsTitle: String
    val sportsEyebrow: String
    val sportsAll: String
    val sportsLiveNow: String
    val sportsUpcomingToday: String
    val sportsUnconfiguredTitle: String
    val sportsUnconfiguredBody: String
    val sportsEmptyTitle: String
    val sportsPickStream: String
    val sportsSettingsHint: String
    val sportsCustomizeBtn: String
    val sportsAllTeams: String
    val sportsFavorites: String
    val sportsNoFavoriteTeamsTitle: String
    val sportsNoMatchingEventsTitle: String
    val sportsAllDisabledTitle: String
    val sportsShowAllTeamsBtn: String
    val sportsLiveBadge: String
    val sportsUpcomingBadge: String
    val sportsRefreshBtn: String
    val sportsRefreshingBtn: String
    // Library
    val libraryTitle: String
    val libraryConnectTitle: String
    val libraryConnectBody: String
    val libraryConnectButton: String
    val statMoviesWatched: String
    val statEpisodesWatched: String
    val statHoursWatched: String
    val filterWatchlist: String
    val filterWatched: String
    val filterFavorites: String
    val filterUpcoming: String
    val filterAnime: String
    val filterDocumentaries: String
    val librarySearchPlaceholder: String
    val libraryEmptyTitle: String
    val libraryEmptyBody: String
    // Search & Detail
    val searchTitle: String
    val searchPlaceholder: String
    val searchRecommendedForYou: String
    val searchTrendingNow: String
    val searchAiPill: String
    val searchAiLoading: String
    val searchAiTypoBannerTemplate: String
    val searchAiMatchesBannerTemplate: String
    val unavailableOnTorboxTitle: String
    val unavailableOnTorboxBody: String
    // Settings Tabs
    val settingsGeneral: String
    val settingsHomePage: String
    val settingsLiveSports: String
    val settingsConnections: String
    val settingsPlayer: String
    val settingsAdmin: String
    val settingsLiveSportsSubtitle: String
    val settingsVisibleSportsTitle: String
    val settingsVisibleSportsDesc: String
    val settingsFavoriteCountryTitle: String
    val settingsFavoriteCountryDesc: String
    val settingsCountryNone: String
    val settingsFavoriteTeamsTitle: String
    val settingsFavoriteTeamsDesc: String
    val settingsTeamSearchPlaceholder: String
    val settingsTeamSearchTvHint: String
    val settingsClearTeamsBtn: String
    val settingsNoTeamsMatch: String
    val settingsLoadingTeams: String
    val reduceAnimationsLabel: String
    val reduceAnimationsDesc: String
    val settingsShowQuebecFilterLabel: String
    val settingsShowQuebecFilterDesc: String
    val resetAllSettings: String
    val resetAllSettingsDesc: String
    val resetBtn: String
    val resetConfirmTitle: String
    val resetConfirmBody: String
    val homeOrderTitle: String
    val homeOrderDesc: String
    val resetOrder: String
    val connectionsSubtitle: String
    val statusConnected: String
    val statusNotConnected: String
    val connectBtn: String
    val disconnectBtn: String
    val simklDesc: String
    val simklStep1: String
    val simklAuthorizeLink: String
    val simklStep2: String
    val simklWaiting: String
    val cancelBtn: String
    val suggestionsWhenPaused: String
    val suggestionsWhenPausedDesc: String
    val preferredQuality: String
    val preferredQualityDesc: String
    val accentColour: String
    val accentColourDesc: String
    val logOutBtn: String
    val savedAccountsHeading: String
    val adminSubtitle: String
    val adminRefreshBtn: String
    val adminRefreshingBtn: String
    val adminDisconnectBtn: String
    val adminSignInTitle: String
    val adminPasswordPlaceholder: String
    val adminSignInBtn: String
    val adminSigningInBtn: String
    val adminTorboxTitle: String
    val adminTorboxDesc: String
    val adminTorboxPlaceholderReplace: String
    val adminTorboxPlaceholderPaste: String
    val adminTorboxKeptToast: String
    val adminTmdbTitle: String
    val adminTmdbActive: String
    val adminTmdbDefault: String
    val adminTmdbPlaceholderReplace: String
    val adminTmdbPlaceholderPaste: String
    val adminTmdbKeptToast: String
    val adminTmdbEmptyToast: String
    val adminSaveBtn: String
    val adminNotSet: String
    val adminSportsTitle: String
    val adminSportsDesc: String
    val adminSportsUrlPlaceholder: String
    val adminCheckBtn: String
    val adminCheckingBtn: String
    val adminAddBtn: String
    val adminReadyLabel: String
    val adminCatalogSingular: String
    val adminCatalogPlural: String
    val adminRemoveBtn: String
    val adminActiveCountSingular: String
    val adminActiveCountPlural: String
    val adminUsersTitle: String
    val adminPendingRequests: String
    val adminRequestReturning: String
    val adminRequestNew: String
    val adminApproveBtn: String
    val adminDeclineBtn: String
    val adminNewUserPlaceholder: String
    val adminCreateCodeBtn: String
    val adminAccessCodeFor: String
    val adminCopyBtn: String
    val adminCopiedToast: String
    val adminPhoneAlerts: String
    val adminDeviceSingular: String
    val adminDevicePlural: String
    val adminCopyLinkBtn: String
    val adminPhoneLinkCopiedToast: String
    val adminTestBtn: String
    val adminStatusActive: String
    val adminStatusRevoked: String
    val adminUnusedCode: String
    val adminLastCode: String
    val adminNoCodeYet: String
    val adminNewCodeBtn: String
    val adminRevokeBtn: String
    val adminRestoreBtn: String
    val adminDeleteBtn: String
    val adminStreamRoutingTitle: String
    val adminStreamModeLabel: String
    val adminRoutingDirect: String
    val adminRoutingProxy: String
    val adminRoutingDirectDesc: String
    val adminRoutingProxyDesc: String
    // App Updates (Settings > General & Update Prompt Modal)
    val appUpdatesTitle: String
    val checkForUpdatesBtn: String
    val checkingUpdatesBtn: String
    val updateUpToDateMsg: String
    val updateOfflineErrorMsg: String
    val updateWhatsNewHeading: String
    val updateNowBtn: String
    val updateLaterBtn: String
    val updateDownloadingLabel: String
    val updateVerifyingLabel: String
    val updateInstallingLabel: String
    val updatePermissionTitle: String
    val updatePermissionBody: String
    val updateOpenSettingsBtn: String
    val updateContinueInstallBtn: String
    val updateDoneBtn: String
    val updateDirectDownloadBtn: String
    // Library Sync & Card Quick Actions
    val librarySyncBtn: String
    val librarySyncingBtn: String
    val discoverNoResults: String
    val discoverResetFilters: String
    val discoverQuebecFilms: String
    val quickActionsMarkWatched: String
    val quickActionsMarkUnwatched: String
    val quickActionsAddWatchlist: String
    val quickActionsRemoveWatchlist: String
    val quickActionsAddFavorites: String
    val quickActionsRemoveFavorites: String
    val quickActionsRewatch: String
    val quickActionsRemoveCurrentlyWatching: String
    val quickActionsViewDetails: String
    val quickActionsSimklConnectHint: String
    val quickActionsBackHint: String
    val rewatchBtn: String
    val rewatchBadge: String
    val rewatchStartLabel: String
    // Live Player Controls
    val playerLiveBadge: String
    val playerBackToLive: String
    // Episode Ratings (Series Graph)
    val episodeRatingsActionBtn: String
    val episodeRatingsTitle: String
    val ratingTierAwesome: String
    val ratingTierGreat: String
    val ratingTierGood: String
    val ratingTierAverage: String
    val ratingTierBad: String
    val ratingTierGarbage: String
    val ratingsAvgLabel: String
    val ratingsLoadingLabel: String
    val ratingsEmptyTitle: String
    val ratingsEmptyBody: String
    val ratingsUnratedLabel: String
    val ratingsVotesSingular: String
    val ratingsVotesPlural: String
    val ratingsPressOkToPlay: String
    val ratingsClickToPlay: String
    val ratingsUpcomingEpisode: String
    val ratingsPoweredBy: String
    // Character Profile Avatars
    val chooseYourCharacterTitle: String
    val chooseYourCharacterSubtitle: String
    val skipForNowBtn: String
    val changeAvatarBtn: String
    val saveAvatarBtn: String
    val profileSectionTitle: String

    fun categoryLabel(category: ContentCategory): String = when (category) {
        ContentCategory.MOVIES -> catMovies
        ContentCategory.TV_SERIES -> catTvSeries
        ContentCategory.ANIME -> catAnime
        ContentCategory.DOCUMENTARY -> catDocumentary
        ContentCategory.LIVE_SPORTS -> catLiveSports
        ContentCategory.ANIMATION -> catAnimation
    }

    fun sportLabel(sportId: String): String = when {
        !isFrench -> sportId
        sportId.equals("Motorsports", ignoreCase = true) -> "Sports motorisés"
        sportId.equals("MMA & Boxing", ignoreCase = true) -> "MMA & Boxe"
        else -> sportId
    }
}

val EnglishStrings: AppStrings = object : AppStrings {
    override val isFrench = false
    override val navHome = "Home"
    override val navDiscover = "Discover"
    override val navMovies = "Movies"
    override val navTvSeries = "TV Shows"
    override val navAnime = "Anime"
    override val navDocumentary = "Documentary"
    override val navLiveSports = "Live Sports"
    override val navLibrary = "Library"
    override val navSearch = "Search"
    override val navSettings = "Settings"
    override val catMovies = "Movies"
    override val catTvSeries = "TV Shows"
    override val catAnime = "Anime"
    override val catDocumentary = "Documentary"
    override val catLiveSports = "Live Sports"
    override val catAnimation = "Animation"
    override val onboardingPrefsTitle = "Personalize Andromeda"
    override val onboardingPrefsSubtitle = "Choose your languages and what you want to see. You can change these anytime in Settings."
    override val contentLanguageLabel = "Preferred Content Language"
    override val uiLanguageLabel = "Menu Language"
    override val whatDoYouWantToSee = "What do you want to see?"
    override val whatDoYouWantToSeeHint = "Toggle categories on or off. Unchecked categories stay discoverable in Search."
    override val continueBtn = "Continue"
    override val heroPlay = "Play"
    override val heroDetails = "Details"
    override val heroTrailer = "Trailer"
    override val rowContinueWatching = "Currently Watching"
    override val rowSimklRecs = "Recommended For You"
    override val rowReshuffle = "Reshuffle"
    override val rowUpcomingAiring = "Upcoming & Airing Next"
    override val rowLiveSportsNow = "Live Sports Now"
    override val badgeNewSeason = "NEW SEASON"
    override val discoverEyebrow = "LIVE TMDB CATALOG"
    override val discoverHeading = "All Movies & TV Shows"
    override val discoverSubtitle = "Explore thousands of blockbuster films and television series across every genre"
    override val discoverAll = "All"
    override val discoverMovies = "Movies"
    override val discoverTvShows = "TV Shows"
    override val discoverNetworks = "Networks & Studios"
    override val discoverFilterGenre = "FILTER BY GENRE"
    override val discoverAllGenres = "All Genres"
    override val sortMostPopular = "Most Popular"
    override val sortTopRated = "Top Rated"
    override val sortTrending = "Trending"
    override val sortNewest = "Newest"
    override val sortTitleAz = "Title A–Z"
    override val discoverStreamingNetworks = "Streaming & TV Networks"
    override val discoverFilmStudios = "Film Studios"
    override val brandNetworkEyebrow = "STREAMING & TV NETWORK"
    override val brandStudioEyebrow = "FILM STUDIO"
    override val moreBtn = "More"
    override val backBtn = "Back"
    override val retryBtn = "Retry"
    override val loadMoreBtn = "Load More"
    override val launchFindingStreams = "Finding streams..."
    override val launchSelectingQuality = "Selecting best quality..."
    override val launchBufferingVideo = "Buffering video..."
    override val launchNoStreamsError = "No streams available for this title."
    override val launchFailedError = "Failed to load stream. Please try again."
    override val librarySortRecentlyAdded = "Recently Added"
    override val librarySortPlaylistOrder = "Playlist Order"
    override val librarySortSoonest = "Soonest First"
    override val librarySortRating = "Top Rated"
    override val librarySortNewest = "Newest"
    override val librarySortTitleAz = "Title A–Z"
    override val sportsTitle = "Live Sports"
    override val sportsEyebrow = "LIVE SPORTS"
    override val sportsAll = "All Sports"
    override val sportsLiveNow = "Live Now"
    override val sportsUpcomingToday = "Upcoming Today"
    override val sportsUnconfiguredTitle = "No Live Sports Add-on Configured"
    override val sportsUnconfiguredBody = "Ask an Admin to add a Stremio Live Sports add-on manifest URL inside Settings → Admin."
    override val sportsEmptyTitle = "No live or upcoming matches right now"
    override val sportsPickStream = "Choose Live Stream"
    override val sportsSettingsHint = "Customize visible sports, favorite teams, and country in Settings."
    override val sportsCustomizeBtn = "Customize Sports & Teams"
    override val sportsAllTeams = "All Teams"
    override val sportsFavorites = "Favorites"
    override val sportsNoFavoriteTeamsTitle = "No favorite teams selected for this sport yet."
    override val sportsNoMatchingEventsTitle = "No live or upcoming games match this filter right now."
    override val sportsAllDisabledTitle = "All sports are currently turned off in Settings."
    override val sportsShowAllTeamsBtn = "Show All Teams"
    override val sportsLiveBadge = "LIVE"
    override val sportsUpcomingBadge = "UPCOMING"
    override val sportsRefreshBtn = "Refresh"
    override val sportsRefreshingBtn = "Refreshing..."
    override val libraryTitle = "Library"
    override val libraryConnectTitle = "Connect Your Simkl Account"
    override val libraryConnectBody = "Connect your personal Simkl account to view your watch stats, watchlist, watched history, and ranked favorites."
    override val libraryConnectButton = "Connect to Simkl"
    override val statMoviesWatched = "Total Movies Watched"
    override val statEpisodesWatched = "Total Episodes Watched"
    override val statHoursWatched = "Total Hours Watched"
    override val filterWatchlist = "Watchlist"
    override val filterWatched = "Watched"
    override val filterFavorites = "Favorites"
    override val filterUpcoming = "Upcoming"
    override val filterAnime = "Anime"
    override val filterDocumentaries = "Documentaries"
    override val librarySearchPlaceholder = "Search titles in library..."
    override val libraryEmptyTitle = "This Library View is Empty"
    override val libraryEmptyBody = "Mark movies or TV shows as watched, add them to your watchlist, or rate favorites on Simkl to populate this view."
    override val searchTitle = "Search"
    override val searchPlaceholder = "Search Movies, TV Shows, Anime & Documentaries..."
    override val searchRecommendedForYou = "Recommended For You"
    override val searchTrendingNow = "Trending Today"
    override val searchAiPill = "AI Search"
    override val searchAiLoading = "Finding smart matches..."
    override val searchAiTypoBannerTemplate = "Showing results for \"{q}\""
    override val searchAiMatchesBannerTemplate = "Smart matches for \"{q}\""
    override val unavailableOnTorboxTitle = "Unavailable on TorBox"
    override val unavailableOnTorboxBody = "No playable TorBox streams were found for this title right now."
    override val settingsGeneral = "General"
    override val settingsHomePage = "Home page"
    override val settingsLiveSports = "Live Sports"
    override val settingsConnections = "Connections"
    override val settingsPlayer = "Player"
    override val settingsAdmin = "Admin"
    override val settingsLiveSportsSubtitle = "Choose which sports appear in Live Sports, pick your favorite country, and follow your favorite teams."
    override val settingsVisibleSportsTitle = "Visible Sports"
    override val settingsVisibleSportsDesc = "Only toggled-on sports appear in the Live Sports top bar."
    override val settingsFavoriteCountryTitle = "Favorite Country"
    override val settingsFavoriteCountryDesc = "Adds a quick country filter tab right beside Favorites on team sports."
    override val settingsCountryNone = "None"
    override val settingsFavoriteTeamsTitle = "Favorite Teams"
    override val settingsFavoriteTeamsDesc = "Select any team logo to follow it. Logos are cached locally from ESPN."
    override val settingsTeamSearchPlaceholder = "Search teams by name, city, or abbreviation..."
    override val settingsTeamSearchTvHint = "OK to search"
    override val settingsClearTeamsBtn = "Clear"
    override val settingsNoTeamsMatch = "No teams matched your search."
    override val settingsLoadingTeams = "Loading team logos from ESPN..."
    override val reduceAnimationsLabel = "Reduce Animations"
    override val reduceAnimationsDesc = "Disables non-essential motion, card zoom, and transitions for faster navigation."
    override val settingsShowQuebecFilterLabel = "Show \"Films Québécois\" Filter"
    override val settingsShowQuebecFilterDesc = "Show a quick Films Québécois filter chip in Discover (Movies)."
    override val resetAllSettings = "Reset all settings"
    override val resetAllSettingsDesc = "Put every setting on this device back to its default."
    override val resetBtn = "Reset"
    override val resetConfirmTitle = "Reset all settings?"
    override val resetConfirmBody = "This restores General, Home page order, and Player settings on this device to defaults."
    override val homeOrderTitle = "Order of rows"
    override val homeOrderDesc = "Move the rows of the home page up or down with the arrows."
    override val resetOrder = "Reset order"
    override val connectionsSubtitle = "Connect your personal Simkl account to keep your watchlist, continue watching, stats, and favorites in sync across devices."
    override val statusConnected = "Connected"
    override val statusNotConnected = "Not connected"
    override val connectBtn = "Connect"
    override val disconnectBtn = "Disconnect"
    override val simklDesc = "Watchlist and continue watching for anime, TV shows and movies."
    override val simklStep1 = "1. Open Simkl's authorization page"
    override val simklAuthorizeLink = "Authorize on Simkl"
    override val simklStep2 = "2. Enter this PIN"
    override val simklWaiting = "Waiting for your approval on Simkl"
    override val cancelBtn = "Cancel"
    override val suggestionsWhenPaused = "Suggestions when paused"
    override val suggestionsWhenPausedDesc = "Show recommended titles, episode shortcuts and details over the paused video."
    override val preferredQuality = "Preferred quality"
    override val preferredQualityDesc = "The player picks this resolution when the stream has it, and the next best when it does not."
    override val accentColour = "Accent colour"
    override val accentColourDesc = "Colours the progress bar, the play button and the highlights inside the player."
    override val logOutBtn = "Log Out"
    override val savedAccountsHeading = "SAVED ACCOUNTS"
    override val adminSubtitle = "Manage API keys, live sports add-ons, user codes, and stream routing."
    override val adminRefreshBtn = "Refresh"
    override val adminRefreshingBtn = "Refreshing..."
    override val adminDisconnectBtn = "Disconnect"
    override val adminSignInTitle = "Admin Sign-In"
    override val adminPasswordPlaceholder = "Admin password"
    override val adminSignInBtn = "Sign In"
    override val adminSigningInBtn = "Signing in..."
    override val adminTorboxTitle = "TorBox API Key"
    override val adminTorboxDesc = "Shared automatically with all viewer accounts."
    override val adminTorboxPlaceholderReplace = "Enter a new key to replace"
    override val adminTorboxPlaceholderPaste = "Paste TorBox API key"
    override val adminTorboxKeptToast = "Current TorBox key kept — enter a new one to replace it."
    override val adminTmdbTitle = "TMDB API Key (Optional)"
    override val adminTmdbActive = "Active"
    override val adminTmdbDefault = "Default"
    override val adminTmdbPlaceholderReplace = "Enter a new key to replace"
    override val adminTmdbPlaceholderPaste = "Paste TMDB API key"
    override val adminTmdbKeptToast = "Current TMDB key kept — enter a new one to replace it."
    override val adminTmdbEmptyToast = "Paste a TMDB API key first."
    override val adminSaveBtn = "Save"
    override val adminNotSet = "Not set"
    override val adminSportsTitle = "Live Sports Add-ons"
    override val adminSportsDesc = "Enabled add-ons appear in Live Sports for all users."
    override val adminSportsUrlPlaceholder = "Add-on URL"
    override val adminCheckBtn = "Check"
    override val adminCheckingBtn = "Checking..."
    override val adminAddBtn = "Add"
    override val adminReadyLabel = "Ready"
    override val adminCatalogSingular = "catalog"
    override val adminCatalogPlural = "catalogs"
    override val adminRemoveBtn = "Remove"
    override val adminActiveCountSingular = "Active"
    override val adminActiveCountPlural = "Active"
    override val adminUsersTitle = "User Accounts & Codes"
    override val adminPendingRequests = "PENDING REQUESTS"
    override val adminRequestReturning = "Returning"
    override val adminRequestNew = "New"
    override val adminApproveBtn = "Approve"
    override val adminDeclineBtn = "Decline"
    override val adminNewUserPlaceholder = "New username"
    override val adminCreateCodeBtn = "Create Code"
    override val adminAccessCodeFor = "Access code for"
    override val adminCopyBtn = "Copy"
    override val adminCopiedToast = "Copied"
    override val adminPhoneAlerts = "Phone Alerts"
    override val adminDeviceSingular = "device"
    override val adminDevicePlural = "devices"
    override val adminCopyLinkBtn = "Copy Link"
    override val adminPhoneLinkCopiedToast = "Phone alert link copied"
    override val adminTestBtn = "Test"
    override val adminStatusActive = "Active"
    override val adminStatusRevoked = "Revoked"
    override val adminUnusedCode = "Active code:"
    override val adminLastCode = "Last code:"
    override val adminNoCodeYet = "No code yet"
    override val adminNewCodeBtn = "New Code"
    override val adminRevokeBtn = "Revoke"
    override val adminRestoreBtn = "Restore"
    override val adminDeleteBtn = "Delete"
    override val adminStreamRoutingTitle = "Stream Routing"
    override val adminStreamModeLabel = "Mode"
    override val adminRoutingDirect = "Direct"
    override val adminRoutingProxy = "Proxy (Hide IP)"
    override val adminRoutingDirectDesc = "Streams directly for the fastest playback."
    override val adminRoutingProxyDesc = "Routes streams through your server to hide your IP address."
    override val appUpdatesTitle = "App Version & Updates"
    override val checkForUpdatesBtn = "Check for Updates"
    override val checkingUpdatesBtn = "Checking..."
    override val updateUpToDateMsg = "You're up to date."
    override val updateOfflineErrorMsg = "Could not reach the update server. Check your connection."
    override val updateWhatsNewHeading = "WHAT'S NEW"
    override val updateNowBtn = "Update Now"
    override val updateLaterBtn = "Later"
    override val updateDownloadingLabel = "Downloading update..."
    override val updateVerifyingLabel = "Verifying package integrity..."
    override val updateInstallingLabel = "Installing update..."
    override val updatePermissionTitle = "One-Time Update Authorization"
    override val updatePermissionBody = "Android TV requires a one-time authorization so Andromeda can install updates directly. Select \"Authorize / Open Settings\", enable Andromeda, then press Back to continue automatically."
    override val updateOpenSettingsBtn = "Authorize / Open Settings"
    override val updateContinueInstallBtn = "Continue Install"
    override val updateDoneBtn = "Done"
    override val updateDirectDownloadBtn = "Download Installer"
    override val librarySyncBtn = "Sync"
    override val librarySyncingBtn = "Syncing..."
    override val discoverNoResults = "No titles matched this filter."
    override val discoverResetFilters = "Reset Filters"
    override val discoverQuebecFilms = "Films Québécois"
    override val quickActionsMarkWatched = "Mark as Watched"
    override val quickActionsMarkUnwatched = "Mark as Unwatched"
    override val quickActionsAddWatchlist = "Add to Watchlist"
    override val quickActionsRemoveWatchlist = "Remove from Watchlist"
    override val quickActionsAddFavorites = "Add to Favorites"
    override val quickActionsRemoveFavorites = "Remove from Favorites"
    override val quickActionsRewatch = "Rewatch"
    override val quickActionsRemoveCurrentlyWatching = "Remove from Currently Watching"
    override val quickActionsViewDetails = "View Details"
    override val quickActionsSimklConnectHint = "Connect Simkl in Settings to sync lists"
    override val quickActionsBackHint = "Press Back to close"
    override val rewatchBtn = "Rewatch"
    override val rewatchBadge = "REWATCH"
    override val rewatchStartLabel = "Start from beginning"
    override val playerLiveBadge = "LIVE"
    override val playerBackToLive = "Back to Live"
    override val episodeRatingsActionBtn = "Ratings"
    override val episodeRatingsTitle = "Episode Ratings"
    override val ratingTierAwesome = "Awesome"
    override val ratingTierGreat = "Great"
    override val ratingTierGood = "Good"
    override val ratingTierAverage = "Average"
    override val ratingTierBad = "Bad"
    override val ratingTierGarbage = "Garbage"
    override val ratingsAvgLabel = "AVG."
    override val ratingsLoadingLabel = "Loading episode ratings..."
    override val ratingsEmptyTitle = "No community ratings yet"
    override val ratingsEmptyBody = "This series has no community ratings on Series Graph yet, or ratings are temporarily unavailable."
    override val ratingsUnratedLabel = "Not rated yet"
    override val ratingsVotesSingular = "vote"
    override val ratingsVotesPlural = "votes"
    override val ratingsPressOkToPlay = "Press OK to play"
    override val ratingsClickToPlay = "Click to play"
    override val ratingsUpcomingEpisode = "Upcoming episode"
    override val ratingsPoweredBy = "Ratings by"
    override val chooseYourCharacterTitle = "Choose Your Character"
    override val chooseYourCharacterSubtitle = "Pick a character avatar for your profile. It syncs across all your devices."
    override val skipForNowBtn = "Skip for Now"
    override val changeAvatarBtn = "Change Avatar"
    override val saveAvatarBtn = "Save Avatar"
    override val profileSectionTitle = "Profile & Avatar"
}

val FrenchStrings: AppStrings = object : AppStrings {
    override val isFrench = true
    override val navHome = "Accueil"
    override val navDiscover = "Découvrir"
    override val navMovies = "Films"
    override val navTvSeries = "Séries TV"
    override val navAnime = "Anime"
    override val navDocumentary = "Documentaires"
    override val navLiveSports = "Sports en direct"
    override val navLibrary = "Bibliothèque"
    override val navSearch = "Recherche"
    override val navSettings = "Paramètres"
    override val catMovies = "Films"
    override val catTvSeries = "Séries TV"
    override val catAnime = "Anime"
    override val catDocumentary = "Documentaires"
    override val catLiveSports = "Sports en direct"
    override val catAnimation = "Animation"
    override val onboardingPrefsTitle = "Personnaliser Andromeda"
    override val onboardingPrefsSubtitle = "Choisissez vos langues et catégories préférées. Modifiable en tout temps dans Paramètres."
    override val contentLanguageLabel = "Langue préférée du contenu"
    override val uiLanguageLabel = "Langue des menus"
    override val whatDoYouWantToSee = "Que voulez-vous voir ?"
    override val whatDoYouWantToSeeHint = "Activez ou masquez les catégories. Toutes les catégories restent accessibles dans la Recherche."
    override val continueBtn = "Continuer"
    override val heroPlay = "Lire"
    override val heroDetails = "Détails"
    override val heroTrailer = "Bande-annonce"
    override val rowContinueWatching = "En cours de lecture"
    override val rowSimklRecs = "Recommandé pour vous"
    override val rowReshuffle = "Mélanger"
    override val rowUpcomingAiring = "À venir & Prochains épisodes"
    override val rowLiveSportsNow = "Sports en direct maintenant"
    override val badgeNewSeason = "NOUVELLE SAISON"
    override val discoverEyebrow = "CATALOGUE TMDB EN DIRECT"
    override val discoverHeading = "Tous les Films & Séries TV"
    override val discoverSubtitle = "Explorez des milliers de films et séries télévisées à travers chaque genre"
    override val discoverAll = "Tout"
    override val discoverMovies = "Films"
    override val discoverTvShows = "Séries TV"
    override val discoverNetworks = "Chaînes & Studios"
    override val discoverFilterGenre = "FILTRER PAR GENRE"
    override val discoverAllGenres = "Tous les genres"
    override val sortMostPopular = "Plus populaires"
    override val sortTopRated = "Les mieux notés"
    override val sortTrending = "Tendances"
    override val sortNewest = "Plus récents"
    override val sortTitleAz = "Titre A–Z"
    override val discoverStreamingNetworks = "Chaînes & Plateformes"
    override val discoverFilmStudios = "Studios de cinéma"
    override val brandNetworkEyebrow = "CHAÎNE & PLATEFORME"
    override val brandStudioEyebrow = "STUDIO DE CINÉMA"
    override val moreBtn = "Plus"
    override val backBtn = "Retour"
    override val retryBtn = "Réessayer"
    override val loadMoreBtn = "Charger plus"
    override val launchFindingStreams = "Recherche de flux..."
    override val launchSelectingQuality = "Sélection de la meilleure qualité..."
    override val launchBufferingVideo = "Mise en mémoire tampon..."
    override val launchNoStreamsError = "Aucun flux disponible pour ce titre."
    override val launchFailedError = "Échec du chargement du flux. Veuillez réessayer."
    override val librarySortRecentlyAdded = "Ajouts récents"
    override val librarySortPlaylistOrder = "Ordre de la liste"
    override val librarySortSoonest = "Plus proche"
    override val librarySortRating = "Les mieux notés"
    override val librarySortNewest = "Plus récents"
    override val librarySortTitleAz = "Titre A–Z"
    override val sportsTitle = "Sports en direct"
    override val sportsEyebrow = "SPORTS EN DIRECT"
    override val sportsAll = "Tous les sports"
    override val sportsLiveNow = "En direct"
    override val sportsUpcomingToday = "À venir aujourd'hui"
    override val sportsUnconfiguredTitle = "Aucun module Sports en direct configuré"
    override val sportsUnconfiguredBody = "Demandez à un Admin d'ajouter un manifeste Stremio dans Paramètres → Admin."
    override val sportsEmptyTitle = "Aucun match en direct ou à venir pour l'instant"
    override val sportsPickStream = "Choisir le flux en direct"
    override val sportsSettingsHint = "Personnalisez vos sports visibles, équipes favorites et pays dans les Paramètres."
    override val sportsCustomizeBtn = "Personnaliser sports et équipes"
    override val sportsAllTeams = "Toutes les équipes"
    override val sportsFavorites = "Favoris"
    override val sportsNoFavoriteTeamsTitle = "Aucune équipe favorite sélectionnée pour ce sport."
    override val sportsNoMatchingEventsTitle = "Aucun match en direct ou à venir ne correspond à ce filtre."
    override val sportsAllDisabledTitle = "Tous les sports sont actuellement désactivés dans les Paramètres."
    override val sportsShowAllTeamsBtn = "Toutes les équipes"
    override val sportsLiveBadge = "EN DIRECT"
    override val sportsUpcomingBadge = "À VENIR"
    override val sportsRefreshBtn = "Actualiser"
    override val sportsRefreshingBtn = "Actualisation..."
    override val libraryTitle = "Bibliothèque"
    override val libraryConnectTitle = "Connectez votre compte Simkl"
    override val libraryConnectBody = "Connectez votre compte Simkl personnel pour voir vos statistiques, votre liste à voir, votre historique et vos favoris."
    override val libraryConnectButton = "Connecter à Simkl"
    override val statMoviesWatched = "Films visionnés"
    override val statEpisodesWatched = "Épisodes visionnés"
    override val statHoursWatched = "Heures visionnées"
    override val filterWatchlist = "À voir"
    override val filterWatched = "Vus"
    override val filterFavorites = "Favoris"
    override val filterUpcoming = "À venir"
    override val filterAnime = "Anime"
    override val filterDocumentaries = "Documentaires"
    override val librarySearchPlaceholder = "Rechercher dans la bibliothèque..."
    override val libraryEmptyTitle = "Cette vue est vide"
    override val libraryEmptyBody = "Marquez des films ou séries comme vus, ajoutez-les à votre liste ou notez vos favoris sur Simkl."
    override val searchTitle = "Recherche"
    override val searchPlaceholder = "Rechercher Films, Séries, Anime et Documentaires..."
    override val searchRecommendedForYou = "Recommandé pour vous"
    override val searchTrendingNow = "Tendances aujourd'hui"
    override val searchAiPill = "Recherche IA"
    override val searchAiLoading = "Recherche intelligente..."
    override val searchAiTypoBannerTemplate = "Résultats pour « {q} »"
    override val searchAiMatchesBannerTemplate = "Suggestions pour « {q} »"
    override val unavailableOnTorboxTitle = "Indisponible sur TorBox"
    override val unavailableOnTorboxBody = "Aucun flux TorBox lisible n'a été trouvé pour ce titre pour le moment."
    override val settingsGeneral = "Général"
    override val settingsHomePage = "Page d'accueil"
    override val settingsLiveSports = "Sports en direct"
    override val settingsConnections = "Connexions"
    override val settingsPlayer = "Lecteur"
    override val settingsAdmin = "Admin"
    override val settingsLiveSportsSubtitle = "Choisissez les sports affichés dans Sports en direct, votre pays favori et vos équipes favorites."
    override val settingsVisibleSportsTitle = "Sports visibles"
    override val settingsVisibleSportsDesc = "Seuls les sports activés apparaissent dans la barre Sports en direct."
    override val settingsFavoriteCountryTitle = "Pays favori"
    override val settingsFavoriteCountryDesc = "Ajoute un onglet pays juste à côté de Favoris pour les sports d'équipe."
    override val settingsCountryNone = "Aucun"
    override val settingsFavoriteTeamsTitle = "Équipes favorites"
    override val settingsFavoriteTeamsDesc = "Sélectionnez un logo d'équipe pour la suivre. Les logos sont mis en cache depuis ESPN."
    override val settingsTeamSearchPlaceholder = "Rechercher par nom, ville ou abréviation..."
    override val settingsTeamSearchTvHint = "OK pour chercher"
    override val settingsClearTeamsBtn = "Effacer"
    override val settingsNoTeamsMatch = "Aucune équipe ne correspond à votre recherche."
    override val settingsLoadingTeams = "Chargement des logos ESPN..."
    override val reduceAnimationsLabel = "Réduire les animations"
    override val reduceAnimationsDesc = "Désactive les transitions et effets non essentiels pour une navigation plus rapide."
    override val settingsShowQuebecFilterLabel = "Afficher le filtre « Films Québécois »"
    override val settingsShowQuebecFilterDesc = "Afficher le filtre rapide Films Québécois dans Découvrir (Films)."
    override val resetAllSettings = "Réinitialiser les paramètres"
    override val resetAllSettingsDesc = "Restaure tous les paramètres de cet appareil par défaut."
    override val resetBtn = "Réinitialiser"
    override val resetConfirmTitle = "Réinitialiser tous les paramètres ?"
    override val resetConfirmBody = "Restaure les réglages Général, Page d'accueil et Lecteur aux valeurs par défaut."
    override val homeOrderTitle = "Ordre des rangées"
    override val homeOrderDesc = "Déplacez les rangées de la page d'accueil vers le haut ou le bas avec les flèches."
    override val resetOrder = "Réinitialiser l'ordre"
    override val connectionsSubtitle = "Connectez votre compte Simkl personnel pour synchroniser votre liste, vos statistiques et vos favoris."
    override val statusConnected = "Connecté"
    override val statusNotConnected = "Non connecté"
    override val connectBtn = "Connecter"
    override val disconnectBtn = "Déconnecter"
    override val simklDesc = "Liste à voir et reprise de lecture pour anime, séries et films."
    override val simklStep1 = "1. Ouvrez la page d'autorisation Simkl"
    override val simklAuthorizeLink = "Autoriser sur Simkl"
    override val simklStep2 = "2. Entrez ce code PIN"
    override val simklWaiting = "En attente de votre approbation sur Simkl"
    override val cancelBtn = "Annuler"
    override val suggestionsWhenPaused = "Suggestions en pause"
    override val suggestionsWhenPausedDesc = "Affiche les titres recommandés, épisodes et détails lorsque la vidéo est en pause."
    override val preferredQuality = "Qualité préférée"
    override val preferredQualityDesc = "Le lecteur sélectionne cette résolution si disponible, sinon la meilleure suivante."
    override val accentColour = "Couleur d'accent"
    override val accentColourDesc = "Colore la barre de progression, le bouton de lecture et les éléments actifs du lecteur."
    override val logOutBtn = "Se déconnecter"
    override val savedAccountsHeading = "COMPTES ENREGISTRÉS"
    override val adminSubtitle = "Gérez les clés API, les modules sports, les codes d'accès et le routage des flux."
    override val adminRefreshBtn = "Actualiser"
    override val adminRefreshingBtn = "Actualisation..."
    override val adminDisconnectBtn = "Déconnecter"
    override val adminSignInTitle = "Connexion Admin"
    override val adminPasswordPlaceholder = "Mot de passe Admin"
    override val adminSignInBtn = "Se connecter"
    override val adminSigningInBtn = "Connexion..."
    override val adminTorboxTitle = "Clé API TorBox"
    override val adminTorboxDesc = "Partagée automatiquement avec tous les comptes."
    override val adminTorboxPlaceholderReplace = "Entrez une nouvelle clé pour remplacer"
    override val adminTorboxPlaceholderPaste = "Collez votre clé API TorBox"
    override val adminTorboxKeptToast = "Clé TorBox actuelle conservée — entrez-en une nouvelle pour la remplacer."
    override val adminTmdbTitle = "Clé API TMDB (Optionnel)"
    override val adminTmdbActive = "Active"
    override val adminTmdbDefault = "Par défaut"
    override val adminTmdbPlaceholderReplace = "Entrez une nouvelle clé pour remplacer"
    override val adminTmdbPlaceholderPaste = "Collez votre clé API TMDB"
    override val adminTmdbKeptToast = "Clé TMDB actuelle conservée — entrez-en une nouvelle pour la remplacer."
    override val adminTmdbEmptyToast = "Collez d'abord une clé API TMDB."
    override val adminSaveBtn = "Enregistrer"
    override val adminNotSet = "Non configuré"
    override val adminSportsTitle = "Modules Sports en direct"
    override val adminSportsDesc = "Les modules activés apparaissent dans Sports en direct pour tous les utilisateurs."
    override val adminSportsUrlPlaceholder = "URL du module"
    override val adminCheckBtn = "Vérifier"
    override val adminCheckingBtn = "Vérification..."
    override val adminAddBtn = "Ajouter"
    override val adminReadyLabel = "Prêt"
    override val adminCatalogSingular = "catalogue"
    override val adminCatalogPlural = "catalogues"
    override val adminRemoveBtn = "Supprimer"
    override val adminActiveCountSingular = "actif"
    override val adminActiveCountPlural = "actifs"
    override val adminUsersTitle = "Comptes et codes d'accès"
    override val adminPendingRequests = "DEMANDES EN ATTENTE"
    override val adminRequestReturning = "Existant"
    override val adminRequestNew = "Nouveau"
    override val adminApproveBtn = "Approuver"
    override val adminDeclineBtn = "Refuser"
    override val adminNewUserPlaceholder = "Nouveau nom d'utilisateur"
    override val adminCreateCodeBtn = "Créer un code"
    override val adminAccessCodeFor = "Code d'accès pour"
    override val adminCopyBtn = "Copier"
    override val adminCopiedToast = "Copié"
    override val adminPhoneAlerts = "Alertes téléphone"
    override val adminDeviceSingular = "appareil"
    override val adminDevicePlural = "appareils"
    override val adminCopyLinkBtn = "Copier le lien"
    override val adminPhoneLinkCopiedToast = "Lien d'alerte copié"
    override val adminTestBtn = "Tester"
    override val adminStatusActive = "Actif"
    override val adminStatusRevoked = "Révoqué"
    override val adminUnusedCode = "Code actif :"
    override val adminLastCode = "Dernier code :"
    override val adminNoCodeYet = "Aucun code"
    override val adminNewCodeBtn = "Nouveau code"
    override val adminRevokeBtn = "Révoquer"
    override val adminRestoreBtn = "Rétablir"
    override val adminDeleteBtn = "Supprimer"
    override val adminStreamRoutingTitle = "Routage des flux"
    override val adminStreamModeLabel = "Mode"
    override val adminRoutingDirect = "Direct"
    override val adminRoutingProxy = "Proxy (Masquer IP)"
    override val adminRoutingDirectDesc = "Lecture directe pour une vitesse optimale."
    override val adminRoutingProxyDesc = "Fait passer les flux par votre serveur pour masquer votre adresse IP."
    override val appUpdatesTitle = "Version et mises à jour"
    override val checkForUpdatesBtn = "Vérifier les mises à jour"
    override val checkingUpdatesBtn = "Vérification..."
    override val updateUpToDateMsg = "Andromeda est à jour."
    override val updateOfflineErrorMsg = "Impossible de joindre le serveur de mises à jour. Vérifiez votre connexion."
    override val updateWhatsNewHeading = "NOUVEAUTÉS"
    override val updateNowBtn = "Mettre à jour"
    override val updateLaterBtn = "Plus tard"
    override val updateDownloadingLabel = "Téléchargement de la mise à jour..."
    override val updateVerifyingLabel = "Vérification de l'intégrité..."
    override val updateInstallingLabel = "Installation en cours..."
    override val updatePermissionTitle = "Autorisation de mise à jour"
    override val updatePermissionBody = "Android TV nécessite une autorisation unique pour installer les mises à jour d'Andromeda. Sélectionnez « Autoriser / Ouvrir les paramètres », activez Andromeda, puis appuyez sur Retour pour continuer automatiquement."
    override val updateOpenSettingsBtn = "Autoriser / Ouvrir les paramètres"
    override val updateContinueInstallBtn = "Poursuivre l'installation"
    override val updateDoneBtn = "Terminer"
    override val updateDirectDownloadBtn = "Télécharger manuellement"
    override val librarySyncBtn = "Synchroniser"
    override val librarySyncingBtn = "Synchronisation..."
    override val discoverNoResults = "Aucun titre ne correspond à ce filtre."
    override val discoverResetFilters = "Réinitialiser les filtres"
    override val discoverQuebecFilms = "Films Québécois"
    override val quickActionsMarkWatched = "Marquer comme vu"
    override val quickActionsMarkUnwatched = "Marquer comme non vu"
    override val quickActionsAddWatchlist = "Ajouter à la liste"
    override val quickActionsRemoveWatchlist = "Retirer de la liste"
    override val quickActionsAddFavorites = "Ajouter aux favoris"
    override val quickActionsRemoveFavorites = "Retirer des favoris"
    override val quickActionsRewatch = "Revoir"
    override val quickActionsRemoveCurrentlyWatching = "Retirer de En cours"
    override val quickActionsViewDetails = "Voir les détails"
    override val quickActionsSimklConnectHint = "Connectez Simkl dans les paramètres pour synchroniser"
    override val quickActionsBackHint = "Appuyez sur Retour pour fermer"
    override val rewatchBtn = "Revoir"
    override val rewatchBadge = "REVOIR"
    override val rewatchStartLabel = "Recommencer au début"
    override val playerLiveBadge = "DIRECT"
    override val playerBackToLive = "Retour au direct"
    override val episodeRatingsActionBtn = "Notes"
    override val episodeRatingsTitle = "Notes par épisode"
    override val ratingTierAwesome = "Exceptionnel"
    override val ratingTierGreat = "Excellent"
    override val ratingTierGood = "Bon"
    override val ratingTierAverage = "Moyen"
    override val ratingTierBad = "Mauvais"
    override val ratingTierGarbage = "Nul"
    override val ratingsAvgLabel = "MOY."
    override val ratingsLoadingLabel = "Chargement des notes..."
    override val ratingsEmptyTitle = "Aucune note disponible"
    override val ratingsEmptyBody = "Cette série n'a pas encore de notes communautaires sur Series Graph ou les notes sont temporairement indisponibles."
    override val ratingsUnratedLabel = "Pas encore noté"
    override val ratingsVotesSingular = "vote"
    override val ratingsVotesPlural = "votes"
    override val ratingsPressOkToPlay = "Appuyez sur OK pour lire"
    override val ratingsClickToPlay = "Cliquez pour lire"
    override val ratingsUpcomingEpisode = "Épisode à venir"
    override val ratingsPoweredBy = "Notes par"
    override val chooseYourCharacterTitle = "Choisissez votre personnage"
    override val chooseYourCharacterSubtitle = "Choisissez un personnage pour votre profil. Il se synchronise sur tous vos appareils."
    override val skipForNowBtn = "Passer"
    override val changeAvatarBtn = "Changer d'avatar"
    override val saveAvatarBtn = "Enregistrer"
    override val profileSectionTitle = "Profil et avatar"
}

fun stringsForLanguage(code: String): AppStrings =
    if (code.equals("fr", ignoreCase = true)) FrenchStrings else EnglishStrings

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
