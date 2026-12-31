package com.example.lutcamera.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.LinkedHashMap
import java.util.Locale

class LutRepository(private val context: Context) {

    private val userLutsDir: File by lazy {
        File(context.filesDir, "luts").apply { mkdirs() }
    }

    private val maxCacheEntries = 10
    private val cubeCache = object : LinkedHashMap<String, LutCube>(maxCacheEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LutCube>?): Boolean {
            return size > maxCacheEntries
        }
    }

    private fun cacheGet(key: String): LutCube? = synchronized(cubeCache) { cubeCache[key] }

    private fun cachePut(key: String, cube: LutCube) = synchronized(cubeCache) {
        cubeCache[key] = cube
    }

    private fun cacheRemove(key: String) = synchronized(cubeCache) {
        cubeCache.remove(key)
    }

    suspend fun loadPresets(): List<LutPreset> = withContext(Dispatchers.IO) {
        val list = mutableListOf(LutPreset.ORIGINAL)

        val assetFiles = context.assets.list("luts")
            ?.filter { it.endsWith(".cube", ignoreCase = true) }
            ?.sorted()
            .orEmpty()

        for (fileName in assetFiles) {
            list += LutPreset(
                id = "asset:$fileName",
                name = formatName(fileName),
                assetPath = "luts/$fileName",
                isBuiltIn = true
            )
        }

        val importedFiles = userLutsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".cube", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            .orEmpty()

        for (file in importedFiles) {
            list += LutPreset(
                id = "file:${file.name}",
                name = formatName(file.name),
                filePath = file.absolutePath,
                isBuiltIn = false
            )
        }

        list
    }

    suspend fun loadCube(preset: LutPreset): LutCube? = withContext(Dispatchers.IO) {
        if (preset.isOriginal) return@withContext null
        cacheGet(preset.id)?.let { return@withContext it }

        val parsed = when {
            preset.assetPath != null -> context.assets.open(preset.assetPath).use {
                CubeParser.parse(it)
            }
            preset.filePath != null -> FileInputStream(preset.filePath).use {
                CubeParser.parse(it)
            }
            else -> return@withContext null
        }

        cachePut(preset.id, parsed)
        parsed
    }

    suspend fun importCube(uri: Uri): Result<LutPreset> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.cube"
            val dest = uniqueUserLutFile(rawName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected file")

            validateAndCache(dest)
        }
    }

    suspend fun saveGeneratedCube(name: String, params: LutParams): Result<LutPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dest = uniqueUserLutFile("$name.cube")
                dest.outputStream().use { output ->
                    LutGenerator.writeCube(params = params, title = name, outputStream = output)
                }
                validateAndCache(dest)
            }
        }

    private fun uniqueUserLutFile(rawName: String): File {
        val safeBase = rawName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9 _-]"), "_")
            .trim()
            .ifEmpty { "lut_${System.currentTimeMillis()}" }
        var dest = File(userLutsDir, "$safeBase.cube")
        var suffix = 1
        while (dest.exists()) {
            dest = File(userLutsDir, "${safeBase}_$suffix.cube")
            suffix++
        }
        return dest
    }

    private fun validateAndCache(dest: File): LutPreset {
        val cube = try {
            FileInputStream(dest).use { CubeParser.parse(it) }
        } catch (e: Exception) {
            dest.delete()
            throw e
        }

        val preset = LutPreset(
            id = "file:${dest.name}",
            name = formatName(dest.name),
            filePath = dest.absolutePath,
            isBuiltIn = false
        )
        cachePut(preset.id, cube)
        return preset
    }

    suspend fun deletePreset(preset: LutPreset) = withContext(Dispatchers.IO) {
        if (preset.isBuiltIn || preset.filePath == null) return@withContext
        File(preset.filePath).delete()
        cacheRemove(preset.id)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun formatName(fileName: String): String {
        return fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
    }
}
