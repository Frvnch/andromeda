package dev.couchplay.shared.model

enum class ProfileAvatarCategory(
    val id: String,
    val labelEn: String,
    val labelFr: String,
) {
    DUNE("dune", "Dune / Arrakis", "Dune / Arrakis"),
    CLASSICS("classics", "Classic Faces", "Classiques"),
    ANIMALS("animals", "Animals", "Animaux"),
    SCIFI("scifi", "Sci-Fi & Cosmic", "Sci-Fi & Espace"),
    HEROES("heroes", "Heroes & Legends", "Héros & Légendes"),
    ;

    fun localizedLabel(isFrench: Boolean): String = if (isFrench) labelFr else labelEn
}

data class ProfileAvatarSpec(
    val id: String,
    val category: ProfileAvatarCategory,
    val labelEn: String,
    val labelFr: String,
    val pngFileName: String,
) {
    fun localizedLabel(isFrench: Boolean): String = if (isFrench) labelFr else labelEn
}

/**
 * Curated 8-character color ink profile avatar allowlist.
 * Legacy avatar IDs safely fall back to [DEFAULT_AVATAR_ID] via [resolveOrDefault].
 */
object ProfileAvatarCatalog {
    const val DEFAULT_AVATAR_ID: String = "dune_paul"

    val all: List<ProfileAvatarSpec> = listOf(
        ProfileAvatarSpec("dune_paul", ProfileAvatarCategory.DUNE, "Paul Atreides", "Paul Atréides", "avatar_dune_paul.png"),
        ProfileAvatarSpec("char_wizard", ProfileAvatarCategory.HEROES, "Magician", "Magicien", "avatar_char_wizard.png"),
        ProfileAvatarSpec("char_fox", ProfileAvatarCategory.ANIMALS, "Fox", "Renard", "avatar_char_fox.png"),
        ProfileAvatarSpec("char_knight", ProfileAvatarCategory.HEROES, "Knight", "Chevalier", "avatar_char_knight.png"),
        // Preserve the existing cloud ID for profiles that used the Ronin.
        ProfileAvatarSpec("char_ninja", ProfileAvatarCategory.ANIMALS, "Monkey", "Singe", "avatar_char_ninja.png"),
        ProfileAvatarSpec("char_astronaut", ProfileAvatarCategory.SCIFI, "Astronaut", "Astronaute", "avatar_char_astronaut.png"),
        ProfileAvatarSpec("char_alien", ProfileAvatarCategory.SCIFI, "Cosmic Alien", "Extraterrestre", "avatar_char_alien.png"),
        ProfileAvatarSpec("char_dragon", ProfileAvatarCategory.HEROES, "Dragon", "Dragon", "avatar_char_dragon.png"),
    )

    val byId: Map<String, ProfileAvatarSpec> = all.associateBy { it.id }

    val allowedIds: Set<String> = byId.keys

    val byCategory: List<Pair<ProfileAvatarCategory, List<ProfileAvatarSpec>>> =
        ProfileAvatarCategory.entries
            .map { category -> category to all.filter { it.category == category } }
            .filter { (_, items) -> items.isNotEmpty() }

    fun isValidAvatarId(id: String?): Boolean = sanitizeAvatarId(id) != null

    fun sanitizeAvatarId(id: String?): String? {
        val clean = id?.trim().orEmpty()
        // Keep existing owl profiles in the same picker slot.
        if (clean == "char_owl") return "char_alien"
        return clean.takeIf { it in byId }
    }

    fun resolveOrDefault(id: String?): String = sanitizeAvatarId(id) ?: DEFAULT_AVATAR_ID

    fun specFor(id: String?): ProfileAvatarSpec = byId[resolveOrDefault(id)] ?: all.first()
}
