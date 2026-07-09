package com.example.ai_agent.core

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log

object ContactDetector {

    data class Contact(
        val name: String,
        val phoneNumber: String,
        val lookupKey: String? = null
    )

    fun searchContacts(context: Context, query: String): List<Contact> {
        if (query.isEmpty()) return emptyList()

        val contacts = mutableListOf<Contact>()
        val contentResolver: ContentResolver = context.contentResolver

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
            ContactsContract.Contacts.LOOKUP_KEY
        )

        val selection = "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )

            cursor?.let {
                val idIndex = it.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIndex = it.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val hasPhoneIndex = it.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
                val lookupKeyIndex = it.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)

                while (it.moveToNext()) {
                    val id = it.getString(idIndex) ?: continue
                    val name = it.getString(nameIndex) ?: continue
                    val hasPhone = it.getInt(hasPhoneIndex)
                    val lookupKey = if (lookupKeyIndex >= 0) it.getString(lookupKeyIndex) else null

                    if (hasPhone > 0) {
                        val phoneNumber = getPrimaryPhoneNumber(contentResolver, id)
                        if (phoneNumber != null) {
                            contacts.add(Contact(name, phoneNumber, lookupKey))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ContactDetector", "Error searching contacts: ${e.message}")
        } finally {
            cursor?.close()
        }

        return contacts.take(5)
    }

    private fun getPrimaryPhoneNumber(contentResolver: ContentResolver, contactId: String): String? {
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val selection = "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?"
        val selectionArgs = arrayOf(contactId)

        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )

            cursor?.let {
                if (it.moveToFirst()) {
                    val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    return it.getString(numberIndex)
                }
            }
        } catch (e: Exception) {
            Log.e("ContactDetector", "Error getting phone number: ${e.message}")
        } finally {
            cursor?.close()
        }
        return null
    }

    fun findContactByName(context: Context, name: String): Contact? {
        val contacts = searchContacts(context, name)
        return contacts.firstOrNull { it.name.contains(name, ignoreCase = true) }
            ?: contacts.firstOrNull()
    }

    fun parsePhoneNumber(input: String): String? {
        val digitsOnly = input.filter { it.isDigit() }
        if (digitsOnly.length >= 3) {
            return digitsOnly
        }
        return null
    }

    fun buildConfirmationMessage(contact: Contact): String {
        return "Do you want to call ${contact.name} at ${contact.phoneNumber}?"
    }

    fun isPhoneNumber(input: String): Boolean {
        val digitsOnly = input.filter { it.isDigit() }
        return digitsOnly.length >= 3 && digitsOnly.length <= 15
    }
    
    fun extractPhoneNumber(input: String): String? {
        val digitsOnly = input.filter { it.isDigit() }
        return if (digitsOnly.length >= 3 && digitsOnly.length <= 15) {
            digitsOnly
        } else {
            null
        }
    }
}
