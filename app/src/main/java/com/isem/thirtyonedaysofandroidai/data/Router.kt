package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicy
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicyStore
import com.isem.thirtyonedaysofandroidai.domain.Conditions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

const val ROUTER_TAG = "Router"

/** The course's `readConditions`: what is true right now, read fresh on every Send. */
fun readConditions(context: Context, deviceReady: Boolean, policy: CloudPolicy): Conditions {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
    val pm = context.getSystemService(PowerManager::class.java)
    return Conditions(
        deviceReady = deviceReady,
        online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        metered = cm.isActiveNetworkMetered,
        powerSave = pm.isPowerSaveMode,
        thermal = thermalStatus(context),
        cloudPolicy = policy,
    )
}

private val Context.routerSettings by preferencesDataStore(name = "router")
private val CLOUD_POLICY = stringPreferencesKey("cloud_policy")

/** "Use the cloud", kept with DataStore. Wi-Fi only until the user picks something else. */
class DataStoreCloudPolicyStore(private val context: Context) : CloudPolicyStore {
    override val policy: Flow<CloudPolicy> = context.routerSettings.data.map { prefs ->
        prefs[CLOUD_POLICY]?.let { saved -> CloudPolicy.entries.firstOrNull { it.name == saved } } ?: CloudPolicy.WIFI_ONLY
    }

    override suspend fun set(policy: CloudPolicy) {
        context.routerSettings.edit { it[CLOUD_POLICY] = policy.name }
    }
}
