/**
 * Andromeda Download & Non-Stop Autonomous Front-End Showcase
 * - Pure autonomous ghost-cursor loop (zero manual click clutter on the TV)
 * - Exact reproduction of Home, Detail (Collection + More Like This + Cast + Denis Villeneuve Person page),
 *   Player (Skip Intro + X-Ray), Discover (Genre dropdown), Live Sports (Pick Your Favorite Teams + 6 real cards),
 *   and Library (SIMKL Stats + Watchlist + Favorites #1-#5 + Upcoming Movies & TV Shows)
 * - Dynamic side feature callouts with pointer arrows synced to the active screen
 * - Live cache-busted `latest.json` + GitHub Releases API loader + inline file sizes
 */
(function () {
  "use strict";

  const DOWNLOADER_CODE = "6930254";

  const CONFIG = {
    githubRepo: "Frvnch/andromeda",
    releasesLatestPage: "https://github.com/Frvnch/andromeda/releases/latest",
    permanentApkUrl: "https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk",
    cloudManifestUrl: "https://andromeda-cloud.andromeda-cinema.workers.dev/releases/latest.json",
  };

  const DEMO_CATALOG = [
    {
      id: "dune2", title: "Dune: Part Two", type: "movie", year: "2024", runtime: "2h 46m",
      genres: "Sci-Fi, Adventure", genreList: ["Sci-Fi", "Adventure"], service: "HBO Max",
      imdb: "8.5", rt: "92%", tmdb: "8.2", director: "Denis Villeneuve",
      cast: [
        { id: "denis", name: "Denis Villeneuve", role: "Director", isDirector: true, photo: "https://image.tmdb.org/t/p/w300/zdDx9Xs93UIrJFWYApYR28J8M6b.jpg" },
        { id: "timothee", name: "Timothée Chalamet", role: "Paul Atreides", photo: "https://image.tmdb.org/t/p/w300/BE2sdjpgsa2rNTFa66f7upkaOP.jpg" },
        { id: "rebecca", name: "Rebecca Ferguson", role: "Lady Jessica", photo: "https://image.tmdb.org/t/p/w300/lJloTOheuQSirSLXNA3JHsrMNfH.jpg" },
        { id: "zendaya", name: "Zendaya", role: "Chani", initials: "Z" },
        { id: "javier", name: "Javier Bardem", role: "Stilgar", initials: "JB" },
        { id: "josh", name: "Josh Brolin", role: "Gurney Halleck", initials: "JB" },
      ],
      synopsis: "Paul Atreides unites with Chani and the Fremen while seeking revenge against the conspirators who destroyed his family.",
      backdrop: "https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg",
      poster: "https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg",
    },
    {
      id: "interstellar", title: "Interstellar", type: "movie", year: "2014", runtime: "2h 49m",
      genres: "Sci-Fi, Drama", genreList: ["Sci-Fi", "Drama"], service: "Prime Video",
      imdb: "8.7", rt: "73%", tmdb: "8.4", director: "Christopher Nolan",
      cast: [{ name: "Matthew McConaughey" }, { name: "Anne Hathaway" }],
      synopsis: "A team of explorers travel through a wormhole in space in an attempt to ensure humanity's survival beyond a dying Earth.",
      backdrop: "https://image.tmdb.org/t/p/w1280/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg",
      poster: "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
    },
    {
      id: "tlou", title: "The Last of Us", type: "tv", year: "2023", runtime: "",
      genres: "Drama, Sci-Fi", genreList: ["Drama", "Sci-Fi"], service: "HBO Max",
      imdb: "8.7", rt: "96%", tmdb: "8.6", director: "Craig Mazin",
      cast: [{ name: "Pedro Pascal" }, { name: "Bella Ramsey" }],
      synopsis: "Twenty years after modern civilization has been destroyed, Joel is hired to smuggle Ellie out of an oppressive quarantine zone.",
      backdrop: "https://image.tmdb.org/t/p/w1280/uDgy6hyPd82kOHh6I95FLtLnj6p.jpg",
      poster: "https://image.tmdb.org/t/p/w500/uKvVjHNqB5VmOrdxqAt2F7J78ED.jpg",
    },
    {
      id: "br2049", title: "Blade Runner 2049", type: "movie", year: "2017", runtime: "2h 44m",
      genres: "Sci-Fi, Thriller", genreList: ["Sci-Fi", "Thriller"], service: "Netflix",
      imdb: "8.0", rt: "88%", tmdb: "7.6", director: "Denis Villeneuve",
      cast: [{ name: "Ryan Gosling" }, { name: "Harrison Ford" }],
      synopsis: "Young Blade Runner K's discovery of a long-buried secret leads him to track down former Blade Runner Rick Deckard.",
      backdrop: "https://image.tmdb.org/t/p/w1280/ilRyazdMJwN05exqhwK4tMKBYZs.jpg",
      poster: "https://image.tmdb.org/t/p/w500/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg",
    },
    {
      id: "arrival", title: "Arrival", type: "movie", year: "2016", runtime: "1h 56m",
      genres: "Sci-Fi, Drama", genreList: ["Sci-Fi", "Drama"], service: "Prime Video",
      imdb: "7.9", rt: "94%", tmdb: "7.6", director: "Denis Villeneuve",
      cast: [{ name: "Amy Adams" }, { name: "Jeremy Renner" }],
      synopsis: "A linguist works with the military to communicate with alien lifeforms after twelve mysterious spacecraft appear around the world.",
      backdrop: "https://image.tmdb.org/t/p/w1280/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg",
      poster: "https://image.tmdb.org/t/p/w500/x2FJsf1ElAgr63Y3PNPtJrcmpoe.jpg",
    },
    {
      id: "dune1", title: "Dune", type: "movie", year: "2021", runtime: "2h 35m",
      genres: "Sci-Fi, Adventure", genreList: ["Sci-Fi", "Adventure"], service: "HBO Max",
      imdb: "8.0", rt: "83%", tmdb: "7.8", director: "Denis Villeneuve",
      cast: [{ name: "Timothée Chalamet" }, { name: "Rebecca Ferguson" }],
      synopsis: "Paul Atreides must travel to the most dangerous planet in the universe to ensure the future of his family and his people.",
      backdrop: "https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg",
      poster: "https://image.tmdb.org/t/p/w500/d5NXSklXo0qyIYkgV94XAgMIckC.jpg",
    },
    {
      id: "prisoners", title: "Prisoners", type: "movie", year: "2013", runtime: "2h 33m",
      genres: "Thriller, Drama", genreList: ["Thriller", "Drama"], service: "Netflix",
      imdb: "8.2", rt: "81%", tmdb: "8.1", director: "Denis Villeneuve",
      cast: [{ name: "Hugh Jackman" }, { name: "Jake Gyllenhaal" }],
      synopsis: "When two young girls go missing, a desperate father takes matters into his own hands as the police pursue multiple leads.",
      backdrop: "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
      poster: "https://image.tmdb.org/t/p/w500/tuZhZ6biFMr5n9YSVuHOJnNL1uU.jpg",
    },
    {
      id: "inception", title: "Inception", type: "movie", year: "2010", runtime: "2h 28m",
      genres: "Sci-Fi, Action", genreList: ["Sci-Fi", "Action"], service: "Netflix",
      imdb: "8.8", rt: "87%", tmdb: "8.4", director: "Christopher Nolan",
      cast: [{ name: "Leonardo DiCaprio" }, { name: "Joseph Gordon-Levitt" }],
      synopsis: "A skilled thief who steals corporate secrets through dream-sharing technology is given the task of planting an idea.",
      backdrop: "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
      poster: "https://image.tmdb.org/t/p/w500/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg",
    },
    {
      id: "darkknight", title: "The Dark Knight", type: "movie", year: "2008", runtime: "2h 32m",
      genres: "Action, Thriller", genreList: ["Action", "Thriller"], service: "HBO Max",
      imdb: "9.0", rt: "94%", tmdb: "8.5", director: "Christopher Nolan",
      cast: [{ name: "Christian Bale" }, { name: "Heath Ledger" }],
      synopsis: "Batman raises the stakes in his war on crime when the Joker wreaks havoc and chaos on the people of Gotham.",
      backdrop: "https://image.tmdb.org/t/p/w1280/nMKdUUepR0i5zn0y1T4CsSB5chy.jpg",
      poster: "https://image.tmdb.org/t/p/w500/qJ2tW6WMUDux911r6m7haRef0WH.jpg",
    },
    {
      id: "spiderverse", title: "Across the Spider-Verse", type: "movie", year: "2023", runtime: "2h 20m",
      genres: "Action, Adventure", genreList: ["Action", "Adventure"], service: "Disney+",
      imdb: "8.6", rt: "95%", tmdb: "8.4", director: "Joaquim Dos Santos",
      cast: [{ name: "Shameik Moore" }, { name: "Hailee Steinfeld" }],
      synopsis: "Miles Morales catapults across the Multiverse, where he encounters a team of Spider-People charged with protecting its existence.",
      backdrop: "https://image.tmdb.org/t/p/w1280/lXhgCODAbBXL5buk9yEmTpOoOgR.jpg",
      poster: "https://image.tmdb.org/t/p/w500/8Vt6mWEReuy4Of61Lnj5Xj704m8.jpg",
    },
    {
      id: "gladiator", title: "Gladiator", type: "movie", year: "2000", runtime: "2h 35m",
      genres: "Action, Drama", genreList: ["Action", "Drama"], service: "Prime Video",
      imdb: "8.5", rt: "80%", tmdb: "8.2", director: "Ridley Scott",
      cast: [{ name: "Russell Crowe" }, { name: "Joaquin Phoenix" }],
      synopsis: "A former Roman General sets out to exact vengeance against the corrupt emperor who murdered his family.",
      backdrop: "https://image.tmdb.org/t/p/w1280/tmU7GeKVybMWFButWEGl2M4GeiP.jpg",
      poster: "https://image.tmdb.org/t/p/w500/ty8TGRuvJLPUmAR1H1nRIsgwvim.jpg",
    },
    {
      id: "oppenheimer", title: "Oppenheimer", type: "movie", year: "2023", runtime: "3h 00m",
      genres: "Drama, Thriller", genreList: ["Drama", "Thriller"], service: "Apple TV+",
      imdb: "8.3", rt: "93%", tmdb: "8.1", director: "Christopher Nolan",
      cast: [{ name: "Cillian Murphy" }, { name: "Emily Blunt" }],
      synopsis: "The story of J. Robert Oppenheimer's role in the development of the atomic bomb during World War II.",
      backdrop: "https://image.tmdb.org/t/p/w1280/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
      poster: "https://image.tmdb.org/t/p/w500/8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg",
    },
  ];

  const FAV_MOVIES = [
    { rank: "#1", title: "Interstellar", meta: "★ 8.7 · 2014", poster: "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg" },
    { rank: "#2", title: "Dune: Part Two", meta: "★ 8.5 · 2024", poster: "https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg" },
    { rank: "#3", title: "Across the Spider-Verse", meta: "★ 8.6 · 2023", poster: "https://image.tmdb.org/t/p/w500/8Vt6mWEReuy4Of61Lnj5Xj704m8.jpg" },
    { rank: "#4", title: "Gladiator", meta: "★ 8.5 · 2000", poster: "https://image.tmdb.org/t/p/w500/ty8TGRuvJLPUmAR1H1nRIsgwvim.jpg" },
    { rank: "#5", title: "Arrival", meta: "★ 7.9 · 2016", poster: "https://image.tmdb.org/t/p/w500/x2FJsf1ElAgr63Y3PNPtJrcmpoe.jpg" },
  ];

  const FAV_SHOWS = [
    { rank: "#1", title: "The Last of Us", meta: "★ 8.7 · 2023", poster: "https://image.tmdb.org/t/p/w500/uKvVjHNqB5VmOrdxqAt2F7J78ED.jpg" },
    { rank: "#2", title: "Breaking Bad", meta: "★ 9.5 · 2008", poster: "https://image.tmdb.org/t/p/w500/ggFHVNu6YYI5L9pCfOacjizRGt.jpg" },
    { rank: "#3", title: "Money Heist", meta: "★ 8.2 · 2017", poster: "https://image.tmdb.org/t/p/w500/reEMJA1uzscCbkpeRJeTT2bjqUp.jpg" },
    { rank: "#4", title: "Stranger Things", meta: "★ 8.6 · 2016", poster: "https://image.tmdb.org/t/p/w500/56v2KjBlU4XaOv9rVYEQypROD7P.jpg" },
    { rank: "#5", title: "Game of Thrones", meta: "★ 9.2 · 2011", poster: "https://image.tmdb.org/t/p/w500/1XS1oqL89opfnbLl8WnZY1O1uJx.jpg" },
  ];

  const UPCOMING_MOVIES = [
    { title: "Dune: Part Three", date: "Out Dec 18, 2026", poster: "https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg" },
    { title: "Avengers: Doomsday", date: "Out Dec 18, 2026", poster: "https://image.tmdb.org/t/p/w500/qJ2tW6WMUDux911r6m7haRef0WH.jpg" },
    { title: "The Odyssey", date: "Out Jul 17, 2026", poster: "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg" },
    { title: "Beyond the Spider-Verse", date: "Out Jun 18, 2027", poster: "https://image.tmdb.org/t/p/w500/8Vt6mWEReuy4Of61Lnj5Xj704m8.jpg" },
    { title: "Star Wars: Starfighter", date: "Out May 28, 2027", poster: "https://image.tmdb.org/t/p/w500/d5NXSklXo0qyIYkgV94XAgMIckC.jpg" },
  ];

  const UPCOMING_TV = [
    { title: "The Last of Us · S3", date: "Coming 2027", poster: "https://image.tmdb.org/t/p/w500/uKvVjHNqB5VmOrdxqAt2F7J78ED.jpg" },
    { title: "3 Body Problem · S2", date: "Coming 2027", poster: "https://image.tmdb.org/t/p/w500/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg" },
    { title: "Stranger Things · Final", date: "Coming 2026", poster: "https://image.tmdb.org/t/p/w500/56v2KjBlU4XaOv9rVYEQypROD7P.jpg" },
    { title: "House of the Dragon · S3", date: "Coming 2026", poster: "https://image.tmdb.org/t/p/w500/1XS1oqL89opfnbLl8WnZY1O1uJx.jpg" },
    { title: "Blade Runner 2099", date: "Coming 2026", poster: "https://image.tmdb.org/t/p/w500/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg" },
  ];

  const LIVE_SPORTS_DEMO = [
    { id: "ucl", sport: "Football", league: "UEFA Champions League", match: "Real Madrid vs Bayern Munich", meta: "68' · 1080p60 · EN / FR", thumb: "https://images.unsplash.com/photo-1522778119026-d647f0596c20?w=800&q=80" },
    { id: "nba", sport: "Basketball", league: "NBA Primetime", match: "LA Lakers vs Boston Celtics", meta: "Q3 04:12 · 1080p60 · Arena Feed", thumb: "https://images.unsplash.com/photo-1546519638-68e109498ffc?w=800&q=80" },
    { id: "nhl", sport: "Hockey", league: "NHL Tonight", match: "Canadiens vs Maple Leafs", meta: "2nd Period · 1080p60 · EN / FR", thumb: "https://images.unsplash.com/photo-1580748141549-71748dbe0bdc?w=800&q=80" },
    { id: "f1", sport: "Motorsport", league: "Formula 1", match: "Monaco GP — Qualifying", meta: "Q3 · 4K HDR · World Feed", thumb: "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&q=80" },
    { id: "ufc", sport: "MMA", league: "UFC Fight Night", match: "Main Card — Lightweight Bout", meta: "Round 2 · 1080p60 · Main Cam", thumb: "https://images.unsplash.com/photo-1549719386-74dfcbf7dbed?w=800&q=80" },
    { id: "epl", sport: "Football", league: "Premier League", match: "Arsenal vs Manchester City", meta: "41' · 4K UHD · Stadium Audio", thumb: "https://images.unsplash.com/photo-1574629810360-7efbbe195018?w=800&q=80" },
  ];

  const CALLOUTS = {
    en: {
      home:     { lk: "CUSTOM LAYOUT", lt: "Drag-to-reorder Home rows & add custom genres", rk: "AUTO UPDATES", rt: "4K HDR playback with automatic in-app updates" },
      detail:   { lk: "MULTI-RATINGS", lt: "Live IMDb, Rotten Tomatoes & TMDB scores on every title", rk: "COLLECTIONS", rt: "Browse full film sagas & click any director or cast member" },
      person:   { lk: "FILMOGRAPHIES", lt: "Explore every movie & series from any director or actor", rk: "ONE-TAP JUMP", rt: "Jump straight from Cast into their entire catalog" },
      player:   { lk: "SMART PLAYER", lt: "Auto Skip Intro, Skip Recap & credits-timed Next Episode", rk: "CLEAN AUDIO", rt: "Pause X-Ray cast portraits + auto-filtered commentary & AD" },
      discover: { lk: "20+ SERVICES", lt: "Filter Netflix, Prime, Disney+, HBO Max & Apple TV+ in one place", rk: "SMART FILTERS", rt: "Narrow by Genre, Year, Service & IMDb Rating instantly" },
      sports:   { lk: "FAVORITE TEAMS", lt: "Pick your favorite teams to pin their live matches first", rk: "LIVE ARENAS", rt: "1080p60 & 4K live feeds across Football, NBA, NHL, F1 & UFC" },
      library:  { lk: "SIMKL SYNC", lt: "Two-way cloud sync for Watchlist, Watched & Favorites", rk: "UPCOMING", rt: "Track upcoming movie releases & new TV seasons automatically" },
    },
    fr: {
      home:     { lk: "ACCUEIL SUR MESURE", lt: "Réorganisez vos rangées et créez vos propres genres", rk: "MISES À JOUR", rt: "Lecture 4K HDR avec mises à jour automatiques intégrées" },
      detail:   { lk: "NOTES MULTI-SOURCES", lt: "IMDb, Rotten Tomatoes et TMDB en direct sur chaque fiche", rk: "COLLECTIONS", rt: "Parcourez les sagas et cliquez sur n'importe quel acteur" },
      person:   { lk: "FILMOGRAPHIES", lt: "Explorez tous les films et séries d'un réalisateur ou acteur", rk: "ACCÈS DIRECT", rt: "Passez du casting à sa filmographie complète en un clic" },
      player:   { lk: "LECTEUR INTELLIGENT", lt: "Skip Intro, Skip Recap et épisode suivant au générique", rk: "AUDIO PROPRE", rt: "X-Ray sur pause + filtrage auto des pistes commentaires/AD" },
      discover: { lk: "20+ SERVICES", lt: "Filtrez Netflix, Prime, Disney+, HBO Max et Apple TV+", rk: "FILTRES INSTANTANÉS", rt: "Affinez par Genre, Année, Service et Note IMDb" },
      sports:   { lk: "ÉQUIPES FAVORITES", lt: "Choisissez vos équipes favorites pour épingler leurs matchs", rk: "EN DIRECT", rt: "Flux 1080p60 & 4K pour Foot, NBA, LNH, F1 et UFC" },
      library:  { lk: "SYNC SIMKL", lt: "Synchronisation cloud pour Watchlist, Vus et Favoris", rk: "À VENIR", rt: "Suivez les sorties cinéma et nouvelles saisons à venir" },
    },
  };

  const I18N = {
    en: {
      pageTitleHome: "Andromeda — Download",
      pageTitleWhatsNew: "Andromeda — What's New",
      navDownload: "Download",
      navWhatsNew: "What's New",
      backToDownloads: "← Downloads",
      heroTagline: "Your personal cinema.",
      loadingVersion: "Checking latest release…",
      latestReleaseFallback: "Latest Release",
      smartCtaDefault: "Download Andromeda",
      smartCtaMac: "Download for Mac",
      smartCtaWindows: "Download for Windows",
      smartCtaAndroid: "Download APK",
      allPlatformsBtn: "All platforms",
      fallbackNotice: "Live release details are temporarily unreachable. Links below open GitHub Releases.",
      openReleasesPage: "GitHub Releases →",
      platformsTitle: "Download",
      platformsSubtitle: "Native apps for macOS, Windows, and Android TV — synced across every screen.",
      recommendedBadge: "This device",
      macKicker: "Apple Silicon · macOS 13+ · .dmg",
      macTitle: "macOS",
      macDesc: "Native hardware-accelerated player with AirPlay and Picture-in-Picture.",
      macDownloadBtn: "Download for Mac",
      winKicker: "Windows 10 / 11 · 64-bit · .exe",
      winTitle: "Windows",
      winDesc: "Native desktop app with OLED dark interface and cloud profile sync.",
      winDownloadBtn: "Download for Windows",
      winDefenderNote: "Windows Defender may prompt once — click <strong>More info</strong> → <strong>Run anyway</strong>.",
      tvKicker: "Google TV · Android TV 8+ · .apk",
      tvTitle: "Android TV",
      tvDesc: "Remote-first TV interface with surround audio and automatic in-app upgrades.",
      tvDownloadBtn: "Download APK",
      tvDownloaderCodeLabel: "Downloader code",
      tvStep1: "Install the free <strong>Downloader</strong> app from Google Play on your Android TV.",
      tvStep2: "Enter code <code>{CODE}</code>, allow <strong>Install unknown apps</strong> once, and install.",
      tvDirectLinkToggle: "Direct APK URL",
      copyBtn: "Copy",
      copied: "Copied!",
      changelogTitle: "What's New",
      loadingNotes: "Loading release notes…",
      noNotesFallback: "See the latest release notes directly on GitHub Releases.",
      goDownloadBtn: "Download Latest Version",
      viewAllReleases: "Full release history on GitHub →",
      filterAll: "All",
      filterFeature: "New Features",
      filterUi: "UI & Design",
      filterOption: "Options",
      filterPerf: "Performance",
      filterFix: "Fixes",
      footerNote: "Private personal cinema",
      buildPrefix: "Build",
      releasedPrefix: "Released",
      categories: { feature: "New Feature", option: "Option", performance: "Performance", ui: "UI & Design", fix: "Bug Fix" },
      summaryTags: {
        default: "Latest Release", featurePerf: "New Features & Performance", featureUi: "New Features & Design",
        featureOption: "New Features & Options", featureFix: "New Features & Fixes", feature: "New Features",
        perfUi: "Performance & Design", perfFix: "Performance & Stability", perf: "Performance Boost",
        optionUi: "Options & Design", optionFix: "Options & Fixes", option: "New Options",
        uiFix: "Design & Stability", ui: "UI & Design Refresh", fix: "Bug Fixes & Stability",
      },
    },
    fr: {
      pageTitleHome: "Andromeda — Téléchargement",
      pageTitleWhatsNew: "Andromeda — Nouveautés",
      navDownload: "Télécharger",
      navWhatsNew: "Nouveautés",
      backToDownloads: "← Téléchargements",
      heroTagline: "Votre cinéma personnel.",
      loadingVersion: "Vérification de la version…",
      latestReleaseFallback: "Dernière version",
      smartCtaDefault: "Télécharger Andromeda",
      smartCtaMac: "Télécharger pour Mac",
      smartCtaWindows: "Télécharger pour Windows",
      smartCtaAndroid: "Télécharger l'APK",
      allPlatformsBtn: "Toutes les plateformes",
      fallbackNotice: "Les détails en direct sont temporairement inaccessibles. Les liens ouvrent GitHub Releases.",
      openReleasesPage: "GitHub Releases →",
      platformsTitle: "Télécharger",
      platformsSubtitle: "Applications natives pour macOS, Windows et Android TV — synchronisées sur tous vos écrans.",
      recommendedBadge: "Cet appareil",
      macKicker: "Apple Silicon · macOS 13+ · .dmg",
      macTitle: "macOS",
      macDesc: "Lecteur natif accéléré matériellement avec AirPlay et Picture-in-Picture.",
      macDownloadBtn: "Télécharger pour Mac",
      winKicker: "Windows 10 / 11 · 64 bits · .exe",
      winTitle: "Windows",
      winDesc: "Application PC native avec interface OLED sombre et synchronisation cloud.",
      winDownloadBtn: "Télécharger pour Windows",
      winDefenderNote: "Windows Defender peut afficher une alerte — cliquez sur <strong>Informations complémentaires</strong> → <strong>Exécuter quand même</strong>.",
      tvKicker: "Google TV · Android TV 8+ · .apk",
      tvTitle: "Android TV",
      tvDesc: "Interface télécommande fluide avec audio surround et mises à jour intégrées.",
      tvDownloadBtn: "Télécharger l'APK",
      tvDownloaderCodeLabel: "Code Downloader",
      tvStep1: "Installez l'app gratuite <strong>Downloader</strong> depuis Google Play sur votre Android TV.",
      tvStep2: "Entrez le code <code>{CODE}</code>, autorisez <strong>Sources inconnues</strong> une fois, puis installez.",
      tvDirectLinkToggle: "Lien direct de l'APK",
      copyBtn: "Copier",
      copied: "Copié !",
      changelogTitle: "Nouveautés",
      loadingNotes: "Chargement des notes…",
      noNotesFallback: "Consultez les notes de version directement sur GitHub Releases.",
      goDownloadBtn: "Télécharger la dernière version",
      viewAllReleases: "Historique complet sur GitHub →",
      filterAll: "Tout",
      filterFeature: "Nouveautés",
      filterUi: "Interface",
      filterOption: "Options",
      filterPerf: "Performance",
      filterFix: "Correctifs",
      footerNote: "Cinéma personnel privé",
      buildPrefix: "Build",
      releasedPrefix: "Publié le",
      categories: { feature: "Nouveauté", option: "Option", performance: "Performance", ui: "Interface", fix: "Correctif" },
      summaryTags: {
        default: "Dernière version", featurePerf: "Nouveautés & Performance", featureUi: "Nouveautés & Interface",
        featureOption: "Nouveautés & Options", featureFix: "Nouveautés & Correctifs", feature: "Nouvelles fonctionnalités",
        perfUi: "Performance & Interface", perfFix: "Performance & Stabilité", perf: "Améliorations de performance",
        optionUi: "Options & Interface", optionFix: "Options & Correctifs", option: "Nouvelles options",
        uiFix: "Interface & Stabilité", ui: "Interface & Design", fix: "Correctifs & Stabilité",
      },
    },
  };

  const ICON_DOWNLOAD =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>';
  const ICON_PLATFORMS =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>';

  const state = {
    page: document.body.dataset.page || "home",
    lang: detectInitialLanguage(),
    os: detectDeviceOs(),
    manifest: null,
    isFallback: false,
    activeFilter: "all",
    // Autonomous TV Showcase state
    appTab: "home",
    appScreen: "tab", // tab | detail | person | player
    detailTab: "more", // more | cast
    discoverGenre: "Any",
    openPopover: null,
    libraryTab: "watchlist", // watchlist | favorites | upcoming
    selectedTitle: DEMO_CATALOG[0],
    playerProgress: 12,
    introSkipped: false,
    calloutKey: "home",
  };

  function getQueryParam(key) {
    try { return new URLSearchParams(window.location.search).get(key); } catch { return null; }
  }

  function detectInitialLanguage() {
    const param = (getQueryParam("lang") || "").toLowerCase();
    if (param === "fr" || param === "en") return param;
    try {
      const saved = localStorage.getItem("andromeda_dl_lang");
      if (saved === "fr" || saved === "en") return saved;
    } catch {}
    const langs = Array.isArray(navigator.languages) && navigator.languages.length
      ? navigator.languages : [navigator.language || "en"];
    return langs.some((l) => String(l).toLowerCase().startsWith("fr")) ? "fr" : "en";
  }

  function detectDeviceOs() {
    const override = (getQueryParam("os") || "").toLowerCase();
    if (["mac", "windows", "android", "other", "ios"].includes(override)) {
      return override === "ios" ? "other" : override;
    }
    const ua = navigator.userAgent || "";
    const platform = navigator.platform || "";
    const maxTouch = navigator.maxTouchPoints || 0;
    if (/iPhone|iPad|iPod/i.test(ua) || (/Mac/i.test(platform) && maxTouch > 1)) return "other";
    if (/Android|GoogleTV|AFT|BRAVIA|SmartTV/i.test(ua)) return "android";
    if (/Win/i.test(platform) || /Windows/i.test(ua)) return "windows";
    if (/Mac/i.test(platform) || /Macintosh/i.test(ua)) return "mac";
    return "other";
  }

  function normalizeCategory(raw) {
    const s = String(raw || "").trim().toLowerCase();
    if (["feature", "feat", "new", "new_feature"].includes(s)) return "feature";
    if (["option", "opt", "setting", "new_option"].includes(s)) return "option";
    if (["performance", "perf", "speed"].includes(s)) return "performance";
    if (["ui", "design", "interface", "ux"].includes(s)) return "ui";
    if (["fix", "bug", "bugfix", "bug_fix", "hotfix"].includes(s)) return "fix";
    return null;
  }

  function parseTaggedNotes(notesText) {
    const out = [];
    for (const rawLine of String(notesText || "").split(/\r?\n/)) {
      const cleaned = rawLine.trim().replace(/^[-*•]\s*/, "");
      if (!cleaned) continue;
      const m = cleaned.match(/^\[([a-zA-Z_-]+)\]\s*(.+)$/);
      if (!m) continue;
      const cat = normalizeCategory(m[1]);
      const text = m[2].trim();
      if (cat && text) out.push({ category: cat, en: text, fr: "" });
    }
    return out;
  }

  function resolveChanges(manifest) {
    if (!manifest) return [];
    if (Array.isArray(manifest.changes) && manifest.changes.length > 0) {
      return manifest.changes
        .map((c) => ({
          category: normalizeCategory(c.category) || "fix",
          en: String(c.en || c.text || "").trim(),
          fr: String(c.fr || "").trim(),
        }))
        .filter((c) => c.en || c.fr);
    }
    return parseTaggedNotes(manifest.notes);
  }

  function computeSummaryTag(changes, dict) {
    const cats = new Set(changes.map((c) => c.category));
    if (cats.size === 0) return dict.summaryTags.default;
    const f = cats.has("feature"), o = cats.has("option"), p = cats.has("performance"), u = cats.has("ui"), x = cats.has("fix");
    if (f && p) return dict.summaryTags.featurePerf;
    if (f && u) return dict.summaryTags.featureUi;
    if (f && o) return dict.summaryTags.featureOption;
    if (f && x) return dict.summaryTags.featureFix;
    if (f) return dict.summaryTags.feature;
    if (p && u) return dict.summaryTags.perfUi;
    if (p && x) return dict.summaryTags.perfFix;
    if (p) return dict.summaryTags.perf;
    if (o && u) return dict.summaryTags.optionUi;
    if (o && x) return dict.summaryTags.optionFix;
    if (o) return dict.summaryTags.option;
    if (u && x) return dict.summaryTags.uiFix;
    if (u) return dict.summaryTags.ui;
    return dict.summaryTags.fix;
  }

  function formatBytes(bytes) {
    const n = Number(bytes);
    if (!Number.isFinite(n) || n <= 0) return "";
    const mb = n / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1024))} KB`;
  }

  function formatDate(isoString, lang) {
    if (!isoString) return "";
    const d = new Date(isoString);
    if (Number.isNaN(d.getTime())) return "";
    try {
      return new Intl.DateTimeFormat(lang === "fr" ? "fr-CA" : "en-US", {
        year: "numeric", month: "short", day: "numeric",
      }).format(d);
    } catch { return isoString.slice(0, 10); }
  }

  function isSafeUrl(u) {
    const s = String(u || "").trim();
    return s.startsWith("https://") || s.startsWith("http://127.0.0.1") || s.startsWith("http://localhost");
  }

  function withCacheBuster(url) {
    return `${url}${url.includes("?") ? "&" : "?"}t=${Date.now()}`;
  }

  function hasAnyDownloadUrl(m) {
    if (!m || !m.platforms) return false;
    const p = m.platforms;
    return isSafeUrl(p.mac?.dmgUrl) || isSafeUrl(p.windows?.downloadUrl) ||
      isSafeUrl(p.windows?.url) || isSafeUrl(p["windows-x86_64"]?.url) || isSafeUrl(p.androidTv?.downloadUrl);
  }

  async function fetchJsonWithTimeout(url, timeoutMs = 6000) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetch(withCacheBuster(url), { cache: "no-store", signal: controller.signal });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      return await resp.json();
    } finally { clearTimeout(timer); }
  }

  function manifestFromGithubApi(release) {
    if (!release || typeof release !== "object" || !release.tag_name) return null;
    const assets = Array.isArray(release.assets) ? release.assets : [];
    const findAsset = (suffix) => assets.find((a) => String(a.name || "").toLowerCase().endsWith(suffix));
    const macDmg = findAsset(".dmg");
    const winExe = findAsset(".exe");
    const apk = findAsset(".apk");
    const version = String(release.tag_name).replace(/^v/, "").trim();
    const buildMatch = String(release.body || "").match(/Build\s+(\d+)/i);
    const changes = parseTaggedNotes(release.body || "");
    return {
      version,
      versionCode: buildMatch ? Number.parseInt(buildMatch[1], 10) : 0,
      pub_date: release.published_at || "",
      notes: changes.map((c) => `[${c.category}] ${c.en}`).join("\n"),
      changes,
      platforms: {
        mac: { dmgUrl: macDmg?.browser_download_url || "", dmgSizeBytes: macDmg?.size || 0 },
        windows: { downloadUrl: winExe?.browser_download_url || "", sizeBytes: winExe?.size || 0 },
        androidTv: { downloadUrl: apk?.browser_download_url || "", sizeBytes: apk?.size || 0 },
      },
    };
  }

  async function loadManifest() {
    const explicitManifest = getQueryParam("manifest");
    if (explicitManifest) {
      if (explicitManifest === "offline") throw new Error("Simulated offline mode");
      const data = await fetchJsonWithTimeout(explicitManifest, 5000);
      if (!data || !data.version) throw new Error("Invalid manifest");
      return data;
    }

    const isLocalHost = ["localhost", "127.0.0.1"].includes(window.location.hostname);
    const candidates = isLocalHost
      ? [CONFIG.cloudManifestUrl, "../releases/latest.json"]
      : [CONFIG.cloudManifestUrl, "./latest.json"];

    let bestPartial = null;
    for (const url of candidates) {
      try {
        const data = await fetchJsonWithTimeout(url, 5500);
        if (data && data.version) {
          if (hasAnyDownloadUrl(data)) return data;
          if (!bestPartial) bestPartial = data;
        }
      } catch {}
    }

    try {
      const ghRelease = await fetchJsonWithTimeout(
        `https://api.github.com/repos/${CONFIG.githubRepo}/releases/latest`, 5500
      );
      const ghManifest = manifestFromGithubApi(ghRelease);
      if (ghManifest && ghManifest.version) {
        if (bestPartial && bestPartial.version === ghManifest.version && Array.isArray(bestPartial.changes) && bestPartial.changes.length) {
          ghManifest.changes = bestPartial.changes;
          ghManifest.notes = bestPartial.notes || ghManifest.notes;
        }
        return ghManifest;
      }
    } catch {}

    if (bestPartial) return bestPartial;
    throw new Error("Unable to load release manifest");
  }

  async function copyText(text, triggerBtn) {
    if (!text) return;
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
      } else {
        const ta = document.createElement("textarea");
        ta.value = text;
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        document.execCommand("copy");
        document.body.removeChild(ta);
      }
      if (triggerBtn) {
        triggerBtn.textContent = I18N[state.lang].copied;
        triggerBtn.classList.add("is-copied");
        clearTimeout(triggerBtn._copyTimer);
        triggerBtn._copyTimer = setTimeout(() => {
          triggerBtn.textContent = I18N[state.lang].copyBtn;
          triggerBtn.classList.remove("is-copied");
        }, 1800);
      }
    } catch {}
  }

  /* ========================================================================
     Dynamic Side Callouts (synced to active TV scene)
     ======================================================================== */
  function updateSideCallouts() {
    // Side callouts removed per design
  }

  /* ========================================================================
     Autonomous Andromeda Front-End Renderer (inside OLED TV)
     ======================================================================== */
  function renderAndromedaApp() {
    if (state.page !== "home") return;
    const viewport = document.getElementById("appViewport");
    const topbar = document.getElementById("appTopbar");
    if (!viewport || !topbar) return;

    const showTopbar = state.appScreen === "tab";
    topbar.classList.toggle("is-hidden", !showTopbar);
    document.querySelectorAll(".app-tab").forEach((btn) => {
      btn.classList.toggle("is-active", btn.dataset.appTab === state.appTab);
    });

    if (state.appScreen === "detail") {
      updateSideCallouts("detail");
      renderAppDetail(viewport, state.selectedTitle);
      return;
    }
    if (state.appScreen === "person") {
      updateSideCallouts("person");
      renderAppPerson(viewport);
      return;
    }
    if (state.appScreen === "player") {
      updateSideCallouts("player");
      renderAppPlayer(viewport, state.selectedTitle);
      return;
    }

    if (state.appTab === "home") { updateSideCallouts("home"); renderAppHome(viewport); }
    else if (state.appTab === "discover") { updateSideCallouts("discover"); renderAppDiscover(viewport); }
    else if (state.appTab === "sports") { updateSideCallouts("sports"); renderAppSports(viewport); }
    else if (state.appTab === "library") { updateSideCallouts("library"); renderAppLibrary(viewport); }
  }

  function renderRatingsHtml(item) {
    const tmdbPart = item.tmdb && item.tmdb !== item.imdb
      ? `<span class="app-rating-badge"><img src="./assets/rating_tmdb.png" alt="TMDB">${item.tmdb}</span>`
      : "";
    return `
      <span class="app-rating-badge"><img src="./assets/rating_imdb.png" alt="IMDb">${item.imdb}</span>
      <span class="app-rating-badge"><img src="./assets/rating_rt.png" alt="RT">${item.rt}</span>
      ${tmdbPart}
    `;
  }

  function renderAppHome(viewport) {
    const hero = DEMO_CATALOG[0];
    const metaRight = ["Movie", hero.year, hero.runtime, hero.genres].join(" · ");

    viewport.innerHTML = `
      <div class="app-home">
        <div class="app-hero-bg" style="background-image:url('${hero.backdrop}')"></div>
        <div class="app-hero-content">
          <div class="app-hero-text">
            <h3 class="app-hero-title">${hero.title}</h3>
            <div class="app-meta-line">
              ${renderRatingsHtml(hero)}
              <span>· ${metaRight}</span>
            </div>
            <p class="app-synopsis">${hero.synopsis}</p>
            <div class="app-actions">
              <button type="button" class="app-btn app-btn-primary" data-demo-target="hero-play">▶ Play</button>
              <button type="button" class="app-btn" data-demo-target="hero-details">ⓘ Details</button>
            </div>
          </div>
          <div class="app-hero-pager">
            <span class="pager-dot is-active"></span>
            <span class="pager-dot"></span>
            <span class="pager-dot"></span>
            <span class="pager-dot"></span>
          </div>
        </div>

        <div class="app-row-block">
          <div class="app-row-heading">Trending Now</div>
          <div class="app-landscape-row">
            ${DEMO_CATALOG.slice(0, 4).map((item) => `
              <div class="app-land-card">
                <img src="${item.backdrop}" alt="${item.title}">
                <div class="app-land-overlay">
                  <span class="app-land-title">${item.title}</span>
                  <span class="app-land-meta">★ ${item.imdb} · ${item.year}</span>
                </div>
              </div>
            `).join("")}
          </div>
        </div>
      </div>
    `;
  }

  function renderAppDetail(viewport, item) {
    const metaRight = ["Movie", item.year, item.runtime, item.genres].join(" · ");
    const isCast = state.detailTab === "cast";

    viewport.innerHTML = `
      <div class="app-detail-scroll" id="detailScrollBox">
        <div class="app-detail-hero">
          <div class="app-hero-bg" style="background-image:url('${item.backdrop}')"></div>
          <button type="button" class="app-back-circle" data-demo-target="detail-back" aria-label="Back">‹</button>

          <div class="app-detail-body">
            <h3 class="app-hero-title">${item.title}</h3>
            <div class="app-meta-line">
              ${renderRatingsHtml(item)}
              <span>· ${metaRight}</span>
            </div>
            <p class="app-synopsis">${item.synopsis}</p>
            <div class="app-meta-line" style="color:rgba(255,255,255,0.56)">Directed by ${item.director}</div>
            <div class="app-actions">
              <button type="button" class="app-btn app-btn-primary" data-demo-target="detail-play">▶ Play</button>
              <span class="app-btn">Trailer</span>
              <span class="app-btn">Watch Together</span>
              <span class="app-btn app-btn-icon-only">☰</span>
            </div>
          </div>
        </div>

        <div class="app-detail-below">
          <div class="app-detail-tabs" style="margin-top:0">
            <button type="button" class="app-detail-tab-btn ${!isCast ? "is-active" : ""}" data-demo-target="tab-more">More like this</button>
            <button type="button" class="app-detail-tab-btn ${isCast ? "is-active" : ""}" data-demo-target="tab-cast">Cast</button>
          </div>

          ${!isCast ? `
            <div>
              <div class="app-row-heading">Dune Collection</div>
              <div class="app-collection-row">
                <div class="app-coll-card">
                  <div class="app-coll-poster"><img src="https://image.tmdb.org/t/p/w500/d5NXSklXo0qyIYkgV94XAgMIckC.jpg" alt="Dune"></div>
                  <span class="app-coll-label">Film 1</span>
                </div>
                <div class="app-coll-card">
                  <div class="app-coll-poster is-here"><img src="https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg" alt="Dune: Part Two"></div>
                  <span class="app-coll-label is-here">You're here</span>
                </div>
              </div>
            </div>
            <div>
              <div class="app-row-heading">More like this</div>
              <div class="app-poster-grid">
                ${DEMO_CATALOG.slice(1, 7).map((m) => `
                  <div class="app-poster-card">
                    <div class="app-poster-img-wrap"><img src="${m.poster}" alt="${m.title}"></div>
                  </div>
                `).join("")}
              </div>
            </div>
          ` : `
            <div class="app-cast-grid">
              ${item.cast.map((c) => `
                <button type="button" class="app-cast-item" ${c.id === "denis" ? 'data-demo-target="cast-denis"' : ""}>
                  <div class="app-cast-avatar">
                    ${c.photo ? `<img src="${c.photo}" alt="${c.name}">` : `<span>${c.initials || c.name.slice(0, 2)}</span>`}
                  </div>
                  <span class="app-cast-name">${c.name}</span>
                  <span class="app-cast-role ${c.isDirector ? "is-director" : ""}">${c.role}</span>
                </button>
              `).join("")}
            </div>
          `}
        </div>
      </div>
    `;
  }

  function renderAppPerson(viewport) {
    const films = [
      DEMO_CATALOG[0], // Dune: Part Two (2024)
      DEMO_CATALOG[5], // Dune (2021)
      DEMO_CATALOG[3], // Blade Runner 2049 (2017)
      DEMO_CATALOG[4], // Arrival (2016)
      DEMO_CATALOG[6], // Prisoners (2013)
    ];
    viewport.innerHTML = `
      <div class="app-person">
        <div class="app-person-header">
          <button type="button" class="app-back-circle" data-demo-target="person-back" aria-label="Back">‹</button>
          <div class="app-person-photo">
            <img src="https://image.tmdb.org/t/p/w300/zdDx9Xs93UIrJFWYApYR28J8M6b.jpg" alt="Denis Villeneuve">
          </div>
          <div>
            <h3 class="app-person-name">Denis Villeneuve</h3>
            <div class="app-person-meta">Directing · Born 1967-10-03 · Gentilly, Québec, Canada · 38 films · 12 series</div>
            <p class="app-person-bio">French-Canadian filmmaker acclaimed for Dune, Blade Runner 2049, Arrival, Prisoners, and Sicario.</p>
          </div>
        </div>

        <div class="app-pills-bar">
          <span class="app-filter-pill is-active">Known for</span>
          <span class="app-filter-pill">Movies (38)</span>
          <span class="app-filter-pill">Series (12)</span>
        </div>

        <div class="app-fav-row">
          ${films.map((m) => `
            <div class="app-poster-card">
              <div class="app-poster-img-wrap"><img src="${m.poster}" alt="${m.title}"></div>
              <span class="app-poster-name">${m.title}</span>
              <span class="app-poster-sub">${m.year}</span>
            </div>
          `).join("")}
        </div>
      </div>
    `;
  }

  function renderAppPlayer(viewport, item) {
    const timeStr = state.introSkipped ? "03:45" : "01:18";
    viewport.innerHTML = `
      <div class="app-player">
        <div class="app-hero-bg" style="background-image:url('${item.backdrop}')"></div>

        <div class="app-player-top">
          <div class="app-player-left">
            <button type="button" class="app-back-circle" data-demo-target="player-back" aria-label="Back">‹</button>
            <span class="app-player-title">${item.title}</span>
          </div>
          <div class="app-xray-chip">
            <span class="app-xray-tag">X-RAY</span>
            <span>Timothée Chalamet · Zendaya</span>
          </div>
        </div>

        <div class="app-player-bottom">
          ${!state.introSkipped ? `<button type="button" class="app-skip-pill" data-demo-target="skip-intro">⏭ Skip Intro</button>` : ""}
          <div class="app-scrubber">
            <div class="app-scrubber-fill" style="width:${state.playerProgress}%"></div>
          </div>
          <div class="app-scrubber-row">
            <span>${timeStr}</span>
            <span>4K HDR · English · Subtitles: Off</span>
            <span>${item.runtime}</span>
          </div>
        </div>
      </div>
    `;
  }

  function renderAppDiscover(viewport) {
    const items = state.discoverGenre === "Any"
      ? DEMO_CATALOG
      : DEMO_CATALOG.filter((m) => m.genreList.includes(state.discoverGenre));
    const genres = ["Any", "Sci-Fi", "Drama", "Action", "Thriller", "Adventure"];

    viewport.innerHTML = `
      <div class="app-catalog">
        <div class="app-catalog-head">
          <div>
            <div class="app-kicker">LIVE TMDB CATALOG</div>
            <h3 class="app-catalog-title">All Movies & TV Shows</h3>
          </div>
          <div class="app-seg-group">
            <span class="app-seg-btn is-active">All</span>
            <span class="app-seg-btn">Movies</span>
            <span class="app-seg-btn">TV Shows</span>
          </div>
        </div>

        <div class="app-pills-bar">
          <div class="app-filter-wrap">
            <button type="button" class="app-filter-pill ${state.discoverGenre !== "Any" ? "has-value" : ""}" data-demo-target="disc-genre">
              ${state.discoverGenre !== "Any" ? `Genre: ${state.discoverGenre} ▾` : "Genre ▾"}
            </button>
            ${state.openPopover === "genre" ? `
              <div class="app-filter-popover">
                ${genres.map((g) => `
                  <button type="button" class="app-popover-item ${state.discoverGenre === g ? "is-selected" : ""}" data-demo-target="genre-${g}">
                    <span>${g}</span>${state.discoverGenre === g ? "<span>✓</span>" : ""}
                  </button>
                `).join("")}
              </div>
            ` : ""}
          </div>
          <span class="app-filter-pill">Year ▾</span>
          <span class="app-filter-pill">Service ▾</span>
          <span class="app-filter-pill">Rating ▾</span>
        </div>

        <div class="app-poster-grid">
          ${(items.length ? items : DEMO_CATALOG).slice(0, 12).map((item) => `
            <div class="app-poster-card">
              <div class="app-poster-img-wrap"><img src="${item.poster}" alt="${item.title}"></div>
              <span class="app-poster-name">${item.title}</span>
              <span class="app-poster-sub">★ ${item.imdb} · ${item.year}</span>
            </div>
          `).join("")}
        </div>
      </div>
    `;
  }

  function renderAppSports(viewport) {
    const sports = ["All", "Football", "Basketball", "Hockey", "Motorsport", "MMA"];
    viewport.innerHTML = `
      <div class="app-catalog">
        <div class="app-catalog-head">
          <div>
            <div class="app-kicker">LIVE STREAMS</div>
            <h3 class="app-catalog-title">Live Sports</h3>
          </div>
          <span class="app-fav-teams-pill">★ Pick Your Favorite Teams</span>
        </div>

        <div class="app-pills-bar">
          ${sports.map((s, idx) => `<span class="app-filter-pill ${idx === 0 ? "is-active" : ""}">${s}</span>`).join("")}
        </div>

        <div class="app-sports-grid">
          ${LIVE_SPORTS_DEMO.map((m) => `
            <div class="app-sport-card">
              <img class="app-sport-thumb" src="${m.thumb}" alt="${m.match}">
              <div class="app-sport-overlay">
                <div class="app-sport-top">
                  <span class="app-sport-league">${m.league}</span>
                  <span class="app-live-pill"><span class="app-live-dot"></span>LIVE</span>
                </div>
                <div>
                  <div class="app-sport-match">${m.match}</div>
                  <div class="app-sport-meta">${m.meta}</div>
                </div>
              </div>
            </div>
          `).join("")}
        </div>
      </div>
    `;
  }

  function renderAppLibrary(viewport) {
    const t = state.libraryTab;
    let bodyHtml = "";

    if (t === "watchlist") {
      bodyHtml = `
        <div class="app-poster-grid">
          ${DEMO_CATALOG.slice(0, 12).map((item) => `
            <div class="app-poster-card">
              <div class="app-poster-img-wrap"><img src="${item.poster}" alt="${item.title}"></div>
              <span class="app-poster-name">${item.title}</span>
              <span class="app-poster-sub">${item.year} · Movie</span>
            </div>
          `).join("")}
        </div>
      `;
    } else if (t === "favorites") {
      bodyHtml = `
        <div>
          <div class="app-fav-section-title">Favorite Movies</div>
          <div class="app-fav-row">
            ${FAV_MOVIES.map((m) => `
              <div class="app-poster-card">
                <div class="app-poster-img-wrap">
                  <img src="${m.poster}" alt="${m.title}">
                  <span class="app-rank-badge">${m.rank}</span>
                  <span class="app-check-badge">✓</span>
                </div>
                <span class="app-poster-name">${m.title}</span>
              </div>
            `).join("")}
          </div>
          <div class="app-fav-section-title" style="margin-top:8px">Favorite TV Shows</div>
          <div class="app-fav-row">
            ${FAV_SHOWS.map((m) => `
              <div class="app-poster-card">
                <div class="app-poster-img-wrap">
                  <img src="${m.poster}" alt="${m.title}">
                  <span class="app-rank-badge">${m.rank}</span>
                  <span class="app-check-badge">✓</span>
                </div>
                <span class="app-poster-name">${m.title}</span>
              </div>
            `).join("")}
          </div>
        </div>
      `;
    } else {
      bodyHtml = `
        <div>
          <div class="app-fav-section-title">Upcoming Movies</div>
          <div class="app-fav-row">
            ${UPCOMING_MOVIES.map((m) => `
              <div class="app-poster-card">
                <div class="app-poster-img-wrap">
                  <img src="${m.poster}" alt="${m.title}">
                  <span class="app-unreleased-badge">UNRELEASED</span>
                </div>
                <span class="app-poster-name">${m.title}</span>
                <span class="app-poster-sub" style="color:#fbbf24">${m.date}</span>
              </div>
            `).join("")}
          </div>
          <div class="app-fav-section-title" style="margin-top:8px">Upcoming TV Shows</div>
          <div class="app-fav-row">
            ${UPCOMING_TV.map((m) => `
              <div class="app-poster-card">
                <div class="app-poster-img-wrap">
                  <img src="${m.poster}" alt="${m.title}">
                  <span class="app-unreleased-badge">UNRELEASED</span>
                </div>
                <span class="app-poster-name">${m.title}</span>
                <span class="app-poster-sub" style="color:#fbbf24">${m.date}</span>
              </div>
            `).join("")}
          </div>
        </div>
      `;
    }

    viewport.innerHTML = `
      <div class="app-catalog" style="gap:8px">
        <div class="app-lib-stats">
          <div class="app-stat-box">
            <span class="app-stat-icon st-red">🎬</span>
            <div><div class="app-stat-num">303</div><div class="app-stat-lbl">Total Movies Watched</div></div>
          </div>
          <div class="app-stat-box">
            <span class="app-stat-icon st-purp">📺</span>
            <div><div class="app-stat-num">1468</div><div class="app-stat-lbl">Total Episodes Watched</div></div>
          </div>
          <div class="app-stat-box">
            <span class="app-stat-icon st-blue">⏱</span>
            <div><div class="app-stat-num">2567h</div><div class="app-stat-lbl">Total Hours Watched</div></div>
          </div>
        </div>

        <div class="app-pills-bar">
          <button type="button" class="app-lib-pill ${t === "watchlist" ? "is-watchlist" : ""}" data-demo-target="lib-watchlist">★ Watchlist <span class="app-lib-count">86</span></button>
          <span class="app-lib-pill">✓ Watched <span class="app-lib-count">364</span></span>
          <button type="button" class="app-lib-pill ${t === "favorites" ? "is-favorites" : ""}" data-demo-target="lib-favorites">♥ Favorites <span class="app-lib-count">10</span></button>
          <button type="button" class="app-lib-pill ${t === "upcoming" ? "is-upcoming" : ""}" data-demo-target="lib-upcoming">📅 Upcoming <span class="app-lib-count">18</span></button>
        </div>

        ${bodyHtml}
      </div>
    `;
  }

  /* ========================================================================
     Seamless Non-Stop Autonomous Ghost Cursor Loop
     ======================================================================== */
  function startAutonomousLoop() {
    if (state.page !== "home") return;
    const app = document.getElementById("andromedaApp");
    const cursor = document.getElementById("ghostCursor");
    if (!app || !cursor) return;

    const wait = (ms) => new Promise((res) => setTimeout(res, ms));

    const moveAndClick = async (selector, onClick, pauseBefore = 800, pauseAfter = 1400) => {
      const el = app.querySelector(selector);
      if (el) {
        const appRect = app.getBoundingClientRect();
        const elRect = el.getBoundingClientRect();
        if (appRect.width && elRect.width) {
          const x = Math.round(elRect.left - appRect.left + elRect.width * 0.5);
          const y = Math.round(elRect.top - appRect.top + elRect.height * 0.5);
          cursor.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        }
      }
      await wait(pauseBefore);
      cursor.classList.remove("is-clicking");
      void cursor.offsetWidth;
      cursor.classList.add("is-clicking");
      if (onClick) onClick();
      renderAndromedaApp();
      await wait(pauseAfter);
    };

    const smoothScrollDetail = async (targetY, duration = 900) => {
      const box = document.getElementById("detailScrollBox");
      if (!box) return;
      const startY = box.scrollTop;
      const diff = targetY - startY;
      const startTime = performance.now();
      await new Promise((resolve) => {
        function step(now) {
          const p = Math.min(1, (now - startTime) / duration);
          const ease = 1 - Math.pow(1 - p, 3);
          box.scrollTop = startY + diff * ease;
          if (p < 1) requestAnimationFrame(step);
          else resolve();
        }
        requestAnimationFrame(step);
      });
    };

    (async function loop() {
      await wait(2200);
      while (true) {
        // 1. From Home -> open Dune: Part Two Details
        await moveAndClick('[data-demo-target="hero-details"]', () => {
          state.selectedTitle = DEMO_CATALOG[0];
          state.detailTab = "more";
          state.appScreen = "detail";
        }, 1150, 1800);

        // 2. Smoothly scroll down to reveal Dune Collection & More like this
        await smoothScrollDetail(240, 1200);
        await wait(2200);

        // 3. Click Cast tab -> reveal circular director & actor portraits
        await moveAndClick('[data-demo-target="tab-cast"]', () => {
          state.detailTab = "cast";
        }, 1050, 1900);

        await smoothScrollDetail(230, 350);
        await wait(1100);

        // 4. Click Denis Villeneuve -> open full Person Filmography page
        await moveAndClick('[data-demo-target="cast-denis"]', () => {
          state.appScreen = "person";
        }, 1100, 3000);

        // 5. Back to Detail -> Click Play -> Skip Intro
        await moveAndClick('[data-demo-target="person-back"]', () => {
          state.appScreen = "detail";
          state.detailTab = "more";
        }, 1050, 1300);

        await moveAndClick('[data-demo-target="detail-play"]', () => {
          state.appScreen = "player";
          state.introSkipped = false;
          state.playerProgress = 12;
        }, 1050, 2100);

        await moveAndClick('[data-demo-target="skip-intro"]', () => {
          state.introSkipped = true;
          state.playerProgress = 28;
        }, 1100, 2200);

        // 6. Back to Home -> Discover -> Genre dropdown -> Sci-Fi
        await moveAndClick('[data-demo-target="player-back"]', () => {
          state.appScreen = "tab";
          state.appTab = "home";
        }, 1000, 1100);

        await moveAndClick('[data-app-tab="discover"]', () => {
          state.appTab = "discover";
          state.discoverGenre = "Any";
          state.openPopover = null;
        }, 1050, 1400);

        await moveAndClick('[data-demo-target="disc-genre"]', () => {
          state.openPopover = "genre";
        }, 1000, 1500);

        await moveAndClick('[data-demo-target="genre-Sci-Fi"]', () => {
          state.discoverGenre = "Sci-Fi";
          state.openPopover = null;
        }, 1000, 2300);

        // 7. Live Sports (with Pick Your Favorite Teams + 6 real cards)
        await moveAndClick('[data-app-tab="sports"]', () => {
          state.appTab = "sports";
        }, 1100, 3000);

        // 8. Library (SIMKL): Watchlist -> Favorites -> Upcoming
        await moveAndClick('[data-app-tab="library"]', () => {
          state.appTab = "library";
          state.libraryTab = "watchlist";
        }, 1100, 2200);

        await moveAndClick('[data-demo-target="lib-favorites"]', () => {
          state.libraryTab = "favorites";
        }, 1050, 3000);

        await moveAndClick('[data-demo-target="lib-upcoming"]', () => {
          state.libraryTab = "upcoming";
        }, 1050, 3000);

        // 9. Clean return to Home before restarting loop!
        await moveAndClick('[data-app-tab="home"]', () => {
          state.appTab = "home";
          state.appScreen = "tab";
        }, 1100, 2600);
      }
    })();
  }

  /* ========================================================================
     Downloads & What's New
     ======================================================================== */
  function applyStaticTranslations() {
    const dict = I18N[state.lang];
    document.documentElement.lang = state.lang;
    document.title = state.page === "whats-new" ? dict.pageTitleWhatsNew : dict.pageTitleHome;

    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.setAttribute("aria-pressed", btn.dataset.lang === state.lang ? "true" : "false");
    });

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (!key || !(key in dict)) return;
      let val = dict[key];
      if (typeof val !== "string") return;
      if (key === "tvStep2") val = val.replace("{CODE}", DOWNLOADER_CODE);
      if (val.includes("<")) el.innerHTML = val;
      else el.textContent = val;
    });

    updateSideCallouts(state.calloutKey);
  }

  function renderVersionMeta() {
    const dict = I18N[state.lang];
    const versionText = document.getElementById("versionText");
    if (!versionText) return;
    const m = state.manifest;
    if (m && m.version) {
      const buildPart = m.versionCode ? ` · ${dict.buildPrefix} ${m.versionCode}` : "";
      versionText.textContent = `Andromeda v${m.version}${buildPart}`;
    } else if (state.isFallback) {
      versionText.textContent = dict.latestReleaseFallback;
    }
  }

  function renderHomeDownloadCards() {
    if (state.page !== "home") return;
    const dict = I18N[state.lang];
    const m = state.manifest;
    const mac = m?.platforms?.mac || {};
    const win = m?.platforms?.windows || {};
    const winArch = m?.platforms?.["windows-x86_64"] || {};
    const tv = m?.platforms?.androidTv || {};

    const macPrimaryUrl = isSafeUrl(mac.dmgUrl) ? mac.dmgUrl : CONFIG.releasesLatestPage;
    const winPrimaryUrl = [win.installerUrl, win.downloadUrl, win.url, winArch.url].find(isSafeUrl) || CONFIG.releasesLatestPage;
    const tvPrimaryUrl = [tv.downloadUrl, tv.url].find(isSafeUrl) || CONFIG.permanentApkUrl;

    const macSize = formatBytes(mac.dmgSizeBytes || mac.sizeBytes);
    const winSize = formatBytes(win.sizeBytes || winArch.sizeBytes);
    const tvSize = formatBytes(tv.sizeBytes);

    const setCard = (btnId, sizeId, url, sizeStr) => {
      const btn = document.getElementById(btnId);
      const chip = document.getElementById(sizeId);
      if (btn) btn.href = url;
      if (chip) { chip.textContent = sizeStr; chip.hidden = !sizeStr; }
    };

    setCard("macDownloadBtn", "macSizeChip", macPrimaryUrl, macSize);
    setCard("winDownloadBtn", "winSizeChip", winPrimaryUrl, winSize);
    setCard("tvDownloadBtn", "tvSizeChip", tvPrimaryUrl, tvSize);

    const smartBtn = document.getElementById("smartCtaBtn");
    const smartIcon = document.getElementById("smartCtaIcon");
    const smartLabel = document.getElementById("smartCtaLabel");
    const smartSize = document.getElementById("smartCtaSize");

    if (smartBtn && smartLabel) {
      if (state.os === "mac") {
        smartBtn.href = macPrimaryUrl;
        smartLabel.textContent = dict.smartCtaMac;
        if (smartIcon) smartIcon.innerHTML = ICON_DOWNLOAD;
        if (smartSize) { smartSize.textContent = macSize ? `· ${macSize}` : ""; smartSize.hidden = !macSize; }
      } else if (state.os === "windows") {
        smartBtn.href = winPrimaryUrl;
        smartLabel.textContent = dict.smartCtaWindows;
        if (smartIcon) smartIcon.innerHTML = ICON_DOWNLOAD;
        if (smartSize) { smartSize.textContent = winSize ? `· ${winSize}` : ""; smartSize.hidden = !winSize; }
      } else if (state.os === "android") {
        smartBtn.href = tvPrimaryUrl;
        smartLabel.textContent = dict.smartCtaAndroid;
        if (smartIcon) smartIcon.innerHTML = ICON_DOWNLOAD;
        if (smartSize) { smartSize.textContent = tvSize ? `· ${tvSize}` : ""; smartSize.hidden = !tvSize; }
      } else {
        smartBtn.href = "#platforms";
        smartLabel.textContent = dict.smartCtaDefault;
        if (smartIcon) smartIcon.innerHTML = ICON_PLATFORMS;
        if (smartSize) smartSize.hidden = true;
      }
    }

    document.querySelectorAll(".bento-card").forEach((card) => {
      const match = card.dataset.platform === state.os;
      card.classList.toggle("is-recommended", match);
      const pill = card.querySelector("[data-recommended-for]");
      if (pill) pill.hidden = !match;
    });

    const codeBox = document.getElementById("downloaderCodeBox");
    const codeVal = document.getElementById("downloaderCodeValue");
    if (DOWNLOADER_CODE && codeBox && codeVal) {
      codeVal.textContent = DOWNLOADER_CODE;
      codeBox.hidden = false;
    }

    const fallbackBanner = document.getElementById("fallbackBanner");
    if (fallbackBanner) fallbackBanner.hidden = !state.isFallback;
  }

  function renderWhatsNewPage() {
    if (state.page !== "whats-new") return;
    const dict = I18N[state.lang];
    const m = state.manifest;
    const dateLine = document.getElementById("changelogDateLine");
    const summaryPill = document.getElementById("highlightSummaryPill");
    const list = document.getElementById("changesList");
    if (!list) return;

    const changes = resolveChanges(m);
    if (dateLine && m?.pub_date) {
      const formatted = formatDate(m.pub_date, state.lang);
      dateLine.textContent = formatted ? `${dict.releasedPrefix} ${formatted}` : "";
    }
    if (summaryPill) {
      summaryPill.textContent = computeSummaryTag(changes, dict);
      summaryPill.hidden = changes.length === 0;
    }

    const filtered = state.activeFilter === "all"
      ? changes
      : changes.filter((c) => c.category === state.activeFilter);

    list.innerHTML = "";
    if (!filtered.length) {
      const li = document.createElement("li");
      li.className = "change-skeleton";
      li.textContent = dict.noNotesFallback;
      list.appendChild(li);
      return;
    }

    for (const item of filtered) {
      const li = document.createElement("li");
      li.className = "change-item";

      const badge = document.createElement("span");
      badge.className = `change-badge cat-${item.category}`;
      badge.textContent = dict.categories[item.category] || item.category;

      const text = document.createElement("span");
      text.className = "change-text";
      text.textContent = (state.lang === "fr" && item.fr) ? item.fr : item.en;

      li.append(badge, text);
      list.appendChild(li);
    }
  }

  function bindGlobalEvents() {
    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const next = btn.dataset.lang === "fr" ? "fr" : "en";
        if (next === state.lang) return;
        state.lang = next;
        try { localStorage.setItem("andromeda_dl_lang", next); } catch {}
        applyStaticTranslations();
        renderVersionMeta();
        renderHomeDownloadCards();
        renderWhatsNewPage();
      });
    });

    const copyCodeBtn = document.getElementById("copyCodeBtn");
    if (copyCodeBtn) copyCodeBtn.addEventListener("click", () => copyText(DOWNLOADER_CODE, copyCodeBtn));

    const copyTvUrlBtn = document.getElementById("copyTvUrlBtn");
    const tvUrlInput = document.getElementById("tvDirectUrlInput");
    if (copyTvUrlBtn && tvUrlInput) {
      copyTvUrlBtn.addEventListener("click", () => copyText(tvUrlInput.value, copyTvUrlBtn));
    }

    document.querySelectorAll(".filter-pill").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.activeFilter = btn.dataset.filter || "all";
        document.querySelectorAll(".filter-pill").forEach((b) => {
          b.classList.toggle("is-active", b === btn);
        });
        renderWhatsNewPage();
      });
    });
  }

  async function init() {
    applyStaticTranslations();
    bindGlobalEvents();
    renderAndromedaApp();
    startAutonomousLoop();

    try {
      state.manifest = await loadManifest();
      state.isFallback = false;
    } catch {
      state.manifest = null;
      state.isFallback = true;
    }

    renderVersionMeta();
    renderHomeDownloadCards();
    renderWhatsNewPage();
  }

  init();
})();
