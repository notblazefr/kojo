package com.kojo.core.command

/**
 * User-facing catalogue of phrases supported by the deterministic offline parser.
 * Keep examples aligned with CommandParser so the UI never advertises AI-only features.
 */
data class OfflineCommandCategory(
    val title: String,
    val description: String,
    val commands: List<OfflineCommandEntry>
)

data class OfflineCommandEntry(
    val title: String,
    val description: String,
    val variants: List<String>,
    val note: String? = null
)

object OfflineCommandCatalog {
    val categories: List<OfflineCommandCategory> = listOf(
        OfflineCommandCategory("Apps", "Open an installed app by its full name.", listOf(
            OfflineCommandEntry("Open an app", "Launch an installed app.",
                listOf("Open YouTube", "Launch YouTube", "Start YouTube"),
                "Replace YouTube with the app's full name.")
        )),
        OfflineCommandCategory("Calls", "Call a saved contact or phone number.", listOf(
            OfflineCommandEntry("Call someone", "Start a normal phone call.",
                listOf("Call Alex", "Phone Alex", "Dial Alex"),
                "Replace Alex with a contact name or phone number.")
        )),
        OfflineCommandCategory("Flashlight", "Switch the phone flashlight on or off.", listOf(
            OfflineCommandEntry("Turn on flashlight", "Enable the flashlight.", listOf(
                "Turn flashlight on", "Turn on flashlight", "Switch flashlight on",
                "Switch on flashlight", "Flashlight on", "Turn the torch on", "Switch the torch on", "Enable flashlight"
            )),
            OfflineCommandEntry("Turn off flashlight", "Disable the flashlight.", listOf(
                "Turn flashlight off", "Turn off flashlight", "Switch flashlight off",
                "Switch off flashlight", "Flashlight off", "Turn the torch off", "Switch the torch off", "Disable flashlight"
            ))
        )),
        OfflineCommandCategory("Media volume", "Control media playback volume.", listOf(
            OfflineCommandEntry("Increase volume", "Raise media volume.", listOf(
                "Increase media volume", "Increase volume", "Volume up", "Turn volume up", "Media volume up", "Raise volume", "Make volume louder"
            )),
            OfflineCommandEntry("Decrease volume", "Lower media volume.", listOf(
                "Decrease media volume", "Lower media volume", "Decrease volume",
                "Volume down", "Turn volume down", "Media volume down", "Lower the volume", "Make volume quieter"
            )),
            OfflineCommandEntry("Set volume level", "Set media volume to a percentage.",
                listOf("Set volume to 50 percent", "Set media volume to 50%"),
                "Replace 50 with a value from 0 to 100.")
        )),
        OfflineCommandCategory("Alarms", "Create an alarm using an explicit AM or PM time.", listOf(
            OfflineCommandEntry("Set an alarm", "Create an alarm for a specific time.", listOf(
                "Set an alarm for 7 AM", "Set alarm at 7 AM", "Create an alarm for 7 AM",
                "Set an alarm of 5 PM", "Wake me up at 7 AM", "Set an alarm for 7:30 PM"
            ), "Include AM or PM, for example 7 AM or 7:30 PM.")
        ))
    )
}
