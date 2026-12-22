package elliptic

data class PackSpec(val id: String, val title: String, val bytes: Int, val sha256: String) {
    val asset get() = "$id.etpack"
    val releaseUrl get() = "https://github.com/janec4sure/elliptic-tunes-app/releases/download/v0.7.41/$asset"
}
object PackCatalog {
    val packs = listOf(
        PackSpec("organic-colors","Organic colors",2740120,"dc0ec44191af5fed0f542f5d86f3fb5136363d2c9e6aa841f8b65756aeca9bf6"),
        PackSpec("digital-keys","Digital keys",794433,"d42ed3a2a88ea6dac48d043cd8c5a290e359cb84d377be3019c99d3c554e0489"),
        PackSpec("bells-and-mallets","Bells and mallets",1058830,"f2d5ca5a6e510b6c1b119a1c710074e31af0ab62a6ad841df29b9aec849a83f1"),
    )
    fun find(id: String) = packs.firstOrNull { it.id == id }
}
