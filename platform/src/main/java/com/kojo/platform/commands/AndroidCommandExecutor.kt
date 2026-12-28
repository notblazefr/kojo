package com.kojo.platform.commands

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.kojo.core.command.KojoCommand
import com.kojo.core.model.CommandResult

class AndroidCommandExecutor(private val context: Context) {
    fun execute(command: KojoCommand): CommandResult = try {
        when (command) {
            is KojoCommand.OpenApp -> openApp(command.appName)
            is KojoCommand.Call -> call(command.destination)
            is KojoCommand.SetMediaVolume -> setMediaVolume(command.percent, command.increase)
            is KojoCommand.SetFlashlight -> setFlashlight(command.enabled)
            is KojoCommand.SetAlarm -> setAlarm(command.hour24, command.minute)
        }
    } catch (security: SecurityException) {
        CommandResult.Failure("Android denied this action. Check KOJO's permission settings.")
    } catch (error: Exception) {
        CommandResult.Failure(error.message ?: "The command couldn't be completed.")
    }

    private fun openApp(requestedName: String): CommandResult {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = context.packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { info ->
                val label = info.loadLabel(context.packageManager)?.toString()?.trim()
                if (label.isNullOrBlank()) null else Triple(label, info.activityInfo.packageName, info.activityInfo.name)
            }
            .filter { it.first.equals(requestedName, ignoreCase = true) }
            .distinctBy { it.second }

        if (matches.isEmpty()) {
            return CommandResult.Failure("$requestedName isn't installed or doesn't have a launchable app.")
        }
        if (matches.size > 1) {
            return CommandResult.NeedsClarification("More than one app is named $requestedName. Please choose the exact app.")
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(matches.single().second)
            ?: return CommandResult.Failure("Couldn't open $requestedName. This app can't be launched right now.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return CommandResult.Success
    }

    private fun call(destination: String): CommandResult {
        val number = if (looksLikePhoneNumber(destination)) {
            PhoneNumberUtils.normalizeNumber(destination)
        } else {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return CommandResult.PermissionRequired(
                    Manifest.permission.READ_CONTACTS,
                    "Allow contacts access so KOJO can find the exact saved contact."
                )
            }
            try {
                resolveContact(destination)
                    ?: return CommandResult.Failure("No saved contact named $destination was found.")
            } catch (ambiguous: AmbiguousContactException) {
                return CommandResult.NeedsClarification(
                    "More than one number matches $destination: ${ambiguous.numbers.joinToString()}. Say 'call' followed by the number you want."
                )
            }
        }

        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val emergencyCheck = runCatching { telephony?.isEmergencyNumber(number) ?: true }.getOrDefault(true)
        if (emergencyCheck) {
            return CommandResult.Failure("KOJO won't place emergency calls. Use your phone's emergency dialer if needed.")
        }
        if (number.isBlank() || number.count(Char::isDigit) < 5) {
            return CommandResult.Failure("That doesn't look like a valid phone number.")
        }

        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return CommandResult.PermissionRequired(
                Manifest.permission.CALL_PHONE,
                "Allow phone permission so KOJO can place an ordinary call directly."
            )
        }

        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) {
            return CommandResult.Failure("No phone app is available to place this call.")
        }
        context.startActivity(intent)
        return CommandResult.Success
    }

    private fun resolveContact(name: String): String? {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        // Group equivalent Indian numbers (e.g. +91XXXXXXXXXX and XXXXXXXXXX)
        // into one destination, while retaining one original dialable number.
        val uniqueNumbers = linkedMapOf<String, String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex).trim().equals(name.trim(), ignoreCase = true)) {
                    val raw = cursor.getString(numberIndex) ?: continue
                    val key = canonicalIndianNumber(raw)
                    if (key.isNotBlank()) uniqueNumbers.putIfAbsent(key, PhoneNumberUtils.normalizeNumber(raw))
                }
            }
        }
        return when (uniqueNumbers.size) {
            1 -> uniqueNumbers.values.single()
            0 -> null
            else -> throw AmbiguousContactException(uniqueNumbers.values.toSet())
        }
    }

    private fun canonicalIndianNumber(raw: String): String {
        val e164 = PhoneNumberUtils.formatNumberToE164(raw, "IN")
        if (!e164.isNullOrBlank()) return e164
        var digits = PhoneNumberUtils.normalizeNumber(raw)
        if (digits.startsWith("+91")) digits = digits.removePrefix("+91")
        else if (digits.startsWith("91") && digits.length == 12) digits = digits.removePrefix("91")
        else if (digits.startsWith("0") && digits.length == 11) digits = digits.removePrefix("0")
        return digits
    }

    private class AmbiguousContactException(val numbers: Set<String>) : Exception()

    private fun looksLikePhoneNumber(value: String): Boolean =
        value.matches(Regex("^[+0-9(). -]+$")) && value.any(Char::isDigit)

    private fun setMediaVolume(percent: Int?, increase: Boolean?): CommandResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = when {
            percent != null -> ((percent.coerceIn(0, 100) / 100f) * max).toInt()
            increase == true -> (current + 1).coerceAtMost(max)
            else -> (current - 1).coerceAtLeast(0)
        }
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        return CommandResult.Success
    }

    private fun setFlashlight(enabled: Boolean): CommandResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return CommandResult.Failure("This device doesn't have an available flashlight.")
        cameraManager.setTorchMode(cameraId, enabled)
        return CommandResult.Success
    }

    private fun setAlarm(hour24: Int, minute: Int): CommandResult {
        if (hour24 !in 0..23 || minute !in 0..59) {
            return CommandResult.Failure("That alarm time is invalid.")
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "KOJO alarm")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            return CommandResult.Failure("No alarm app on this device can accept a new alarm.")
        }
        context.startActivity(intent)
        return CommandResult.Success
    }
}
