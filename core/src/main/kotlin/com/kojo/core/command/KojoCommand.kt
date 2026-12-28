package com.kojo.core.command

sealed interface KojoCommand {
    data class OpenApp(val appName: String) : KojoCommand
    data class Call(val destination: String) : KojoCommand
    data class SetMediaVolume(val percent: Int? = null, val increase: Boolean? = null) : KojoCommand
    data class SetFlashlight(val enabled: Boolean) : KojoCommand
    data class SetAlarm(val hour24: Int, val minute: Int) : KojoCommand
}

sealed interface CommandParseResult {
    data class Parsed(val command: KojoCommand) : CommandParseResult
    data class Unclear(val message: String) : CommandParseResult
    data object Unsupported : CommandParseResult
}
