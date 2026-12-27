// The few parts of Android the phone's party code touches, just enough to run it on a PC. Kept in memory only.
package android.content

interface SharedPreferences {
    fun getString(key: String, default: String?): String?
    fun edit(): Editor
    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun remove(key: String): Editor
        fun apply()
        fun commit(): Boolean
    }
}

class MemoryPreferences : SharedPreferences {
    private val values = java.util.concurrent.ConcurrentHashMap<String, String>()
    override fun getString(key: String, default: String?) = values[key] ?: default
    override fun edit() = object : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = apply { if (value == null) values.remove(key) else values[key] = value }
        override fun remove(key: String) = apply { values.remove(key) }
        override fun apply() = Unit
        override fun commit() = true
    }
}

class Context {
    val applicationContext get() = this
    private val stores = java.util.concurrent.ConcurrentHashMap<String, SharedPreferences>()
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = stores.getOrPut(name) { MemoryPreferences() }
    fun <T> getSystemService(type: Class<T>): T? = null
    companion object { const val MODE_PRIVATE = 0 }
}

class Intent {
    val action: String? = null
    val dataString: String? = null
    fun getBooleanExtra(name: String, default: Boolean) = default
    fun putExtra(name: String, value: Boolean) = this
    companion object { const val ACTION_VIEW = "android.intent.action.VIEW" }
}
