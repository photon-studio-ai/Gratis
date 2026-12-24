package com.gratis.app.data

import android.content.Context

// Non-secret settings. Provider credentials live separately in SecureKeyStore.
class NativePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE)

    fun appearance(): String = prefs.getString("appearance", "system") ?: "system"
    fun setAppearance(value: String) {
        require(value == "system" || value == "light" || value == "dark")
        prefs.edit().putString("appearance", value).apply()
    }

    // A fresh install starts on the offline demo model, which needs no key and never uses the network.
    fun selectedProvider(): String = prefs.getString("model_provider", ProviderCatalog.OFFLINE_PROVIDER)
        ?: ProviderCatalog.OFFLINE_PROVIDER
    fun selectedModel(): String = prefs.getString("model_name", ProviderCatalog.OFFLINE_MODEL)
        ?: ProviderCatalog.OFFLINE_MODEL
    fun setModel(providerId: String, model: String) {
        require(ProviderCatalog.find(providerId)?.models?.contains(model) == true)
        prefs.edit().putString("model_provider", providerId).putString("model_name", model).apply()
    }

    fun effort(): String = prefs.getString("model_effort", "medium") ?: "medium"
    // ROUND 4: the effort page lists Low, Medium, High, Extra and Max, so all five are real stored values.
    fun setEffort(value: String) {
        require(value in EFFORT_LEVELS)
        prefs.edit().putString("model_effort", value).apply()
    }

    // ROUND 4: the Web search switch saves its on/off state only. There is no web-search backend yet, so
    // the value is remembered and nothing else is promised by it.
    fun webSearchEnabled(): Boolean = prefs.getBoolean("web_search_enabled", false)
    fun setWebSearchEnabled(value: Boolean) {
        prefs.edit().putBoolean("web_search_enabled", value).apply()
    }

    fun permissionMode(): String = prefs.getString("permission_mode", "ask") ?: "ask"
    fun setPermissionMode(value: String) {
        require(value == "ask" || value == "auto-accept-edits" || value == "plan")
        prefs.edit().putString("permission_mode", value).apply()
    }

    fun alwaysAllowed(): Set<String> =
        prefs.getStringSet("always_allowed", emptySet())?.toSet().orEmpty()

    fun setAlwaysAllowed(kind: String, allowed: Boolean) {
        require(kind == "read" || kind == "edit" || kind == "write")
        val next = alwaysAllowed().toMutableSet()
        if (allowed) next.add(kind) else next.remove(kind)
        prefs.edit().putStringSet("always_allowed", next).apply()
    }

    fun clearAlwaysAllowed() {
        prefs.edit().remove("always_allowed").apply()
    }

    fun projectMemory(): String = prefs.getString("project_memory", "") ?: ""
    fun setProjectMemory(value: String) {
        prefs.edit().putString("project_memory", value.take(4000)).apply()
    }

    fun instructions(): String = prefs.getString("instructions", "") ?: ""
    fun setInstructions(value: String) {
        prefs.edit().putString("instructions", value.take(4000)).apply()
    }

    // ---- Notifications (reference 28) ---------------------------------------------------------------
    // Two switches, stored exactly like every other non-secret setting above: a key, a getter with a
    // default, and a setter that writes through `apply()`. Both default to OFF, which is what reference
    // 28 shows (both knobs sit at the left of their track).
    //
    // WHY THESE ARE REAL AND NOT DECORATION (rule 54): SharedPreferences is a file on the device, so the
    // value is still there after the process is killed and the phone is restarted. A switch that reads
    // back a fresh `false` every launch would be a drawn-but-dead control, which is a defect.
    companion object {
        // The five effort words the model sheet offers, low to high. Kept here so the setter, the sheet
        // and the pill all agree on the same list.
        val EFFORT_LEVELS: List<String> = listOf("low", "medium", "high", "extra", "max")
    }

    fun repliesNotifications(): Boolean = prefs.getBoolean("notify_replies", false)
    fun setRepliesNotifications(value: Boolean) {
        prefs.edit().putBoolean("notify_replies", value).apply()
    }

    fun productUpdates(): Boolean = prefs.getBoolean("notify_product_updates", false)
    fun setProductUpdates(value: Boolean) {
        prefs.edit().putBoolean("notify_product_updates", value).apply()
    }
}
