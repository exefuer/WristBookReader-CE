package com.exefuer.textreader.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import rikka.shizuku.Shizuku

object ShizukuHelper {
    private const val TAG = "ShizukuHelper"
    private const val REQUEST_CODE = 1001

    enum class State { NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, READY }

    /**
     * 检查 Shizuku / Whizuku 当前的状态
     */
    fun getState(): State {
        return try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                State.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                State.READY
            } else {
                State.NEEDS_PERMISSION
            }
        } catch (e: Exception) {
            State.NOT_INSTALLED
        }
    }

    /**
     * 请求 Shizuku 权限，并在授权成功后执行授予文件管理权限的命令
     */
    fun requestPermissionAndGrant(context: Context, onResult: (Boolean, String) -> Unit) {
        val state = getState()
        when (state) {
            State.READY -> grantFileManagement(context, onResult)
            State.NEEDS_PERMISSION -> {
                Shizuku.addRequestPermissionResultListener(object : Shizuku.OnRequestPermissionResultListener {
                    override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                        if (requestCode == REQUEST_CODE) {
                            Shizuku.removeRequestPermissionResultListener(this)
                            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                                grantFileManagement(context, onResult)
                            } else {
                                onResult(false, "用户拒绝了 Shizuku 授权")
                            }
                        }
                    }
                })
                Shizuku.requestPermission(REQUEST_CODE)
            }
            State.NOT_RUNNING -> onResult(false, "Shizuku/Whizuku 未运行，请先在手表上激活服务")
            State.NOT_INSTALLED -> onResult(false, "未安装 Shizuku/Whizuku")
        }
    }

    /**
     * 通过反射执行 appops 命令授予 MANAGE_EXTERNAL_STORAGE
     */
    private fun grantFileManagement(context: Context, onResult: (Boolean, String) -> Unit) {
        val mainHandler = Handler(Looper.getMainLooper())
        Thread {
            try {
                val packageName = context.packageName
                // 核心命令：授予全盘文件管理权限
                val command = arrayOf("appops", "set", "--uid", packageName, "MANAGE_EXTERNAL_STORAGE", "allow")

                // 反射调用 Shizuku.newProcess
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
                )
                method.isAccessible = true
                val process = method.invoke(null, command, null, null) as Process

                val errorStream = process.errorStream.bufferedReader().use { it.readText() }
                val exitCode = process.waitFor()

                mainHandler.post {
                    if (exitCode == 0) {
                        onResult(true, "权限授予成功！建议重启应用生效。")
                    } else {
                        onResult(false, "命令执行失败: $errorStream")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "grantFileManagement error", e)
                mainHandler.post { onResult(false, "执行异常: ${e.message}") }
            }
        }.start()
    }
}