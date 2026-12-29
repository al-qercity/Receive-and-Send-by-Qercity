package com.alqercity.wirelessreceive

import android.app.Application
import com.alqercity.wirelessreceive.data.DEFAULT_SERVER_PORT
import com.alqercity.wirelessreceive.server.TransferStateHolder
import com.alqercity.wirelessreceive.util.NetworkUtils

class WirelessReceiveApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val ip = NetworkUtils.findLocalIpv4Address()?.ipv4
        TransferStateHolder.setRunning(
            running = false,
            localIp = ip,
            pin = container.pinAuthManager.getCurrentPin(),
            port = DEFAULT_SERVER_PORT,
            error = null
        )
    }
}
