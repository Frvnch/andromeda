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
    val navLiveCreators: String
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
    val badgeNewEpisode: String
    val badgeWatching: String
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
    val sportsChooseProvider: String
    val sportsProviderBackupHintTemplate: String
    val sportsProviderOnlySourceHint: String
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
    val statMovieWatched: String
    val statMoviesWatched: String
    val statEpisodeWatched: String
    val statEpisodesWatched: String
    val statHourWatched: String
    val statHoursWatched: String
    val filterWatchlist: String
    val filterWatched: String
    val filterFavorites: String
    val filterUpcoming: String
    val filterLists: String
    val filterAnime: String
    val filterDocumentaries: String
    val addSimklListBtn: String
    val createListBtn: String
    val importSimklListBtn: String
    val createListDialogTitle: String
    val createListNameLabel: String
    val createListNamePlaceholder: String
    val createListDescLabel: String
    val createListDescPlaceholder: String
    val createListPrivacyLabel: String
    val privacyPublic: String
    val privacyUnlisted: String
    val privacyPrivate: String
    val createListSubmitBtn: String
    val addToListBtn: String
    val addToListModalTitle: String
    val addToListEmptyHint: String
    val addToListNewBtn: String
    val listToastCreated: String
    val listToastAddedFmt: String
    val listToastRemovedFmt: String
    val listConnectSimklHint: String
    val addSimklListTitle: String
    val addSimklListSubtitle: String
    val addSimklListPlaceholder: String
    val addingSimklListBtn: String
    val hideListAction: String
    val unhideListAction: String
    val openListAction: String
    val removeListAction: String
    val listsEmptyTitle: String
    val listsEmptyBody: String
    val listHiddenBadge: String
    val listTitlesCountSingular: String
    val listTitlesCountPlural: String
    val hiddenListsChipTemplate: String
    val settingsSimklListsTitle: String
    val settingsSimklListsDesc: String
    val settingsSimklListsEmpty: String
    val watchlistToastAdded: String
    val watchlistToastRemoved: String
    val detailWatchlistBtn: String
    val detailInWatchlistBtn: String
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
    val settingsLibrary: String
    val settingsLibrarySubtitle: String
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
    val settingsHidePre1995Label: String
    val settingsHidePre1995Desc: String
    val settingsHideIpLabel: String
    val settingsHideIpDesc: String
    val ipProtectionFallbackNotice: String
    val directAddonIpNotice: String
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
    val updateNowShortBtn: String
    val updateLaterBtn: String
    val updateAvailableTitle: String
    val updateAvailableReadyBody: String
    val updateOptInEnableBtn: String
    val updateOptInKeepHiddenBtn: String
    val updateOptInKeepOffBtn: String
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
    val discoverQuebecTv: String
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
    // Common / Media / Badges / Details
    val closeBtn: String
    val resumeBtn: String
    val seasonLabel: String
    val seasonSpecialsLabel: String
    val episodeLabel: String
    val episodesTitle: String
    val serversBtn: String
    val watchTrailerBtn: String
    val checkServersBtn: String
    val episodeNotReleasedToast: String
    val mediaTypeMovie: String
    val mediaTypeTvShow: String
    val badgeUnreleased: String
    val badgeWatched: String
    val badgeWatchedUpper: String
    val badgeOutUpper: String
    val badgeSoonUpper: String
    val comingSoonLabel: String
    val comingSoonUpper: String
    val notYetReleasedLabel: String
    val outOnPrefix: String
    val directedByPrefix: String
    val starringPrefix: String
    val timeRemainingShortSuffix: String
    val timeRemainingSuffix: String
    val clearBtn: String
    val titlesCountSingular: String
    val titlesCountPlural: String
    val noTitlesAvailable: String
    val noBrandTitlesTemplate: String
    val discoverAvailableLabel: String
    val detailNoServersFound: String
    val streamInstantTag: String
    val streamSubtitlesTag: String
    val streamQualitiesPrefix: String
    val streamSeedersSuffix: String
    val detailSelectStreamDesc: String
    val detailMarkWatchedShort: String
    // Home / TopNavBar / Simkl Library & Alerts
    val homeSimklMoviesToWatch: String
    val homeSimklShowsToWatch: String
    val homeMySimklWatchlist: String
    val homeSimklWatchlistEmpty: String
    val homeSimklConnectPrompt: String
    val homeSimklSettingsBtn: String
    val homeConnectSimklBtn: String
    val homePrevSlideDesc: String
    val homeNextSlideDesc: String
    val navReleaseAlertsDesc: String
    val navReleaseAlertsTitle: String
    val navMarkAllReadDesc: String
    val navRefreshReleasesDesc: String
    val navTrackDropsTitle: String
    val navTrackDropsBody: String
    val navAllCaughtUpTitle: String
    val navAllCaughtUpBody: String
    val simklAiredToday: String
    val simklOutToday: String
    val simklAirsPrefix: String
    val simklReleasedPrefix: String
    val simklReleasesPrefix: String
    val simklSyncedLabel: String
    val simklUpNextPrefix: String
    val simklPlayNextBtn: String
    val simklSessionExpiredTitle: String
    val simklSessionExpiredBody: String
    val simklReconnectBtn: String
    val simklSyncingLibrary: String
    val simklRateLimitedTitle: String
    val simklRateLimitedBody: String
    val simklRetrySyncBtn: String
    val libSectionFavMovies: String
    val libSectionFavShows: String
    val libSectionFavAnime: String
    val libSectionUpcomingMovies: String
    val libSectionUpcomingShows: String
    val libSectionUpcomingAnime: String
    val libSectionUpcomingDocs: String
    // Live Sports extra
    val sportsConfigureInAdminBtn: String
    val sportsNoStreamsReturned: String
    // Search extra
    val searchTvOkHint: String
    val searchInputPrompt: String
    val searchClearDesc: String
    val searchNoMatchesTemplate: String
    val searchPlaceholderExtended: String
    // Settings / Profile / Update Modal extra
    val settingsCloseDesc: String
    val settingsRoleAdmin: String
    val settingsRoleMember: String
    val settingsLastCheckedPrefix: String
    val settingsAutoUpdatesEnabled: String
    val settingsDefaultStreamQuality: String
    val settingsDefaultStreamQualityDesc: String
    val settingsAutoBestOption: String
    val settingsHomeLayoutLandscape: String
    val settingsSimklGeneratePinBtn: String
    val settingsSimklGetPinBtn: String
    val settingsSimklPersonalClientIdHeading: String
    val settingsSimklHideGuide: String
    val settingsSimklShowGuide: String
    val settingsSimklClientIdPlaceholder: String
    val settingsWatchCompletionTitle: String
    val settingsWatchCompletionDesc: String
    val settingsPromptThresholdTitle: String
    val settingsPromptThresholdDesc: String
    val settingsAutoPlayNextTitle: String
    val settingsAutoPlayNextDesc: String
    val switchProfileTitle: String
    val joinWithInviteBtn: String
    val tvModeOverlayHint: String
    val updateGeneralFallbackNote: String
    val updateInstallerLaunchedMsg: String
    val scrollLeftDesc: String
    val scrollRightDesc: String
    // Onboarding & Sources
    val onboardingWelcomeTitle: String
    val onboardingSignUp: String
    val onboardingEntryDescription: String
    val onboardingCodeDescription: String
    val onboardingNeedCode: String
    val onboardingRequestSent: String
    val onboardingAdminTitle: String
    val onboardingPartyDescription: String
    val onboardingRoomCodeError: String
    val onboardingGuestNameError: String
    val onboardingPartyJoinError: String
    val onboardingOptionalSimkl: String
    val onboardingSubtitleAccountRestored: String
    val onboardingSubtitleSimkl: String
    val onboardingSubtitleReturning: String
    val onboardingSubtitleAdmin: String
    val onboardingSubtitlePrivateAccess: String
    val onboardingModeNewViewer: String
    val onboardingModeReturningViewer: String
    val onboardingRequestNewAccountTitle: String
    val onboardingRestoredProfile: String
    val onboardingWelcomeActiveTemplate: String
    val onboardingStepAccess: String
    val onboardingStepAvatar: String
    val onboardingStepReady: String
    val onboardingStepPreferences: String
    val onboardingStepSimkl: String
    val onboardingProfileSwitcherHeading: String
    val onboardingInviteOnlyBanner: String
    val onboardingNewCodeDesc: String
    val onboardingAccessCodeHeading: String
    val onboardingServerUrlHeading: String
    val onboardingReturningDesc: String
    val onboardingReturningCodeHeading: String
    val onboardingAdminDesc: String
    val onboardingAdminPasscodeHeading: String
    val onboardingAdminPasscodePlaceholder: String
    val onboardingActivatingBtn: String
    val onboardingActivateAccountBtn: String
    val onboardingRestoringBtn: String
    val onboardingRestoreAccountBtn: String
    val onboardingSignInAsAdminBtn: String
    val onboardingHideRequestBtn: String
    val onboardingRequestCodeBtn: String
    val onboardingUsePhoneBtn: String
    val onboardingHideServerBtn: String
    val onboardingServerUrlBtn: String
    val onboardingRequestModalTitle: String
    val onboardingRequestModalDesc: String
    val onboardingRequestNamePlaceholder: String
    val onboardingRequestNotePlaceholder: String
    val onboardingSendingBtn: String
    val onboardingSendRequestBtn: String
    val onboardingWelcomeBackTemplate: String
    val onboardingRestoredSubtitle: String
    val onboardingRestoredStreaming: String
    val onboardingRestoredPlayback: String
    val onboardingRestoredHistoryTemplate: String
    val onboardingRestoredSimklTemplate: String
    val onboardingStartWatchingBtn: String
    val onboardingWelcomeReadyTemplate: String
    val onboardingSimklDesc: String
    val onboardingSimklConnectedTemplate: String
    val onboardingSimklMemberFallback: String
    val onboardingPhoneSignInTitle: String
    val onboardingPhoneSignInBody: String
    val onboardingStartingServer: String
    val onboardingModeNew: String
    val onboardingModeReturning: String
    val onboardingModeAdmin: String
    val sourcesTitle: String
    val sourcesSubtitle: String
    val sourcesPhoneSetupBtn: String
    val sourcesConnectedHeading: String
    val sourcesAddConnectionHeading: String
    val sourcesTorboxTitle: String
    val sourcesTorboxDesc: String
    val sourcesTorboxNamePlaceholder: String
    val sourcesVerifyTorboxBtn: String
    val sourcesStremioTitle: String
    val sourcesStremioDesc: String
    val sourcesStremioUrlPlaceholder: String
    val sourcesStremioNamePlaceholder: String
    val sourcesAddStremioBtn: String
    val sourcesJellyfinTitle: String
    val sourcesJellyfinUrlPlaceholder: String
    val sourcesJellyfinNamePlaceholder: String
    val sourcesUsernamePlaceholder: String
    val sourcesPasswordPlaceholder: String
    val sourcesConnectJellyfinBtn: String
    val sourcesQuickSetupTitle: String
    val sourcesQuickSetupDesc: String
    val okToTypeHint: String
    // Video Player Overlays
    val playerUnableToPlayServer: String
    val playerSwitchServer: String
    val playerBackToDetails: String
    val playerUnavailable: String
    val playerTrailerUnavailable: String
    val playerVideoPlaybackError: String
    val playerBuffering: String
    val playerPlay: String
    val playerPause: String
    val playerBack10s: String
    val playerForward10s: String
    val playerSubtitles: String
    val playerSubtitlesAndStyle: String
    val playerSubtitlesEnFr: String
    val playerAudio: String
    val playerAudioTracks: String
    val playerAudioTracksEnFr: String
    val playerSpeed: String
    val playerPlaybackSpeed: String
    val playerQuality: String
    val playerServers: String
    val playerSources: String
    val playerServersAndSources: String
    val playerEpisodes: String
    val playerExit: String
    val playerOff: String
    val playerDefault: String
    val playerNoSubtitlesAvailable: String
    val playerCaptionStyleHeading: String
    val playerSubtitleSizeHeading: String
    val playerOnlineSubtitlesHeading: String
    val playerEmbeddedTag: String
    val playerSizeLabel: String
    val playerColorLabel: String
    val playerBackgroundLabel: String
    val playerBgNone: String
    val playerBgSoft: String
    val playerBgDark: String
    val playerEdgeAndPosition: String
    val playerEdgeOutline: String
    val playerEdgeShadow: String
    val playerEdgeNone: String
    val playerBottomLow: String
    val playerBottomRaised: String
    val playerDefaultAudioOnly: String
    val playerNoAudioDetected: String
    val playerSpeedNormal: String
    val playerAutoTestNextServer: String
    val playerNextEpisodePrefix: String
    val playerNextEpisodeCountdownTemplate: String
    val playerPlayNowBtn: String
    val playerLoadingQualityTemplate: String
    // Feedback & Problem Reports (User Form, Admin Notifications, Admin Inbox)
    val settingsFeedback: String
    val feedbackTitle: String
    val feedbackSubtitle: String
    val feedbackCategoryLabel: String
    val feedbackCatBug: String
    val feedbackCatPlayback: String
    val feedbackCatLiveSports: String
    val feedbackCatFeature: String
    val feedbackCatOther: String
    val feedbackQuickPickLabel: String
    val feedbackQuickStreamWontLoad: String
    val feedbackQuickAppLagging: String
    val feedbackQuickAudioSubtitles: String
    val feedbackQuickLiveSportsDown: String
    val feedbackQuickRemoteIssue: String
    val feedbackSubjectLabel: String
    val feedbackSubjectPlaceholder: String
    val feedbackMessageLabel: String
    val feedbackMessagePlaceholder: String
    val feedbackDiagnosticsNote: String
    val feedbackSubmitBtn: String
    val feedbackSubmittingBtn: String
    val feedbackSuccessMsg: String
    val feedbackErrorEmptyMsg: String
    val feedbackRateLimitedMsg: String
    val adminSubtabOverview: String
    val adminSubtabUsers: String
    val adminSubtabAnnouncements: String
    val adminSubtabFeedback: String
    val settingsProfile: String
    val settingsAppearance: String
    val settingsTabFeedback: String
    val profileChangeUsernameTitle: String
    val profileChangeUsernameHint: String
    val profileUsernamePlaceholder: String
    val profileUsernameSaveBtn: String
    val profileUsernameReady: String
    val appearanceAccentTitle: String
    val appearanceAccentDesc: String
    val appearanceCustomColorLabel: String
    val appearanceHueLabel: String
    val appearanceSaturationLabel: String
    val appearanceBrightnessLabel: String
    val appearanceHexLabel: String
    val appearancePreviewLabel: String
    val appearanceResetDefaultBtn: String
    val appearanceQuickSwatchesLabel: String
    val appearanceSaveSwatchBtn: String
    val appearanceSwatchNamePlaceholder: String
    val appearanceReplaceSwatchLabel: String
    val appearanceRevertSwatchBtn: String
    val appearanceRevertAllSwatchesBtn: String
    val appearanceHomeLayoutTitle: String
    val generalNotificationsTitle: String
    val generalNotificationsDesc: String
    val generalOpenNotificationsBtn: String
    val adminOverviewTotalUsers: String
    val adminOverviewActiveUsers: String
    val adminOverviewWatchPartyHosts: String
    val adminOverviewOpenReports: String
    val adminRenameBtn: String
    val adminRenamePlaceholder: String
    val adminCanHostWatchParty: String
    val adminAnnouncementsTitle: String
    val adminAnnouncementsSubtitle: String
    val adminAnnouncementTitlePlaceholder: String
    val adminAnnouncementMessagePlaceholder: String
    val adminAnnouncementSendBtn: String
    val adminAnnouncementsEmpty: String
    val adminHiddenTitlesTitle: String
    val adminHiddenTitlesSubtitle: String
    val adminHiddenTitlePlaceholder: String
    val adminHiddenTmdbPlaceholder: String
    val adminHiddenAddBtn: String
    val adminHiddenTitlesEmpty: String
    val loginTabSignIn: String
    val loginTabJoinWatchParty: String
    val wpGuestBadge: String
    val wpRoomCodeLabel: String
    val wpRoomCodePlaceholder: String
    val wpGuestNameLabel: String
    val wpGuestNamePlaceholder: String
    val wpJoinBtn: String
    val wpJoiningBtn: String
    val wpWatchTogetherBtn: String
    val wpStartModalTitle: String
    val wpStartModalDesc: String
    val wpAllowGuestControlsLabel: String
    val wpAllowAccountMembersLabel: String
    val wpStartPartyBtn: String
    val wpStartingPartyBtn: String
    val wpCreateLobbyBtn: String
    val wpCreatingLobbyBtn: String
    val wpLobbyBadge: String
    val wpCopyLink: String
    val wpHostSubtitles: String
    val wpLobbyShareHint: String
    val wpLobbyStartMovieBtn: String
    val wpLobbyStartEpisodeBtn: String
    val wpLobbyWaitingForHostFmt: String
    val wpLobbyChatTitle: String
    val wpLobbyChatEmpty: String
    val wpLobbyChatPlaceholder: String
    val wpLobbySendBtn: String
    val wpLobbyJoinedFmt: String
    val wpLobbyHostTag: String
    val wpLobbyGuestTag: String
    val wpLobbyConnected: String
    val wpLobbyConnecting: String
    val wpEndPartyBtn: String
    val wpLeavePartyBtn: String
    val wpWaitingForBufferFmt: String
    val wpGuestControlsHint: String
    val wpRoomPrefix: String
    val wpCopyCodeBtn: String
    val wpCopiedFeedback: String
    val wpDrawerTitle: String
    val wpParticipantsLabel: String
    val adminFeedbackTitle: String
    val adminFeedbackSubtitle: String
    val adminFeedbackFilterAll: String
    val adminFeedbackFilterUnread: String
    val adminFeedbackFilterOpen: String
    val adminFeedbackFilterInProgress: String
    val adminFeedbackFilterResolved: String
    val adminFeedbackEmpty: String
    val adminFeedbackMarkRead: String
    val adminFeedbackMarkUnread: String
    val adminFeedbackStatusOpen: String
    val adminFeedbackStatusInProgress: String
    val adminFeedbackStatusResolved: String
    val adminFeedbackNotePlaceholder: String
    val adminFeedbackSaveNoteBtn: String
    val adminFeedbackDeleteBtn: String
    val adminFeedbackConfirmDeleteBtn: String
    val adminFeedbackToastTitleTemplate: String
    val adminFeedbackToastViewBtn: String
    val adminFeedbackToastDismissBtn: String
    val homeCustomizeBtn: String
    val homeCustomizeTitle: String
    val homeCustomizeSubtitle: String
    val homeAddCustomRowBtn: String
    val homeRestoreDefaultsBtn: String
    val homeRowHideBtn: String
    val homeRowShowBtn: String
    val homeRowRemoveBtn: String
    val homeRowHiddenBadge: String
    val homeRowCustomBadge: String
    val homeCustomRowTitleLabel: String
    val homeCustomRowTitlePlaceholder: String
    val homeCustomRowMediaTypeLabel: String
    val homeCustomRowBoth: String
    val homeCustomRowFilterLabel: String
    val homeCustomRowProviderLabel: String
    val homeCustomRowMoodLabel: String
    val homeCustomRowSortLabel: String
    val homeCustomRowSaveBtn: String
    val homeCustomRowCancelBtn: String
    val homeCustomRowAny: String
    val homeBecauseYouWatchedPrefix: String
    val discoverStreamingServicesLabel: String
    val discoverAllServices: String
    val discoverMoodUnder95: String
    val discoverMoodAcclaimed: String
    val discoverMoodHiddenGems: String
    val discoverDecadeLabel: String
    val discoverAllDecades: String
    val discoverUnwatchedOnly: String
    val sortShortestRuntime: String
    val settingsHomeLayoutPortrait: String
    val settingsHomeLayoutContinueWatching: String
    val discoverPillGenre: String
    val discoverPillYear: String
    val discoverPillService: String
    val discoverPillCountry: String
    val discoverPillLanguage: String
    val discoverPillRating: String
    val discoverAnyGenre: String
    val discoverAnyYear: String
    val discoverBefore1970: String
    val discoverAnyService: String
    val discoverAnyCountry: String
    val discoverAnyLanguage: String
    val discoverAnyRating: String
    val discoverAllDecadePrefix: String
    // Phase 2: Details Tabs, Collections, Person Filmography & Expanded Notifications
    val detailTabMoreLikeThis: String
    val detailTabCast: String
    val detailCollectionFilmPrefix: String
    val detailCollectionYouAreHere: String
    val personTabKnownFor: String
    val personTabMovies: String
    val personTabSeries: String
    val personBioMore: String
    val personBioLess: String
    val personNoCredits: String
    val notifCenterTitle: String
    val notifFilterAll: String
    val notifCatNewEpisodes: String
    val notifCatNewFilms: String
    val notifCatWatchParty: String
    val notifCatAdmin: String
    val notifEmptyAll: String
    val notifSettingsTitle: String
    val notifSettingsDesc: String
    val notifFreqLabel: String
    val notifFreqInstant: String
    val notifFreqFrequent: String
    val notifFreqDaily: String
    val notifFreqQuiet: String
    val notifCategoriesLabel: String
    // Phase 3: Video Player Upgrades
    val playerSkipIntro: String
    val playerSkipRecap: String
    val playerShortcutSpace: String
    val playerCancelBtn: String
    val playerOneLineSubtitles: String
    val playerOneLineSubtitlesDesc: String
    val playerSubtitleDelayHeading: String
    val playerSearchExternalSubsBtn: String
    val playerSearchingSubsLabel: String
    val playerNoExternalSubsFound: String
    val playerPipBtn: String
    val playerPipExitBtn: String
    val playerXRayCastTitle: String
    val settingsPauseCastStripTv: String
    val settingsPauseCastStripTvDesc: String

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
    override val navLiveCreators = "LIVE"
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
    override val badgeNewEpisode = "NEW EPISODE"
    override val badgeWatching = "WATCHING"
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
    override val sportsChooseProvider = "Choose Provider"
    override val sportsProviderBackupHintTemplate = "Auto-fallback to {backup} if unavailable"
    override val sportsProviderOnlySourceHint = "Scan working English & French servers"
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
    override val statMovieWatched = "movie watched"
    override val statMoviesWatched = "movies watched"
    override val statEpisodeWatched = "episode watched"
    override val statEpisodesWatched = "episodes watched"
    override val statHourWatched = "hour watched"
    override val statHoursWatched = "hours watched"
    override val filterWatchlist = "Watchlist"
    override val filterWatched = "Watched"
    override val filterFavorites = "Favorites"
    override val filterUpcoming = "Upcoming"
    override val filterLists = "Lists"
    override val filterAnime = "Anime"
    override val filterDocumentaries = "Documentaries"
    override val addSimklListBtn = "Add Simkl List"
    override val createListBtn = "Create List"
    override val importSimklListBtn = "Import List"
    override val createListDialogTitle = "Create Simkl List"
    override val createListNameLabel = "List Name"
    override val createListNamePlaceholder = "e.g. Weekend Sci-Fi Picks"
    override val createListDescLabel = "Description (optional)"
    override val createListDescPlaceholder = "What belongs in this list?"
    override val createListPrivacyLabel = "Privacy"
    override val privacyPublic = "Public"
    override val privacyUnlisted = "Unlisted"
    override val privacyPrivate = "Private"
    override val createListSubmitBtn = "Create"
    override val addToListBtn = "Add to List"
    override val addToListModalTitle = "Add to List"
    override val addToListEmptyHint = "No lists yet. Create your first Simkl list below."
    override val addToListNewBtn = "New List"
    override val listToastCreated = "List created"
    override val listToastAddedFmt = "Added to \"%s\""
    override val listToastRemovedFmt = "Removed from \"%s\""
    override val listConnectSimklHint = "Connect Simkl in Settings → Library to sync custom lists"
    override val addSimklListTitle = "Add Simkl List"
    override val addSimklListSubtitle = "Paste any public/shared Simkl list URL or numeric list ID to add it to your Library."
    override val addSimklListPlaceholder = "https://simkl.com/12345/list/67890/... or ID"
    override val addingSimklListBtn = "Adding..."
    override val hideListAction = "Hide List"
    override val unhideListAction = "Unhide List"
    override val openListAction = "Open List"
    override val removeListAction = "Remove List"
    override val listsEmptyTitle = "No Lists Yet"
    override val listsEmptyBody = "Connect Simkl to sync your custom playlists, or add any Simkl list by URL or ID."
    override val listHiddenBadge = "Hidden"
    override val listTitlesCountSingular = "title"
    override val listTitlesCountPlural = "titles"
    override val hiddenListsChipTemplate = "Hidden ({n})"
    override val settingsSimklListsTitle = "Simkl Lists"
    override val settingsSimklListsDesc = "Add any public Simkl playlist URL or ID, hide or unhide lists from Library > Lists, or remove added lists."
    override val settingsSimklListsEmpty = "No custom Simkl lists synced or added yet."
    override val watchlistToastAdded = "Added to Watchlist"
    override val watchlistToastRemoved = "Removed from Watchlist"
    override val detailWatchlistBtn = "Watchlist"
    override val detailInWatchlistBtn = "In Watchlist"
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
    override val settingsLibrary = "Library"
    override val settingsLibrarySubtitle = "Connect your Simkl account and manage custom or hidden Simkl lists shown in Library."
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
    override val settingsShowQuebecFilterLabel = "Show Quebec Content Filters"
    override val settingsShowQuebecFilterDesc = "Show Québécois (Movies) and Télé Québécoise (TV Shows) filters in Discover."
    override val settingsHidePre1995Label = "Hide Movies & Shows Before 1995"
    override val settingsHidePre1995Desc = "Hide movies and TV shows released before 1995 across Home, Discover, and recommendations. Search is unaffected."
    override val settingsHideIpLabel = "Hide my IP"
    override val settingsHideIpDesc = "TorBox and its video streams require the relay. If a lookup fails, Torrentio or Comet may see your IP during a direct retry."
    override val ipProtectionFallbackNotice = "IP protection unavailable — direct connection blocked"
    override val directAddonIpNotice = "IP public"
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
    override val updateNowShortBtn = "Update"
    override val updateLaterBtn = "Later"
    override val updateAvailableTitle = "New Update Available"
    override val updateAvailableReadyBody = "Andromeda v{v} is ready to install. You'll see what's new the first time it opens after updating."
    override val updateOptInEnableBtn = "Enable"
    override val updateOptInKeepHiddenBtn = "Keep Hidden"
    override val updateOptInKeepOffBtn = "Keep Off"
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
    override val discoverQuebecFilms = "Québécois"
    override val discoverQuebecTv = "Télé Québécoise"
    override val quickActionsMarkWatched = "Mark as Watched"
    override val quickActionsMarkUnwatched = "Mark as Unwatched"
    override val quickActionsAddWatchlist = "Add to Watchlist"
    override val quickActionsRemoveWatchlist = "Remove from Watchlist"
    override val quickActionsAddFavorites = "Add to Favorites"
    override val quickActionsRemoveFavorites = "Remove from Favorites"
    override val quickActionsRewatch = "Rewatch"
    override val quickActionsRemoveCurrentlyWatching = "Remove from Continue Watching"
    override val quickActionsViewDetails = "View Details"
    override val quickActionsSimklConnectHint = "Connect Simkl in Settings to sync lists"
    override val quickActionsBackHint = "Press Back to close"
    override val rewatchBtn = "Rewatch"
    override val rewatchBadge = "REWATCHING"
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
    override val closeBtn = "Close"
    override val resumeBtn = "Resume"
    override val seasonLabel = "Season"
    override val seasonSpecialsLabel = "Specials"
    override val episodeLabel = "Episode"
    override val episodesTitle = "Episodes"
    override val serversBtn = "Servers"
    override val watchTrailerBtn = "Watch Trailer"
    override val checkServersBtn = "Check Servers"
    override val episodeNotReleasedToast = "This episode hasn't released yet"
    override val mediaTypeMovie = "Movie"
    override val mediaTypeTvShow = "TV Show"
    override val badgeUnreleased = "UNRELEASED"
    override val badgeWatched = "Watched"
    override val badgeWatchedUpper = "WATCHED"
    override val badgeOutUpper = "OUT"
    override val badgeSoonUpper = "SOON"
    override val comingSoonLabel = "Coming Soon"
    override val comingSoonUpper = "COMING SOON"
    override val notYetReleasedLabel = "Not yet released"
    override val outOnPrefix = "Out"
    override val directedByPrefix = "Directed by"
    override val starringPrefix = "Starring"
    override val timeRemainingShortSuffix = "m left"
    override val timeRemainingSuffix = "m remaining"
    override val clearBtn = "Clear"
    override val titlesCountSingular = "title"
    override val titlesCountPlural = "titles"
    override val noTitlesAvailable = "No titles available right now."
    override val noBrandTitlesTemplate = "No titles found for {brand} with this filter."
    override val discoverAvailableLabel = "AVAILABLE"
    override val detailNoServersFound = "No servers returned by active sources. Add a TorBox key, Stremio stream addon, or Jellyfin server in Settings → Sources."
    override val streamInstantTag = "Instant"
    override val streamSubtitlesTag = "Subtitles"
    override val streamQualitiesPrefix = "Qualities:"
    override val streamSeedersSuffix = "seeders"
    override val detailSelectStreamDesc = "Select stream"
    override val detailMarkWatchedShort = "Mark Watched"
    override val homeSimklMoviesToWatch = "Simkl · Movies to Watch"
    override val homeSimklShowsToWatch = "Simkl · Shows to Watch"
    override val homeMySimklWatchlist = "My Simkl Watchlist"
    override val homeSimklWatchlistEmpty = "Your Watchlist is empty — add movies or shows on Simkl and sync to see them here."
    override val homeSimklConnectPrompt = "Connect Simkl to browse the movies and TV shows you want to watch right on Home."
    override val homeSimklSettingsBtn = "Simkl Settings"
    override val homeConnectSimklBtn = "Connect Simkl"
    override val homePrevSlideDesc = "Previous slide"
    override val homeNextSlideDesc = "Next slide"
    override val navReleaseAlertsDesc = "Release Notifications"
    override val navReleaseAlertsTitle = "Simkl Release Alerts"
    override val navMarkAllReadDesc = "Mark all read"
    override val navRefreshReleasesDesc = "Refresh releases"
    override val navTrackDropsTitle = "Track Episode & Movie Drops"
    override val navTrackDropsBody = "Connect your Simkl account to get notified right here whenever a show you watch or a movie on your list releases."
    override val navAllCaughtUpTitle = "All caught up"
    override val navAllCaughtUpBody = "No new or upcoming releases matched your Simkl lists this month."
    override val simklAiredToday = "Aired Today"
    override val simklOutToday = "Out Today"
    override val simklAirsPrefix = "Airs"
    override val simklReleasedPrefix = "Released"
    override val simklReleasesPrefix = "Releases"
    override val simklSyncedLabel = "Simkl Synced"
    override val simklUpNextPrefix = "UP NEXT IN"
    override val simklPlayNextBtn = "Play Next"
    override val simklSessionExpiredTitle = "Simkl session expired — Reconnect"
    override val simklSessionExpiredBody = "Your Simkl access token expired or was revoked. Reconnect your account to restore your Watchlist, Watched history, and Favorites."
    override val simklReconnectBtn = "Reconnect Simkl"
    override val simklSyncingLibrary = "Syncing your Simkl library..."
    override val simklRateLimitedTitle = "Simkl API limit temporarily reached"
    override val simklRateLimitedBody = "Simkl temporarily rate-limited requests for this account. Try syncing again shortly."
    override val simklRetrySyncBtn = "Retry Sync"
    override val libSectionFavMovies = "Favorite Movies"
    override val libSectionFavShows = "Favorite TV Shows"
    override val libSectionFavAnime = "Favorite Anime"
    override val libSectionUpcomingMovies = "Upcoming Movies"
    override val libSectionUpcomingShows = "Upcoming TV Shows"
    override val libSectionUpcomingAnime = "Upcoming Anime"
    override val libSectionUpcomingDocs = "Upcoming Documentaries"
    override val sportsConfigureInAdminBtn = "Configure in Settings → Admin"
    override val sportsNoStreamsReturned = "No live streams returned by the add-on for this match right now."
    override val searchTvOkHint = "OK to search"
    override val searchInputPrompt = "Type a title and press Search..."
    override val searchClearDesc = "Clear search"
    override val searchNoMatchesTemplate = "No matches for \"{q}\"."
    override val searchPlaceholderExtended = "Search movies, shows, TMDB, TorBox, Jellyfin..."
    override val settingsCloseDesc = "Close Settings"
    override val settingsRoleAdmin = "Admin"
    override val settingsRoleMember = "Member"
    override val settingsLastCheckedPrefix = "Last checked:"
    override val settingsAutoUpdatesEnabled = "Automatic updates enabled"
    override val settingsDefaultStreamQuality = "Default Stream Quality"
    override val settingsDefaultStreamQualityDesc = "Choose Auto / Best, 1080p, or 720p for smooth playback on any internet speed."
    override val settingsAutoBestOption = "Auto / Best"
    override val settingsHomeLayoutLandscape = "Portrait Poster"
    override val settingsSimklGeneratePinBtn = "Generate PIN"
    override val settingsSimklGetPinBtn = "Get PIN"
    override val settingsSimklPersonalClientIdHeading = "PERSONAL SIMKL CLIENT ID"
    override val settingsSimklHideGuide = "Hide setup guide"
    override val settingsSimklShowGuide = "How to get a Client ID?"
    override val settingsSimklClientIdPlaceholder = "Paste your 64-character Simkl Client ID"
    override val settingsWatchCompletionTitle = "Watch Completion Prompt"
    override val settingsWatchCompletionDesc = "Ask to mark movies and episodes watched near the end of playback."
    override val settingsPromptThresholdTitle = "Prompt Threshold"
    override val settingsPromptThresholdDesc = "Trigger the completion pill once playback reaches this progress."
    override val settingsAutoPlayNextTitle = "Auto-Play Next Episode"
    override val settingsAutoPlayNextDesc = "Automatically queue the next episode with a countdown near credits."
    override val switchProfileTitle = "Switch Profile"
    override val joinWithInviteBtn = "Join with Invite"
    override val tvModeOverlayHint = "TV MODE · ↑↓←→ Enter Esc · ⌘⇧T"
    override val updateGeneralFallbackNote = "General improvements and stability updates."
    override val updateInstallerLaunchedMsg = "Installer launched. Follow the on-screen prompt to finish."
    override val scrollLeftDesc = "Scroll left"
    override val scrollRightDesc = "Scroll right"
    override val onboardingWelcomeTitle = "Welcome to Andromeda"
    override val onboardingSignUp = "Sign up"
    override val onboardingEntryDescription = "Andromeda is invite-only. New viewers can request an access code."
    override val onboardingCodeDescription = "Enter the one-time access code from your admin."
    override val onboardingNeedCode = "Need a new code?"
    override val onboardingRequestSent = "Request sent. Enter your code here when your admin sends it."
    override val onboardingAdminTitle = "Admin sign-in"
    override val onboardingPartyDescription = "Ask your host for the room code."
    override val onboardingRoomCodeError = "Enter a 6-character room code."
    override val onboardingGuestNameError = "Enter a display name with at least 2 characters."
    override val onboardingPartyJoinError = "Could not join the Watch Party."
    override val onboardingOptionalSimkl = "Connect SIMKL"
    override val onboardingSubtitleAccountRestored = "Account Restored"
    override val onboardingSubtitleSimkl = "Optional Simkl Watch Tracking"
    override val onboardingSubtitleReturning = "Returning Viewer Sign-In"
    override val onboardingSubtitleAdmin = "Administrator Sign-In"
    override val onboardingSubtitlePrivateAccess = "Private Access Activation"
    override val onboardingModeNewViewer = "New Viewer"
    override val onboardingModeReturningViewer = "Returning Viewer"
    override val onboardingRequestNewAccountTitle = "Request an Account & Access Code"
    override val onboardingRestoredProfile = "Account profile restored"
    override val onboardingWelcomeActiveTemplate = "Welcome, {name}! Your account is active."
    override val onboardingStepAccess = "Access"
    override val onboardingStepAvatar = "Avatar"
    override val onboardingStepReady = "Ready"
    override val onboardingStepPreferences = "Preferences"
    override val onboardingStepSimkl = "Simkl"
    override val onboardingProfileSwitcherHeading = "PROFILE SWITCHER"
    override val onboardingInviteOnlyBanner = "Andromeda is invite-only. Please contact your Admin to request your account and a one-time access code."
    override val onboardingNewCodeDesc = "Enter the single-use access code created for you by your Admin. Your username and streaming access will be configured automatically."
    override val onboardingAccessCodeHeading = "ONE-TIME ACCESS CODE"
    override val onboardingServerUrlHeading = "ANDROMEDA CLOUD SERVER URL"
    override val onboardingReturningDesc = "Returning after an update, reset, or setting up a new device? Request a fresh one-time code from your Admin and enter it below — your profile, preferences, watch history, Simkl account, and streaming access will be restored automatically."
    override val onboardingReturningCodeHeading = "NEW ONE-TIME ACCESS CODE FROM ADMIN"
    override val onboardingAdminDesc = "Sign in with your Andromeda Cloud URL and Admin passcode to create accounts, manage one-time invite codes, and sync your streaming vault."
    override val onboardingAdminPasscodeHeading = "ADMIN PASSCODE"
    override val onboardingAdminPasscodePlaceholder = "Enter your Admin passcode"
    override val onboardingActivatingBtn = "Activating..."
    override val onboardingActivateAccountBtn = "Activate Account"
    override val onboardingRestoringBtn = "Restoring..."
    override val onboardingRestoreAccountBtn = "Restore My Account"
    override val onboardingSignInAsAdminBtn = "Sign In as Admin"
    override val onboardingHideRequestBtn = "Hide Request"
    override val onboardingRequestCodeBtn = "Request Code"
    override val onboardingUsePhoneBtn = "Use Phone"
    override val onboardingHideServerBtn = "Hide Server"
    override val onboardingServerUrlBtn = "Server URL"
    override val onboardingRequestModalTitle = "Request a New Code from Admin"
    override val onboardingRequestModalDesc = "Enter your real name so your Admin knows it's you. Once approved, your Admin will text you your one-time access code."
    override val onboardingRequestNamePlaceholder = "Your real name (e.g. Alex Tremblay)"
    override val onboardingRequestNotePlaceholder = "Optional note (e.g. Just updated my Chromecast)"
    override val onboardingSendingBtn = "Sending..."
    override val onboardingSendRequestBtn = "Send Request to Admin"
    override val onboardingWelcomeBackTemplate = "Welcome back, {name}!"
    override val onboardingRestoredSubtitle = "Your account has been fully restored from Andromeda Cloud."
    override val onboardingRestoredStreaming = "Streaming access automatically activated"
    override val onboardingRestoredPlayback = "Playback & subtitle preferences restored"
    override val onboardingRestoredHistoryTemplate = "Watch history restored ({count} saved titles)"
    override val onboardingRestoredSimklTemplate = "Simkl account reconnected automatically ({user})"
    override val onboardingStartWatchingBtn = "Start Watching"
    override val onboardingWelcomeReadyTemplate = "Welcome, {name}! Instant streaming is ready."
    override val onboardingSimklDesc = "Connect your personal Simkl account to sync your watchlist, track watched episodes, and get release alerts — your setup will be backed up automatically so you never have to reconfigure it again."
    override val onboardingSimklConnectedTemplate = "Simkl connected as {user} (saved to cloud)"
    override val onboardingSimklMemberFallback = "Simkl Member"
    override val onboardingPhoneSignInTitle = "Sign In from Your Phone"
    override val onboardingPhoneSignInBody = "Open this address in any browser on the same Wi-Fi to enter your one-time access code from your Admin:"
    override val onboardingStartingServer = "Starting local server..."
    override val onboardingModeNew = "I have a Code"
    override val onboardingModeReturning = "Returning User"
    override val onboardingModeAdmin = "Admin"
    override val sourcesTitle = "Media Sources"
    override val sourcesSubtitle = "Modular connections for TorBox Cloud, Stremio addons, and Jellyfin servers."
    override val sourcesPhoneSetupBtn = "Phone Setup"
    override val sourcesConnectedHeading = "CONNECTED LIBRARIES"
    override val sourcesAddConnectionHeading = "ADD CONNECTION"
    override val sourcesTorboxTitle = "TorBox Streaming"
    override val sourcesTorboxDesc = "Enter your TorBox API key from torbox.app/settings to enable instant 4K and HD streaming across the catalog."
    override val sourcesTorboxNamePlaceholder = "Display Name (e.g. TorBox Cloud)"
    override val sourcesVerifyTorboxBtn = "Verify & Connect TorBox"
    override val sourcesStremioTitle = "Stremio-Compatible Addon"
    override val sourcesStremioDesc = "Add any Stremio catalog or stream addon manifest URL (Comet, AIOStreams, MediaFusion)."
    override val sourcesStremioUrlPlaceholder = "Manifest URL (https://.../manifest.json)"
    override val sourcesStremioNamePlaceholder = "Display Name (optional — auto-detected)"
    override val sourcesAddStremioBtn = "Add Stremio Addon"
    override val sourcesJellyfinTitle = "Jellyfin Media Server"
    override val sourcesJellyfinUrlPlaceholder = "Server URL (e.g. http://192.168.0.50:8096)"
    override val sourcesJellyfinNamePlaceholder = "Server Name"
    override val sourcesUsernamePlaceholder = "Username"
    override val sourcesPasswordPlaceholder = "Password"
    override val sourcesConnectJellyfinBtn = "Sign In & Connect Jellyfin"
    override val sourcesQuickSetupTitle = "Quick Setup from Phone or Mac"
    override val sourcesQuickSetupDesc = "Open this URL in any browser on the same Wi-Fi to paste your TorBox API key, Stremio addon URLs, Jellyfin credentials, or Simkl Client ID:"
    override val okToTypeHint = "OK to type"
    override val playerUnableToPlayServer = "Unable to Play Server"
    override val playerSwitchServer = "Switch Server"
    override val playerBackToDetails = "Back to Details"
    override val playerUnavailable = "Player Unavailable"
    override val playerTrailerUnavailable = "Embedded Trailer Player Unavailable"
    override val playerVideoPlaybackError = "Video Playback Error"
    override val playerBuffering = "Buffering..."
    override val playerPlay = "Play"
    override val playerPause = "Pause"
    override val playerBack10s = "Back 10s"
    override val playerForward10s = "Forward 10s"
    override val playerSubtitles = "Subtitles"
    override val playerSubtitlesAndStyle = "Subtitles & Style"
    override val playerSubtitlesEnFr = "Subtitles (EN / FR)"
    override val playerAudio = "Audio"
    override val playerAudioTracks = "Audio Tracks"
    override val playerAudioTracksEnFr = "Audio Tracks (EN / FR)"
    override val playerSpeed = "Speed"
    override val playerPlaybackSpeed = "Playback Speed"
    override val playerQuality = "Quality"
    override val playerServers = "Servers"
    override val playerSources = "Sources"
    override val playerServersAndSources = "Servers / Sources"
    override val playerEpisodes = "Episodes"
    override val playerExit = "Exit"
    override val playerOff = "Off"
    override val playerDefault = "Default"
    override val playerNoSubtitlesAvailable = "No English or French subtitles available"
    override val playerCaptionStyleHeading = "CAPTION STYLE"
    override val playerSubtitleSizeHeading = "SUBTITLE SIZE"
    override val playerOnlineSubtitlesHeading = "ONLINE SUBTITLES"
    override val playerEmbeddedTag = "Embedded"
    override val playerSizeLabel = "Size"
    override val playerColorLabel = "Color"
    override val playerBackgroundLabel = "Background"
    override val playerBgNone = "None"
    override val playerBgSoft = "Soft"
    override val playerBgDark = "Dark"
    override val playerEdgeAndPosition = "Edge & Position"
    override val playerEdgeOutline = "Outline"
    override val playerEdgeShadow = "Shadow"
    override val playerEdgeNone = "No Edge"
    override val playerBottomLow = "Bottom: Low"
    override val playerBottomRaised = "Bottom: Raised"
    override val playerDefaultAudioOnly = "Default audio track only."
    override val playerNoAudioDetected = "No audio tracks detected yet."
    override val playerSpeedNormal = "1.0× Normal"
    override val playerAutoTestNextServer = "⚡ Auto-Test Next Server"
    override val playerNextEpisodePrefix = "Next:"
    override val playerNextEpisodeCountdownTemplate = "Next episode in {s}s"
    override val playerPlayNowBtn = "Play Now"
    override val playerLoadingQualityTemplate = "Loading {q} stream..."
    override val settingsFeedback = "Feedback"
    override val feedbackTitle = "Feedback & Report a Problem"
    override val feedbackSubtitle = "Report playback bugs, Live Sports issues, or share feature ideas directly with the Andromeda team."
    override val feedbackCategoryLabel = "Category"
    override val feedbackCatBug = "Bug / Crash"
    override val feedbackCatPlayback = "Playback / Stream"
    override val feedbackCatLiveSports = "Live Sports"
    override val feedbackCatFeature = "Feature Idea"
    override val feedbackCatOther = "Other"
    override val feedbackQuickPickLabel = "Quick-Pick Issue"
    override val feedbackQuickStreamWontLoad = "Stream won't load"
    override val feedbackQuickAppLagging = "App lagging"
    override val feedbackQuickAudioSubtitles = "Audio / Subtitles issue"
    override val feedbackQuickLiveSportsDown = "Live Sports channel down"
    override val feedbackQuickRemoteIssue = "Remote / D-pad issue"
    override val feedbackSubjectLabel = "Short Title (Optional)"
    override val feedbackSubjectPlaceholder = "e.g. 4K stream freezes after 2 minutes"
    override val feedbackMessageLabel = "Describe the problem or idea"
    override val feedbackMessagePlaceholder = "Tell us what happened, which movie/show or channel, and any helpful details..."
    override val feedbackDiagnosticsNote = "Includes app version & device type"
    override val feedbackSubmitBtn = "Send Report"
    override val feedbackSubmittingBtn = "Sending..."
    override val feedbackSuccessMsg = "Thank you! Your report has been sent."
    override val feedbackErrorEmptyMsg = "Please describe the problem or feedback."
    override val feedbackRateLimitedMsg = "You've sent several reports recently. Please wait a few minutes before sending another."
    override val adminSubtabOverview = "Overview"
    override val adminSubtabUsers = "Users & Permissions"
    override val adminSubtabAnnouncements = "Announcements"
    override val adminSubtabFeedback = "Feedback & Reports"
    override val settingsProfile = "Profile"
    override val settingsAppearance = "Appearance"
    override val settingsTabFeedback = "Report Issue / Feedback"
    override val profileChangeUsernameTitle = "Change Username"
    override val profileChangeUsernameHint = "3–24 characters (letters, numbers, _ or .). Regular accounts can change username once every 14 days."
    override val profileUsernamePlaceholder = "New username"
    override val profileUsernameSaveBtn = "Save Username"
    override val profileUsernameReady = "Available to change now"
    override val appearanceAccentTitle = "Accent Color"
    override val appearanceAccentDesc = "Personalize buttons, active navigation pills, focus rings, toggles, and progress bars on pure black."
    override val appearanceCustomColorLabel = "Custom Color"
    override val appearanceHueLabel = "Hue"
    override val appearanceSaturationLabel = "Saturation"
    override val appearanceBrightnessLabel = "Brightness"
    override val appearanceHexLabel = "Hex"
    override val appearancePreviewLabel = "Preview"
    override val appearanceResetDefaultBtn = "Reset to Default"
    override val appearanceQuickSwatchesLabel = "QUICK SWATCHES"
    override val appearanceSaveSwatchBtn = "Save Swatch"
    override val appearanceSwatchNamePlaceholder = "Name this color"
    override val appearanceReplaceSwatchLabel = "Replace a quick swatch"
    override val appearanceRevertSwatchBtn = "Revert"
    override val appearanceRevertAllSwatchesBtn = "Revert All"
    override val appearanceHomeLayoutTitle = "Home Page Layout"
    override val generalNotificationsTitle = "Notifications"
    override val generalNotificationsDesc = "Silent dot-only alerts for new episodes, film releases, Watch Parties, daily fun picks, and Admin messages. Automatically paused while watching."
    override val generalOpenNotificationsBtn = "Open Inbox"
    override val adminOverviewTotalUsers = "Total Users"
    override val adminOverviewActiveUsers = "Active Accounts"
    override val adminOverviewWatchPartyHosts = "Watch Party Hosts"
    override val adminOverviewOpenReports = "Open Reports"
    override val adminRenameBtn = "Rename"
    override val adminRenamePlaceholder = "New username (3-24 chars)"
    override val adminCanHostWatchParty = "Can Host Watch Party"
    override val adminAnnouncementsTitle = "Broadcast to All Users"
    override val adminAnnouncementsSubtitle = "Messages sent here appear in every user's Notification Center under 'From Admin'."
    override val adminAnnouncementTitlePlaceholder = "Announcement title (e.g. Server Maintenance, New Feature)"
    override val adminAnnouncementMessagePlaceholder = "Write your message for friends and family..."
    override val adminAnnouncementSendBtn = "Send Notification"
    override val adminAnnouncementsEmpty = "No active announcements yet."
    override val adminHiddenTitlesTitle = "Hidden Catalog Titles"
    override val adminHiddenTitlesSubtitle = "Hide unwanted or unreleased movies and shows across all users instantly without an app update."
    override val adminHiddenTitlePlaceholder = "Exact title to hide (e.g. Helldivers)"
    override val adminHiddenTmdbPlaceholder = "Optional TMDB or IMDb ID (e.g. 1707175 or tt1234567)"
    override val adminHiddenAddBtn = "Hide Title"
    override val adminHiddenTitlesEmpty = "No custom hidden titles yet."
    override val loginTabSignIn = "Sign In"
    override val loginTabJoinWatchParty = "Join a Watch Party"
    override val wpGuestBadge = "One-time guest access • No account needed"
    override val wpRoomCodeLabel = "6-Character Room Code"
    override val wpRoomCodePlaceholder = "e.g. DUNE42"
    override val wpGuestNameLabel = "Guest Display Name"
    override val wpGuestNamePlaceholder = "e.g. Alex"
    override val wpJoinBtn = "Join Watch Party"
    override val wpJoiningBtn = "Joining..."
    override val wpWatchTogetherBtn = "Watch Together"
    override val wpStartModalTitle = "Start a Watch Party"
    override val wpStartModalDesc = "Open a waiting room first so you can share the 6-character code and chat with friends before starting."
    override val wpAllowGuestControlsLabel = "Allow guests to pause / seek"
    override val wpAllowAccountMembersLabel = "Notify & allow Andromeda friends to join"
    override val wpStartPartyBtn = "Start Watch Party"
    override val wpStartingPartyBtn = "Starting..."
    override val wpCreateLobbyBtn = "Create Waiting Room"
    override val wpCreatingLobbyBtn = "Creating Room..."
    override val wpLobbyBadge = "Waiting Room"
    override val wpCopyLink = "Copy invite link"
    override val wpHostSubtitles = "The host chooses subtitles for everyone."
    override val wpLobbyShareHint = "Enter this code at frvnch.github.io/andromeda/watch/ or in the app. No account needed."
    override val wpLobbyStartMovieBtn = "Start Movie"
    override val wpLobbyStartEpisodeBtn = "Start Episode"
    override val wpLobbyWaitingForHostFmt = "Waiting for %s to start the show..."
    override val wpLobbyChatTitle = "Waiting Room Chat"
    override val wpLobbyChatEmpty = "Say hello while everyone joins!"
    override val wpLobbyChatPlaceholder = "Write a message..."
    override val wpLobbySendBtn = "Send"
    override val wpLobbyJoinedFmt = "%s joined the waiting room"
    override val wpLobbyHostTag = "Host"
    override val wpLobbyGuestTag = "Guest"
    override val wpLobbyConnected = "Live"
    override val wpLobbyConnecting = "Connecting..."
    override val wpEndPartyBtn = "End Watch Party"
    override val wpLeavePartyBtn = "Leave Party"
    override val wpWaitingForBufferFmt = "Waiting for %s to buffer..."
    override val wpGuestControlsHint = "Playback synced to host"
    override val wpRoomPrefix = "Room:"
    override val wpCopyCodeBtn = "Copy Code"
    override val wpCopiedFeedback = "Copied!"
    override val wpDrawerTitle = "Watch Party"
    override val wpParticipantsLabel = "Participants"
    override val adminFeedbackTitle = "Feedback & Reports"
    override val adminFeedbackSubtitle = "Review incoming bug reports and feature suggestions from Android TV, macOS, and Windows."
    override val adminFeedbackFilterAll = "All"
    override val adminFeedbackFilterUnread = "Unread"
    override val adminFeedbackFilterOpen = "Open"
    override val adminFeedbackFilterInProgress = "In Progress"
    override val adminFeedbackFilterResolved = "Resolved"
    override val adminFeedbackEmpty = "No reports match this filter."
    override val adminFeedbackMarkRead = "Mark as Read"
    override val adminFeedbackMarkUnread = "Mark Unread"
    override val adminFeedbackStatusOpen = "Open"
    override val adminFeedbackStatusInProgress = "In Progress"
    override val adminFeedbackStatusResolved = "Resolved"
    override val adminFeedbackNotePlaceholder = "Add optional internal admin note..."
    override val adminFeedbackSaveNoteBtn = "Save Note"
    override val adminFeedbackDeleteBtn = "Delete"
    override val adminFeedbackConfirmDeleteBtn = "Confirm Delete"
    override val adminFeedbackToastTitleTemplate = "New problem report from {user} • {platform}"
    override val adminFeedbackToastViewBtn = "View"
    override val adminFeedbackToastDismissBtn = "Dismiss"
    override val homeCustomizeBtn = "Customize Home"
    override val homeCustomizeTitle = "Customize Home"
    override val homeCustomizeSubtitle = "Reorder, hide, or add custom auto-updating rows to your Home screen."
    override val homeAddCustomRowBtn = "Add Custom Row"
    override val homeRestoreDefaultsBtn = "Restore Defaults"
    override val homeRowHideBtn = "Hide"
    override val homeRowShowBtn = "Show"
    override val homeRowRemoveBtn = "Remove"
    override val homeRowHiddenBadge = "Hidden"
    override val homeRowCustomBadge = "Custom Row"
    override val homeCustomRowTitleLabel = "Row Title"
    override val homeCustomRowTitlePlaceholder = "e.g. Sci-Fi on Netflix"
    override val homeCustomRowMediaTypeLabel = "Media Type"
    override val homeCustomRowBoth = "Both"
    override val homeCustomRowFilterLabel = "Genre"
    override val homeCustomRowProviderLabel = "Streaming Service"
    override val homeCustomRowMoodLabel = "Mood / Decade"
    override val homeCustomRowSortLabel = "Sort Order"
    override val homeCustomRowSaveBtn = "Add Row"
    override val homeCustomRowCancelBtn = "Cancel"
    override val homeCustomRowAny = "Any"
    override val homeBecauseYouWatchedPrefix = "Because You Watched"
    override val discoverStreamingServicesLabel = "STREAMING SERVICES"
    override val discoverAllServices = "All Services"
    override val discoverMoodUnder95 = "Under 95 mins"
    override val discoverMoodAcclaimed = "8.0+ Acclaimed"
    override val discoverMoodHiddenGems = "Hidden Gems"
    override val discoverDecadeLabel = "Decade"
    override val discoverAllDecades = "Any Era"
    override val discoverUnwatchedOnly = "Unwatched Only"
    override val sortShortestRuntime = "Shortest Runtime"
    override val settingsHomeLayoutPortrait = "Portrait Poster"
    override val settingsHomeLayoutContinueWatching = "Continue Watching"
    override val discoverPillGenre = "Genre"
    override val discoverPillYear = "Year"
    override val discoverPillService = "Service"
    override val discoverPillCountry = "Country"
    override val discoverPillLanguage = "Language"
    override val discoverPillRating = "Rating"
    override val discoverAnyGenre = "Any genre"
    override val discoverAnyYear = "Any year"
    override val discoverBefore1970 = "Before 1970"
    override val discoverAnyService = "Any service"
    override val discoverAnyCountry = "Any country"
    override val discoverAnyLanguage = "Any language"
    override val discoverAnyRating = "Any rating"
    override val discoverAllDecadePrefix = "All"
    override val detailTabMoreLikeThis = "More like this"
    override val detailTabCast = "Cast"
    override val detailCollectionFilmPrefix = "Film"
    override val detailCollectionYouAreHere = "You're here"
    override val personTabKnownFor = "Known for"
    override val personTabMovies = "Movies"
    override val personTabSeries = "Series"
    override val personBioMore = "More"
    override val personBioLess = "Less"
    override val personNoCredits = "No filmography credits found."
    override val notifCenterTitle = "Notifications"
    override val notifFilterAll = "All"
    override val notifCatNewEpisodes = "New Episodes"
    override val notifCatNewFilms = "New Film Releases"
    override val notifCatWatchParty = "Watch Party"
    override val notifCatAdmin = "From Admin"
    override val notifEmptyAll = "You're all caught up! New episodes, film releases, Watch Party invites, and admin updates will appear here."
    override val notifSettingsTitle = "Notifications"
    override val notifSettingsDesc = "Choose how often Andromeda notifies you and which alert categories are active. Alerts pause automatically during playback."
    override val notifFreqLabel = "Alert Frequency"
    override val notifFreqInstant = "Instant"
    override val notifFreqFrequent = "Frequent"
    override val notifFreqDaily = "Daily"
    override val notifFreqQuiet = "Quiet"
    override val notifCategoriesLabel = "Alert Categories"
    override val playerSkipIntro = "Skip Intro"
    override val playerSkipRecap = "Skip Recap"
    override val playerShortcutSpace = "Space"
    override val playerCancelBtn = "Cancel"
    override val playerOneLineSubtitles = "One-Line Subtitles"
    override val playerOneLineSubtitlesDesc = "Flatten stacked two-line subtitles into a single clean horizontal line."
    override val playerSubtitleDelayHeading = "SUBTITLE DELAY"
    override val playerSearchExternalSubsBtn = "Search External Subtitles"
    override val playerSearchingSubsLabel = "Searching subtitles…"
    override val playerNoExternalSubsFound = "No extra external subtitles found"
    override val playerPipBtn = "Picture-in-Picture"
    override val playerPipExitBtn = "Exit PiP"
    override val playerXRayCastTitle = "CAST"
    override val settingsPauseCastStripTv = "Pause Cast Strip (X-Ray)"
    override val settingsPauseCastStripTvDesc = "Show top-billed cast thumbnails when paused on Android TV / Chromecast."
}

val FrenchStrings: AppStrings = object : AppStrings {
    override val isFrench = true
    override val navHome = "Accueil"
    override val navDiscover = "Découvrir"
    override val navMovies = "Films"
    override val navTvSeries = "Séries TV"
    override val navAnime = "Anime"
    override val navDocumentary = "Documentaires"
    override val navLiveCreators = "LIVE"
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
    override val badgeNewEpisode = "NOUVEL ÉPISODE"
    override val badgeWatching = "EN COURS"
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
    override val sportsChooseProvider = "Choisir le fournisseur"
    override val sportsProviderBackupHintTemplate = "Bascule auto vers {backup} si indisponible"
    override val sportsProviderOnlySourceHint = "Recherche des serveurs anglais et français"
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
    override val statMovieWatched = "film visionné"
    override val statMoviesWatched = "films visionnés"
    override val statEpisodeWatched = "épisode visionné"
    override val statEpisodesWatched = "épisodes visionnés"
    override val statHourWatched = "heure visionnée"
    override val statHoursWatched = "heures visionnées"
    override val filterWatchlist = "À voir"
    override val filterWatched = "Vus"
    override val filterFavorites = "Favoris"
    override val filterUpcoming = "À venir"
    override val filterLists = "Listes"
    override val filterAnime = "Anime"
    override val filterDocumentaries = "Documentaires"
    override val addSimklListBtn = "Ajouter une liste Simkl"
    override val createListBtn = "Créer une liste"
    override val importSimklListBtn = "Importer une liste"
    override val createListDialogTitle = "Créer une liste Simkl"
    override val createListNameLabel = "Nom de la liste"
    override val createListNamePlaceholder = "ex. Films de science-fiction"
    override val createListDescLabel = "Description (optionnelle)"
    override val createListDescPlaceholder = "Que contient cette liste ?"
    override val createListPrivacyLabel = "Confidentialité"
    override val privacyPublic = "Publique"
    override val privacyUnlisted = "Non répertoriée"
    override val privacyPrivate = "Privée"
    override val createListSubmitBtn = "Créer"
    override val addToListBtn = "Ajouter à une liste"
    override val addToListModalTitle = "Ajouter à une liste"
    override val addToListEmptyHint = "Aucune liste pour l'instant. Créez votre première liste Simkl ci-dessous."
    override val addToListNewBtn = "Nouvelle liste"
    override val listToastCreated = "Liste créée"
    override val listToastAddedFmt = "Ajouté à « %s »"
    override val listToastRemovedFmt = "Retiré de « %s »"
    override val listConnectSimklHint = "Connectez Simkl dans Paramètres → Bibliothèque pour synchroniser vos listes"
    override val addSimklListTitle = "Ajouter une liste Simkl"
    override val addSimklListSubtitle = "Collez l'URL d'une liste Simkl publique/partagée ou son identifiant numérique pour l'ajouter à votre Bibliothèque."
    override val addSimklListPlaceholder = "https://simkl.com/12345/list/67890/... ou ID"
    override val addingSimklListBtn = "Ajout..."
    override val hideListAction = "Masquer la liste"
    override val unhideListAction = "Afficher la liste"
    override val openListAction = "Ouvrir la liste"
    override val removeListAction = "Supprimer la liste"
    override val listsEmptyTitle = "Aucune liste pour l'instant"
    override val listsEmptyBody = "Connectez Simkl pour synchroniser vos listes personnalisées, ou ajoutez une liste Simkl par URL ou ID."
    override val listHiddenBadge = "Masquée"
    override val listTitlesCountSingular = "titre"
    override val listTitlesCountPlural = "titres"
    override val hiddenListsChipTemplate = "Masquées ({n})"
    override val settingsSimklListsTitle = "Listes Simkl"
    override val settingsSimklListsDesc = "Ajoutez n'importe quelle liste Simkl par URL ou ID, masquez ou réaffichez des listes, ou supprimez les listes ajoutées."
    override val settingsSimklListsEmpty = "Aucune liste Simkl synchronisée ou ajoutée pour l'instant."
    override val watchlistToastAdded = "Ajouté à la liste à voir"
    override val watchlistToastRemoved = "Retiré de la liste à voir"
    override val detailWatchlistBtn = "À voir"
    override val detailInWatchlistBtn = "Dans À voir"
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
    override val settingsLibrary = "Bibliothèque"
    override val settingsLibrarySubtitle = "Connectez votre compte Simkl et gérez les listes Simkl personnalisées ou masquées de la Bibliothèque."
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
    override val settingsShowQuebecFilterLabel = "Afficher les filtres Québec (Films & Télé)"
    override val settingsShowQuebecFilterDesc = "Afficher les filtres Québécois (Films) et Télé Québécoise (Séries TV) dans Découvrir."
    override val settingsHidePre1995Label = "Masquer les films et séries avant 1995"
    override val settingsHidePre1995Desc = "Masque les films et séries sortis avant 1995 sur l'Accueil, Découvrir et les recommandations. La recherche n'est pas affectée."
    override val settingsHideIpLabel = "Masquer mon IP"
    override val settingsHideIpDesc = "TorBox et ses flux vidéo exigent le relais. Si une recherche échoue, Torrentio ou Comet peut voir votre IP lors d’un nouvel essai direct."
    override val ipProtectionFallbackNotice = "Protection IP indisponible — connexion directe bloquée"
    override val directAddonIpNotice = "IP publique"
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
    override val updateNowShortBtn = "Mettre à jour"
    override val updateLaterBtn = "Plus tard"
    override val updateAvailableTitle = "Nouvelle mise à jour disponible"
    override val updateAvailableReadyBody = "Andromeda v{v} est prête à être installée. Vous découvrirez les nouveautés dès le premier lancement après la mise à jour."
    override val updateOptInEnableBtn = "Activer"
    override val updateOptInKeepHiddenBtn = "Garder masqué"
    override val updateOptInKeepOffBtn = "Désactiver"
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
    override val discoverQuebecFilms = "Québécois"
    override val discoverQuebecTv = "Télé Québécoise"
    override val quickActionsMarkWatched = "Marquer comme vu"
    override val quickActionsMarkUnwatched = "Marquer comme non vu"
    override val quickActionsAddWatchlist = "Ajouter à la liste"
    override val quickActionsRemoveWatchlist = "Retirer de la liste"
    override val quickActionsAddFavorites = "Ajouter aux favoris"
    override val quickActionsRemoveFavorites = "Retirer des favoris"
    override val quickActionsRewatch = "Revoir"
    override val quickActionsRemoveCurrentlyWatching = "Retirer de Reprendre la lecture"
    override val quickActionsViewDetails = "Voir les détails"
    override val quickActionsSimklConnectHint = "Connectez Simkl dans les paramètres pour synchroniser"
    override val quickActionsBackHint = "Appuyez sur Retour pour fermer"
    override val rewatchBtn = "Revoir"
    override val rewatchBadge = "REVISIONNAGE"
    override val rewatchStartLabel = "Recommencer au début"
    override val playerLiveBadge = "DIRECT"
    override val playerBackToLive = "Retour au direct"
    override val episodeRatingsActionBtn = "Notes"
    override val episodeRatingsTitle = "Notes par épisode"
    override val ratingTierAwesome = "Exceptionnel"
    override val ratingTierGreat = "Très bon"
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
    override val closeBtn = "Fermer"
    override val resumeBtn = "Reprendre"
    override val seasonLabel = "Saison"
    override val seasonSpecialsLabel = "Épisodes spéciaux"
    override val episodeLabel = "Épisode"
    override val episodesTitle = "Épisodes"
    override val serversBtn = "Serveurs"
    override val watchTrailerBtn = "Bande-annonce"
    override val checkServersBtn = "Serveurs"
    override val episodeNotReleasedToast = "Cet épisode n'est pas encore sorti"
    override val mediaTypeMovie = "Film"
    override val mediaTypeTvShow = "Série TV"
    override val badgeUnreleased = "NON SORTI"
    override val badgeWatched = "Vu"
    override val badgeWatchedUpper = "VU"
    override val badgeOutUpper = "SORTI"
    override val badgeSoonUpper = "BIENTÔT"
    override val comingSoonLabel = "Bientôt"
    override val comingSoonUpper = "BIENTÔT"
    override val notYetReleasedLabel = "Bientôt disponible"
    override val outOnPrefix = "Sorti le"
    override val directedByPrefix = "Réalisé par"
    override val starringPrefix = "Avec"
    override val timeRemainingShortSuffix = " min"
    override val timeRemainingSuffix = " min restantes"
    override val clearBtn = "Effacer"
    override val titlesCountSingular = "titre"
    override val titlesCountPlural = "titres"
    override val noTitlesAvailable = "Aucun titre disponible pour le moment."
    override val noBrandTitlesTemplate = "Aucun titre trouvé pour {brand} avec ce filtre."
    override val discoverAvailableLabel = "DISPONIBLES"
    override val detailNoServersFound = "Aucun serveur retourné par vos sources actives. Ajoutez une clé TorBox, un module Stremio ou un serveur Jellyfin dans Paramètres."
    override val streamInstantTag = "Instantané"
    override val streamSubtitlesTag = "Sous-titres"
    override val streamQualitiesPrefix = "Qualités :"
    override val streamSeedersSuffix = "sources"
    override val detailSelectStreamDesc = "Choisir un flux"
    override val detailMarkWatchedShort = "Marquer vu"
    override val homeSimklMoviesToWatch = "Simkl · Films à voir"
    override val homeSimklShowsToWatch = "Simkl · Séries à voir"
    override val homeMySimklWatchlist = "Ma liste Simkl"
    override val homeSimklWatchlistEmpty = "Votre liste À voir est vide — ajoutez des films ou séries sur Simkl et synchronisez pour les voir ici."
    override val homeSimklConnectPrompt = "Connectez Simkl pour retrouver vos films et séries à voir directement sur l'accueil."
    override val homeSimklSettingsBtn = "Paramètres Simkl"
    override val homeConnectSimklBtn = "Connecter Simkl"
    override val homePrevSlideDesc = "Diapositive précédente"
    override val homeNextSlideDesc = "Diapositive suivante"
    override val navReleaseAlertsDesc = "Alertes de sorties"
    override val navReleaseAlertsTitle = "Alertes de sorties Simkl"
    override val navMarkAllReadDesc = "Tout marquer comme lu"
    override val navRefreshReleasesDesc = "Actualiser les sorties"
    override val navTrackDropsTitle = "Suivez les sorties d'épisodes et de films"
    override val navTrackDropsBody = "Connectez votre compte Simkl pour être averti ici dès qu'une série suivie ou un film de votre liste sort."
    override val navAllCaughtUpTitle = "Tout est à jour"
    override val navAllCaughtUpBody = "Aucune sortie récente ou à venir ne correspond à vos listes Simkl ce mois-ci."
    override val simklAiredToday = "Diffusé aujourd'hui"
    override val simklOutToday = "Sorti aujourd'hui"
    override val simklAirsPrefix = "Diffusion le"
    override val simklReleasedPrefix = "Sorti le"
    override val simklReleasesPrefix = "Sortie le"
    override val simklSyncedLabel = "Synchronisé Simkl"
    override val simklUpNextPrefix = "SUIVANT DANS"
    override val simklPlayNextBtn = "Épisode suivant"
    override val simklSessionExpiredTitle = "Session Simkl expirée — Reconnectez-vous"
    override val simklSessionExpiredBody = "Votre jeton d'accès Simkl a expiré ou a été révoqué. Reconnectez votre compte pour restaurer votre liste, votre historique et vos favoris."
    override val simklReconnectBtn = "Reconnecter Simkl"
    override val simklSyncingLibrary = "Synchronisation de votre bibliothèque Simkl..."
    override val simklRateLimitedTitle = "Limite de l'API Simkl atteinte"
    override val simklRateLimitedBody = "Simkl limite temporairement les requêtes pour ce compte. Réessayez de synchroniser dans un instant."
    override val simklRetrySyncBtn = "Réessayer la sync"
    override val libSectionFavMovies = "Films favoris"
    override val libSectionFavShows = "Séries favorites"
    override val libSectionFavAnime = "Anime favoris"
    override val libSectionUpcomingMovies = "Films à venir"
    override val libSectionUpcomingShows = "Séries TV à venir"
    override val libSectionUpcomingAnime = "Anime à venir"
    override val libSectionUpcomingDocs = "Documentaires à venir"
    override val sportsConfigureInAdminBtn = "Configurer dans Paramètres → Admin"
    override val sportsNoStreamsReturned = "Aucun flux en direct retourné par le module pour ce match."
    override val searchTvOkHint = "OK pour chercher"
    override val searchInputPrompt = "Tapez un titre et appuyez sur Rechercher..."
    override val searchClearDesc = "Effacer la recherche"
    override val searchNoMatchesTemplate = "Aucun résultat pour « {q} »."
    override val searchPlaceholderExtended = "Rechercher films, séries, TMDB, TorBox, Jellyfin..."
    override val settingsCloseDesc = "Fermer les paramètres"
    override val settingsRoleAdmin = "Admin"
    override val settingsRoleMember = "Membre"
    override val settingsLastCheckedPrefix = "Dernière vérification :"
    override val settingsAutoUpdatesEnabled = "Mises à jour automatiques activées"
    override val settingsDefaultStreamQuality = "Qualité de flux par défaut"
    override val settingsDefaultStreamQualityDesc = "Choisissez Auto / Meilleure, 1080p ou 720p pour une lecture fluide selon votre connexion."
    override val settingsAutoBestOption = "Auto / Meilleure"
    override val settingsHomeLayoutLandscape = "Affiche portrait"
    override val settingsSimklGeneratePinBtn = "Générer un PIN"
    override val settingsSimklGetPinBtn = "Obtenir un PIN"
    override val settingsSimklPersonalClientIdHeading = "CLIENT ID SIMKL PERSONNEL"
    override val settingsSimklHideGuide = "Masquer le guide"
    override val settingsSimklShowGuide = "Comment obtenir un Client ID ?"
    override val settingsSimklClientIdPlaceholder = "Collez votre Client ID Simkl (64 caractères)"
    override val settingsWatchCompletionTitle = "Invitation de fin de visionnage"
    override val settingsWatchCompletionDesc = "Proposer de marquer films et épisodes comme vus vers la fin de la lecture."
    override val settingsPromptThresholdTitle = "Seuil de déclenchement"
    override val settingsPromptThresholdDesc = "Afficher la pastille de fin lorsque la lecture atteint ce pourcentage."
    override val settingsAutoPlayNextTitle = "Lecture auto de l'épisode suivant"
    override val settingsAutoPlayNextDesc = "Lancer automatiquement l'épisode suivant avec un compte à rebours près du générique."
    override val switchProfileTitle = "Changer de profil"
    override val joinWithInviteBtn = "Rejoindre avec un code"
    override val tvModeOverlayHint = "MODE TV · ↑↓←→ Entrée Échap · ⌘⇧T"
    override val updateGeneralFallbackNote = "Améliorations générales et correctifs de stabilité."
    override val updateInstallerLaunchedMsg = "Programme d'installation ouvert. Suivez les étapes à l'écran."
    override val scrollLeftDesc = "Défiler à gauche"
    override val scrollRightDesc = "Défiler à droite"
    override val onboardingWelcomeTitle = "Bienvenue sur Andromeda"
    override val onboardingSignUp = "Créer un compte"
    override val onboardingEntryDescription = "Andromeda est accessible sur invitation. Demandez un code d’accès pour créer un compte."
    override val onboardingCodeDescription = "Saisissez le code d’accès unique fourni par votre administrateur."
    override val onboardingNeedCode = "Besoin d’un nouveau code ?"
    override val onboardingRequestSent = "Demande envoyée. Saisissez votre code ici lorsque votre administrateur vous le transmet."
    override val onboardingAdminTitle = "Connexion administrateur"
    override val onboardingPartyDescription = "Demandez le code de la salle à l’hôte."
    override val onboardingRoomCodeError = "Saisissez un code de salle de 6 caractères."
    override val onboardingGuestNameError = "Saisissez un nom d’au moins 2 caractères."
    override val onboardingPartyJoinError = "Impossible de rejoindre la soirée cinéma."
    override val onboardingOptionalSimkl = "Connecter SIMKL"
    override val onboardingSubtitleAccountRestored = "Compte restauré"
    override val onboardingSubtitleSimkl = "Suivi Simkl (facultatif)"
    override val onboardingSubtitleReturning = "Connexion membre existant"
    override val onboardingSubtitleAdmin = "Connexion administrateur"
    override val onboardingSubtitlePrivateAccess = "Activation d'accès privé"
    override val onboardingModeNewViewer = "Nouveau membre"
    override val onboardingModeReturningViewer = "Membre existant"
    override val onboardingRequestNewAccountTitle = "Demander un compte et un code d'accès"
    override val onboardingRestoredProfile = "Profil restauré"
    override val onboardingWelcomeActiveTemplate = "Bienvenue, {name} ! Votre compte est actif."
    override val onboardingStepAccess = "Accès"
    override val onboardingStepAvatar = "Avatar"
    override val onboardingStepReady = "Prêt"
    override val onboardingStepPreferences = "Préférences"
    override val onboardingStepSimkl = "Simkl"
    override val onboardingProfileSwitcherHeading = "CHANGER DE PROFIL"
    override val onboardingInviteOnlyBanner = "Andromeda est sur invitation uniquement. Contactez votre Admin pour demander un compte et un code d'accès unique."
    override val onboardingNewCodeDesc = "Entrez le code d'accès unique créé par votre Admin. Votre profil et votre accès au streaming seront configurés automatiquement."
    override val onboardingAccessCodeHeading = "CODE D'ACCÈS UNIQUE"
    override val onboardingServerUrlHeading = "URL DU SERVEUR ANDROMEDA CLOUD"
    override val onboardingReturningDesc = "De retour après une mise à jour, une réinitialisation ou sur un nouvel appareil ? Demandez un nouveau code unique à votre Admin — votre profil, vos préférences, votre historique, votre compte Simkl et vos accès seront restaurés automatiquement."
    override val onboardingReturningCodeHeading = "NOUVEAU CODE D'ACCÈS UNIQUE DE L'ADMIN"
    override val onboardingAdminDesc = "Connectez-vous avec l'URL Andromeda Cloud et votre code Admin pour créer des comptes, gérer les codes d'invitation et synchroniser votre coffre."
    override val onboardingAdminPasscodeHeading = "CODE D'ACCÈS ADMIN"
    override val onboardingAdminPasscodePlaceholder = "Entrez votre code Admin"
    override val onboardingActivatingBtn = "Activation..."
    override val onboardingActivateAccountBtn = "Activer le compte"
    override val onboardingRestoringBtn = "Restauration..."
    override val onboardingRestoreAccountBtn = "Restaurer mon compte"
    override val onboardingSignInAsAdminBtn = "Connexion Admin"
    override val onboardingHideRequestBtn = "Masquer"
    override val onboardingRequestCodeBtn = "Demander un code"
    override val onboardingUsePhoneBtn = "Via téléphone"
    override val onboardingHideServerBtn = "Masquer serveur"
    override val onboardingServerUrlBtn = "URL serveur"
    override val onboardingRequestModalTitle = "Demander un code à l'Admin"
    override val onboardingRequestModalDesc = "Entrez votre vrai nom afin que votre Admin vous reconnaisse. Une fois approuvé, il vous enverra votre code d'accès unique."
    override val onboardingRequestNamePlaceholder = "Votre vrai nom (ex. Alex Tremblay)"
    override val onboardingRequestNotePlaceholder = "Note facultative (ex. Mise à jour du Chromecast)"
    override val onboardingSendingBtn = "Envoi..."
    override val onboardingSendRequestBtn = "Envoyer la demande"
    override val onboardingWelcomeBackTemplate = "Bon retour, {name} !"
    override val onboardingRestoredSubtitle = "Votre compte a été entièrement restauré depuis Andromeda Cloud."
    override val onboardingRestoredStreaming = "Accès au streaming activé automatiquement"
    override val onboardingRestoredPlayback = "Préférences de lecture et sous-titres restaurées"
    override val onboardingRestoredHistoryTemplate = "Historique restauré ({count} titres enregistrés)"
    override val onboardingRestoredSimklTemplate = "Compte Simkl reconnecté automatiquement ({user})"
    override val onboardingStartWatchingBtn = "Commencer"
    override val onboardingWelcomeReadyTemplate = "Bienvenue, {name} ! Le streaming instantané est prêt."
    override val onboardingSimklDesc = "Connectez votre compte Simkl personnel pour synchroniser votre liste, suivre vos épisodes vus et recevoir les alertes de sorties — votre configuration est sauvegardée automatiquement."
    override val onboardingSimklConnectedTemplate = "Simkl connecté en tant que {user} (sauvegardé)"
    override val onboardingSimklMemberFallback = "Membre Simkl"
    override val onboardingPhoneSignInTitle = "Connexion depuis votre téléphone"
    override val onboardingPhoneSignInBody = "Ouvrez cette adresse dans un navigateur sur le même Wi-Fi pour entrer le code d'accès unique de votre Admin :"
    override val onboardingStartingServer = "Démarrage du serveur local..."
    override val onboardingModeNew = "J'ai un code"
    override val onboardingModeReturning = "Déjà inscrit"
    override val onboardingModeAdmin = "Admin"
    override val sourcesTitle = "Sources multimédias"
    override val sourcesSubtitle = "Connexions modulaires pour TorBox Cloud, modules Stremio et serveurs Jellyfin."
    override val sourcesPhoneSetupBtn = "Config. téléphone"
    override val sourcesConnectedHeading = "BIBLIOTHÈQUES CONNECTÉES"
    override val sourcesAddConnectionHeading = "AJOUTER UNE CONNEXION"
    override val sourcesTorboxTitle = "Streaming TorBox"
    override val sourcesTorboxDesc = "Entrez votre clé API TorBox depuis torbox.app/settings pour activer le streaming 4K et HD instantané."
    override val sourcesTorboxNamePlaceholder = "Nom affiché (ex. TorBox Cloud)"
    override val sourcesVerifyTorboxBtn = "Vérifier et connecter TorBox"
    override val sourcesStremioTitle = "Module compatible Stremio"
    override val sourcesStremioDesc = "Ajoutez l'URL de manifeste d'un module Stremio de catalogue ou de flux (Comet, AIOStreams, MediaFusion)."
    override val sourcesStremioUrlPlaceholder = "URL du manifeste (https://.../manifest.json)"
    override val sourcesStremioNamePlaceholder = "Nom affiché (facultatif — détecté automatiquement)"
    override val sourcesAddStremioBtn = "Ajouter le module Stremio"
    override val sourcesJellyfinTitle = "Serveur multimédia Jellyfin"
    override val sourcesJellyfinUrlPlaceholder = "URL du serveur (ex. http://192.168.0.50:8096)"
    override val sourcesJellyfinNamePlaceholder = "Nom du serveur"
    override val sourcesUsernamePlaceholder = "Nom d'utilisateur"
    override val sourcesPasswordPlaceholder = "Mot de passe"
    override val sourcesConnectJellyfinBtn = "Se connecter à Jellyfin"
    override val sourcesQuickSetupTitle = "Configuration rapide (téléphone ou Mac)"
    override val sourcesQuickSetupDesc = "Ouvrez cette URL dans un navigateur sur le même Wi-Fi pour coller votre clé API TorBox, vos modules Stremio, identifiants Jellyfin ou Client ID Simkl :"
    override val okToTypeHint = "OK pour saisir"
    override val playerUnableToPlayServer = "Impossible de lire ce serveur"
    override val playerSwitchServer = "Changer de serveur"
    override val playerBackToDetails = "Retour aux détails"
    override val playerUnavailable = "Lecteur indisponible"
    override val playerTrailerUnavailable = "Lecteur de bande-annonce indisponible"
    override val playerVideoPlaybackError = "Erreur du lecteur vidéo"
    override val playerBuffering = "Mise en mémoire tampon..."
    override val playerPlay = "Lire"
    override val playerPause = "Pause"
    override val playerBack10s = "Reculer de 10 s"
    override val playerForward10s = "Avancer de 10 s"
    override val playerSubtitles = "Sous-titres"
    override val playerSubtitlesAndStyle = "Sous-titres et style"
    override val playerSubtitlesEnFr = "Sous-titres (EN / FR)"
    override val playerAudio = "Audio"
    override val playerAudioTracks = "Pistes audio"
    override val playerAudioTracksEnFr = "Pistes audio (EN / FR)"
    override val playerSpeed = "Vitesse"
    override val playerPlaybackSpeed = "Vitesse de lecture"
    override val playerQuality = "Qualité"
    override val playerServers = "Serveurs"
    override val playerSources = "Sources"
    override val playerServersAndSources = "Serveurs / Sources"
    override val playerEpisodes = "Épisodes"
    override val playerExit = "Quitter"
    override val playerOff = "Désactivés"
    override val playerDefault = "Par défaut"
    override val playerNoSubtitlesAvailable = "Aucun sous-titre français ou anglais disponible"
    override val playerCaptionStyleHeading = "STYLE DES SOUS-TITRES"
    override val playerSubtitleSizeHeading = "TAILLE DES SOUS-TITRES"
    override val playerOnlineSubtitlesHeading = "SOUS-TITRES EN LIGNE"
    override val playerEmbeddedTag = "Intégré"
    override val playerSizeLabel = "Taille"
    override val playerColorLabel = "Couleur"
    override val playerBackgroundLabel = "Arrière-plan"
    override val playerBgNone = "Aucun"
    override val playerBgSoft = "Léger"
    override val playerBgDark = "Sombre"
    override val playerEdgeAndPosition = "Contour et position"
    override val playerEdgeOutline = "Contour"
    override val playerEdgeShadow = "Ombre"
    override val playerEdgeNone = "Aucun"
    override val playerBottomLow = "Position : Bas"
    override val playerBottomRaised = "Position : Relevée"
    override val playerDefaultAudioOnly = "Piste audio par défaut uniquement."
    override val playerNoAudioDetected = "Aucune piste audio détectée."
    override val playerSpeedNormal = "1.0× Normale"
    override val playerAutoTestNextServer = "⚡ Tester le serveur suivant"
    override val playerNextEpisodePrefix = "Suivant :"
    override val playerNextEpisodeCountdownTemplate = "Épisode suivant dans {s} s"
    override val playerPlayNowBtn = "Lire maintenant"
    override val playerLoadingQualityTemplate = "Chargement du flux {q}..."
    override val settingsFeedback = "Signalement"
    override val feedbackTitle = "Commentaires et signaler un problème"
    override val feedbackSubtitle = "Signalez un bug de lecture, un problème de sports en direct ou partagez une suggestion avec l'équipe Andromeda."
    override val feedbackCategoryLabel = "Catégorie"
    override val feedbackCatBug = "Bug / Plantage"
    override val feedbackCatPlayback = "Lecture / Flux"
    override val feedbackCatLiveSports = "Sports en direct"
    override val feedbackCatFeature = "Suggestion"
    override val feedbackCatOther = "Autre"
    override val feedbackQuickPickLabel = "Sélection rapide"
    override val feedbackQuickStreamWontLoad = "Le flux ne charge pas"
    override val feedbackQuickAppLagging = "L'application ralentit"
    override val feedbackQuickAudioSubtitles = "Problème audio / sous-titres"
    override val feedbackQuickLiveSportsDown = "Chaîne sportive hors ligne"
    override val feedbackQuickRemoteIssue = "Problème télécommande"
    override val feedbackSubjectLabel = "Titre court (optionnel)"
    override val feedbackSubjectPlaceholder = "ex. Le flux 4K bloque après 2 minutes"
    override val feedbackMessageLabel = "Décrivez le problème ou votre idée"
    override val feedbackMessagePlaceholder = "Expliquez ce qui s'est passé, le film/la série ou la chaîne concernée..."
    override val feedbackDiagnosticsNote = "Inclut la version de l'app et l'appareil"
    override val feedbackSubmitBtn = "Envoyer le signalement"
    override val feedbackSubmittingBtn = "Envoi en cours..."
    override val feedbackSuccessMsg = "Merci ! Votre signalement a bien été envoyé."
    override val feedbackErrorEmptyMsg = "Veuillez décrire le problème ou votre commentaire."
    override val feedbackRateLimitedMsg = "Vous avez envoyé plusieurs signalements récemment. Veuillez patienter quelques minutes."
    override val adminSubtabOverview = "Aperçu"
    override val adminSubtabUsers = "Utilisateurs et permissions"
    override val adminSubtabAnnouncements = "Annonces"
    override val adminSubtabFeedback = "Signalements et avis"
    override val settingsProfile = "Profil"
    override val settingsAppearance = "Apparence"
    override val settingsTabFeedback = "Signaler un problème"
    override val profileChangeUsernameTitle = "Changer le nom d'utilisateur"
    override val profileChangeUsernameHint = "3 à 24 caractères (lettres, chiffres, _ ou .). Un changement tous les 14 jours pour les membres."
    override val profileUsernamePlaceholder = "Nouveau nom d'utilisateur"
    override val profileUsernameSaveBtn = "Enregistrer"
    override val profileUsernameReady = "Modification disponible maintenant"
    override val appearanceAccentTitle = "Couleur d'accentuation"
    override val appearanceAccentDesc = "Personnalisez les boutons, onglets actifs, bordures de focus, interrupteurs et barres de progression sur fond noir pur."
    override val appearanceCustomColorLabel = "Couleur personnalisée"
    override val appearanceHueLabel = "Teinte"
    override val appearanceSaturationLabel = "Saturation"
    override val appearanceBrightnessLabel = "Luminosité"
    override val appearanceHexLabel = "Hex"
    override val appearancePreviewLabel = "Aperçu"
    override val appearanceResetDefaultBtn = "Réinitialiser par défaut"
    override val appearanceQuickSwatchesLabel = "NUANCIER RAPIDE"
    override val appearanceSaveSwatchBtn = "Enregistrer"
    override val appearanceSwatchNamePlaceholder = "Nommer cette couleur"
    override val appearanceReplaceSwatchLabel = "Remplacer une couleur rapide"
    override val appearanceRevertSwatchBtn = "Rétablir"
    override val appearanceRevertAllSwatchesBtn = "Tout rétablir"
    override val appearanceHomeLayoutTitle = "Disposition de l'accueil"
    override val generalNotificationsTitle = "Notifications"
    override val generalNotificationsDesc = "Alertes silencieuses (pastille discrète) pour les nouveaux épisodes, sorties films, soirées Watch Party, suggestions du jour et messages Admin. En pause pendant la lecture."
    override val generalOpenNotificationsBtn = "Ouvrir la boîte"
    override val adminOverviewTotalUsers = "Utilisateurs"
    override val adminOverviewActiveUsers = "Comptes actifs"
    override val adminOverviewWatchPartyHosts = "Hôtes Watch Party"
    override val adminOverviewOpenReports = "Signalements ouverts"
    override val adminRenameBtn = "Renommer"
    override val adminRenamePlaceholder = "Nouveau nom (3-24 car.)"
    override val adminCanHostWatchParty = "Peut héberger Watch Party"
    override val adminAnnouncementsTitle = "Envoyer une annonce à tous"
    override val adminAnnouncementsSubtitle = "Les messages envoyés ici apparaissent dans le centre de notifications de chaque utilisateur sous « De l'Admin »."
    override val adminAnnouncementTitlePlaceholder = "Titre de l'annonce (ex. Nouveauté, Maintenance)"
    override val adminAnnouncementMessagePlaceholder = "Écrivez votre message pour vos proches..."
    override val adminAnnouncementSendBtn = "Envoyer la notification"
    override val adminAnnouncementsEmpty = "Aucune annonce active pour le moment."
    override val adminHiddenTitlesTitle = "Titres masqués du catalogue"
    override val adminHiddenTitlesSubtitle = "Masquez instantanément des films ou séries indésirables pour tous les utilisateurs sans mise à jour."
    override val adminHiddenTitlePlaceholder = "Titre exact à masquer (ex. Helldivers)"
    override val adminHiddenTmdbPlaceholder = "ID TMDB ou IMDb optionnel (ex. 1707175 ou tt1234567)"
    override val adminHiddenAddBtn = "Masquer"
    override val adminHiddenTitlesEmpty = "Aucun titre masqué personnalisé."
    override val loginTabSignIn = "Connexion"
    override val loginTabJoinWatchParty = "Rejoindre une soirée cinéma"
    override val wpGuestBadge = "Accès invité unique • Aucun compte requis"
    override val wpRoomCodeLabel = "Code de salle (6 caractères)"
    override val wpRoomCodePlaceholder = "ex. DUNE42"
    override val wpGuestNameLabel = "Votre prénom / pseudo"
    override val wpGuestNamePlaceholder = "ex. Alex"
    override val wpJoinBtn = "Rejoindre la soirée"
    override val wpJoiningBtn = "Connexion..."
    override val wpWatchTogetherBtn = "Regarder ensemble"
    override val wpStartModalTitle = "Lancer une soirée cinéma"
    override val wpStartModalDesc = "Ouvrez d'abord une salle d'attente pour partager le code à 6 caractères et discuter avant de lancer la lecture."
    override val wpAllowGuestControlsLabel = "Autoriser les invités à mettre en pause / avancer"
    override val wpAllowAccountMembersLabel = "Notifier et autoriser les amis Andromeda à rejoindre"
    override val wpStartPartyBtn = "Lancer la soirée"
    override val wpStartingPartyBtn = "Démarrage..."
    override val wpCreateLobbyBtn = "Créer la salle d'attente"
    override val wpCreatingLobbyBtn = "Création..."
    override val wpLobbyBadge = "Salle d’attente"
    override val wpCopyLink = "Copier le lien"
    override val wpHostSubtitles = "L’hôte choisit les sous-titres pour tout le monde."
    override val wpLobbyShareHint = "Entrez ce code sur frvnch.github.io/andromeda/watch/ ou dans l’appli, sans compte."
    override val wpLobbyStartMovieBtn = "Démarrer le film"
    override val wpLobbyStartEpisodeBtn = "Démarrer l'épisode"
    override val wpLobbyWaitingForHostFmt = "En attente que %s lance la lecture..."
    override val wpLobbyChatTitle = "Chat de la salle d'attente"
    override val wpLobbyChatEmpty = "Dites bonjour en attendant tout le monde !"
    override val wpLobbyChatPlaceholder = "Écrire un message..."
    override val wpLobbySendBtn = "Envoyer"
    override val wpLobbyJoinedFmt = "%s a rejoint la salle d'attente"
    override val wpLobbyHostTag = "Hôte"
    override val wpLobbyGuestTag = "Invité"
    override val wpLobbyConnected = "En ligne"
    override val wpLobbyConnecting = "Connexion..."
    override val wpEndPartyBtn = "Terminer la soirée"
    override val wpLeavePartyBtn = "Quitter"
    override val wpWaitingForBufferFmt = "En attente de %s..."
    override val wpGuestControlsHint = "Lecture synchronisée avec l'hôte"
    override val wpRoomPrefix = "Salle :"
    override val wpCopyCodeBtn = "Copier le code"
    override val wpCopiedFeedback = "Copié !"
    override val wpDrawerTitle = "Soirée cinéma"
    override val wpParticipantsLabel = "Participants"
    override val adminFeedbackTitle = "Signalements et avis"
    override val adminFeedbackSubtitle = "Consultez les signalements et suggestions envoyés depuis Android TV, macOS et Windows."
    override val adminFeedbackFilterAll = "Tous"
    override val adminFeedbackFilterUnread = "Non lus"
    override val adminFeedbackFilterOpen = "Ouverts"
    override val adminFeedbackFilterInProgress = "En cours"
    override val adminFeedbackFilterResolved = "Résolus"
    override val adminFeedbackEmpty = "Aucun signalement pour ce filtre."
    override val adminFeedbackMarkRead = "Marquer comme lu"
    override val adminFeedbackMarkUnread = "Marquer non lu"
    override val adminFeedbackStatusOpen = "Ouvert"
    override val adminFeedbackStatusInProgress = "En cours"
    override val adminFeedbackStatusResolved = "Résolu"
    override val adminFeedbackNotePlaceholder = "Ajouter une note interne admin..."
    override val adminFeedbackSaveNoteBtn = "Enregistrer la note"
    override val adminFeedbackDeleteBtn = "Supprimer"
    override val adminFeedbackConfirmDeleteBtn = "Confirmer"
    override val adminFeedbackToastTitleTemplate = "Nouveau signalement de {user} • {platform}"
    override val adminFeedbackToastViewBtn = "Voir"
    override val adminFeedbackToastDismissBtn = "Fermer"
    override val homeCustomizeBtn = "Personnaliser l'accueil"
    override val homeCustomizeTitle = "Personnaliser l'accueil"
    override val homeCustomizeSubtitle = "Réorganisez, masquez ou ajoutez des rangées dynamiques à votre page d'accueil."
    override val homeAddCustomRowBtn = "Ajouter une rangée"
    override val homeRestoreDefaultsBtn = "Rétablir par défaut"
    override val homeRowHideBtn = "Masquer"
    override val homeRowShowBtn = "Afficher"
    override val homeRowRemoveBtn = "Supprimer"
    override val homeRowHiddenBadge = "Masquée"
    override val homeRowCustomBadge = "Rangée personnalisée"
    override val homeCustomRowTitleLabel = "Titre de la rangée"
    override val homeCustomRowTitlePlaceholder = "ex. Sci-Fi sur Netflix"
    override val homeCustomRowMediaTypeLabel = "Type de contenu"
    override val homeCustomRowBoth = "Les deux"
    override val homeCustomRowFilterLabel = "Genre"
    override val homeCustomRowProviderLabel = "Plateforme"
    override val homeCustomRowMoodLabel = "Ambiance / Décennie"
    override val homeCustomRowSortLabel = "Tri"
    override val homeCustomRowSaveBtn = "Ajouter la rangée"
    override val homeCustomRowCancelBtn = "Annuler"
    override val homeCustomRowAny = "Tous"
    override val homeBecauseYouWatchedPrefix = "Parce que vous avez regardé"
    override val discoverStreamingServicesLabel = "PLATEFORMES DE STREAMING"
    override val discoverAllServices = "Toutes"
    override val discoverMoodUnder95 = "Moins de 95 min"
    override val discoverMoodAcclaimed = "Acclamés 8.0+"
    override val discoverMoodHiddenGems = "Pépites cachées"
    override val discoverDecadeLabel = "Décennie"
    override val discoverAllDecades = "Toutes époques"
    override val discoverUnwatchedOnly = "Non vus uniquement"
    override val sortShortestRuntime = "Durée la plus courte"
    override val settingsHomeLayoutPortrait = "Affiche portrait"
    override val settingsHomeLayoutContinueWatching = "En cours de lecture"
    override val discoverPillGenre = "Genre"
    override val discoverPillYear = "Année"
    override val discoverPillService = "Service"
    override val discoverPillCountry = "Pays"
    override val discoverPillLanguage = "Langue"
    override val discoverPillRating = "Note"
    override val discoverAnyGenre = "Tous les genres"
    override val discoverAnyYear = "Toutes les années"
    override val discoverBefore1970 = "Avant 1970"
    override val discoverAnyService = "Tous les services"
    override val discoverAnyCountry = "Tous les pays"
    override val discoverAnyLanguage = "Toutes les langues"
    override val discoverAnyRating = "Toutes les notes"
    override val discoverAllDecadePrefix = "Tout"
    override val detailTabMoreLikeThis = "Similaires"
    override val detailTabCast = "Distribution"
    override val detailCollectionFilmPrefix = "Film"
    override val detailCollectionYouAreHere = "Vous êtes ici"
    override val personTabKnownFor = "Connu pour"
    override val personTabMovies = "Films"
    override val personTabSeries = "Séries"
    override val personBioMore = "Plus"
    override val personBioLess = "Moins"
    override val personNoCredits = "Aucun crédit trouvé."
    override val notifCenterTitle = "Notifications"
    override val notifFilterAll = "Tout"
    override val notifCatNewEpisodes = "Nouveaux épisodes"
    override val notifCatNewFilms = "Sorties films"
    override val notifCatWatchParty = "Watch Party"
    override val notifCatAdmin = "Admin"
    override val notifEmptyAll = "Tout est à jour ! Vos nouveaux épisodes, sorties films, invitations Watch Party et messages de l'Admin apparaîtront ici."
    override val notifSettingsTitle = "Notifications"
    override val notifSettingsDesc = "Choisissez la fréquence des alertes et les catégories actives. Les notifications se mettent en pause pendant la lecture."
    override val notifFreqLabel = "Fréquence des alertes"
    override val notifFreqInstant = "Instantanée"
    override val notifFreqFrequent = "Fréquente"
    override val notifFreqDaily = "Quotidienne"
    override val notifFreqQuiet = "Silencieuse"
    override val notifCategoriesLabel = "Catégories d'alertes"
    override val playerSkipIntro = "Passer l'intro"
    override val playerSkipRecap = "Passer le résumé"
    override val playerShortcutSpace = "Espace"
    override val playerCancelBtn = "Annuler"
    override val playerOneLineSubtitles = "Sous-titres sur une ligne"
    override val playerOneLineSubtitlesDesc = "Aplatir les sous-titres empilés sur deux lignes en une seule ligne horizontale."
    override val playerSubtitleDelayHeading = "DÉCALAGE SOUS-TITRES"
    override val playerSearchExternalSubsBtn = "Rechercher sous-titres externes"
    override val playerSearchingSubsLabel = "Recherche de sous-titres…"
    override val playerNoExternalSubsFound = "Aucun sous-titre externe supplémentaire trouvé"
    override val playerPipBtn = "Image dans l'image"
    override val playerPipExitBtn = "Quitter PiP"
    override val playerXRayCastTitle = "DISTRIBUTION"
    override val settingsPauseCastStripTv = "Bandeau distribution en pause (X-Ray)"
    override val settingsPauseCastStripTvDesc = "Afficher les acteurs principaux en pause sur Android TV / Chromecast."
}

fun stringsForLanguage(code: String): AppStrings =
    if (code.equals("fr", ignoreCase = true)) FrenchStrings else EnglishStrings

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
