import Foundation

struct SubtitleCue {
    let startMs: Int64
    let endMs: Int64
    let text: String
}

func parseSubtitles(raw: String) -> [SubtitleCue] {
    var cues: [SubtitleCue] = []
    let normalized = raw.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n")
    let blocks = normalized.components(separatedBy: "\n\n")
    for block in blocks {
        let lines = block.components(separatedBy: "\n")
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        guard let arrowIdx = lines.firstIndex(where: { $0.contains("-->") }) else { continue }
        let parts = lines[arrowIdx].components(separatedBy: "-->")
        guard parts.count >= 2 else { continue }
        let startToken = parts[0].trimmingCharacters(in: .whitespaces).components(separatedBy: " ").first ?? ""
        let endToken = parts[1].trimmingCharacters(in: .whitespaces).components(separatedBy: " ").first ?? ""
        guard let sMs = parseTimestampMs(startToken), let eMs = parseTimestampMs(endToken) else { continue }
        let text = lines.dropFirst(arrowIdx + 1)
            .joined(separator: "\n")
            .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        if !text.isEmpty {
            cues.append(SubtitleCue(startMs: sMs, endMs: eMs, text: text))
        }
    }
    return cues
}

func parseTimestampMs(_ s: String) -> Int64? {
    let clean = s.replacingOccurrences(of: ",", with: ".")
    let comps = clean.components(separatedBy: ":")
    guard comps.count == 2 || comps.count == 3 else { return nil }
    var hours: Int64 = 0
    var mins: Int64 = 0
    var secPart = ""
    if comps.count == 3 {
        hours = Int64(comps[0]) ?? 0
        mins = Int64(comps[1]) ?? 0
        secPart = comps[2]
    } else {
        mins = Int64(comps[0]) ?? 0
        secPart = comps[1]
    }
    let secPieces = secPart.components(separatedBy: ".")
    let secs = Int64(secPieces[0]) ?? 0
    let msStr = secPieces.count > 1
        ? String(secPieces[1].prefix(3)).padding(toLength: 3, withPad: "0", startingAt: 0)
        : "0"
    let ms = Int64(msStr) ?? 0
    return ((hours * 3600) + (mins * 60) + secs) * 1000 + ms
}

func formatTimecode(_ seconds: Double, remaining: Bool = false) -> String {
    guard seconds.isFinite && seconds >= 0 else { return remaining ? "-0:00" : "0:00" }
    let total = Int(seconds.rounded(.down))
    let h = total / 3600
    let m = (total % 3600) / 60
    let s = total % 60
    let body = h > 0
        ? String(format: "%d:%02d:%02d", h, m, s)
        : String(format: "%d:%02d", m, s)
    return remaining ? "-\(body)" : body
}

// MARK: - Strict English & French Subtitle Allowlist (1:1 mirror of SubtitleLanguageFilter.kt)

enum AllowedSubtitleLanguage: Int, Equatable, CaseIterable {
    case english = 0
    case french = 1

    var sortRank: Int { rawValue }

    var displayName: String {
        switch self {
        case .english: return "English"
        case .french: return "French"
        }
    }

    var canonicalCode: String {
        switch self {
        case .english: return "en"
        case .french: return "fr"
        }
    }
}

struct ClassifiedSubtitle: Equatable {
    let language: AllowedSubtitleLanguage
    let isCanadian: Bool
    let isForced: Bool
    let isSdh: Bool

    /// Variant order within language group:
    /// - English: standard (0) -> forced (1) -> SDH (2)
    /// - French:  standard (0) -> Canadian (1) -> forced (2) -> SDH (3)
    var variantSortRank: Int {
        switch language {
        case .english:
            if isSdh { return 2 }
            if isForced { return 1 }
            return 0
        case .french:
            if isSdh { return 3 }
            if isForced { return 2 }
            if isCanadian { return 1 }
            return 0
        }
    }

    var subSortRank: Int {
        if isForced && isSdh { return 2 }
        if isCanadian && (isForced || isSdh) { return 1 }
        return 0
    }

    var cleanLabel: String {
        var tags: [String] = []
        if language == .french && isCanadian { tags.append("Canada") }
        if isForced { tags.append("Forced") }
        if isSdh { tags.append("SDH") }
        if tags.isEmpty { return language.displayName }
        return "\(language.displayName) (\(tags.joined(separator: " · ")))"
    }
}

private let unknownSubtitleLangCodes: Set<String> = [
    "", "und", "unk", "unknown", "none", "mul", "zxx", "mis", "qaa", "n/a", "na", "null",
]
private let englishExactCodes: Set<String> = ["en", "eng", "en-us", "en-gb", "en-ca", "en-au"]
private let frenchExactCodes: Set<String> = ["fr", "fre", "fra", "fr-fr", "fr-ca", "fr-qc"]
private let canadianFrenchExactCodes: Set<String> = ["fr-ca", "fr-qc", "fre-ca", "fra-ca", "fre-qc", "fra-qc"]

private let englishLabelRegex = try! NSRegularExpression(pattern: "(?<![a-z0-9])(english|anglais)(?![a-z0-9])")
private let frenchLabelRegex = try! NSRegularExpression(pattern: "(?<![a-z0-9])(french|francais|quebecois|quebecoise|vff|vfq)(?![a-z0-9])")
private let canadianFrenchLabelRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(canada|canadian|canadien|canadienne|quebec|quebecois|quebecoise|vfq|fr-ca|fr-qc)(?![a-z0-9])"
)
private let forcedEnRegex = try! NSRegularExpression(pattern: "(?<![a-z0-9])forced(?![a-z0-9])")
private let forcedFrRegex = try! NSRegularExpression(pattern: "(?<![a-z0-9])(forced|force|forces|forcee|forcees)(?![a-z0-9])")
private let sdhRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(sdh|cc|closed captions?|hearing impaired|hi|sme|malentendants?|sourds?)(?![a-z0-9])"
)

private func foldSubtitleAsciiLower(_ input: String) -> String {
    guard !input.isEmpty else { return "" }
    return input
        .lowercased()
        .folding(options: .diacriticInsensitive, locale: Locale(identifier: "en_US_POSIX"))
}

private func normalizeSubtitleCode(_ raw: String) -> String {
    foldSubtitleAsciiLower(raw)
        .trimmingCharacters(in: .whitespacesAndNewlines)
        .replacingOccurrences(of: "_", with: "-")
}

private func regexMatches(_ regex: NSRegularExpression, in text: String) -> Bool {
    guard !text.isEmpty else { return false }
    let range = NSRange(text.startIndex..<text.endIndex, in: text)
    return regex.firstMatch(in: text, options: [], range: range) != nil
}

private func isEnglishCode(_ code: String) -> Bool {
    englishExactCodes.contains(code) || code.hasPrefix("en-") || code.hasPrefix("eng-")
}

private func isFrenchCode(_ code: String) -> Bool {
    frenchExactCodes.contains(code) || code.hasPrefix("fr-") || code.hasPrefix("fre-") || code.hasPrefix("fra-")
}

private func isCanadianFrenchCode(_ code: String) -> Bool {
    canadianFrenchExactCodes.contains(code)
        || code.hasPrefix("fr-ca-")
        || code.hasPrefix("fr-qc-")
        || code.hasPrefix("fre-ca-")
        || code.hasPrefix("fra-ca-")
        || code.hasPrefix("fre-qc-")
        || code.hasPrefix("fra-qc-")
}

private func classifySubtitleFromText(label: String?, title: String?) -> AllowedSubtitleLanguage? {
    let parts = [label, title]
        .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
        .filter { !$0.isEmpty }
    guard !parts.isEmpty else { return nil }

    for part in parts {
        let code = normalizeSubtitleCode(part)
        if isEnglishCode(code) { return .english }
        if isFrenchCode(code) { return .french }
    }

    let combined = foldSubtitleAsciiLower(parts.joined(separator: " "))
    if regexMatches(englishLabelRegex, in: combined) { return .english }
    if regexMatches(frenchLabelRegex, in: combined) { return .french }
    return nil
}

func isAllowedSubtitleLanguage(language: String?, label: String? = nil, title: String? = nil) -> Bool {
    classifySubtitleTrack(language: language, label: label, title: title) != nil
}

func classifySubtitleTrack(
    language: String?,
    label: String? = nil,
    title: String? = nil,
    isForcedFlag: Bool = false,
    isSdhFlag: Bool = false
) -> ClassifiedSubtitle? {
    let rawLang = (language ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    let normalizedCode = normalizeSubtitleCode(rawLang)

    let resolvedLang: AllowedSubtitleLanguage
    if !unknownSubtitleLangCodes.contains(normalizedCode) {
        if isEnglishCode(normalizedCode) {
            resolvedLang = .english
        } else if isFrenchCode(normalizedCode) {
            resolvedLang = .french
        } else if regexMatches(englishLabelRegex, in: foldSubtitleAsciiLower(rawLang)) {
            resolvedLang = .english
        } else if regexMatches(frenchLabelRegex, in: foldSubtitleAsciiLower(rawLang)) {
            resolvedLang = .french
        } else {
            return nil
        }
    } else {
        guard let fromText = classifySubtitleFromText(label: label, title: title) else {
            return nil
        }
        resolvedLang = fromText
    }

    let combinedMeta = foldSubtitleAsciiLower(
        [label, title]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
    )

    let isCanadian = resolvedLang == .french && (
        isCanadianFrenchCode(normalizedCode)
            || isCanadianFrenchCode(normalizeSubtitleCode(label ?? ""))
            || isCanadianFrenchCode(normalizeSubtitleCode(title ?? ""))
            || regexMatches(canadianFrenchLabelRegex, in: combinedMeta)
    )

    let isForced: Bool = isForcedFlag || {
        switch resolvedLang {
        case .english: return regexMatches(forcedEnRegex, in: combinedMeta)
        case .french: return regexMatches(forcedFrRegex, in: combinedMeta)
        }
    }()

    let isSdh = isSdhFlag || regexMatches(sdhRegex, in: combinedMeta)

    return ClassifiedSubtitle(
        language: resolvedLang,
        isCanadian: isCanadian,
        isForced: isForced,
        isSdh: isSdh
    )
}

func formatDisambiguatedSubtitleLabels(_ items: [(ClassifiedSubtitle, Bool)]) -> [String] {
    let hasEmbedded = items.contains { !$0.1 }
    var baseCounts: [String: Int] = [:]
    return items.map { (classified, isExternal) in
        let base = (isExternal && hasEmbedded)
            ? "\(classified.cleanLabel) · External"
            : classified.cleanLabel
        let n = (baseCounts[base] ?? 0) + 1
        baseCounts[base] = n
        return n > 1 ? "\(base) #\(n)" : base
    }
}

func filterAndSortExternalSubtitles(
    _ tracks: [SessionSubOption],
    maxStandardPerLanguage: Int = 3,
    maxVariantPerType: Int = 2,
    maxPerLanguage: Int = 6
) -> [SessionSubOption] {
    guard !tracks.isEmpty else { return [] }

    struct IndexedCandidate {
        let originalIndex: Int
        let track: SessionSubOption
        let classified: ClassifiedSubtitle
    }

    var seenUrls: Set<String> = []
    var candidates: [IndexedCandidate] = []
    for (idx, tr) in tracks.enumerated() {
        let trimmedUrl = tr.url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedUrl.isEmpty, seenUrls.insert(trimmedUrl).inserted else { continue }
        guard let classified = classifySubtitleTrack(language: tr.language, label: tr.label) else { continue }
        let cleanedTrack = SessionSubOption(
            id: tr.id,
            language: tr.language,
            label: tr.label,
            url: trimmedUrl
        )
        candidates.append(IndexedCandidate(originalIndex: idx, track: cleanedTrack, classified: classified))
    }

    let sorted = candidates.sorted { a, b in
        if a.classified.language.sortRank != b.classified.language.sortRank {
            return a.classified.language.sortRank < b.classified.language.sortRank
        }
        if a.classified.variantSortRank != b.classified.variantSortRank {
            return a.classified.variantSortRank < b.classified.variantSortRank
        }
        if a.classified.subSortRank != b.classified.subSortRank {
            return a.classified.subSortRank < b.classified.subSortRank
        }
        return a.originalIndex < b.originalIndex
    }

    var kept: [IndexedCandidate] = []
    for lang in AllowedSubtitleLanguage.allCases {
        let langGroup = sorted.filter { $0.classified.language == lang }
        if langGroup.isEmpty { continue }

        var variantOrder: [String] = []
        var byVariant: [String: [IndexedCandidate]] = [:]
        for cand in langGroup {
            let key = cand.classified.cleanLabel
            if byVariant[key] == nil {
                variantOrder.append(key)
                byVariant[key] = []
            }
            let cap = cand.classified.variantSortRank == 0 ? maxStandardPerLanguage : maxVariantPerType
            if (byVariant[key]?.count ?? 0) < cap {
                byVariant[key]?.append(cand)
            }
        }

        var selectedForLang: [IndexedCandidate] = []
        var remaining: [IndexedCandidate] = []
        for key in variantOrder {
            guard let bucket = byVariant[key], !bucket.isEmpty else { continue }
            if selectedForLang.count < maxPerLanguage {
                selectedForLang.append(bucket[0])
                if bucket.count > 1 {
                    remaining.append(contentsOf: bucket.dropFirst())
                }
            }
        }
        for extra in remaining {
            if selectedForLang.count >= maxPerLanguage { break }
            selectedForLang.append(extra)
        }

        selectedForLang.sort { a, b in
            if a.classified.variantSortRank != b.classified.variantSortRank {
                return a.classified.variantSortRank < b.classified.variantSortRank
            }
            if a.classified.subSortRank != b.classified.subSortRank {
                return a.classified.subSortRank < b.classified.subSortRank
            }
            return a.originalIndex < b.originalIndex
        }
        kept.append(contentsOf: selectedForLang)
    }

    let labels = formatDisambiguatedSubtitleLabels(kept.map { ($0.classified, false) })
    return kept.enumerated().map { idx, cand in
        let canonicalLang = (cand.classified.language == .french && cand.classified.isCanadian)
            ? "fr-CA"
            : cand.classified.language.canonicalCode
        return SessionSubOption(
            id: cand.track.id,
            language: canonicalLang,
            label: labels[idx],
            url: cand.track.url
        )
    }
}

// MARK: - Strict English & French Audio Track Allowlist + VFQ Priority (1:1 mirror of AudioLanguageFilter.kt)

enum AllowedAudioLanguage: Int, Equatable {
    case english = 0
    case french = 1

    var displayName: String {
        switch self {
        case .english: return "English"
        case .french: return "French"
        }
    }
}

struct ClassifiedAudioTrack: Equatable {
    let language: AllowedAudioLanguage
    let isVfq: Bool

    var cleanLanguageLabel: String {
        if language == .french && isVfq {
            return "French (VFQ)"
        }
        return language.displayName
    }
}

private let audioEnglishLabelRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(english|anglais|en-us|en-gb|en-ca)(?![a-z0-9])"
)
private let audioFrenchLabelRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(french|francais|quebecois|quebecoise|truefrench|vff|vfq|vfi|vf2|vf|fr-ca|fr-qc|fr-fr)(?![a-z0-9])"
)
private let audioVfqLabelRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(vfq|fr-ca|fr-qc|qc|quebec|quebecois|quebecoise|canada|canadian|canadien|canadienne)(?![a-z0-9])"
)

func isFrenchAudioPreference(_ preferredLanguage: String?) -> Bool {
    let norm = normalizeSubtitleCode(preferredLanguage ?? "")
    guard !norm.isEmpty else { return false }
    return isFrenchCode(norm) || regexMatches(audioFrenchLabelRegex, in: norm)
}

func mpvAlangOption(for preferredLanguage: String?) -> String {
    if isFrenchAudioPreference(preferredLanguage) {
        return "fr-ca,fr-CA,fr-qc,fr,fre,fra,en,eng"
    }
    return "en,eng,fr,fre,fra"
}

private let audioExcludedAuxiliaryRegex = try! NSRegularExpression(
    pattern: "(?<![a-z0-9])(commentary|commentaire|commentaires|director'?s?\\s+comment|cast\\s+comment|audio\\s+comment|audio\\s*description|audiodescription|descriptive\\s+audio|descriptive|visually\\s+impaired|visual\\s+impaired|for\\s+the\\s+blind|blind|dvs|sdh|hearing\\s+impaired|hard\\s+of\\s+hearing|malvoyant|malvoyants|non-?voyant|sourds|malentendants|isolated\\s+score|music\\s+only|ad)(?![a-z0-9])",
    options: []
)

func isExcludedAuxiliaryAudioTrack(
    language: String?,
    label: String? = nil,
    title: String? = nil
) -> Bool {
    let combined = foldSubtitleAsciiLower(
        [language, label, title]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
    )
    guard !combined.isEmpty else { return false }
    return regexMatches(audioExcludedAuxiliaryRegex, in: combined)
}

func classifyAudioTrack(
    language: String?,
    label: String? = nil,
    title: String? = nil
) -> ClassifiedAudioTrack? {
    if isExcludedAuxiliaryAudioTrack(language: language, label: label, title: title) {
        return nil
    }
    let rawLang = (language ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    let normalizedCode = normalizeSubtitleCode(rawLang)

    let resolvedLang: AllowedAudioLanguage
    if !unknownSubtitleLangCodes.contains(normalizedCode) {
        if isEnglishCode(normalizedCode) {
            resolvedLang = .english
        } else if isFrenchCode(normalizedCode) {
            resolvedLang = .french
        } else if regexMatches(audioEnglishLabelRegex, in: foldSubtitleAsciiLower(rawLang)) {
            resolvedLang = .english
        } else if regexMatches(audioFrenchLabelRegex, in: foldSubtitleAsciiLower(rawLang)) {
            resolvedLang = .french
        } else {
            return nil
        }
    } else {
        let parts = [label, title]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        guard !parts.isEmpty else { return nil }
        var detected: AllowedAudioLanguage? = nil
        for part in parts {
            let code = normalizeSubtitleCode(part)
            if isEnglishCode(code) { detected = .english; break }
            if isFrenchCode(code) { detected = .french; break }
        }
        if detected == nil {
            let combined = foldSubtitleAsciiLower(parts.joined(separator: " "))
            if regexMatches(audioFrenchLabelRegex, in: combined) {
                detected = .french
            } else if regexMatches(audioEnglishLabelRegex, in: combined) {
                detected = .english
            }
        }
        guard let found = detected else { return nil }
        resolvedLang = found
    }

    let combinedMeta = foldSubtitleAsciiLower(
        [rawLang, label, title]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
    )

    let isVfq = resolvedLang == .french && (
        isCanadianFrenchCode(normalizedCode)
            || isCanadianFrenchCode(normalizeSubtitleCode(label ?? ""))
            || isCanadianFrenchCode(normalizeSubtitleCode(title ?? ""))
            || regexMatches(audioVfqLabelRegex, in: combinedMeta)
    )

    return ClassifiedAudioTrack(language: resolvedLang, isVfq: isVfq)
}

func audioTrackSortRank(_ classified: ClassifiedAudioTrack, preferFrench: Bool) -> Int {
    if preferFrench {
        if classified.language == .french && classified.isVfq { return 0 }
        if classified.language == .french { return 1 }
        return 2
    } else {
        if classified.language == .english { return 0 }
        if classified.language == .french && classified.isVfq { return 1 }
        return 2
    }
}

// MARK: - Forced-Subtitle Startup Selection (1:1 mirror of SubtitleLanguageFilter.kt)

enum StartupSubtitleMode: Equatable {
    case explicitLanguage
    case autoForcedOnly
    case explicitOff
}

func resolveStartupSubtitleMode(_ preferredSubLang: String?) -> StartupSubtitleMode {
    let norm = (preferredSubLang ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    switch norm {
    case "explicit_off":
        return .explicitOff
    case "", "off", "none", "auto_forced":
        return .autoForcedOnly
    default:
        return .explicitLanguage
    }
}

private struct StartupSubtitleCandidate<T> {
    let index: Int
    let track: T
    let classified: ClassifiedSubtitle
    let isExternal: Bool
}

func pickStartupSubtitleTrack<T>(
    tracks: [T],
    preferredSubLang: String?,
    preferredAudioOrAppLang: String?,
    languageOf: (T) -> String?,
    labelOf: (T) -> String? = { _ in nil },
    titleOf: (T) -> String? = { _ in nil },
    isForcedFlagOf: (T) -> Bool = { _ in false },
    isSdhFlagOf: (T) -> Bool = { _ in false },
    isExternalOf: (T) -> Bool = { _ in false }
) -> T? {
    guard !tracks.isEmpty else { return nil }
    let mode = resolveStartupSubtitleMode(preferredSubLang)
    if mode == .explicitOff { return nil }

    var classifiedTracks: [StartupSubtitleCandidate<T>] = []
    for (idx, tr) in tracks.enumerated() {
        guard let cls = classifySubtitleTrack(
            language: languageOf(tr),
            label: labelOf(tr),
            title: titleOf(tr),
            isForcedFlag: isForcedFlagOf(tr),
            isSdhFlag: isSdhFlagOf(tr)
        ) else { continue }
        classifiedTracks.append(
            StartupSubtitleCandidate(index: idx, track: tr, classified: cls, isExternal: isExternalOf(tr))
        )
    }
    guard !classifiedTracks.isEmpty else { return nil }

    switch mode {
    case .explicitOff:
        return nil
    case .explicitLanguage:
        let rawPref = (preferredSubLang ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let folded = foldSubtitleAsciiLower(rawPref)
        let desiredLang: AllowedSubtitleLanguage = classifySubtitleTrack(language: rawPref, label: rawPref)?.language
            ?? ((folded.hasPrefix("fr") || folded.contains("french") || folded.contains("francais")) ? .french : .english)
        return classifiedTracks
            .filter { $0.classified.language == desiredLang }
            .sorted { a, b in
                if a.classified.isForced != b.classified.isForced { return !a.classified.isForced }
                if a.classified.isSdh != b.classified.isSdh { return !a.classified.isSdh }
                if a.isExternal != b.isExternal { return !a.isExternal }
                return a.index < b.index
            }
            .first?.track
    case .autoForcedOnly:
        let rawAudio = (preferredAudioOrAppLang ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let normAudio = normalizeSubtitleCode(rawAudio)
        let audioFolded = foldSubtitleAsciiLower(rawAudio)
        let desiredLang: AllowedSubtitleLanguage = (isFrenchCode(normAudio) || regexMatches(frenchLabelRegex, in: audioFolded))
            ? .french
            : .english
        let preferCanadian = desiredLang == .french && (
            isCanadianFrenchCode(normAudio) || regexMatches(canadianFrenchLabelRegex, in: audioFolded)
        )
        return classifiedTracks
            .filter { $0.classified.language == desiredLang && $0.classified.isForced }
            .sorted { a, b in
                if a.isExternal != b.isExternal { return !a.isExternal }
                if a.classified.isSdh != b.classified.isSdh { return !a.classified.isSdh }
                if preferCanadian && a.classified.isCanadian != b.classified.isCanadian {
                    return a.classified.isCanadian
                }
                return a.index < b.index
            }
            .first?.track
    }
}
