package com.minimallauncher

/** New versions come from this repo's Releases page, tagged v1.0.<build>. */
object Updates {
    private const val REPO = "daffaraissya/minimal-launcher"
    const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"

    fun build(tag: String): Long? = Regex("v1\\.0\\.(\\d{1,9})").matchEntire(tag)?.groupValues?.get(1)?.toLong()

    fun download(tag: String) = "https://github.com/$REPO/releases/download/$tag/minimal-launcher.apk"
}
