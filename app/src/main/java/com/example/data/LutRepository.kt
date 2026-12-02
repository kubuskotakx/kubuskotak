package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.lut.BuiltinLutGenerator
import com.example.lut.LutData
import com.example.lut.LutImporter
import com.example.model.AspectRatioMode
import com.example.model.ColorGradeParams
import com.example.model.ExportFormat
import com.example.model.GridOverlayMode
import com.example.model.LutProfile
import com.example.model.LutSourceType
import com.example.model.SocialExportPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private val Context.alphaPrefsDataStore by preferencesDataStore(name = "alphalens_prefs")

data class PersistedSettings(
    val selectedLutId: String = "builtin_st",
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_4_5,
    val gridOverlay: GridOverlayMode = GridOverlayMode.RULE_OF_THIRDS,
    val exportPreset: SocialExportPreset = SocialExportPreset.IG_FEED_4_5,
    val exportFormat: ExportFormat = ExportFormat.JPEG_ULTRA
)

class LutRepository(private val context: Context) {

    private val lutsDir = File(context.filesDir, "luts")
    private val catalogFile = File(context.filesDir, "lut_catalog.json")
    private val lutCache = ConcurrentHashMap<String, LutData>()

    private object Keys {
        val SELECTED_LUT_ID = stringPreferencesKey("selected_lut_id")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val GRID_OVERLAY = stringPreferencesKey("grid_overlay")
        val EXPORT_PRESET = stringPreferencesKey("export_preset")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
    }

    val settingsFlow: Flow<PersistedSettings> = context.alphaPrefsDataStore.data.map { prefs ->
        PersistedSettings(
            selectedLutId = prefs[Keys.SELECTED_LUT_ID] ?: "builtin_st",
            aspectRatio = prefs[Keys.ASPECT_RATIO]?.let {
                runCatching { AspectRatioMode.valueOf(it) }.getOrNull()
            } ?: AspectRatioMode.RATIO_4_5,
            gridOverlay = prefs[Keys.GRID_OVERLAY]?.let {
                runCatching { GridOverlayMode.valueOf(it) }.getOrNull()
            } ?: GridOverlayMode.RULE_OF_THIRDS,
            exportPreset = prefs[Keys.EXPORT_PRESET]?.let {
                runCatching { SocialExportPreset.valueOf(it) }.getOrNull()
            } ?: SocialExportPreset.IG_FEED_4_5,
            exportFormat = prefs[Keys.EXPORT_FORMAT]?.let {
                runCatching { ExportFormat.valueOf(it) }.getOrNull()
            } ?: ExportFormat.JPEG_ULTRA
        )
    }

    suspend fun saveSelectedLutId(id: String) {
        context.alphaPrefsDataStore.edit { it[Keys.SELECTED_LUT_ID] = id }
    }

    suspend fun saveAspectRatio(mode: AspectRatioMode) {
        context.alphaPrefsDataStore.edit { it[Keys.ASPECT_RATIO] = mode.name }
    }

    suspend fun saveGridOverlay(mode: GridOverlayMode) {
        context.alphaPrefsDataStore.edit { it[Keys.GRID_OVERLAY] = mode.name }
    }

    suspend fun saveExportConfig(preset: SocialExportPreset, format: ExportFormat) {
        context.alphaPrefsDataStore.edit {
            it[Keys.EXPORT_PRESET] = preset.name
            it[Keys.EXPORT_FORMAT] = format.name
        }
    }

    suspend fun loadAllProfiles(): List<LutProfile> = withContext(Dispatchers.IO) {
        val builtins = BuiltinLutGenerator.getBuiltinProfiles()
        val imported = readImportedCatalog()
        builtins + imported
    }

    suspend fun getLutData(profile: LutProfile): LutData = withContext(Dispatchers.IO) {
        lutCache[profile.id]?.let { return@withContext it }
        val loaded = if (profile.filePath != null) {
            LutImporter.loadCubeFile(File(profile.filePath)) ?: LutData.identity()
        } else {
            BuiltinLutGenerator.generateLutForId(profile.id)
        }
        lutCache[profile.id] = loaded
        loaded
    }

    suspend fun importProfileFromUri(uri: Uri): Result<LutProfile> = withContext(Dispatchers.IO) {
        val result = LutImporter.importFromUri(context, uri, lutsDir)
        result.onSuccess { imported ->
            lutCache[imported.profile.id] = imported.lutData
            val current = readImportedCatalog().toMutableList()
            current.add(0, imported.profile)
            writeImportedCatalog(current)
        }
        result.map { it.profile }
    }

    suspend fun deleteImportedProfile(profile: LutProfile) = withContext(Dispatchers.IO) {
        profile.filePath?.let { path ->
            runCatching { File(path).delete() }
        }
        lutCache.remove(profile.id)
        val remaining = readImportedCatalog().filterNot { it.id == profile.id }
        writeImportedCatalog(remaining)
    }

    suspend fun getInitialSettings(): PersistedSettings = settingsFlow.first()

    private fun readImportedCatalog(): List<LutProfile> {
        if (!catalogFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(catalogFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val filePath = obj.optString("filePath")
                    if (filePath.isNotBlank() && File(filePath).exists()) {
                        val gObj = obj.optJSONObject("defaultGrade")
                        val grade = if (gObj != null) {
                            ColorGradeParams(
                                exposure = gObj.optDouble("exposure", 0.0).toFloat(),
                                contrast = gObj.optDouble("contrast", 0.0).toFloat(),
                                highlights = gObj.optDouble("highlights", 0.0).toFloat(),
                                shadows = gObj.optDouble("shadows", 0.0).toFloat(),
                                temperature = gObj.optDouble("temperature", 0.0).toFloat(),
                                tint = gObj.optDouble("tint", 0.0).toFloat(),
                                saturation = gObj.optDouble("saturation", 0.0).toFloat(),
                                vibrance = gObj.optDouble("vibrance", 0.0).toFloat(),
                                fade = gObj.optDouble("fade", 0.0).toFloat(),
                                vignette = gObj.optDouble("vignette", 0.0).toFloat(),
                                lutIntensity = gObj.optDouble("lutIntensity", 1.0).toFloat()
                            )
                        } else ColorGradeParams.DEFAULT

                        add(
                            LutProfile(
                                id = obj.getString("id"),
                                name = obj.getString("name"),
                                code = obj.optString("code", "LUT"),
                                sourceType = runCatching {
                                    LutSourceType.valueOf(obj.getString("sourceType"))
                                }.getOrDefault(LutSourceType.IMPORTED_CUBE),
                                description = obj.optString("description", "Imported 3D LUT"),
                                accentHex = obj.optLong("accentHex", 0xFFFF6B00),
                                filePath = filePath,
                                defaultGrade = grade
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeImportedCatalog(profiles: List<LutProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("code", p.code)
                put("sourceType", p.sourceType.name)
                put("description", p.description)
                put("accentHex", p.accentHex)
                put("filePath", p.filePath ?: "")
                put("defaultGrade", JSONObject().apply {
                    put("exposure", p.defaultGrade.exposure.toDouble())
                    put("contrast", p.defaultGrade.contrast.toDouble())
                    put("highlights", p.defaultGrade.highlights.toDouble())
                    put("shadows", p.defaultGrade.shadows.toDouble())
                    put("temperature", p.defaultGrade.temperature.toDouble())
                    put("tint", p.defaultGrade.tint.toDouble())
                    put("saturation", p.defaultGrade.saturation.toDouble())
                    put("vibrance", p.defaultGrade.vibrance.toDouble())
                    put("fade", p.defaultGrade.fade.toDouble())
                    put("vignette", p.defaultGrade.vignette.toDouble())
                    put("lutIntensity", p.defaultGrade.lutIntensity.toDouble())
                })
            }
            arr.put(obj)
        }
        catalogFile.writeText(arr.toString())
    }
}
