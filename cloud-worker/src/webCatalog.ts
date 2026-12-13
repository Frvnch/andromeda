/**
 * Authenticated Web App (PWA) Catalog Engine — 1:1 feature parity with Andromeda Mac & Android TV:
 * - Home Showcase Hero (TMDB Trending Today + clearlogos + YouTube trailers) & all 9 Home thematic rows
 * - Movies (8 rows), TV Series (6 rows), Anime (7 batched AniList rows), Documentary (6 rows)
 * - Live TMDB Discover (All | Movies | TV Shows | Networks & Studios, 24 genres, 5 sorts, infinite pagination)
 * - 11 Streaming Networks & 10 Film Studios dedicated Brand Catalogs
 * - Full Cinematic Detail metadata (clearlogo, YouTube trailer, cast, real Season/Episode stills & air dates)
 * - Live Sports powered by Admin-configured Stremio sports add-ons with proxied stream signing
 * - Automatic IMDb dataset rating overlay from D1 (`imdb_ratings`, strictly read-only)
 */

import { lookupImdbRatings } from "./imdbRatings";
import {
  buildProxiedStreamUrl,
  isSsrfSafeHttpUrl,
  sanitizeProxyHeaders,
  signStreamToken,
} from "./streamProxy";

export interface WebMediaItem {
  id: string;
  tmdbId?: number;
  imdbId?: string;
  type: "movie" | "series";
  title: string;
  overview: string;
  year: string;
  releaseDate: string;
  rating: number | null;
  ratingSource?: "imdb" | "tmdb" | "anilist";
  posterUrl: string;
  backdropUrl: string;
  logoUrl?: string;
  trailerYoutubeId?: string;
  genres: string[];
  isUnreleased?: boolean;
  isNewSeason?: boolean;
  isAnime?: boolean;
  isDocumentary?: boolean;
  badgeLabel?: string;
  // Live Sports fields
  isLiveEvent?: boolean;
  isLiveNow?: boolean;
  sportCategory?: string;
  startLabel?: string;
  addonId?: string;
  stremioType?: string;
  stremioId?: string;
}

export interface WebCatalogRow {
  id: string;
  titleEn: string;
  titleFr: string;
  mediaType: "movie" | "series";
  category?: string;
  items: WebMediaItem[];
}

export interface BrandDefinition {
  id: string;
  name: string;
  kind: "network" | "studio";
  monogram: string;
  accentHex: string;
  tmdbNetworkId?: number;
  tmdbCompanyId?: number;
  tvQuery: Record<string, string>;
  movieQuery: Record<string, string>;
  supportsMovies: boolean;
  supportsTv: boolean;
  defaultMediaFilter: "all" | "movies" | "tv";
}

export interface SportsAddonConfig {
  id: string;
  manifestUrl: string;
  name: string;
  enabled: boolean;
}

export const DISCOVER_GENRES: Array<{ id: number; nameEn: string; nameFr: string; elfhostedName: string }> = [
  { id: 10759, nameEn: "Action & Adventure", nameFr: "Action & Aventure", elfhostedName: "Action & Adventure" },
  { id: 28, nameEn: "Action", nameFr: "Action", elfhostedName: "Action" },
  { id: 12, nameEn: "Adventure", nameFr: "Aventure", elfhostedName: "Adventure" },
  { id: 16, nameEn: "Animation", nameFr: "Animation", elfhostedName: "Animation" },
  { id: 35, nameEn: "Comedy", nameFr: "Comédie", elfhostedName: "Comedy" },
  { id: 80, nameEn: "Crime", nameFr: "Crime", elfhostedName: "Crime" },
  { id: 99, nameEn: "Documentary", nameFr: "Documentaire", elfhostedName: "Documentary" },
  { id: 18, nameEn: "Drama", nameFr: "Drame", elfhostedName: "Drama" },
  { id: 10751, nameEn: "Family", nameFr: "Famille", elfhostedName: "Family" },
  { id: 14, nameEn: "Fantasy", nameFr: "Fantastique", elfhostedName: "Fantasy" },
  { id: 36, nameEn: "History", nameFr: "Histoire", elfhostedName: "History" },
  { id: 27, nameEn: "Horror", nameFr: "Horreur", elfhostedName: "Horror" },
  { id: 10762, nameEn: "Kids", nameFr: "Enfants", elfhostedName: "Kids" },
  { id: 10402, nameEn: "Music", nameFr: "Musique", elfhostedName: "Music" },
  { id: 9648, nameEn: "Mystery", nameFr: "Mystère", elfhostedName: "Mystery" },
  { id: 10763, nameEn: "News", nameFr: "Actualités", elfhostedName: "News" },
  { id: 10764, nameEn: "Reality", nameFr: "Télé-réalité", elfhostedName: "Reality" },
  { id: 10749, nameEn: "Romance", nameFr: "Romance", elfhostedName: "Romance" },
  { id: 878, nameEn: "Science Fiction", nameFr: "Science-Fiction", elfhostedName: "Science Fiction" },
  { id: 10765, nameEn: "Sci-Fi & Fantasy", nameFr: "Sci-Fi & Fantastique", elfhostedName: "Sci-Fi & Fantasy" },
  { id: 10766, nameEn: "Soap", nameFr: "Feuilleton", elfhostedName: "Soap" },
  { id: 10767, nameEn: "Talk", nameFr: "Talk-show", elfhostedName: "Talk" },
  { id: 53, nameEn: "Thriller", nameFr: "Thriller", elfhostedName: "Thriller" },
  { id: 10752, nameEn: "War & Western", nameFr: "Guerre & Western", elfhostedName: "War" },
];

const GENRE_ID_MAP: Record<number, string> = Object.fromEntries([
  ...DISCOVER_GENRES.map((g) => [g.id, g.nameEn]),
  [37, "Western"],
  [10768, "War & Politics"],
  [10770, "TV Movie"],
]);

export const STREAMING_NETWORKS: BrandDefinition[] = [
  {
    id: "net_netflix", name: "Netflix", kind: "network", monogram: "N", accentHex: "#E50914", tmdbNetworkId: 213,
    tvQuery: { with_networks: "213" },
    movieQuery: { with_watch_providers: "8", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_apple_tv", name: "Apple TV+", kind: "network", monogram: "tv+", accentHex: "#E2E8F0", tmdbNetworkId: 2552,
    tvQuery: { with_networks: "2552" },
    movieQuery: { with_watch_providers: "350", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_hbo_max", name: "HBO / Max", kind: "network", monogram: "HBO", accentHex: "#8B5CF6", tmdbNetworkId: 49,
    tvQuery: { with_networks: "49|3186" },
    movieQuery: { with_watch_providers: "1899|384", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_disney_plus", name: "Disney+", kind: "network", monogram: "D+", accentHex: "#2563EB", tmdbNetworkId: 2739,
    tvQuery: { with_networks: "2739" },
    movieQuery: { with_watch_providers: "337", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_prime_video", name: "Prime Video", kind: "network", monogram: "prime", accentHex: "#00A8E1", tmdbNetworkId: 1024,
    tvQuery: { with_networks: "1024" },
    movieQuery: { with_watch_providers: "9", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_hulu", name: "Hulu", kind: "network", monogram: "hulu", accentHex: "#1CE783", tmdbNetworkId: 453,
    tvQuery: { with_networks: "453" },
    movieQuery: { with_watch_providers: "15", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_paramount_plus", name: "Paramount+", kind: "network", monogram: "P+", accentHex: "#0064FF", tmdbNetworkId: 4330,
    tvQuery: { with_networks: "4330" },
    movieQuery: { with_watch_providers: "531", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_peacock", name: "Peacock", kind: "network", monogram: "peacock", accentHex: "#F59E0B", tmdbNetworkId: 3353,
    tvQuery: { with_networks: "3353" },
    movieQuery: { with_watch_providers: "386|387", watch_region: "US", with_watch_monetization_types: "flatrate" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "all",
  },
  {
    id: "net_fx", name: "FX", kind: "network", monogram: "FX", accentHex: "#E5E7EB", tmdbNetworkId: 88,
    tvQuery: { with_networks: "88" }, movieQuery: {},
    supportsMovies: false, supportsTv: true, defaultMediaFilter: "tv",
  },
  {
    id: "net_amc", name: "AMC", kind: "network", monogram: "AMC", accentHex: "#38BDF8", tmdbNetworkId: 174,
    tvQuery: { with_networks: "174" }, movieQuery: {},
    supportsMovies: false, supportsTv: true, defaultMediaFilter: "tv",
  },
  {
    id: "net_showtime", name: "Showtime", kind: "network", monogram: "SHO", accentHex: "#E50914", tmdbNetworkId: 67,
    tvQuery: { with_networks: "67" }, movieQuery: {},
    supportsMovies: false, supportsTv: true, defaultMediaFilter: "tv",
  },
];

export const FILM_STUDIOS: BrandDefinition[] = [
  {
    id: "studio_a24", name: "A24", kind: "studio", monogram: "A24", accentHex: "#E5E7EB", tmdbCompanyId: 41077,
    tvQuery: { with_companies: "41077" }, movieQuery: { with_companies: "41077" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_marvel", name: "Marvel Studios", kind: "studio", monogram: "MARVEL", accentHex: "#ED1D24", tmdbCompanyId: 420,
    tvQuery: { with_companies: "420" }, movieQuery: { with_companies: "420" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_warner", name: "Warner Bros.", kind: "studio", monogram: "WB", accentHex: "#3B82F6", tmdbCompanyId: 174,
    tvQuery: { with_companies: "174" }, movieQuery: { with_companies: "174" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_universal", name: "Universal Pictures", kind: "studio", monogram: "UNI", accentHex: "#60A5FA", tmdbCompanyId: 33,
    tvQuery: { with_companies: "33" }, movieQuery: { with_companies: "33" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_paramount", name: "Paramount Pictures", kind: "studio", monogram: "PAR", accentHex: "#2563EB", tmdbCompanyId: 4,
    tvQuery: { with_companies: "4" }, movieQuery: { with_companies: "4" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_sony", name: "Sony / Columbia", kind: "studio", monogram: "SONY", accentHex: "#94A3B8", tmdbCompanyId: 5,
    tvQuery: { with_companies: "5|34" }, movieQuery: { with_companies: "5|34" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_pixar", name: "Pixar", kind: "studio", monogram: "PIXAR", accentHex: "#38BDF8", tmdbCompanyId: 3,
    tvQuery: { with_companies: "3" }, movieQuery: { with_companies: "3" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_lucasfilm", name: "Lucasfilm", kind: "studio", monogram: "LF", accentHex: "#F5C518", tmdbCompanyId: 1,
    tvQuery: { with_companies: "1" }, movieQuery: { with_companies: "1" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_lionsgate", name: "Lionsgate", kind: "studio", monogram: "LG", accentHex: "#F97316", tmdbCompanyId: 1632,
    tvQuery: { with_companies: "1632|35" }, movieQuery: { with_companies: "1632|35" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
  {
    id: "studio_blumhouse", name: "Blumhouse", kind: "studio", monogram: "BH", accentHex: "#DC2626", tmdbCompanyId: 3172,
    tvQuery: { with_companies: "3172" }, movieQuery: { with_companies: "3172" },
    supportsMovies: true, supportsTv: true, defaultMediaFilter: "movies",
  },
];

export const ALL_BRANDS: BrandDefinition[] = [...STREAMING_NETWORKS, ...FILM_STUDIOS];

interface RowSpec {
  id: string;
  titleEn: string;
  titleFr: string;
  mediaType: "movie" | "series";
  tmdbPath: string;
  query?: Record<string, string>;
  fallbackGenre?: string;
  requiresAnimation?: boolean;
  isDocumentary?: boolean;
}

export const MOVIE_ROW_SPECS: RowSpec[] = [
  { id: "mov_trending", titleEn: "Trending Now", titleFr: "Tendances du moment", mediaType: "movie", tmdbPath: "/trending/movie/week" },
  { id: "mov_top_rated", titleEn: "Top Rated", titleFr: "Les mieux notés", mediaType: "movie", tmdbPath: "/discover/movie", query: { sort_by: "vote_average.desc", "vote_count.gte": "500" } },
  { id: "mov_action_thriller", titleEn: "Action & Thriller", titleFr: "Action & Thriller", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "28,53", "vote_count.gte": "200" }, fallbackGenre: "Action" },
  { id: "mov_scifi_fantasy", titleEn: "Sci-Fi & Fantasy", titleFr: "Science-Fiction & Fantastique", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "878,14", "vote_count.gte": "200" }, fallbackGenre: "Science Fiction" },
  { id: "mov_comedy", titleEn: "Comedy", titleFr: "Comédie", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "35", "vote_count.gte": "200" }, fallbackGenre: "Comedy" },
  { id: "mov_family_animation", titleEn: "Family & Animation", titleFr: "Famille & Animation", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "10751,16", "vote_count.gte": "150" }, fallbackGenre: "Animation", requiresAnimation: true },
  { id: "mov_horror_mystery", titleEn: "Horror & Mystery", titleFr: "Horreur & Mystère", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "27,9648", "vote_count.gte": "150" }, fallbackGenre: "Horror" },
  { id: "mov_critically_acclaimed", titleEn: "Critically Acclaimed", titleFr: "Acclamés par la critique", mediaType: "movie", tmdbPath: "/discover/movie", query: { sort_by: "vote_average.desc", "vote_count.gte": "1500", "vote_average.gte": "7.6" }, fallbackGenre: "Drama" },
];

export const TV_ROW_SPECS: RowSpec[] = [
  { id: "tv_trending", titleEn: "Trending Series", titleFr: "Séries tendances", mediaType: "series", tmdbPath: "/trending/tv/week" },
  { id: "tv_top_dramas", titleEn: "Top Rated Dramas", titleFr: "Drames les mieux notés", mediaType: "series", tmdbPath: "/discover/tv", query: { with_genres: "18", sort_by: "vote_average.desc", "vote_count.gte": "250" }, fallbackGenre: "Drama" },
  { id: "tv_scifi_fantasy", titleEn: "Sci-Fi & Fantasy", titleFr: "Science-Fiction & Fantastique", mediaType: "series", tmdbPath: "/discover/tv", query: { with_genres: "10765", "vote_count.gte": "150" }, fallbackGenre: "Sci-Fi & Fantasy" },
  { id: "tv_crime_mystery", titleEn: "Crime & Mystery", titleFr: "Crime & Mystère", mediaType: "series", tmdbPath: "/discover/tv", query: { with_genres: "80,9648", "vote_count.gte": "150" }, fallbackGenre: "Crime" },
  { id: "tv_comedy_sitcoms", titleEn: "Comedy & Sitcoms", titleFr: "Comédies & Sitcoms", mediaType: "series", tmdbPath: "/discover/tv", query: { with_genres: "35", "vote_count.gte": "150" }, fallbackGenre: "Comedy" },
  { id: "tv_miniseries", titleEn: "Miniseries / Limited Series", titleFr: "Mini-séries", mediaType: "series", tmdbPath: "/discover/tv", query: { with_type: "2", sort_by: "vote_average.desc", "vote_count.gte": "100" }, fallbackGenre: "Drama" },
];

export const DOC_ROW_SPECS: RowSpec[] = [
  { id: "doc_trending", titleEn: "Trending Documentaries", titleFr: "Documentaires tendances", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "99", sort_by: "popularity.desc", "vote_count.gte": "40" }, fallbackGenre: "Documentary", isDocumentary: true },
  { id: "doc_true_crime", titleEn: "True Crime", titleFr: "Affaires criminelles", mediaType: "series", tmdbPath: "/discover/tv", query: { with_genres: "99,80", sort_by: "popularity.desc" }, fallbackGenre: "Documentary", isDocumentary: true },
  { id: "doc_nature_wildlife", titleEn: "Nature & Wildlife", titleFr: "Nature & Faune", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "99", with_keywords: "18330|10787|3358", sort_by: "popularity.desc" }, fallbackGenre: "Documentary", isDocumentary: true },
  { id: "doc_history_bio", titleEn: "History & Biographies", titleFr: "Histoire & Biographies", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "99,36", sort_by: "popularity.desc" }, fallbackGenre: "Documentary", isDocumentary: true },
  { id: "doc_science_tech", titleEn: "Science & Tech", titleFr: "Science & Technologie", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "99", without_genres: "878,80", with_keywords: "9882|210024|1432", sort_by: "popularity.desc" }, fallbackGenre: "Documentary", isDocumentary: true },
  { id: "doc_sports", titleEn: "Sports Documentaries", titleFr: "Documentaires sportifs", mediaType: "movie", tmdbPath: "/discover/movie", query: { with_genres: "99", with_keywords: "6075|180547", sort_by: "popularity.desc" }, fallbackGenre: "Documentary", isDocumentary: true },
];

const ANIME_ROW_SPECS = [
  { id: "anime_airing_season", titleEn: "Airing This Season", titleFr: "En cours cette saison", mediaType: "series" as const, filterClause: "status: RELEASING", sortClause: "[POPULARITY_DESC, TRENDING_DESC]" },
  { id: "anime_all_time_popular", titleEn: "All-Time Popular", titleFr: "Populaires de tous les temps", mediaType: "series" as const, filterClause: "averageScore_greater: 68", sortClause: "[POPULARITY_DESC]" },
  { id: "anime_top_rated", titleEn: "Top Rated", titleFr: "Les mieux notés", mediaType: "series" as const, filterClause: "averageScore_greater: 78", sortClause: "[SCORE_DESC]" },
  { id: "anime_action_shonen", titleEn: "Action & Shonen", titleFr: "Action & Shonen", mediaType: "series" as const, filterClause: 'genre_in: ["Action", "Adventure"], averageScore_greater: 68', sortClause: "[POPULARITY_DESC]" },
  { id: "anime_fantasy_isekai", titleEn: "Fantasy & Isekai", titleFr: "Fantastique & Isekai", mediaType: "series" as const, filterClause: 'genre: "Fantasy", tag_in: ["Isekai", "Magic", "Swordplay"], averageScore_greater: 66', sortClause: "[POPULARITY_DESC]" },
  { id: "anime_slice_of_life_romance", titleEn: "Slice of Life & Romance", titleFr: "Tranche de vie & Romance", mediaType: "series" as const, filterClause: 'genre_in: ["Slice of Life", "Romance"], averageScore_greater: 68', sortClause: "[POPULARITY_DESC]" },
  { id: "anime_movies", titleEn: "Anime Movies", titleFr: "Films d'animation japonais", mediaType: "movie" as const, filterClause: "format: MOVIE, averageScore_greater: 68", sortClause: "[POPULARITY_DESC]" },
];

export const ALL_ROW_SPEC_BY_ID: Record<string, RowSpec> = Object.fromEntries(
  [
    ...MOVIE_ROW_SPECS,
    ...TV_ROW_SPECS,
    ...DOC_ROW_SPECS,
    { id: "home_trending_movies", titleEn: "Trending Movies", titleFr: "Films tendances", mediaType: "movie" as const, tmdbPath: "/trending/movie/week" },
    { id: "home_trending_series", titleEn: "Trending TV Shows", titleFr: "Séries TV tendances", mediaType: "series" as const, tmdbPath: "/trending/tv/week" },
    { id: "home_top_rated", titleEn: "Top Rated Masterpieces", titleFr: "Chefs-d'œuvre les mieux notés", mediaType: "movie" as const, tmdbPath: "/discover/movie", query: { sort_by: "vote_average.desc", "vote_count.gte": "1200" } },
    { id: "home_scifi_fantasy", titleEn: "Sci-Fi & Future Universes", titleFr: "Sci-Fi & Univers futurs", mediaType: "movie" as const, tmdbPath: "/discover/movie", query: { with_genres: "878,14", "vote_count.gte": "200" }, fallbackGenre: "Science Fiction" },
    { id: "home_action_thriller", titleEn: "High-Octane Action", titleFr: "Action intense", mediaType: "movie" as const, tmdbPath: "/discover/movie", query: { with_genres: "28", "vote_count.gte": "250" }, fallbackGenre: "Action" },
    { id: "home_animation", titleEn: "Animated Worlds", titleFr: "Mondes animés", mediaType: "movie" as const, tmdbPath: "/discover/movie", query: { with_genres: "16", "vote_count.gte": "150" }, fallbackGenre: "Animation", requiresAnimation: true },
    { id: "home_documentary", titleEn: "Documentaries", titleFr: "Documentaires", mediaType: "movie" as const, tmdbPath: "/discover/movie", query: { with_genres: "99", sort_by: "popularity.desc", "vote_count.gte": "40" }, fallbackGenre: "Documentary", isDocumentary: true },
    { id: "home_upcoming_airing", titleEn: "Upcoming & Airing Next", titleFr: "À venir & Prochains épisodes", mediaType: "movie" as const, tmdbPath: "/movie/upcoming" },
  ].map((s) => [s.id, s])
);

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

async function fetchJsonWithTimeout<T>(url: string, init: RequestInit = {}, timeoutMs = 8000): Promise<T | null> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const resp = await fetch(url, { ...init, signal: controller.signal });
    if (!resp.ok) return null;
    return (await resp.json()) as T;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

function buildTmdbRequest(
  tmdbKey: string,
  subPath: string,
  params: Record<string, string>
): { url: string; headers: Record<string, string> } {
  const target = new URL(`https://api.themoviedb.org/3${subPath}`);
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== "") target.searchParams.set(k, v);
  }
  const headers: Record<string, string> = { Accept: "application/json" };
  if (tmdbKey.length > 40 && tmdbKey.includes(".")) {
    headers["Authorization"] = `Bearer ${tmdbKey}`;
  } else {
    target.searchParams.set("api_key", tmdbKey);
  }
  return { url: target.toString(), headers };
}

function mapTmdbItem(x: Record<string, unknown>, defaultType?: "movie" | "series"): WebMediaItem | null {
  const idNum = Number(x.id);
  if (!Number.isFinite(idNum) || idNum <= 0) return null;
  const mt = String(x.media_type ?? "").toLowerCase();
  if (mt === "person") return null;
  const type: "movie" | "series" =
    mt === "tv" ? "series" : mt === "movie" ? "movie" : defaultType ?? (x.first_air_date ? "series" : "movie");
  const title = String(type === "series" ? (x.name ?? x.title ?? "") : (x.title ?? x.name ?? "")).trim();
  if (!title) return null;
  const releaseDate = String(type === "series" ? (x.first_air_date ?? "") : (x.release_date ?? "")).slice(0, 10);
  const year = releaseDate.slice(0, 4);
  const rawVote = typeof x.vote_average === "number" && x.vote_average > 0 ? Number(x.vote_average.toFixed(1)) : null;
  const genreIds = Array.isArray(x.genre_ids) ? (x.genre_ids as number[]) : [];
  const genres = genreIds.map((id) => GENRE_ID_MAP[id]).filter(Boolean);
  const origLang = String(x.original_language ?? "").toLowerCase();
  const isDoc = genreIds.includes(99);
  const isAnime = genreIds.includes(16) && origLang === "ja";
  const today = todayIso();
  const isUnreleased = releaseDate.length === 10 && releaseDate > today;

  return {
    id: `tmdb:${idNum}`,
    tmdbId: idNum,
    type,
    title,
    overview: String(x.overview ?? ""),
    year,
    releaseDate,
    rating: rawVote,
    ratingSource: rawVote ? "tmdb" : undefined,
    posterUrl: typeof x.poster_path === "string" && x.poster_path.startsWith("/") ? `https://image.tmdb.org/t/p/w500${x.poster_path}` : "",
    backdropUrl: typeof x.backdrop_path === "string" && x.backdrop_path.startsWith("/") ? `https://image.tmdb.org/t/p/w780${x.backdrop_path}` : "",
    genres,
    isUnreleased,
    isAnime,
    isDocumentary: isDoc,
  };
}

export async function fetchTmdbList(
  tmdbKey: string,
  subPath: string,
  params: Record<string, string>,
  defaultType?: "movie" | "series",
  limit = 20
): Promise<WebMediaItem[]> {
  if (!tmdbKey) return [];
  const req = buildTmdbRequest(tmdbKey, subPath, params);
  const raw = await fetchJsonWithTimeout<{ results?: Array<Record<string, unknown>> }>(req.url, { headers: req.headers }, 7500);
  if (!raw || !Array.isArray(raw.results)) return [];
  const out: WebMediaItem[] = [];
  for (const r of raw.results) {
    const mapped = mapTmdbItem(r, defaultType);
    if (mapped) out.push(mapped);
    if (out.length >= limit) break;
  }
  return out;
}

async function fetchElfHostedFallback(
  mediaType: "movie" | "series",
  catalogId: string,
  genre?: string,
  skip = 0,
  limit = 20,
  lang = "en"
): Promise<WebMediaItem[]> {
  const extras: string[] = [];
  if (genre) extras.push(`genre=${encodeURIComponent(genre)}`);
  if (skip > 0) extras.push(`skip=${skip}`);
  const suffix = extras.length ? `/${extras.join("&")}.json` : ".json";
  const elfPrefix = lang.toLowerCase().startsWith("fr") ? "/%7B%22language%22%3A%22fr-FR%22%7D" : "";
  const endpoint = `https://tmdb.elfhosted.com${elfPrefix}/catalog/${mediaType}/${catalogId}${suffix}`;
  const raw = await fetchJsonWithTimeout<{ metas?: Array<Record<string, unknown>> }>(endpoint, { headers: { Accept: "application/json" } }, 7500);
  if (!raw || !Array.isArray(raw.metas)) return [];
  const today = todayIso();
  return raw.metas.slice(0, limit).map((m) => {
    const rawId = String(m.imdb_id ?? m.id ?? "");
    const imdbId = typeof m.imdb_id === "string" && m.imdb_id.startsWith("tt")
      ? m.imdb_id
      : rawId.startsWith("tt") ? rawId : "";
    const rel = String(m.released ?? "").slice(0, 10);
    const genres = Array.isArray(m.genres) ? (m.genres as string[]).map(String) : [];
    const ratingNum = m.imdbRating ? Number(m.imdbRating) : NaN;
    return {
      id: rawId || imdbId,
      imdbId,
      type: mediaType,
      title: String(m.name ?? "Untitled"),
      overview: String(m.description ?? ""),
      year: String(m.releaseInfo ?? m.year ?? rel).slice(0, 4),
      releaseDate: rel,
      rating: Number.isFinite(ratingNum) && ratingNum > 0 ? Number(ratingNum.toFixed(1)) : null,
      ratingSource: Number.isFinite(ratingNum) && ratingNum > 0 ? "imdb" : undefined,
      posterUrl: typeof m.poster === "string" && !m.poster.endsWith("null") ? m.poster : "",
      backdropUrl: typeof m.background === "string" && !m.background.endsWith("null") ? m.background : "",
      genres,
      isUnreleased: rel.length === 10 && rel > today,
      isDocumentary: genres.some((g) => g.toLowerCase() === "documentary"),
    };
  });
}

function dedupeItems(items: WebMediaItem[]): WebMediaItem[] {
  const seen = new Set<string>();
  const out: WebMediaItem[] = [];
  for (const it of items) {
    const key = `${it.type}:${(it.imdbId || it.id || it.title).toLowerCase()}`;
    if (!seen.has(key)) {
      seen.add(key);
      out.push(it);
    }
  }
  return out;
}

function interleave<T>(a: T[], b: T[]): T[] {
  const out: T[] = [];
  const max = Math.max(a.length, b.length);
  for (let i = 0; i < max; i++) {
    if (i < a.length) out.push(a[i]);
    if (i < b.length) out.push(b[i]);
  }
  return out;
}

function filterAnimation(items: WebMediaItem[], includeAnimation: boolean): WebMediaItem[] {
  if (includeAnimation) return items;
  return items.filter((it) => !it.genres.some((g) => g.toLowerCase() === "animation"));
}

async function overlayD1ImdbRatings(db: D1Database, items: WebMediaItem[]): Promise<WebMediaItem[]> {
  const ids = [...new Set(items.map((i) => i.imdbId).filter((id): id is string => Boolean(id && /^tt\d{5,10}$/.test(id))))];
  if (!ids.length) return items;
  try {
    const map = await lookupImdbRatings(db, ids);
    return items.map((it) => {
      const hit = it.imdbId ? map[it.imdbId] : undefined;
      if (hit && hit.rating > 0) {
        return { ...it, rating: Number(hit.rating.toFixed(1)), ratingSource: "imdb" };
      }
      return it;
    });
  } catch {
    return items;
  }
}

function stripHtmlTags(s: string): string {
  return s.replace(/<br\s*\/?>/gi, " ").replace(/<[^>]+>/g, "").replace(/\s+/g, " ").trim();
}

function mapAniListMedia(m: Record<string, unknown>, forceType?: "movie" | "series"): WebMediaItem | null {
  const idNum = Number(m.id);
  if (!Number.isFinite(idNum) || idNum <= 0) return null;
  const titleObj = (m.title ?? {}) as Record<string, unknown>;
  const title = String(titleObj.english ?? titleObj.romaji ?? titleObj.native ?? "").trim();
  if (!title) return null;
  const fmt = String(m.format ?? "").toUpperCase();
  const type: "movie" | "series" = forceType ?? (fmt === "MOVIE" ? "movie" : "series");
  const cover = (m.coverImage ?? {}) as Record<string, unknown>;
  const posterUrl = String(cover.extraLarge ?? cover.large ?? "");
  const backdropUrl = String(m.bannerImage ?? posterUrl);
  const score = typeof m.averageScore === "number" && m.averageScore > 0 ? Number((m.averageScore / 10).toFixed(1)) : null;
  const year = m.seasonYear ? String(m.seasonYear) : "";
  const genres = Array.isArray(m.genres) ? (m.genres as string[]).map(String) : ["Anime"];
  const trailerObj = (m.trailer ?? {}) as Record<string, unknown>;
  const trailerYoutubeId = trailerObj.site === "youtube" && typeof trailerObj.id === "string" ? trailerObj.id : undefined;
  return {
    id: `anilist:${idNum}`,
    type,
    title,
    overview: stripHtmlTags(String(m.description ?? "")),
    year,
    releaseDate: year ? `${year}-01-01` : "",
    rating: score,
    ratingSource: score ? "anilist" : undefined,
    posterUrl,
    backdropUrl,
    trailerYoutubeId,
    genres,
    isAnime: true,
    badgeLabel: fmt === "MOVIE" ? "ANIME FILM" : undefined,
  };
}

export async function fetchAniListBatchedRows(perPage = 18): Promise<WebCatalogRow[]> {
  const fields = `id format title { english romaji native } description(asHtml: false) seasonYear averageScore genres bannerImage coverImage { extraLarge large } trailer { id site }`;
  const parts = ANIME_ROW_SPECS.map(
    (s, idx) => `r${idx}: Page(page: 1, perPage: ${perPage}) { media(type: ANIME, isAdult: false, ${s.filterClause}, sort: ${s.sortClause}) { ${fields} } }`
  );
  const query = `query { ${parts.join(" ")} }`;
  const resp = await fetchJsonWithTimeout<{ data?: Record<string, { media?: Array<Record<string, unknown>> }> }>(
    "https://graphql.anilist.co",
    {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ query }),
    },
    8500
  );
  if (!resp?.data) return [];
  const rows: WebCatalogRow[] = [];
  ANIME_ROW_SPECS.forEach((spec, idx) => {
    const mediaArr = resp.data?.[`r${idx}`]?.media ?? [];
    const items = mediaArr.map((m) => mapAniListMedia(m, spec.mediaType)).filter((x): x is WebMediaItem => x !== null);
    if (items.length > 0) {
      rows.push({
        id: spec.id,
        titleEn: spec.titleEn,
        titleFr: spec.titleFr,
        mediaType: spec.mediaType,
        category: "anime",
        items,
      });
    }
  });
  return rows;
}

export async function fetchAniListSingleRow(rowId: string, page = 1, sort = "popular"): Promise<WebMediaItem[]> {
  const spec = ANIME_ROW_SPECS.find((s) => s.id === rowId) ?? ANIME_ROW_SPECS[1];
  const sortClause =
    sort === "top_rated" ? "[SCORE_DESC]"
    : sort === "trending" ? "[TRENDING_DESC]"
    : sort === "newest" ? "[START_DATE_DESC]"
    : sort === "az" ? "[TITLE_ENGLISH]"
    : spec.sortClause;
  const query = `query { Page(page: ${Math.max(1, page)}, perPage: 22) { media(type: ANIME, isAdult: false, ${spec.filterClause}, sort: ${sortClause}) { id format title { english romaji native } description(asHtml: false) seasonYear averageScore genres bannerImage coverImage { extraLarge large } trailer { id site } } } }`;
  const resp = await fetchJsonWithTimeout<{ data?: { Page?: { media?: Array<Record<string, unknown>> } } }>(
    "https://graphql.anilist.co",
    {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ query }),
    },
    8000
  );
  return (resp?.data?.Page?.media ?? [])
    .map((m) => mapAniListMedia(m, spec.mediaType))
    .filter((x): x is WebMediaItem => x !== null);
}

function applySortParams(params: Record<string, string>, type: "movie" | "series", sort: string): void {
  const isTv = type === "series";
  const today = todayIso();
  if (sort === "top_rated") {
    params.sort_by = "vote_average.desc";
    if (!params["vote_count.gte"]) params["vote_count.gte"] = isTv ? "100" : "200";
  } else if (sort === "newest") {
    params.sort_by = isTv ? "first_air_date.desc" : "primary_release_date.desc";
    params[isTv ? "first_air_date.lte" : "primary_release_date.lte"] = today;
    params["vote_count.gte"] = isTv ? "10" : "15";
  } else if (sort === "az") {
    params.sort_by = isTv ? "name.asc" : "title.asc";
    params["vote_count.gte"] = isTv ? "30" : "50";
  } else if (sort === "trending") {
    params.sort_by = "popularity.desc";
    const cutoff = new Date(Date.now() - 180 * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
    params[isTv ? "air_date.gte" : "primary_release_date.gte"] = cutoff;
  } else {
    params.sort_by = "popularity.desc";
  }
}

function sortLocally(items: WebMediaItem[], sort: string): WebMediaItem[] {
  const copy = [...items];
  if (sort === "top_rated") return copy.sort((a, b) => (b.rating ?? -1) - (a.rating ?? -1));
  if (sort === "newest") return copy.sort((a, b) => (b.releaseDate || b.year).localeCompare(a.releaseDate || a.year));
  if (sort === "az") return copy.sort((a, b) => a.title.localeCompare(b.title));
  return copy;
}

async function loadSpecRow(
  spec: RowSpec,
  tmdbKey: string,
  langTag: string,
  includeAnimation: boolean,
  page = 1,
  sortOverride?: string
): Promise<WebMediaItem[]> {
  const params: Record<string, string> = {
    ...(spec.query ?? {}),
    language: langTag,
    page: String(Math.max(1, page)),
  };
  let path = spec.tmdbPath;
  if (sortOverride && sortOverride !== "popular") {
    if (path.startsWith("/trending/") && sortOverride !== "trending") {
      path = spec.mediaType === "series" ? "/discover/tv" : "/discover/movie";
    }
    if (path.startsWith("/discover/")) {
      applySortParams(params, spec.mediaType, sortOverride);
    }
  }
  if (path.startsWith("/discover/") && !includeAnimation && !spec.requiresAnimation) {
    params.without_genres = params.without_genres ? `${params.without_genres},16` : "16";
  }

  let items = await fetchTmdbList(tmdbKey, path, params, spec.mediaType, 20);
  if (!items.length) {
    const skip = (Math.max(1, page) - 1) * 20;
    const catId = spec.id === "home_upcoming_airing" ? "tmdb.latest" : "tmdb.top";
    items = await fetchElfHostedFallback(spec.mediaType, catId, spec.fallbackGenre, skip, 20);
    if (sortOverride) items = sortLocally(items, sortOverride);
  }
  items = filterAnimation(dedupeItems(items), includeAnimation || Boolean(spec.requiresAnimation));
  if (spec.isDocumentary) items = items.map((i) => ({ ...i, isDocumentary: true }));
  return items;
}

async function enrichHeroSlide(item: WebMediaItem, tmdbKey: string, langTag: string): Promise<WebMediaItem> {
  if (!tmdbKey || !item.tmdbId) return item;
  const tmdbType = item.type === "series" ? "tv" : "movie";
  const req = buildTmdbRequest(tmdbKey, `/${tmdbType}/${item.tmdbId}`, {
    language: langTag,
    append_to_response: "images,videos,external_ids",
    include_image_language: "en,fr,null",
  });
  const d = await fetchJsonWithTimeout<Record<string, any>>(req.url, { headers: req.headers }, 5500);
  if (!d) return item;
  const imdbId = String(d.imdb_id ?? d.external_ids?.imdb_id ?? item.imdbId ?? "");
  const logos: Array<Record<string, any>> = Array.isArray(d.images?.logos) ? d.images.logos : [];
  const bestLogo =
    logos.find((l) => l.iso_639_1 === (langTag.startsWith("fr") ? "fr" : "en") && typeof l.file_path === "string") ??
    logos.find((l) => l.iso_639_1 === "en" && typeof l.file_path === "string") ??
    logos.find((l) => typeof l.file_path === "string");
  const logoUrl = bestLogo?.file_path ? `https://image.tmdb.org/t/p/w500${bestLogo.file_path}` : undefined;
  const videos: Array<Record<string, any>> = Array.isArray(d.videos?.results) ? d.videos.results : [];
  const trailer =
    videos.find((v) => v.site === "YouTube" && v.type === "Trailer" && v.official) ??
    videos.find((v) => v.site === "YouTube" && v.type === "Trailer") ??
    videos.find((v) => v.site === "YouTube");
  const trailerYoutubeId = typeof trailer?.key === "string" ? trailer.key : undefined;
  const backdropUrl = d.backdrop_path ? `https://image.tmdb.org/t/p/w1280${d.backdrop_path}` : item.backdropUrl;
  return { ...item, imdbId: imdbId || item.imdbId, logoUrl, trailerYoutubeId, backdropUrl };
}

export async function loadHomeBundle(
  db: D1Database,
  tmdbKey: string,
  lang: string,
  enabledCategories: Set<string>
): Promise<{ hero: WebMediaItem[]; rows: WebCatalogRow[] }> {
  const langTag = lang === "fr" ? "fr-FR" : "en-US";
  const incAnim = enabledCategories.has("ANIMATION");
  const incMovies = enabledCategories.has("MOVIES");
  const incTv = enabledCategories.has("TV_SERIES");
  const incAnime = enabledCategories.has("ANIME");
  const incDoc = enabledCategories.has("DOCUMENTARY");

  // 1. Hero Trending Today + Core Home Rows in parallel (well within Cloudflare Workers subrequest limits)
  const heroPromise = (async () => {
    let raw = await fetchTmdbList(tmdbKey, "/trending/all/day", { language: langTag, page: "1" }, undefined, 16);
    if (!raw.length) {
      const [m, t] = await Promise.all([
        fetchElfHostedFallback("movie", "tmdb.top", undefined, 0, 8),
        fetchElfHostedFallback("series", "tmdb.top", undefined, 0, 8),
      ]);
      raw = interleave(m, t);
    }
    const filtered = raw.filter((it) => {
      if (!incAnim && it.genres.some((g) => g.toLowerCase() === "animation")) return false;
      if (it.isAnime && !incAnime) return false;
      if (it.isDocumentary && !incDoc) return false;
      if (!it.isAnime && !it.isDocumentary) {
        if (it.type === "movie" && !incMovies) return false;
        if (it.type === "series" && !incTv) return false;
      }
      return Boolean(it.backdropUrl || it.posterUrl);
    });
    const topSlides = dedupeItems(filtered).slice(0, 6);
    const enriched = await Promise.all(
      topSlides.map((s, idx) => (idx < 4 ? enrichHeroSlide(s, tmdbKey, langTag) : Promise.resolve(s)))
    );
    return overlayD1ImdbRatings(db, enriched);
  })();

  const specsToLoad: RowSpec[] = [];
  if (incMovies) specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_trending_movies);
  if (incTv) specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_trending_series);
  if (incMovies) {
    specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_upcoming_airing);
    specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_top_rated);
    specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_scifi_fantasy);
    specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_action_thriller);
  }
  if (incAnim) specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_animation);
  if (incDoc) specsToLoad.push(ALL_ROW_SPEC_BY_ID.home_documentary);

  const rowPromises = specsToLoad.map(async (spec): Promise<WebCatalogRow | null> => {
    const items = await loadSpecRow(spec, tmdbKey, langTag, incAnim, 1);
    if (!items.length) return null;
    return {
      id: spec.id,
      titleEn: spec.titleEn,
      titleFr: spec.titleFr,
      mediaType: spec.mediaType,
      items: await overlayD1ImdbRatings(db, items),
    };
  });

  const animeHomePromise = incAnime
    ? fetchAniListSingleRow("anime_all_time_popular", 1).then((items): WebCatalogRow | null =>
        items.length
          ? { id: "home_anime", titleEn: "Popular Anime", titleFr: "Anime populaires", mediaType: "series", items }
          : null
      )
    : Promise.resolve(null);

  const [hero, loadedRows, animeRow] = await Promise.all([heroPromise, Promise.all(rowPromises), animeHomePromise]);
  const rows = [...loadedRows.filter((r): r is WebCatalogRow => r !== null), ...(animeRow ? [animeRow] : [])];
  return { hero, rows };
}

export async function loadCategoryBundle(
  db: D1Database,
  tmdbKey: string,
  category: string,
  lang: string,
  includeAnimation: boolean
): Promise<WebCatalogRow[]> {
  const langTag = lang === "fr" ? "fr-FR" : "en-US";
  if (category === "anime") {
    return fetchAniListBatchedRows(18);
  }
  const specs =
    category === "shows" ? TV_ROW_SPECS
    : category === "documentary" ? DOC_ROW_SPECS
    : MOVIE_ROW_SPECS.filter((s) => includeAnimation || !s.requiresAnimation);

  const rows = await Promise.all(
    specs.map(async (spec): Promise<WebCatalogRow | null> => {
      const items = await loadSpecRow(spec, tmdbKey, langTag, includeAnimation, 1);
      if (!items.length) return null;
      return {
        id: spec.id,
        titleEn: spec.titleEn,
        titleFr: spec.titleFr,
        mediaType: spec.mediaType,
        category,
        items: await overlayD1ImdbRatings(db, items),
      };
    })
  );
  return rows.filter((r): r is WebCatalogRow => r !== null);
}

export async function loadDiscoverItems(
  db: D1Database,
  tmdbKey: string,
  opts: {
    filter: string;
    sort: string;
    genreId?: number;
    brandId?: string;
    brandMedia?: string;
    rowId?: string;
    page: number;
    lang: string;
    includeAnimation: boolean;
  }
): Promise<{ items: WebMediaItem[]; brand?: BrandDefinition }> {
  const langTag = opts.lang === "fr" ? "fr-FR" : "en-US";
  const page = Math.max(1, opts.page);

  // 1. Category "More" paginated grid
  if (opts.rowId) {
    if (opts.rowId.startsWith("anime_") || opts.rowId === "home_anime") {
      const target = opts.rowId === "home_anime" ? "anime_all_time_popular" : opts.rowId;
      return { items: await fetchAniListSingleRow(target, page, opts.sort) };
    }
    const spec = ALL_ROW_SPEC_BY_ID[opts.rowId];
    if (spec) {
      const items = await loadSpecRow(spec, tmdbKey, langTag, opts.includeAnimation, page, opts.sort);
      return { items: await overlayD1ImdbRatings(db, items) };
    }
  }

  // 2. Brand Catalog (Network or Studio)
  if (opts.brandId) {
    const brand = ALL_BRANDS.find((b) => b.id === opts.brandId);
    if (!brand) return { items: [] };
    const effectiveMedia =
      opts.brandMedia === "movies" && brand.supportsMovies ? "movies"
      : opts.brandMedia === "tv" && brand.supportsTv ? "tv"
      : opts.brandMedia === "all" && brand.supportsMovies && brand.supportsTv ? "all"
      : brand.defaultMediaFilter;

    const fetchBrandType = async (type: "movie" | "series"): Promise<WebMediaItem[]> => {
      const baseQ = type === "series" ? brand.tvQuery : brand.movieQuery;
      if (!Object.keys(baseQ).length) return [];
      const params: Record<string, string> = { ...baseQ, language: langTag, page: String(page) };
      if (!opts.includeAnimation) params.without_genres = "16";
      applySortParams(params, type, opts.sort);
      const path = type === "series" ? "/discover/tv" : "/discover/movie";
      let res = await fetchTmdbList(tmdbKey, path, params, type, 20);
      if (!res.length && params.with_watch_monetization_types) {
        delete params.with_watch_monetization_types;
        delete params["vote_count.gte"];
        res = await fetchTmdbList(tmdbKey, path, params, type, 20);
      }
      if (!res.length) {
        res = await fetchElfHostedFallback(type, "tmdb.top", undefined, (page - 1) * 20, 20);
      }
      return filterAnimation(res, opts.includeAnimation);
    };

    let items: WebMediaItem[];
    if (effectiveMedia === "all") {
      const [m, t] = await Promise.all([fetchBrandType("movie"), fetchBrandType("series")]);
      items = interleave(m, t);
    } else if (effectiveMedia === "tv") {
      items = await fetchBrandType("series");
    } else {
      items = await fetchBrandType("movie");
    }
    return { items: await overlayD1ImdbRatings(db, dedupeItems(items)), brand };
  }

  // 3. Standard Discover (All | Movies | TV Shows + Genre + Sort + Page)
  const genreChip = opts.genreId ? DISCOVER_GENRES.find((g) => g.id === opts.genreId) : undefined;
  const fetchOne = async (type: "movie" | "series"): Promise<WebMediaItem[]> => {
    const isTv = type === "series";
    let path = isTv ? "/discover/tv" : "/discover/movie";
    const params: Record<string, string> = { language: langTag, page: String(page) };
    if (opts.sort === "trending" && !genreChip) {
      path = isTv ? "/trending/tv/week" : "/trending/movie/week";
    } else {
      if (genreChip) params.with_genres = String(genreChip.id);
      if (!opts.includeAnimation && genreChip?.id !== 16) params.without_genres = "16";
      applySortParams(params, type, opts.sort);
    }
    let res = await fetchTmdbList(tmdbKey, path, params, type, 20);
    if (!res.length) {
      const catId = opts.sort === "newest" ? "tmdb.latest" : "tmdb.top";
      const elfGenre = opts.lang === "fr" ? genreChip?.nameFr : genreChip?.elfhostedName;
      res = await fetchElfHostedFallback(type, catId, elfGenre, (page - 1) * 20, 20, opts.lang);
      res = sortLocally(res, opts.sort);
    }
    return filterAnimation(res, opts.includeAnimation || genreChip?.id === 16);
  };

  let items: WebMediaItem[];
  if (opts.filter === "movies") {
    items = await fetchOne("movie");
  } else if (opts.filter === "tv") {
    items = await fetchOne("series");
  } else {
    const [m, t] = await Promise.all([fetchOne("movie"), fetchOne("series")]);
    items = interleave(m, t);
  }
  return { items: await overlayD1ImdbRatings(db, dedupeItems(items)) };
}

export async function loadDetailedMeta(
  db: D1Database,
  tmdbKey: string,
  opts: { id: string; type: "movie" | "series"; lang: string; season?: number; titleHint?: string }
): Promise<Record<string, unknown>> {
  const langTag = opts.lang === "fr" ? "fr-FR" : "en-US";
  let rawId = opts.id.trim();
  let mediaType = opts.type;
  let imdbId = rawId.startsWith("tt") ? rawId : "";
  let tmdbNum = rawId.match(/^tmdb:(\d+)$/)?.[1] ?? "";

  // Resolve AniList IDs into TMDB IDs using title lookup so Anime plays via TorBox seamlessly
  if (rawId.startsWith("anilist:") && opts.titleHint && tmdbKey) {
    const tmdbType = mediaType === "series" ? "tv" : "movie";
    const req = buildTmdbRequest(tmdbKey, `/search/${tmdbType}`, { query: opts.titleHint, language: langTag, page: "1" });
    const sr = await fetchJsonWithTimeout<{ results?: Array<Record<string, unknown>> }>(req.url, { headers: req.headers }, 6000);
    const first = sr?.results?.[0];
    if (first?.id) tmdbNum = String(first.id);
  }

  // Resolve IMDb ID to TMDB ID if we have a TMDB key so we get clearlogos, trailers & episode stills
  if (!tmdbNum && imdbId && tmdbKey) {
    const req = buildTmdbRequest(tmdbKey, `/find/${encodeURIComponent(imdbId)}`, { external_source: "imdb_id", language: langTag });
    const found = await fetchJsonWithTimeout<Record<string, any>>(req.url, { headers: req.headers }, 6000);
    const hit = mediaType === "series" ? found?.tv_results?.[0] : found?.movie_results?.[0];
    if (hit?.id) tmdbNum = String(hit.id);
  }

  let meta: Record<string, unknown> = {
    id: rawId,
    tmdbId: tmdbNum ? Number(tmdbNum) : undefined,
    imdbId,
    type: mediaType,
    title: opts.titleHint || "",
    overview: "",
    year: "",
    runtime: "",
    genres: [],
    cast: [],
    seasons: [],
    episodes: [],
  };

  if (tmdbNum && tmdbKey) {
    const tmdbType = mediaType === "series" ? "tv" : "movie";
    const req = buildTmdbRequest(tmdbKey, `/${tmdbType}/${tmdbNum}`, {
      language: langTag,
      append_to_response: "external_ids,images,videos,credits",
      include_image_language: "en,fr,null",
    });
    const d = await fetchJsonWithTimeout<Record<string, any>>(req.url, { headers: req.headers }, 8000);
    if (d) {
      imdbId = String(d.imdb_id ?? d.external_ids?.imdb_id ?? imdbId ?? "");
      const logos: Array<Record<string, any>> = Array.isArray(d.images?.logos) ? d.images.logos : [];
      const bestLogo =
        logos.find((l) => l.iso_639_1 === (opts.lang === "fr" ? "fr" : "en") && typeof l.file_path === "string") ??
        logos.find((l) => l.iso_639_1 === "en" && typeof l.file_path === "string") ??
        logos.find((l) => typeof l.file_path === "string");
      const videos: Array<Record<string, any>> = Array.isArray(d.videos?.results) ? d.videos.results : [];
      const trailer =
        videos.find((v) => v.site === "YouTube" && v.type === "Trailer" && v.official) ??
        videos.find((v) => v.site === "YouTube" && v.type === "Trailer") ??
        videos.find((v) => v.site === "YouTube");
      const castArr: Array<Record<string, any>> = Array.isArray(d.credits?.cast) ? d.credits.cast : [];
      const seasons = Array.isArray(d.seasons)
        ? d.seasons
            .filter((s: any) => Number(s.season_number) > 0)
            .map((s: any) => ({
              season: Number(s.season_number),
              name: String(s.name ?? `Season ${s.season_number}`),
              episodeCount: Number(s.episode_count ?? 0),
            }))
        : [];
      meta = {
        id: rawId,
        tmdbId: Number(tmdbNum),
        imdbId,
        type: mediaType,
        title: String(d.title ?? d.name ?? opts.titleHint ?? ""),
        tagline: String(d.tagline ?? ""),
        overview: String(d.overview ?? ""),
        year: String(d.release_date ?? d.first_air_date ?? "").slice(0, 4),
        runtime: d.runtime ? `${d.runtime} min` : (Array.isArray(d.episode_run_time) && d.episode_run_time[0] ? `${d.episode_run_time[0]} min` : ""),
        genres: Array.isArray(d.genres) ? d.genres.map((g: any) => String(g.name ?? "")).filter(Boolean) : [],
        rating: typeof d.vote_average === "number" && d.vote_average > 0 ? Number(d.vote_average.toFixed(1)) : null,
        ratingSource: "tmdb",
        backdropUrl: d.backdrop_path ? `https://image.tmdb.org/t/p/w1280${d.backdrop_path}` : "",
        posterUrl: d.poster_path ? `https://image.tmdb.org/t/p/w500${d.poster_path}` : "",
        logoUrl: bestLogo?.file_path ? `https://image.tmdb.org/t/p/w500${bestLogo.file_path}` : "",
        trailerYoutubeId: typeof trailer?.key === "string" ? trailer.key : "",
        cast: castArr.slice(0, 6).map((c) => String(c.name ?? "")).filter(Boolean),
        seasons,
        episodes: [],
      };

      // Fetch real episode details & stills for requested season (default season 1)
      if (mediaType === "series" && seasons.length > 0) {
        const targetSeason = opts.season || seasons[0].season;
        const sReq = buildTmdbRequest(tmdbKey, `/tv/${tmdbNum}/season/${targetSeason}`, { language: langTag });
        const sData = await fetchJsonWithTimeout<{ episodes?: Array<Record<string, any>> }>(sReq.url, { headers: sReq.headers }, 7000);
        if (sData?.episodes) {
          meta.activeSeason = targetSeason;
          meta.episodes = sData.episodes.map((ep) => ({
            season: Number(ep.season_number ?? targetSeason),
            episode: Number(ep.episode_number ?? 1),
            name: String(ep.name ?? `Episode ${ep.episode_number}`),
            overview: String(ep.overview ?? ""),
            airDate: String(ep.air_date ?? ""),
            runtime: ep.runtime ? `${ep.runtime} min` : "",
            stillUrl: typeof ep.still_path === "string" && ep.still_path.startsWith("/") ? `https://image.tmdb.org/t/p/w500${ep.still_path}` : "",
          }));
        }
      }
    }
  }

  // Fallback via ElfHosted Stremio meta addon when TMDB key is missing or IMDb ID unresolved
  if (!imdbId || (mediaType === "series" && (!Array.isArray(meta.episodes) || (meta.episodes as unknown[]).length === 0))) {
    const addonId = imdbId || rawId;
    if (addonId && !addonId.startsWith("anilist:")) {
      const elfPrefix = opts.lang === "fr" ? "/%7B%22language%22%3A%22fr-FR%22%7D" : "";
      const d = await fetchJsonWithTimeout<{ meta?: Record<string, any> }>(
        `https://tmdb.elfhosted.com${elfPrefix}/meta/${mediaType}/${encodeURIComponent(addonId)}.json`,
        { headers: { Accept: "application/json" } },
        7000
      );
      const m = d?.meta;
      if (m) {
        if (!imdbId && typeof m.imdb_id === "string") imdbId = m.imdb_id;
        if (!imdbId && typeof m.id === "string" && m.id.startsWith("tt")) imdbId = m.id;
        const videos = Array.isArray(m.videos) ? m.videos : [];
        const seasonMap = new Map<number, Array<Record<string, unknown>>>();
        for (const v of videos) {
          const sn = Number(v.season ?? 0);
          if (sn > 0) {
            const list = seasonMap.get(sn) ?? [];
            list.push({
              season: sn,
              episode: Number(v.episode ?? v.number ?? list.length + 1),
              name: String(v.name ?? v.title ?? `Episode ${v.episode ?? list.length + 1}`),
              overview: String(v.overview ?? v.description ?? ""),
              airDate: String(v.released ?? "").slice(0, 10),
              runtime: "",
              stillUrl: typeof v.thumbnail === "string" ? v.thumbnail : "",
            });
            seasonMap.set(sn, list);
          }
        }
        const fallbackSeasons = [...seasonMap.entries()]
          .sort((a, b) => a[0] - b[0])
          .map(([season, eps]) => ({ season, name: `Season ${season}`, episodeCount: eps.length }));
        const targetSeason = opts.season || fallbackSeasons[0]?.season || 1;
        meta = {
          ...meta,
          imdbId,
          title: String(meta.title || m.name || ""),
          overview: String(meta.overview || m.description || ""),
          runtime: String(meta.runtime || m.runtime || ""),
          logoUrl: String(meta.logoUrl || m.logo || ""),
          backdropUrl: String(meta.backdropUrl || m.background || ""),
          posterUrl: String(meta.posterUrl || m.poster || ""),
          genres: Array.isArray(meta.genres) && (meta.genres as unknown[]).length ? meta.genres : (Array.isArray(m.genres) ? m.genres : []),
          seasons: Array.isArray(meta.seasons) && (meta.seasons as unknown[]).length ? meta.seasons : fallbackSeasons,
          episodes: Array.isArray(meta.episodes) && (meta.episodes as unknown[]).length ? meta.episodes : (seasonMap.get(targetSeason) ?? []),
        };
      }
    }
  }

  // Overlay authentic D1 IMDb rating
  if (imdbId && /^tt\d{5,10}$/.test(imdbId)) {
    try {
      const ratings = await lookupImdbRatings(db, [imdbId]);
      const hit = ratings[imdbId];
      if (hit && hit.rating > 0) {
        meta.rating = Number(hit.rating.toFixed(1));
        meta.ratingSource = "imdb";
        meta.imdbVotes = hit.votes;
      }
    } catch {
      // Ignore
    }
  }

  return meta;
}

// ── Live Sports Engine (Stremio Sports Add-ons configured in Admin) ───────────

const CANONICAL_SPORTS = ["Hockey", "Basketball", "Football", "Motorsports", "MMA & Boxing", "Baseball", "Tennis", "Soccer"];
const REPLAY_VOD_RE = /\b(replays?|re-?runs?|rebroadcasts?|full\s+(match|game|event|fight|race)\s+replay|(match|game|event|fight|race)\s+replay|highlights?|extended\s+highlights|condensed\s+(game|match)|vod|on[\s-]?demand|archived?|recaps?|encore|classic\s+(match|game|fight|race))\b/i;
const NON_SPORTS_CHANNEL_RE = /\b(cnn|bbc\s*news|fox\s*news|msnbc|sky\s*news|cnbc|bloomberg|al\s*jazeera|euronews|france\s*24|hbo|showtime|netflix|disney\s*channel|cartoon\s*network|nickelodeon|mtv|discovery\s*channel|history\s*channel|national\s*geographic|24\/7\s*channel)\b/i;
const AMERICAN_FOOTBALL_RE = /\b(american\s*football|nfl|ncaaf|ncaa\s*football|college\s*football|cfb|cfl|ufl|xfl|super\s*bowl|gridiron|redzone|red\s*zone)\b/i;

function normalizeSportName(raw: string): string | null {
  const s = raw.trim().toLowerCase();
  if (!s) return null;
  if (AMERICAN_FOOTBALL_RE.test(s)) return "Football";
  if (/\b(hockey|nhl|ahl|khl|iihf|pwhl|stanley\s*cup)\b/.test(s)) return "Hockey";
  if (/\b(basketball|nba|wnba|ncaab|ncaam|ncaaw|euroleague|fiba|march\s*madness)\b/.test(s)) return "Basketball";
  if (/\b(motorsports?|f1|formula\s*1|formula\s*one|formula\s*2|formula\s*3|formula\s*e|nascar|motogp|moto2|moto3|indycar|wrc|wec|le\s*mans|superbike|wsbk|imsa|supercars|grand\s*prix|auto\s*racing|motor\s*racing)\b/.test(s)) return "Motorsports";
  if (/\b(ufc|mma|boxing|bellator|pfl|bkfc|one\s*championship|cage\s*warriors|fight\s*night|mixed\s*martial\s*arts|combat\s*sports)\b/.test(s)) return "MMA & Boxing";
  if (/\b(baseball|mlb|milb|npb|kbo|world\s*series|college\s*baseball)\b/.test(s)) return "Baseball";
  if (/\b(tennis|atp|wta|wimbledon|roland\s*garros|french\s*open|australian\s*open|davis\s*cup)\b/.test(s)) return "Tennis";
  if (s === "football" || /\b(soccer|football|premier\s*league|epl|champions\s*league|ucl|europa\s*league|conference\s*league|mls|la\s*liga|laliga|serie\s*a|bundesliga|ligue\s*1|ligue\s*2|uefa|fifa|fa\s*cup|carabao\s*cup|efl|eredivisie|primeira\s*liga|liga\s*mx|copa\s*america|copa\s*libertadores|world\s*cup|nwsl|wsl|concacaf)\b/.test(s)) return "Soccer";
  return null;
}

function normalizeAddonBase(manifestUrl: string): string {
  return manifestUrl.trim().replace(/\/manifest\.json(\?.*)?$/i, "").replace(/\/+$/, "");
}

export async function loadLiveSportsSnapshot(addons: SportsAddonConfig[]): Promise<{
  configured: boolean;
  pills: Array<{ id: string; label: string; liveCount: number; totalCount: number }>;
  events: WebMediaItem[];
}> {
  const active = addons.filter((a) => a.enabled && a.manifestUrl);
  if (!active.length) {
    return { configured: false, pills: [], events: [] };
  }

  const allEvents: WebMediaItem[] = [];
  await Promise.all(
    active.slice(0, 4).map(async (addon) => {
      const base = normalizeAddonBase(addon.manifestUrl);
      const manifest = await fetchJsonWithTimeout<{ catalogs?: Array<Record<string, any>> }>(`${base}/manifest.json`, { headers: { Accept: "application/json" } }, 6500);
      const catalogs = Array.isArray(manifest?.catalogs) ? manifest.catalogs.slice(0, 10) : [];
      await Promise.all(
        catalogs.map(async (cat) => {
          const cType = String(cat.type ?? "");
          const cId = String(cat.id ?? "");
          const cName = String(cat.name ?? cId);
          if (!cType || !cId) return;
          if (REPLAY_VOD_RE.test(`${cId} ${cName}`)) return;
          const catUrl = `${base}/catalog/${encodeURIComponent(cType)}/${encodeURIComponent(cId)}.json`;
          const data = await fetchJsonWithTimeout<{ metas?: Array<Record<string, any>> }>(catUrl, { headers: { Accept: "application/json" } }, 6500);
          for (const m of data?.metas ?? []) {
            const rawId = String(m.id ?? "").trim();
            const name = String(m.name ?? "").trim();
            if (!rawId || !name) continue;
            const desc = String(m.description ?? "");
            const releaseInfo = String(m.releaseInfo ?? "");
            const genres = Array.isArray(m.genres) ? (m.genres as string[]).map(String) : [];
            const status = String(m.status ?? "").toLowerCase();
            if (m.isReplay === true || m.vod === true || m.isVod === true || m.isLive === false) continue;
            if (["replay", "vod", "ended", "finished", "final", "archived"].includes(status)) continue;
            if (REPLAY_VOD_RE.test(`${name} ${desc} ${releaseInfo} ${genres.join(" ")} ${rawId} ${cName}`)) continue;
            if (NON_SPORTS_CHANNEL_RE.test(`${name} ${desc}`)) continue;
            const sport = AMERICAN_FOOTBALL_RE.test(`${name} ${desc}`)
              ? "Football"
              : (genres.map((g) => normalizeSportName(g)).find(Boolean) ?? normalizeSportName(`${name} ${desc}`) ?? normalizeSportName(cName));
            if (!sport) continue;
            const isLiveNow = /\blive\b|🔴|●\s*live|in progress|now playing/i.test(`${name} ${desc} ${releaseInfo}`);
            allEvents.push({
              id: `sports::${addon.id}::${cType}::${rawId}`,
              type: "movie",
              title: name,
              overview: desc,
              year: "",
              releaseDate: "",
              rating: null,
              posterUrl: typeof m.poster === "string" && m.poster.startsWith("http") ? m.poster : (typeof m.background === "string" ? m.background : ""),
              backdropUrl: typeof m.background === "string" && m.background.startsWith("http") ? m.background : (typeof m.poster === "string" ? m.poster : ""),
              genres: [sport],
              isLiveEvent: true,
              isLiveNow,
              sportCategory: sport,
              startLabel: String(m.releaseInfo ?? (isLiveNow ? "LIVE NOW" : "Upcoming")),
              addonId: addon.id,
              stremioType: cType,
              stremioId: rawId,
            });
          }
        })
      );
    })
  );

  // Dedupe
  const seen = new Set<string>();
  const events = allEvents.filter((e) => {
    const k = `${e.sportCategory}:${e.title.toLowerCase()}`;
    if (seen.has(k)) return false;
    seen.add(k);
    return true;
  });

  if (!events.length) return { configured: true, pills: [], events: [] };

  const bySport = new Map<string, WebMediaItem[]>();
  for (const ev of events) {
    const sp = ev.sportCategory;
    if (!sp || !CANONICAL_SPORTS.includes(sp)) continue;
    const list = bySport.get(sp) ?? [];
    list.push(ev);
    bySport.set(sp, list);
  }

  const ordered: Array<{ id: string; label: string; liveCount: number; totalCount: number }> = [];
  for (const canon of CANONICAL_SPORTS) {
    const list = bySport.get(canon);
    if (list?.length) ordered.push({ id: canon, label: canon, liveCount: list.filter((e) => e.isLiveNow).length, totalCount: list.length });
  }

  return { configured: true, pills: ordered, events };
}

export async function resolveSportsEventStreams(
  addons: SportsAddonConfig[],
  opts: { addonId: string; stremioType: string; stremioId: string; origin: string; vaultKey: string }
): Promise<Array<{ label: string; quality: string; url: string; source: string }>> {
  const addon = addons.find((a) => a.enabled && a.id === opts.addonId);
  if (!addon) return [];
  const base = normalizeAddonBase(addon.manifestUrl);
  const endpoint = `${base}/stream/${encodeURIComponent(opts.stremioType)}/${encodeURIComponent(opts.stremioId)}.json`;
  const data = await fetchJsonWithTimeout<{ streams?: Array<Record<string, any>> }>(endpoint, { headers: { Accept: "application/json" } }, 8500);
  const out: Array<{ label: string; quality: string; url: string; source: string }> = [];
  for (const s of data?.streams ?? []) {
    const rawUrl = typeof s.url === "string" ? s.url.trim() : "";
    if (!rawUrl.startsWith("http")) continue;
    const ssrf = isSsrfSafeHttpUrl(rawUrl);
    if (!ssrf.ok) continue;
    const reqHeaders = sanitizeProxyHeaders(s.behaviorHints?.proxyHeaders?.request);
    // Always proxy live sports streams through Andromeda Cloud so CORS & Referer headers work cleanly in Safari/Chrome
    const tok = await signStreamToken({ u: rawUrl, h: reqHeaders, k: "sports" }, opts.vaultKey);
    const proxiedUrl = buildProxiedStreamUrl(opts.origin, tok);
    const rawTitle = `${String(s.name ?? "")} ${String(s.title ?? s.description ?? "")}`.trim();
    const qual = rawTitle.match(/\b(4K|2160p|1080p|720p|HD|SD)\b/i)?.[1]?.toUpperCase() ?? "LIVE";
    out.push({
      source: addon.name,
      quality: qual,
      label: rawTitle || `${addon.name} · ${qual}`,
      url: proxiedUrl,
    });
  }
  return out;
}
