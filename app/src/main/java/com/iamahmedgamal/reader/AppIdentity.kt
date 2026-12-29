package com.iamahmedgamal.reader

/** Never mistake the optional private test install for the stable Play app. */
object AppIdentity {
    val labelResource: Int get() = if (BuildConfig.ISOLATED_LAB) R.string.app_name_lab else R.string.app_name
}
