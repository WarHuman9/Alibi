package com.warhuman.alibi.util

import android.provider.CallLog
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class CallLogHelperTest {

    @Test
    fun groupCallsByDay_usesLatestCallTimestampInGroup() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
        }
        val morningTime = baseCal.timeInMillis // 10:00 AM

        val eveningCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 18, 30, 0)
        }
        val eveningTime = eveningCal.timeInMillis // 6:30 PM

        val earlierCall = CallLogHelper.CallLogItem(
            id = 1L,
            number = "+15550199100",
            type = CallLog.Calls.INCOMING_TYPE,
            date = morningTime,
            duration = 30L
        )

        val laterCall = CallLogHelper.CallLogItem(
            id = 2L,
            number = "+15550199100",
            type = CallLog.Calls.OUTGOING_TYPE,
            date = eveningTime,
            duration = 120L
        )

        // Raw calls ordered earliest to latest
        val rawCallsEarliestFirst = listOf(earlierCall, laterCall)
        val groupedAsc = CallLogHelper.groupCallsByDayStatic(rawCallsEarliestFirst)

        assertEquals(1, groupedAsc.size)
        assertEquals(2, groupedAsc[0].count)
        assertEquals(eveningTime, groupedAsc[0].date)
        assertEquals(2L, groupedAsc[0].id)
        assertEquals(CallLog.Calls.OUTGOING_TYPE, groupedAsc[0].type)
        assertEquals(150L, groupedAsc[0].duration)

        // Raw calls ordered latest to earliest
        val rawCallsLatestFirst = listOf(laterCall, earlierCall)
        val groupedDesc = CallLogHelper.groupCallsByDayStatic(rawCallsLatestFirst)

        assertEquals(1, groupedDesc.size)
        assertEquals(2, groupedDesc[0].count)
        assertEquals(eveningTime, groupedDesc[0].date)
        assertEquals(2L, groupedDesc[0].id)
    }

    @Test
    fun groupCallsByDay_retainsNameIfLatestCallNameIsNull() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
        }
        val morningTime = baseCal.timeInMillis

        val eveningCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 18, 30, 0)
        }
        val eveningTime = eveningCal.timeInMillis

        val earlierCallWithName = CallLogHelper.CallLogItem(
            id = 1L,
            number = "+15550199100",
            name = "Jane Doe",
            type = CallLog.Calls.INCOMING_TYPE,
            date = morningTime,
            duration = 30L
        )

        val laterCallWithoutName = CallLogHelper.CallLogItem(
            id = 2L,
            number = "+15550199100",
            name = null,
            type = CallLog.Calls.OUTGOING_TYPE,
            date = eveningTime,
            duration = 120L
        )

        val rawCalls = listOf(earlierCallWithName, laterCallWithoutName)
        val grouped = CallLogHelper.groupCallsByDayStatic(rawCalls)

        assertEquals(1, grouped.size)
        assertEquals("Jane Doe", grouped[0].name)
    }

    @Test
    fun groupCallsByDay_prioritizesLatestCallNameWhenBothHaveNames() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
        }
        val morningTime = baseCal.timeInMillis

        val eveningCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 18, 30, 0)
        }
        val eveningTime = eveningCal.timeInMillis

        val earlierCall = CallLogHelper.CallLogItem(
            id = 1L,
            number = "+15550199100",
            name = "Old Name",
            type = CallLog.Calls.INCOMING_TYPE,
            date = morningTime,
            duration = 30L
        )

        val laterCall = CallLogHelper.CallLogItem(
            id = 2L,
            number = "+15550199100",
            name = "Updated Name",
            type = CallLog.Calls.OUTGOING_TYPE,
            date = eveningTime,
            duration = 120L
        )

        val rawCallsEarliestFirst = listOf(earlierCall, laterCall)
        val grouped = CallLogHelper.groupCallsByDayStatic(rawCallsEarliestFirst)

        assertEquals(1, grouped.size)
        assertEquals("Updated Name", grouped[0].name)
    }

    @Test
    fun groupCallsByDay_retainsValidNumberIfLatestCallNumberIsUnknown() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
        }
        val morningTime = baseCal.timeInMillis

        val eveningCal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 18, 30, 0)
        }
        val eveningTime = eveningCal.timeInMillis

        val earlierCallWithNumber = CallLogHelper.CallLogItem(
            id = 1L,
            number = "+15550199100",
            type = CallLog.Calls.INCOMING_TYPE,
            date = morningTime,
            duration = 30L
        )

        val laterCallFormatted = CallLogHelper.CallLogItem(
            id = 2L,
            number = "+1 (555) 019-9100",
            type = CallLog.Calls.OUTGOING_TYPE,
            date = eveningTime,
            duration = 120L
        )

        val rawCalls = listOf(earlierCallWithNumber, laterCallFormatted)
        val grouped = CallLogHelper.groupCallsByDayStatic(rawCalls)

        assertEquals(1, grouped.size)
        assertEquals("+1 (555) 019-9100", grouped[0].number)
    }
}
