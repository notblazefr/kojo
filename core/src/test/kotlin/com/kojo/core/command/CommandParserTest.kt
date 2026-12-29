package com.kojo.core.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    @Test fun parsesOpenAppAndNormalizesYoutubeSpacing() {
        assertEquals(
            CommandParseResult.Parsed(KojoCommand.OpenApp("youtube")),
            CommandParser.parse("Open you tube")
        )
    }

    @Test fun parsesCallDestination() {
        assertEquals(
            CommandParseResult.Parsed(KojoCommand.Call("alex")),
            CommandParser.parse("Call Alex")
        )
    }

    @Test fun parsesFlashlightOnAndOff() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(true)), CommandParser.parse("turn on flashlight"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(false)), CommandParser.parse("flashlight off"))
    }

    @Test fun parsesNaturalFlashlightVariations() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(true)), CommandParser.parse("switch the torch on"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(false)), CommandParser.parse("please turn off the flashlight"))
    }

    @Test fun parsesNaturalAlarmVariationsAndAsksForAmPm() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(8, 0)), CommandParser.parse("wake me up at 8 am"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(20, 15)), CommandParser.parse("set an alarm at 8:15 pm"))
        assertTrue(CommandParser.parse("set an alarm for 8") is CommandParseResult.Unclear)
    }

    @Test fun parsesMediaVolumeCommands() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetMediaVolume(increase = true)), CommandParser.parse("increase media volume"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetMediaVolume(percent = 50)), CommandParser.parse("set media volume to 50 percent"))
    }

    @Test fun parsesSpeechFormattedAlarmTimes() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(17, 0)), CommandParser.parse("set an alarm of 5pm"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(17, 0)), CommandParser.parse("set an alarm of 5:00 p.m."))
    }

    @Test fun parsesAlarmWithExplicitAmPm() {
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(7, 30)), CommandParser.parse("set an alarm for 7:30 am"))
        assertEquals(CommandParseResult.Parsed(KojoCommand.SetAlarm(19, 0)), CommandParser.parse("set alarm for 7 pm"))
    }

    @Test fun rejectsInvalidAlarmAndVolume() {
        assertTrue(CommandParser.parse("set alarm for 15 pm") is CommandParseResult.Unclear)
        assertTrue(CommandParser.parse("set volume to 120") is CommandParseResult.Unclear)
    }

    @Test fun parsesExpandedFlashlightAndVolumeVariants() {\n        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(true)), CommandParser.parse("enable flashlight"))\n        assertEquals(CommandParseResult.Parsed(KojoCommand.SetFlashlight(false)), CommandParser.parse("disable flashlight"))\n        assertEquals(CommandParseResult.Parsed(KojoCommand.SetMediaVolume(increase = true)), CommandParser.parse("raise volume"))\n        assertEquals(CommandParseResult.Parsed(KojoCommand.SetMediaVolume(increase = false)), CommandParser.parse("make volume quieter"))\n    }\n\n    @Test fun everyPublishedOfflineCatalogueVariantParses() {
        OfflineCommandCatalog.categories
            .flatMap { it.commands }
            .flatMap { it.variants }
            .forEach { phrase ->
                assertTrue("Catalogue phrase should parse: $phrase", CommandParser.parse(phrase) is CommandParseResult.Parsed)
            }
    }
}
