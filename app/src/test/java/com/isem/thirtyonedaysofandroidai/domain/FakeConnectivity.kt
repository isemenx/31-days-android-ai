package com.isem.thirtyonedaysofandroidai.domain

/** [Connectivity] the test switches with [online]. */
class FakeConnectivity : Connectivity {
    var online = true
    override fun isOnline() = online
}
