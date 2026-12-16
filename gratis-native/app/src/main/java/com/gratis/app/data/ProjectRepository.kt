package com.gratis.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ProjectRecord(
    val id: String,
    val name: String,
    val instructions: String,
    val createdAt: Long,
    val updatedAt: Long
)

// Local project metadata and instructions. Project files remain inside WorkspaceStore.
class ProjectRepository(context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val prefs = context.applicationContext.getSharedPreferences("gratis_native_projects", Context.MODE_PRIVATE)

    @Synchronized
    fun list(): List<ProjectRecord> = readAll().sortedByDescending { it.updatedAt }

    @Synchronized
    fun get(id: String): ProjectRecord? = readAll().firstOrNull { it.id == id }

    @Synchronized
    fun create(name: String): ProjectRecord {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Project name cannot be empty." }
        val time = now()
        val project = ProjectRecord(UUID.randomUUID().toString(), clean.take(80), "", time, time)
        writeAll(readAll() + project)
        return project
    }

    @Synchronized
    fun update(id: String, name: String, instructions: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Project name cannot be empty." }
        val projects = readAll().toMutableList()
        val index = projects.indexOfFirst { it.id == id }
        require(index >= 0) { "Project not found." }
        projects[index] = projects[index].copy(
            name = clean.take(80),
            instructions = instructions.take(4000),
            updatedAt = now()
        )
        writeAll(projects)
    }

    @Synchronized
    fun delete(id: String) {
        writeAll(readAll().filterNot { it.id == id })
    }

    private fun readAll(): List<ProjectRecord> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(ProjectRecord(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        instructions = item.optString("instructions"),
                        createdAt = item.optLong("createdAt"),
                        updatedAt = item.optLong("updatedAt")
                    ))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAll(projects: List<ProjectRecord>) {
        val array = JSONArray()
        projects.forEach { project ->
            array.put(JSONObject()
                .put("id", project.id)
                .put("name", project.name)
                .put("instructions", project.instructions)
                .put("createdAt", project.createdAt)
                .put("updatedAt", project.updatedAt))
        }
        check(prefs.edit().putString(KEY, array.toString()).commit()) { "Could not save projects." }
    }

    companion object { private const val KEY = "projects.v1" }
}
