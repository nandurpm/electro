package com.electrokit.app.update

/**
 * Strict numeric app version.
 *
 * @property major Breaking version.
 * @property feature Feature milestone.
 * @property patch Maintenance patch.
 */
data class ElectroVersion(val major: Int, val feature: Int, val patch: Int) :
    Comparable<ElectroVersion> {
    /** @param other Version to compare. @return Numeric ordering. */
    override fun compareTo(other: ElectroVersion): Int =
        compareValuesBy(
            this,
            other,
            ElectroVersion::major,
            ElectroVersion::feature,
            ElectroVersion::patch,
        )

    companion object {
        /** @param value Published version tag. @return Parsed version or null for invalid tags. */
        fun parse(value: String): ElectroVersion? {
            val match =
                Regex("^v?(\\d{1,5})\\.(\\d{1,5})\\.(\\d{1,5})$").matchEntire(value.trim())
                    ?: return null
            val parts = match.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
            return ElectroVersion(parts[0], parts[1], parts[2])
        }
    }
}

/** Update policy categories for release availability. */
enum class UpdatePriority {
    NONE,
    OPTIONAL_PATCH,
    REQUIRED_FEATURE,
}

/** e.g. 4.3.1 is optional over 4.3.0, but 4.4.0 is a required feature release. */
object UpdatePolicy {
    /**
     * @param installed Installed app version.
     * @param published Valid stable candidate from the official release checker.
     * @param lastAlert Version already announced on this device, if any.
     * @param patchDismissed Whether this specific optional release was postponed.
     * @return True if the candidate is newer and this device should show it once.
     */
    fun shouldShowAlert(
        installed: String, published: String, lastAlert: String?, patchDismissed: Boolean,
    ): Boolean {
        val priority = priority(installed, published)
        return priority != UpdatePriority.NONE && published != lastAlert &&
            (priority != UpdatePriority.OPTIONAL_PATCH || !patchDismissed)
    }

    /**
     * Checks whether official release metadata has withdrawn a remembered higher version.
     *
     * @param required Previously recorded version requirement.
     * @param published Fresh official stable version.
     * @return True only when both versions are valid and the published version is lower.
     */
    fun withdrawn(required: String, published: String): Boolean {
        val previous = ElectroVersion.parse(required) ?: return false
        val current = ElectroVersion.parse(published) ?: return false
        return current < previous
    }

    /**
     * @param installed Installed version. @param published Published version. @return Optional or
     *   required priority.
     */
    fun priority(installed: String, published: String): UpdatePriority {
        val current = ElectroVersion.parse(installed) ?: return UpdatePriority.NONE
        val latest = ElectroVersion.parse(published) ?: return UpdatePriority.NONE
        if (latest <= current) return UpdatePriority.NONE
        return if (latest.major > current.major || latest.feature > current.feature)
            UpdatePriority.REQUIRED_FEATURE
        else UpdatePriority.OPTIONAL_PATCH
    }
}
