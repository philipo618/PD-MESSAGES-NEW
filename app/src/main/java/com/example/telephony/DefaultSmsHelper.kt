package com.example.telephony

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony

object DefaultSmsHelper {

  fun isDefaultSmsApp(context: Context): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
          return roleManager.isRoleHeld(RoleManager.ROLE_SMS)
        }
      }
      Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    } catch (_: Throwable) {
      false
    }
  }

  fun createDefaultSmsIntent(context: Context): Intent {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val roleManager = context.getSystemService(RoleManager::class.java)
      if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
        return roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
      }
    }
    return Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
      putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
    }
  }
}
