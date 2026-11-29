package com.lihan.moneymanager

import android.app.Application
import android.content.pm.ApplicationInfo
import app.di.initKoin
import org.koin.android.ext.koin.androidContext

class MoneyManagerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val isDebug = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        initKoin(isDebug = isDebug) {
            androidContext(this@MoneyManagerApp)
        }
    }
}
