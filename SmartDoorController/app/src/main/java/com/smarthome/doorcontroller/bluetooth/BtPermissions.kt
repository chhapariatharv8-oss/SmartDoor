package com.smarthome.doorcontroller.bluetooth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object BtPermissions {
    /** Needed to list paired devices and to connect. (Install-time permission before Android 12.) */
    val connect: Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    /** Needed to discover new devices. Android 12+: Nearby devices. Older: Location. */
    val scan: Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    val all: Array<String> = connect + scan

    private fun granted(context: Context, permissions: Array<String>) = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun hasConnect(context: Context) = granted(context, connect)
    fun hasScan(context: Context) = granted(context, scan)
    fun hasAll(context: Context) = granted(context, all)
}
