package com.velocompanion.companion.platform

import android.content.SharedPreferences

/**
 * The smallest `SharedPreferences` a JVM test needs.
 *
 * The pair record is verified on the bytes it actually stores, not on the object
 * it hoped to store (INV-6): this fake records every key the store writes, so a
 * `pairingKey` appearing in preferences would fail the test instead of hiding
 * behind an interface.
 */
internal class FakeSharedPreferences : SharedPreferences {

    val values: MutableMap<String, Any?> = LinkedHashMap()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(values)

    override fun getString(key: String, defValue: String?): String? =
        values[key] as? String ?: defValue

    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
        values[key] as? MutableSet<String> ?: defValues

    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue

    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue

    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun edit(): SharedPreferences.Editor = FakeEditor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class FakeEditor : SharedPreferences.Editor {

        private val pending: MutableMap<String, Any?> = LinkedHashMap()
        private val removals: MutableSet<String> = LinkedHashSet()
        private var clearAll: Boolean = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = set(key, value)

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ): SharedPreferences.Editor = set(key, values)

        override fun putInt(key: String, value: Int): SharedPreferences.Editor = set(key, value)

        override fun putLong(key: String, value: Long): SharedPreferences.Editor = set(key, value)

        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = set(key, value)

        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = set(key, value)

        override fun remove(key: String): SharedPreferences.Editor {
            removals += key
            pending.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            pending.clear()
            removals.clear()
            return this
        }

        override fun commit(): Boolean {
            applyChanges()
            return true
        }

        override fun apply() = applyChanges()

        private fun applyChanges() {
            if (clearAll) values.clear()
            removals.forEach { values.remove(it) }
            values.putAll(pending)
            pending.clear()
            removals.clear()
            clearAll = false
        }

        private fun set(key: String, value: Any?): SharedPreferences.Editor {
            pending[key] = value
            return this
        }
    }
}
