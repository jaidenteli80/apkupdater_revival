package com.apkupdater.repository

private val alphaMarker = Regex("""(?:^|[^A-Za-z0-9])alpha(?=$|[^A-Za-z0-9]|[0-9])""", RegexOption.IGNORE_CASE)
private val betaMarker = Regex("""(?:^|[^A-Za-z0-9])beta(?=$|[^A-Za-z0-9]|[0-9])""", RegexOption.IGNORE_CASE)
private val preReleaseMarker = Regex(
    """(?:^|[^A-Za-z0-9])(?:alpha|beta|rc|dev|preview|pre[-_. ]?release|nightly|snapshot|canary)(?=$|[^A-Za-z0-9]|[0-9])""",
    RegexOption.IGNORE_CASE,
)

internal fun isIgnoredRelease(
    version: String,
    ignorePreRelease: Boolean,
    ignoreAlpha: Boolean,
    ignoreBeta: Boolean,
    isPreRelease: Boolean = false,
): Boolean =
    (ignorePreRelease && (isPreRelease || preReleaseMarker.containsMatchIn(version))) ||
        (ignoreAlpha && alphaMarker.containsMatchIn(version)) ||
        (ignoreBeta && betaMarker.containsMatchIn(version))
