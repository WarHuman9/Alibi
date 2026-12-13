package com.warhuman.alibi.telecom

import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesTest {

    @Test
    fun preferenceDefaults_areCorrect() {
        assertEquals("ASK_EACH_TIME", AppPreferences.ASK_EACH_TIME)
    }
}
