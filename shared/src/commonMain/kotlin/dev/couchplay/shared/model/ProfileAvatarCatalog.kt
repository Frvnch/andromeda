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
 * Static character-only Netflix-style profile avatar allowlist (30 pre-generated characters,
 * zero non-character object icons, zero custom uploads). Matches `composeResources/files/avatars.json`.
 */
object ProfileAvatarCatalog {
    const val DEFAULT_AVATAR_ID: String = "classic_red_smile"

    val all: List<ProfileAvatarSpec> = listOf(
        // Dune / Arrakis (6)
        ProfileAvatarSpec("dune_paul", ProfileAvatarCategory.DUNE, "Paul Atreides", "Paul Atréides", "avatar_dune_paul.png"),
        ProfileAvatarSpec("dune_sandworm", ProfileAvatarCategory.DUNE, "Sandworm", "Ver des sables", "avatar_dune_sandworm.png"),
        ProfileAvatarSpec("dune_chani", ProfileAvatarCategory.DUNE, "Chani", "Chani", "avatar_dune_chani.png"),
        ProfileAvatarSpec("dune_stilgar", ProfileAvatarCategory.DUNE, "Stilgar", "Stilgar", "avatar_dune_stilgar.png"),
        ProfileAvatarSpec("dune_jessica", ProfileAvatarCategory.DUNE, "Lady Jessica", "Dame Jessica", "avatar_dune_jessica.png"),
        ProfileAvatarSpec("dune_feyd", ProfileAvatarCategory.DUNE, "Feyd-Rautha", "Feyd-Rautha", "avatar_dune_feyd.png"),

        // Classic Faces (6)
        ProfileAvatarSpec("classic_red_smile", ProfileAvatarCategory.CLASSICS, "Crimson Smile", "Sourire Rouge", "avatar_classic_red_smile.png"),
        ProfileAvatarSpec("classic_blue_cool", ProfileAvatarCategory.CLASSICS, "Cobalt Cool", "Bleu Cool", "avatar_classic_blue_cool.png"),
        ProfileAvatarSpec("classic_teal_wink", ProfileAvatarCategory.CLASSICS, "Teal Wink", "Clin d'œil", "avatar_classic_teal_wink.png"),
        ProfileAvatarSpec("classic_gold_joy", ProfileAvatarCategory.CLASSICS, "Sunny Grin", "Sourire Soleil", "avatar_classic_gold_joy.png"),
        ProfileAvatarSpec("classic_purple_chill", ProfileAvatarCategory.CLASSICS, "Violet Chill", "Violet Détendu", "avatar_classic_purple_chill.png"),
        ProfileAvatarSpec("classic_coral_star", ProfileAvatarCategory.CLASSICS, "Coral Star", "Étoile Corail", "avatar_classic_coral_star.png"),

        // Animals (6)
        ProfileAvatarSpec("char_fox", ProfileAvatarCategory.ANIMALS, "Fox", "Renard", "avatar_char_fox.png"),
        ProfileAvatarSpec("char_cat", ProfileAvatarCategory.ANIMALS, "Midnight Cat", "Chat Nocturne", "avatar_char_cat.png"),
        ProfileAvatarSpec("char_panda", ProfileAvatarCategory.ANIMALS, "Panda", "Panda", "avatar_char_panda.png"),
        ProfileAvatarSpec("char_owl", ProfileAvatarCategory.ANIMALS, "Night Owl", "Hibou", "avatar_char_owl.png"),
        ProfileAvatarSpec("char_bear", ProfileAvatarCategory.ANIMALS, "Grizzly Bear", "Ours", "avatar_char_bear.png"),
        ProfileAvatarSpec("char_penguin", ProfileAvatarCategory.ANIMALS, "Ice Penguin", "Pingouin", "avatar_char_penguin.png"),

        // Sci-Fi & Cosmic (6)
        ProfileAvatarSpec("char_astronaut", ProfileAvatarCategory.SCIFI, "Astronaut", "Astronaute", "avatar_char_astronaut.png"),
        ProfileAvatarSpec("char_alien", ProfileAvatarCategory.SCIFI, "Cosmic Alien", "Extraterrestre", "avatar_char_alien.png"),
        ProfileAvatarSpec("char_robot", ProfileAvatarCategory.SCIFI, "Mecha Bot", "Robot", "avatar_char_robot.png"),
        ProfileAvatarSpec("char_cyber", ProfileAvatarCategory.SCIFI, "Cyber Hero", "Cyber Héros", "avatar_char_cyber.png"),
        ProfileAvatarSpec("char_monster", ProfileAvatarCategory.SCIFI, "Star Monster", "Petit Monstre", "avatar_char_monster.png"),
        ProfileAvatarSpec("char_ghost", ProfileAvatarCategory.SCIFI, "Boo Ghost", "Fantôme", "avatar_char_ghost.png"),

        // Heroes & Legends (6)
        ProfileAvatarSpec("char_ninja", ProfileAvatarCategory.HEROES, "Shadow Ninja", "Ninja", "avatar_char_ninja.png"),
        ProfileAvatarSpec("char_wizard", ProfileAvatarCategory.HEROES, "Wizard", "Sorcier", "avatar_char_wizard.png"),
        ProfileAvatarSpec("char_pirate", ProfileAvatarCategory.HEROES, "Sea Pirate", "Pirate", "avatar_char_pirate.png"),
        ProfileAvatarSpec("char_dragon", ProfileAvatarCategory.HEROES, "Baby Dragon", "Dragon", "avatar_char_dragon.png"),
        ProfileAvatarSpec("char_knight", ProfileAvatarCategory.HEROES, "Silver Knight", "Chevalier", "avatar_char_knight.png"),
        ProfileAvatarSpec("char_hero", ProfileAvatarCategory.HEROES, "Super Mask", "Super Héros", "avatar_char_hero.png"),
    )

    val byId: Map<String, ProfileAvatarSpec> = all.associateBy { it.id }

    val allowedIds: Set<String> = byId.keys

    val byCategory: List<Pair<ProfileAvatarCategory, List<ProfileAvatarSpec>>> =
        ProfileAvatarCategory.entries.map { category ->
            category to all.filter { it.category == category }
        }

    fun isValidAvatarId(id: String?): Boolean {
        val clean = id?.trim().orEmpty()
        return clean.isNotEmpty() && clean in byId
    }

    fun sanitizeAvatarId(id: String?): String? {
        val clean = id?.trim().orEmpty()
        return clean.takeIf { it in byId }
    }

    fun resolveOrDefault(id: String?): String = sanitizeAvatarId(id) ?: DEFAULT_AVATAR_ID

    fun specFor(id: String?): ProfileAvatarSpec = byId[resolveOrDefault(id)] ?: all.first()
}
