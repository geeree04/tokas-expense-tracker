package io.github.geeree04.tokas.screens.notices

/** The apps on the phone, and whether ToKas may see notifications at all. */
interface NoticeApps {
    /** The screens watch this, so it has to be kept in Compose state. */
    val allowed: Boolean

    /** Opens the settings of the phone, because only the person can allow it. */
    fun askToAllow()

    /** Can take a moment. */
    suspend fun installed(): List<InstalledApp>
}

/** @param id the package name */
data class InstalledApp(val id: String, val name: String)
