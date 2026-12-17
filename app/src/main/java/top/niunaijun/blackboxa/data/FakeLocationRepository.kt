package top.niunaijun.blackboxa.data

import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.lifecycle.MutableLiveData
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import top.niunaijun.blackboxa.bean.FakeLocationBean


class FakeLocationRepository {
    val TAG: String = "FakeLocationRepository"

    fun setPattern(userId: Int, pkg: String, pattern: Int) {
        BLocationManager.get().setPattern(userId, pkg, pattern)
    }

    private fun getPattern(userId: Int, pkg: String): Int {
        return try {
            BLocationManager.get().getPattern(userId, pkg)
        } catch (e: Throwable) {
            Log.w(TAG, "getPattern gagal untuk $pkg: ${e.message}")
            BLocationManager.CLOSE_MODE
        }
    }

    private fun getLocation(userId: Int, pkg: String): BLocation? {
        return try {
            BLocationManager.get().getLocation(userId, pkg)
        } catch (e: Throwable) {
            Log.w(TAG, "getLocation gagal untuk $pkg: ${e.message}")
            null
        }
    }

    fun setLocation(userId: Int, pkg: String, location: BLocation) {
        BLocationManager.get().setLocation(userId, pkg, location)
    }

    fun getInstalledAppList(
        userID: Int,
        appsFakeLiveData: MutableLiveData<List<FakeLocationBean>>
    ) {
        val installedList = mutableListOf<FakeLocationBean>()
        try {
            val installedApplications: List<ApplicationInfo> =
                BlackBoxCore.get().getInstalledApplications(0, userID) ?: emptyList()
            val pm = BlackBoxCore.getPackageManager()

            for (app in installedApplications) {
                // Satu app bermasalah tidak boleh membuat seluruh daftar hilang.
                try {
                    val name = try {
                        app.loadLabel(pm).toString()
                    } catch (e: Throwable) {
                        app.packageName
                    }
                    val icon = try {
                        app.loadIcon(pm)
                    } catch (e: Throwable) {
                        pm.defaultActivityIcon
                    }
                    installedList.add(
                        FakeLocationBean(
                            userID,
                            name,
                            icon,
                            app.packageName,
                            getPattern(userID, app.packageName),
                            getLocation(userID, app.packageName)
                        )
                    )
                } catch (e: Throwable) {
                    Log.w(TAG, "Lewati ${app.packageName}: ${e.message}")
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Gagal memuat daftar app ruang $userID", e)
        }
        // Selalu kirim hasil, supaya layar tidak menggantung di "loading".
        appsFakeLiveData.postValue(installedList)
    }
}
