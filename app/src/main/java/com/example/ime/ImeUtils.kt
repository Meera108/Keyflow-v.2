package com.example.ime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.example.overlay.FloatingControlService

data class ImeSetupStatus(
    val isEnabled: Boolean = false,
    val isSelected: Boolean = false
)

object ImeUtils {

    fun getSetupStatus(context: Context): ImeSetupStatus {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return ImeSetupStatus()
        val pkg = context.packageName
        val enabled = imm.enabledInputMethodList.any { it.packageName == pkg }
        val defaultIme = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        val selected = defaultIme.startsWith("$pkg/") ||
            defaultIme.contains(KeyFlowImeService::class.java.simpleName)
        return ImeSetupStatus(isEnabled = enabled, isSelected = selected)
    }

    fun openInputMethodSettings(context: Context) {
        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun showInputMethodPicker(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun startFloatingBar(context: Context): Boolean {
        if (!canDrawOverlays(context)) return false
        val intent = Intent(context, FloatingControlService::class.java).apply {
            action = FloatingControlService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
        return true
    }

    fun stopFloatingBar(context: Context) {
        val intent = Intent(context, FloatingControlService::class.java).apply {
            action = FloatingControlService.ACTION_STOP
        }
        context.startService(intent)
    }
}
