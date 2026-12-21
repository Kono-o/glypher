package dev.glypher.core.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The `.glypher` file for glyphs (`.glyph` in early versions): a self-describing, versioned JSON document holding one or more scenes and,
 * optionally, profiles (rule sets). This is the sharing/import/export format and also how built-in
 * presets are shipped in app assets.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class GlyphFile(
    @EncodeDefault val format: String = FORMAT,
    @EncodeDefault val version: Int = VERSION,
    @EncodeDefault val device: String = DEVICE_4A_PRO,
    val scenes: List<Scene> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    val meta: Meta = Meta(),
) {
    @Serializable
    data class Meta(
        val title: String = "",
        val author: String = "",
        val description: String = "",
        val license: String = "",
        val createdWith: String = "Glypher",
    )

    companion object {
        const val FORMAT = "glypher"
        const val VERSION = 1
        const val DEVICE_4A_PRO = "25111p"
        const val EXTENSION = "glypher"
        const val MIME_TYPE = "application/vnd.glypher+json"
    }
}

object GlyphJson {
    /** Lenient reader / stable writer shared by storage, import/export and presets. */
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        prettyPrint = false
        classDiscriminator = "type"
        explicitNulls = false
        // Values from a newer (or older) version that this build doesn't know fall back to defaults.
        coerceInputValues = true
    }

    fun encode(file: GlyphFile): String = json.encodeToString(GlyphFile.serializer(), file)

    /**
     * Parses a `.glyph` document. Throws [GlyphFormatException] when the file is not a Glypher
     * file or is from a newer, incompatible version.
     */
    fun decode(text: String): GlyphFile {
        val file = try {
            json.decodeFromString(GlyphFile.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw GlyphFormatException("Not a valid .glyph file: ${e.message}", e)
        }
        if (file.format != GlyphFile.FORMAT) throw GlyphFormatException("Unknown format '${file.format}'")
        if (file.version > GlyphFile.VERSION) {
            throw GlyphFormatException("File version ${file.version} is newer than supported ${GlyphFile.VERSION}")
        }
        if (file.device != GlyphFile.DEVICE_4A_PRO) {
            throw GlyphFormatException("File targets device '${file.device}', Glypher supports only Phone (4a) Pro")
        }
        return file
    }

    fun encodeScene(scene: Scene): String = json.encodeToString(Scene.serializer(), scene)
    fun decodeScene(text: String): Scene = json.decodeFromString(Scene.serializer(), text)
    fun encodeProfile(profile: Profile): String = json.encodeToString(Profile.serializer(), profile)
    fun decodeProfile(text: String): Profile = json.decodeFromString(Profile.serializer(), text)
}

class GlyphFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)
