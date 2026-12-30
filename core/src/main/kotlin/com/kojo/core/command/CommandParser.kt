package com.kojo.core.command

/**
 * Small deterministic parser for the first offline command catalogue.
 * Speech-specific spelling normalization is deliberately limited to known variants.
 */
object CommandParser {
    fun parse(input: String): CommandParseResult {
        val text = normalize(input)
        if (text.isBlank()) return CommandParseResult.Unclear("I didn't catch a command.")
        if (text in setOf("open", "launch", "start")) return CommandParseResult.Unclear("Which app should I open?")
        if (text in setOf("call", "phone", "dial")) return CommandParseResult.Unclear("Who should I call?")
        if (text in setOf("set alarm", "set an alarm", "create alarm")) return CommandParseResult.Unclear("What time should I set the alarm for?")

        val open = Regex("^(?:please )?(?:open|launch|start) (.+)$").matchEntire(text)
        if (open != null) {
            val appName = open.groupValues[1].trim()
            return if (appName.isBlank()) {
                CommandParseResult.Unclear("Which app should I open?")
            } else {
                CommandParseResult.Parsed(KojoCommand.OpenApp(appName))
            }
        }

        val call = Regex("^(?:please )?(?:call|phone|dial) (.+)$").matchEntire(text)
        if (call != null) {
            val destination = call.groupValues[1].trim()
            return if (destination.isBlank()) {
                CommandParseResult.Unclear("Who should I call?")
            } else {
                CommandParseResult.Parsed(KojoCommand.Call(destination))
            }
        }

        val flashlightOn = Regex("^(?:(?:please )?(?:turn|switch) (?:the )?(?:flashlight|torch) on|(?:please )?(?:turn on|switch on) (?:the )?(?:flashlight|torch)|(?:please )?(?:flashlight|torch) on|(?:please )?enable (?:the )?(?:flashlight|torch))$").matches(text)
        if (flashlightOn) return CommandParseResult.Parsed(KojoCommand.SetFlashlight(true))
        val flashlightOff = Regex("^(?:(?:please )?(?:turn|switch) (?:the )?(?:flashlight|torch) off|(?:please )?(?:turn off|switch off) (?:the )?(?:flashlight|torch)|(?:please )?(?:flashlight|torch) off|(?:please )?disable (?:the )?(?:flashlight|torch))$").matches(text)
        if (flashlightOff) return CommandParseResult.Parsed(KojoCommand.SetFlashlight(false))

        if (text in setOf("increase media volume", "increase volume", "volume up", "turn volume up", "media volume up", "raise volume", "make volume louder")) {
            return CommandParseResult.Parsed(KojoCommand.SetMediaVolume(increase = true))
        }
        if (text in setOf("decrease media volume", "lower media volume", "decrease volume", "volume down", "turn volume down", "media volume down", "lower the volume", "make volume quieter")) {
            return CommandParseResult.Parsed(KojoCommand.SetMediaVolume(increase = false))
        }
        val volume = Regex("^(?:set )?(?:the )?(?:media )?volume to (\\d{1,3})(?: percent|%)?$").matchEntire(text)
        if (volume != null) {
            val percent = volume.groupValues[1].toInt()
            return if (percent in 0..100) {
                CommandParseResult.Parsed(KojoCommand.SetMediaVolume(percent = percent))
            } else {
                CommandParseResult.Unclear("Choose a media volume from 0 to 100 percent.")
            }
        }

        val alarm = Regex("^(?:please )?(?:set|create) (?:an? )?alarm (?:for|at|of) (\\d{1,2})(?::(\\d{2}))? ?(am|pm)$").matchEntire(text)
            ?: Regex("^(?:please )?wake me up at (\\d{1,2})(?::(\\d{2}))? ?(am|pm)$").matchEntire(text)
        if (alarm != null) {
            val hour = alarm.groupValues[1].toInt()
            val minute = alarm.groupValues[2].ifBlank { "0" }.toInt()
            if (hour !in 1..12 || minute !in 0..59) {
                return CommandParseResult.Unclear("Use a valid time, such as 7 AM or 7:30 PM.")
            }
            val hour24 = (hour % 12) + if (alarm.groupValues[3] == "pm") 12 else 0
            return CommandParseResult.Parsed(KojoCommand.SetAlarm(hour24, minute))
        }
        if (Regex("^(?:please )?(?:set|create) (?:an? )?alarm (?:for|at|of) \\d{1,2}(?::\\d{2})?$").matches(text) ||
            Regex("^(?:please )?wake me up at \\d{1,2}(?::\\d{2})?$").matches(text)) {
            return CommandParseResult.Unclear("Please include AM or PM, for example: set an alarm for 7 AM.")
        }

        return CommandParseResult.Unsupported
    }

    private fun normalize(input: String): String {
        var value = input.lowercase()
            .replace(Regex("\\b([ap])\\s*\\.\\s*m\\s*\\."), "$1m")
            .replace(Regex("[’']"), "")
            .replace(Regex("[^a-z0-9:+% ]"), " ")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\b([ap]) m\\b"), "$1m")
            .trim()
        // Common Vosk segmentation for the app name; the raw transcript is never changed.
        value = value.replace(Regex("\\byou tube\\b"), "youtube")
        return value
    }
}
