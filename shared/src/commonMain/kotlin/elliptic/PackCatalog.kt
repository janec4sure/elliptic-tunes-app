package elliptic

data class PackSpec(val id: String, val title: String, val bytes: Int, val sha256: String, val releaseTag: String = "v0.7.41") {
    val asset get() = "$id.etpack"
    val releaseUrl get() = "https://github.com/janec4sure/elliptic-tunes-app/releases/download/$releaseTag/$asset"
}
object PackCatalog {
    val packs = listOf(
        PackSpec("acoustic-bass","Acoustic bass",1284868,"3e4936e544f04c87528f306483c1ed510e249b46eceec9c17fda7df462dd129e","v0.8.12"),
        PackSpec("organ-keys","Pipe organ",2647101,"861f6d2214d2299d6ebb279eb8ca15d048ac0174fb06ffcffff636ae92d87ef9","v0.8.7"),
        PackSpec("atmospheric-voices","Atmospheric Voices",309131,"5bcb85aed0482840921e3c321ce5c036c231e1e438f54355301c15248b142adf","v0.8.4"),
        PackSpec("organic-colors","Organic colors",2740120,"dc0ec44191af5fed0f542f5d86f3fb5136363d2c9e6aa841f8b65756aeca9bf6"),
        PackSpec("digital-keys","Digital keys",794433,"d42ed3a2a88ea6dac48d043cd8c5a290e359cb84d377be3019c99d3c554e0489"),
        PackSpec("bells-and-mallets","Bells and mallets",1058830,"f2d5ca5a6e510b6c1b119a1c710074e31af0ab62a6ad841df29b9aec849a83f1"),
        PackSpec("break-recordings","Acoustic break recordings",784111,
            "743d3af9c40f88947571022b46102a8517a42400b723275d0e3c871fd6769189","v0.8.29"),
    ) + ImportedSounds.packs
    fun find(id: String) = packs.firstOrNull { it.id == id }
}
