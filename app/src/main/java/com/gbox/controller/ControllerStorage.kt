package com.gbox.controller

import android.content.Context

class ControllerStorage(context: Context) {

    private val prefs = context.getSharedPreferences("gbox_controller_prefs", Context.MODE_PRIVATE)

    fun getAdminToken(): String {
        return prefs.getString(KEY_ADMIN_TOKEN, "") ?: ""
    }

    fun saveAdminToken(token: String) {
        prefs.edit().putString(KEY_ADMIN_TOKEN, token.trim()).apply()
    }

    fun clearAdminToken() {
        prefs.edit().remove(KEY_ADMIN_TOKEN).apply()
    }

    companion object {
        private const val KEY_ADMIN_TOKEN = "admin_token"
    }
}
