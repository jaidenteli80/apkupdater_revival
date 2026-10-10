package com.apkupdater.data.ui


sealed class Link {
    data object Empty: Link()
    data class Url(val link: String, val size: Long = 0L): Link()
    data class Xapk(val link: String): Link()
}
