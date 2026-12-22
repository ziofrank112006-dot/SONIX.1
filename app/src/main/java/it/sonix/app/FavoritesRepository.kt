package it.sonix.app

import android.content.Context

class FavoritesRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("sonix_favorites", Context.MODE_PRIVATE)

    fun load(): Set<String> = preferences.getStringSet("contacts", emptySet())?.toSet() ?: emptySet()

    fun setFavorite(contact: SonixContact, favorite: Boolean): Set<String> {
        val updated = load().toMutableSet()
        val key = "${contact.id}:${contact.phoneNumber}"
        if (favorite) updated.add(key) else updated.remove(key)
        preferences.edit().putStringSet("contacts", updated).apply()
        return updated
    }
}
