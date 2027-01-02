package com.kojo.engineprototype

import org.json.JSONArray
import org.json.JSONObject

/**
 * Strict parser for the versioned engine package manifest.
 *
 * The parser deliberately accepts only the fields emitted by the package builder. The
 * signature verifier authenticates the parsed representation; callers must still verify
 * every payload hash before loading executable content.
 */
object EnginePackageManifestParser {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_MANIFEST_BYTES = 1024 * 1024
    private const val MAX_ABIS = 8
    private const val MAX_NATIVE_LIBRARIES = 64
    private const val MAX_ASSETS = 4096

    @JvmStatic
    fun parse(bytes: ByteArray): NativeEnginePluginLoader.Manifest {
        require(bytes.isNotEmpty() && bytes.size <= MAX_MANIFEST_BYTES) {
            "Engine manifest is empty or exceeds the size limit."
        }
        val source = bytes.toString(Charsets.UTF_8)
        require(source.toByteArray(Charsets.UTF_8).contentEquals(bytes)) {
            "Engine manifest is not valid UTF-8."
        }
        val json = JSONObject(source)
        requireKeys(
            json,
            setOf(
                "schemaVersion", "engineId", "engineVersion", "entryPoint",
                "hostApiVersion", "supportedAbis", "dexFile", "dexSha256",
                "nativeDirectory", "nativeLibraries", "assetsDirectory", "assetFiles",
            ),
        )
        val schemaVersion = json.requireInt("schemaVersion")
        require(schemaVersion == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported engine manifest schema version."
        }
        val engineId = json.requireString("engineId").also { require(it.isNotBlank() && it.length <= 128) }
        val engineVersion = json.requireString("engineVersion").also { require(it.isNotBlank() && it.length <= 128) }
        val entryPoint = json.requireString("entryPoint").also { require(EnginePackageFiles.isClassName(it)) }
        val hostApiVersion = json.requireInt("hostApiVersion")
        require(hostApiVersion > 0)
        val abis = parseStrings(json.requireArray("supportedAbis"), MAX_ABIS)
        require(abis.isNotEmpty() && abis.all { it.matches(Regex("[A-Za-z0-9_-]{1,32}")) })
        val dexFile = json.requireString("dexFile").also { require(safePath(it)) }
        val dexHash = json.requireString("dexSha256").also { require(EnginePackageFiles.isSha256(it)) }
        val nativeDirectory = json.requireString("nativeDirectory").also { require(safePath(it)) }
        val nativeLibraries = parseHashMap(json.requireObject("nativeLibraries"), MAX_NATIVE_LIBRARIES)
        require(nativeLibraries.isNotEmpty() && nativeLibraries.keys.all(EnginePackageFiles::isNativeLibraryName))
        val assetsDirectory = json.requireString("assetsDirectory").also { require(safePath(it)) }
        val assetFiles = parseHashMap(json.requireObject("assetFiles"), MAX_ASSETS)
        require(assetFiles.isNotEmpty() && assetFiles.keys.all(::safePath))

        return NativeEnginePluginLoader.Manifest(
            engineId = engineId,
            engineVersion = engineVersion,
            entryPoint = entryPoint,
            hostApiVersion = hostApiVersion,
            supportedAbis = abis,
            dexFile = dexFile,
            dexSha256 = dexHash,
            nativeDirectory = nativeDirectory,
            nativeLibraries = nativeLibraries,
            assetsDirectory = assetsDirectory,
            assetFiles = assetFiles,
            schemaVersion = schemaVersion,
        )
    }

    private fun parseStrings(array: JSONArray, maximum: Int): Set<String> {
        require(array.length() in 1..maximum) { "Manifest list is empty or too large." }
        val values = linkedSetOf<String>()
        for (index in 0 until array.length()) {
            val value = array.opt(index) as? String
                ?: throw IllegalArgumentException("Manifest list contains a non-string value.")
            require(value.isNotBlank() && values.add(value)) { "Manifest list contains an invalid or duplicate value." }
        }
        return values
    }

    private fun parseHashMap(json: JSONObject, maximum: Int): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val keys = json.keys().asSequence().toList()
        require(keys.size in 1..maximum) { "Manifest inventory is empty or too large." }
        keys.sorted().forEach { key ->
            val hash = json.opt(key) as? String
                ?: throw IllegalArgumentException("Manifest inventory contains a non-string checksum.")
            require(safePath(key) && EnginePackageFiles.isSha256(hash)) {
                "Manifest inventory contains an invalid path or checksum."
            }
            result[key] = hash.lowercase()
        }
        return result
    }


    private fun JSONObject.requireString(key: String): String =
        opt(key) as? String ?: throw IllegalArgumentException("Manifest field '" + key + "' must be a string.")

    private fun JSONObject.requireInt(key: String): Int {
        val value = opt(key) as? Number
            ?: throw IllegalArgumentException("Manifest field '" + key + "' must be an integer.")
        val numeric = value.toDouble()
        val longValue = value.toLong()
        require(numeric.isFinite() && numeric == longValue.toDouble() &&
            longValue in Int.MIN_VALUE..Int.MAX_VALUE) {
            "Manifest field '" + key + "' must be an integer."
        }
        return longValue.toInt()
    }

    private fun JSONObject.requireArray(key: String): JSONArray =
        opt(key) as? JSONArray
            ?: throw IllegalArgumentException("Manifest field '" + key + "' must be an array.")

    private fun JSONObject.requireObject(key: String): JSONObject =
        opt(key) as? JSONObject
            ?: throw IllegalArgumentException("Manifest field '" + key + "' must be an object.")

    private fun requireKeys(json: JSONObject, expected: Set<String>) {
        val actual = json.keys().asSequence().toSet()
        require(actual == expected) { "Engine manifest contains missing or unknown fields." }
    }

    private fun safePath(path: String): Boolean {
        if (path.isBlank() || path.length > 512 || path.startsWith("/") || path.startsWith("\\\\")) return false
        if ('\\' in path || ':' in path || path.any { it.code < 0x20 }) return false
        val segments = path.split('/')
        return segments.all { it.isNotBlank() && it != "." && it != ".." }
    }
}
