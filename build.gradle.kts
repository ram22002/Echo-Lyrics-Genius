plugins {
    id("dev.brahmkshatriya.echo.wasm") version "1.1.1"
}

echoExtensionRepo {
    packageId = "dev.brahmkshatriya.echo.extension.echo_lyrics_genius"
    version = "1.1.1"
    versionCode = 2
    minEchoVersion = "0.1.0"
    author("ram22002", "https://github.com/ram22002")
    repoUrl = "https://github.com/ram22002/Echo-Lyrics-Genius"
    license = "GPL-3.0"

    extension("echo_lyrics_genius") {
        name = "Genius"
        description = "Genius lyrics (plain text, no timestamps)."
        icon = "icon.png"
        tags("lyrics")

        permissions {
            http("genius.com")
        }
    }
}
