package com.rawi.reader

import android.app.Application
import com.rawi.reader.di.AppContainer

class RawiApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
