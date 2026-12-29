package io.github.dathaze20.weekbyweek.update

import java.util.Locale

/**
 * What a published release says it is.
 *
 * The release workflow reads these values back out of the APK it just built and publishes them as
 * [UpdateVersion.VERSION_MANIFEST_ASSET] beside it, so the two cannot drift apart.
 */
data class PublishedVersion(
    /** Android's own upgrade number, read out of the published APK. */
    val versionCode: Int,
    /** Human-facing name, for the dialog. */
    val versionName: String,
    /** Which asset in the release is the APK this manifest describes. */
    val apkName: String,
    /**
     * Lower-case hex SHA-256 of that APK. Required: a manifest without one is refused by
     * [ReleaseMetadata.parseVersionManifest] rather than read with this left empty.
     */
    val apkSha256: String,
)

object UpdateVersion {

    /** The asset a release publishes to say, authoritatively, which version it is. */
    const val VERSION_MANIFEST_ASSET = "version.json"

    /**
     * True when [availableCode] names a build newer than [installedCode].
     *
     * Strictly greater, which is also exactly how Android decides whether an APK may be
     * installed over another. Equal is not an update — offering it would mean the button
     * proposes the build already running, every time it is tapped. Lower is a downgrade, which
     * Android refuses anyway; refusing it here means saying so plainly instead of letting the
     * installer throw up an error the user cannot act on.
     *
     * A null code means the release did not say what version it is. That is never an update:
     * guessing would be how a phone ends up downloading an APK it already has.
     */
    fun isNewer(availableCode: Int?, installedCode: Int): Boolean =
        availableCode != null && availableCode > installedCode
}

/** A release that has an installable APK attached, and says which version it is. */
data class AvailableUpdate(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkBytes: Long,
    /** Always present; see [PublishedVersion.apkSha256]. */
    val apkSha256: String,
) {
    /** "14.4 MB", or empty when the release did not report a size. */
    val readableSize: String
        // Locale.US on purpose: the decimal separator must be a dot whatever the phone's
        // language is, or the test for this passes only on some machines.
        get() = if (apkBytes > 0) {
            String.format(Locale.US, "%.1f MB", apkBytes / 1048576.0)
        } else {
            ""
        }
}

/**
 * Where the update flow has got to, so the dialog never has to infer it from nulls.
 *
 * Every terminal state carries the text it should show. Nothing in this file reaches the network
 * or the installer — these are the states, and [AppUpdater] is what moves between them.
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState

    /** The newest release is the one already installed. */
    data object UpToDate : UpdateState

    data class Available(val update: AvailableUpdate) : UpdateState

    /** Percent is -1 while the server has not said how big the file is. */
    data class Downloading(val percent: Int) : UpdateState

    /** The download finished, was verified, and Android's installer has been handed the file. */
    data object ReadyToInstall : UpdateState

    /** Installing is blocked until the user allows this app to install apps. */
    data object NeedsInstallPermission : UpdateState

    data class Failed(val message: String) : UpdateState
}
