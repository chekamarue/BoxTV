package com.boxtv.features.update

/**
 * Compares the version in a GitHub release tag against the installed [BuildConfig.VERSION_NAME].
 *
 * Extracted from [BoxTVUpdateManager] so the comparison the whole updater hinges on can be tested
 * without an Android context: a wrong verdict here means either an "update" loop the user can never
 * clear, or a release nobody is ever offered.
 *
 * Both sides are dotted numeric segments. Each segment is read as its leading digits, so a pre-release
 * suffix (`4.3-beta1`) compares as `4.3` and a stray tag (`v4.2.5`, already stripped by the caller, or
 * `release-1`) degrades to zeros rather than throwing. Segments missing on one side count as 0, which
 * makes `4.2` older than `4.2.1` and equal to `4.2.0`.
 */
object VersionCompare {

    /** True when [remote] is a strictly newer version than [local]. Equal versions are not newer. */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.segments()
        val l = local.segments()
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun String.segments(): List<Int> =
        split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
}