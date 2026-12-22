package it.sonix.app

import android.Manifest
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import android.content.Context
import java.text.Normalizer
import java.util.Locale

/**
 * Lettura locale della rubrica Android.
 *
 * Non effettua chiamate e non invia contatti in rete: restituisce solo i dati
 * disponibili sul dispositivo dopo che l'utente ha concesso READ_CONTACTS.
 */
data class SonixContact(
    val id: String,
    val displayName: String,
    val phoneNumber: String
)

class ContactsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver
        get() = appContext.contentResolver

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Carica i contatti con numero telefonico. Se il permesso manca,
     * restituisce una lista vuota senza provocare SecurityException.
     */
    fun loadContacts(): List<SonixContact> {
        if (!hasContactsPermission()) return emptyList()

        val contacts = linkedMapOf<String, SonixContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"

        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameColumn = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberColumn = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                if (idColumn < 0 || nameColumn < 0 || numberColumn < 0) return emptyList()

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idColumn) ?: continue
                    val name = cursor.getString(nameColumn)?.trim().orEmpty()
                    val number = cursor.getString(numberColumn)?.trim().orEmpty()
                    if (name.isBlank() || number.isBlank()) continue

                    val key = "$id:$number"
                    contacts[key] = SonixContact(id, name, number)
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }

        return contacts.values.toList()
    }

    /**
     * Ricerca senza distinzione tra maiuscole/minuscole e accenti.
     * Cerca contemporaneamente in nome, cognome e numero.
     */
    fun search(query: String, source: List<SonixContact> = loadContacts()): List<SonixContact> {
        val term = normalize(query)
        if (term.isBlank()) return source

        return source.filter { contact ->
            normalize(contact.displayName).contains(term) ||
                normalize(contact.phoneNumber).contains(term)
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .trim()
}
