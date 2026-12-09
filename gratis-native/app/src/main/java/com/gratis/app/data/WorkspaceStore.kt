package com.gratis.app.data

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets

data class WorkspaceMatch(val path: String, val lineNumber: Int, val line: String)

// File operations confined to Gratis' private app workspace. Real shell access is intentionally absent.
class WorkspaceStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "gratis_workspace").canonicalFile
    val rootPath: String get() = root.absolutePath

    init {
        if (!root.exists()) check(root.mkdirs()) { "Could not create the private workspace." }
    }

    fun read(path: String): String {
        val file = resolve(path)
        if (!file.isFile) throw WorkspaceException("""No workspace file named "$path" exists.""")
        return file.readText(StandardCharsets.UTF_8)
    }

    fun write(path: String, text: String): Int {
        require(text.length <= MAX_FILE_CHARS) { "That file is too large for the workspace tool." }
        val file = resolve(path)
        val parent = file.parentFile ?: throw WorkspaceException("That workspace path is not valid.")
        if (!parent.exists()) check(parent.mkdirs()) { "Could not create the workspace folder." }
        file.writeText(text, StandardCharsets.UTF_8)
        return text.length
    }

    fun edit(path: String, find: String, replace: String, all: Boolean = false): Int {
        require(find.isNotEmpty()) { "The edit tool needs text to find." }
        val before = read(path)
        val count = before.windowed(find.length).count { it == find }
        if (count == 0) throw WorkspaceException("The requested text was not found; no change was made.")
        val after = if (all) before.replace(find, replace) else before.replaceFirst(find, replace)
        write(path, after)
        return if (all) count else 1
    }

    fun list(directory: String = ""): List<String> {
        val base = if (directory.isBlank()) root else resolve(directory)
        if (!base.exists()) return emptyList()
        if (!base.isDirectory) throw WorkspaceException("That workspace path is not a folder.")
        return base.walkTopDown().filter { it.isFile }.map { relative(it) }.sorted().toList()
    }

    fun search(query: String): List<WorkspaceMatch> {
        require(query.isNotEmpty()) { "Enter text to search for." }
        val matches = mutableListOf<WorkspaceMatch>()
        list().forEach { path ->
            val file = resolve(path)
            if (file.length() > MAX_SEARCH_FILE_BYTES) return@forEach
            file.useLines(StandardCharsets.UTF_8) { lines ->
                lines.forEachIndexed { index, line ->
                    if (line.contains(query, ignoreCase = true) && matches.size < MAX_MATCHES) {
                        matches += WorkspaceMatch(path, index + 1, line.take(MAX_LINE_CHARS))
                    }
                }
            }
        }
        return matches
    }

    fun delete(path: String) {
        val file = resolve(path)
        if (!file.isFile) throw WorkspaceException("That workspace file does not exist.")
        check(file.delete()) { "Could not delete that workspace file." }
        var parent = file.parentFile
        while (parent != null && parent != root && parent.list()?.isEmpty() == true) {
            parent.delete()
            parent = parent.parentFile
        }
    }

    fun clear() {
        if (root.exists()) {
            root.listFiles()?.forEach { child ->
                check(child.deleteRecursively()) { "Could not clear the private workspace." }
            }
        }
    }

    private fun resolve(path: String): File {
        require(path.isNotBlank()) { "A workspace path is required." }
        require(!path.startsWith("/") && !path.contains('\\')) { "Only relative workspace paths are allowed." }
        require(path.split('/').none { it == ".." || it == "." || it.isBlank() }) {
            "That path tries to leave the private workspace."
        }
        val candidate = File(root, path).canonicalFile
        val prefix = root.path + File.separator
        require(candidate.path.startsWith(prefix)) { "That path is outside the private workspace." }
        return candidate
    }

    private fun relative(file: File): String = file.canonicalPath.removePrefix(root.path + File.separator)

    companion object {
        private const val MAX_FILE_CHARS = 1_000_000
        private const val MAX_SEARCH_FILE_BYTES = 2_000_000L
        private const val MAX_MATCHES = 200
        private const val MAX_LINE_CHARS = 500
    }
}

class WorkspaceException(message: String) : IllegalStateException(message)
