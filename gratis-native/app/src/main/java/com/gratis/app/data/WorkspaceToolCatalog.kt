// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// This data-only file contains no screen geometry.
// Workspace tool schema and argument validation; this file has no UI geometry.
package com.gratis.app.data

import org.json.JSONArray
import org.json.JSONObject

// Only these bounded private-workspace actions are exposed to model function calling.
object WorkspaceToolCatalog {
    val definitions: List<ProviderToolDefinition> = listOf(
        ProviderToolDefinition(
            name = "read_file",
            description = "Read a UTF-8 text file from the private Gratis workspace.",
            parameters = schema(
                properties = JSONObject().put("path", stringProperty("Relative file path")),
                required = listOf("path")
            )
        ),
        ProviderToolDefinition(
            name = "list_files",
            description = "List files inside the private Gratis workspace or one subfolder.",
            parameters = schema(
                properties = JSONObject().put("directory", stringProperty("Optional relative folder path")),
                required = emptyList()
            )
        ),
        ProviderToolDefinition(
            name = "search_files",
            description = "Search text in files inside the private Gratis workspace.",
            parameters = schema(
                properties = JSONObject().put("query", stringProperty("Text to find")),
                required = listOf("query")
            )
        ),
        ProviderToolDefinition(
            name = "write_file",
            description = "Create or replace a UTF-8 text file inside the private Gratis workspace.",
            parameters = schema(
                properties = JSONObject()
                    .put("path", stringProperty("Relative file path"))
                    .put("content", stringProperty("Complete file contents")),
                required = listOf("path", "content")
            )
        ),
        ProviderToolDefinition(
            name = "edit_file",
            description = "Replace text in a file inside the private Gratis workspace.",
            parameters = schema(
                properties = JSONObject()
                    .put("path", stringProperty("Relative file path"))
                    .put("find", stringProperty("Exact text to find"))
                    .put("replacement", stringProperty("Replacement text"))
                    .put("replace_all", JSONObject().put("type", "boolean").put("description", "Replace every match")),
                required = listOf("path", "find", "replacement")
            )
        )
    )

    fun toCall(call: ProviderToolCall): WorkspaceToolCall {
        val args = JSONObject(call.arguments)
        return when (call.name) {
            "read_file" -> WorkspaceToolCall(action = "read", path = args.getString("path"))
            "list_files" -> WorkspaceToolCall(action = "list", path = args.optString("directory", ""))
            "search_files" -> WorkspaceToolCall(action = "search", query = args.getString("query"))
            "write_file" -> WorkspaceToolCall(
                action = "write",
                path = args.getString("path"),
                content = args.getString("content")
            )
            "edit_file" -> WorkspaceToolCall(
                action = "edit",
                path = args.getString("path"),
                find = args.getString("find"),
                replacement = args.getString("replacement"),
                replaceAll = args.optBoolean("replace_all", false)
            )
            else -> throw IllegalArgumentException("That workspace tool is not supported.")
        }
    }

    fun approvalDescription(call: ProviderToolCall): String {
        val args = runCatching { JSONObject(call.arguments) }.getOrElse { JSONObject() }
        val path = args.optString("path", args.optString("directory", "the workspace"))
        return when (call.name) {
            "read_file" -> "Read $path"
            "list_files" -> "List files in $path"
            "search_files" -> "Search workspace files"
            "write_file" -> "Create or replace $path"
            "edit_file" -> "Edit $path"
            else -> "Run a workspace action"
        }
    }

    private fun stringProperty(description: String) =
        JSONObject().put("type", "string").put("description", description)

    private fun schema(properties: JSONObject, required: List<String>) =
        JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("required", JSONArray(required))
            .put("additionalProperties", false)
}
