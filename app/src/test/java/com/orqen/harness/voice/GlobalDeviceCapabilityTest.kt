package com.orqen.harness.voice

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GlobalDeviceCapabilityTest {
    @Test fun globalCalendarRequiresJustInTimeAccessAndPerQueryReview() {
        val owner = VoiceChatOwner("project", "chat")
        val project = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "s", owner, "p", null)
        val tools = listOf("calendar_request_read_access", "calendar_get_availability", "alarm_open_clock")
        for (name in tools) {
            val tool = requireNotNull(AssistantCatalog.find(name))
            assertFalse(project.allowsTool(name))
            assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL, tool.risk))
            assertFalse(AssistantCatalog.permitted(VoiceAgentAccess.CONVERSATION, tool.risk))
        }
        assertTrue(AssistantCatalog.permitted(VoiceAgentAccess.READ_ONLY, AssistantRisk.PRIVATE_READ))
    }

    @Test fun availabilityRequiresUnambiguousAtMostSevenDayWindowAndConsentForProvider() {
        val query = JSONObject().put("start", "2026-12-16T15:00:00+07:00").put("end", "2026-12-23T08:00:00Z")
        val valid = requireNotNull(DeviceCapabilityTools.availabilityWindow(query))
        assertEquals(7 * 24 * 60 * 60_000L, valid.last - valid.first)
        val details = requireNotNull(DeviceCapabilityTools.reviewDetails("calendar_get_availability", query, "Test provider / model", false))
        assertTrue(details.contains("Test provider / model"))
        assertTrue(details.contains("2026-12-16T15:00:00+07:00"))
        assertTrue(details.contains("No titles"))
        assertNull(DeviceCapabilityTools.availabilityWindow(query.put("end", "2026-12-23T08:00:00.001Z")))
        assertNull(DeviceCapabilityTools.availabilityWindow(query.put("end", "2026-12-16T08:00:00Z")))
        assertNull(DeviceCapabilityTools.availabilityWindow(query.put("start", "2026-12-16T15:00:00")))
    }

    @Test fun busyIntervalsAreClippedAndMergedWithoutExposingIndividualEvents() {
        assertEquals(listOf(100L to 140L, 180L to 200L),
            DeviceCapabilityTools.mergeBusy(100L..200L,
                listOf(185L to 230L, 20L to 90L, 80L to 121L, 121L to 140L, 180L to 190L, 155L to 149L)))
    }

    @Test fun privateCalendarRowsNeverEscapeReviewScope() {
        val names = listOf("calendar_list_events", "calendar_search_events", "calendar_create_event",
            "alarm_create", "timer_create", "device_open_app", "device_open_url")
        val boundary = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "s",
            VoiceChatOwner("project", "chat"), "p", null)
        names.forEach {
            val tool = requireNotNull(AssistantCatalog.find(it))
            assertFalse(boundary.authorizes(it, JSONObject()))
            assertTrue(DeviceCapabilityTools.hasDedicatedReview(it))
            assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL, tool.risk))
        }
        assertNull(DeviceCapabilityTools.shareableEventTitle("Private meeting", android.provider.CalendarContract.Events.ACCESS_PRIVATE))
        assertNull(DeviceCapabilityTools.shareableEventTitle("Unknown visibility", -1))
        assertNull(DeviceCapabilityTools.shareableEventTitle("Newline\nmeeting", android.provider.CalendarContract.Events.ACCESS_PUBLIC))
        assertEquals("Lunch", DeviceCapabilityTools.shareableEventTitle("Lunch", android.provider.CalendarContract.Events.ACCESS_DEFAULT))
    }

    @Test fun calendarSearchApprovalNamesProviderWindowAndLiteralQuery() {
        val args = JSONObject().put("start", "2026-12-16T15:00:00+07:00")
            .put("end", "2026-12-17T08:00:00Z").put("query", "checkup")
        val text = requireNotNull(DeviceCapabilityTools.reviewDetails("calendar_search_events", args, "Test / Model", false))
        assertTrue(text.contains("Test / Model"))
        assertTrue(text.contains("checkup"))
        assertTrue(text.contains("2026-12-17T08:00:00Z"))
        assertNull(DeviceCapabilityTools.reviewDetails("calendar_search_events", args.put("query", " "), "Test / Model", false))
    }

    @Test fun clockHandoffsApproveExactParametersAndFailClosed() {
        val alarm = JSONObject().put("hour", "7").put("minute", "05")
        assertEquals(7 to 5, DeviceCapabilityTools.clockRequest("alarm_create", alarm))
        assertTrue(DeviceCapabilityTools.reviewDetails("alarm_create", alarm, "Test", false)!!.contains("07:05"))
        assertNull(DeviceCapabilityTools.clockRequest("alarm_create", alarm.put("hour", "24")))
        val timer = JSONObject().put("seconds", "321")
        assertEquals(321 to 0, DeviceCapabilityTools.clockRequest("timer_create", timer))
        assertTrue(DeviceCapabilityTools.reviewDetails("timer_create", timer, "Test", false)!!.contains("321-second"))
        assertNull(DeviceCapabilityTools.clockRequest("timer_create", timer.put("seconds", "86401")))
        assertNull(DeviceCapabilityTools.clockRequest("timer_create", timer.put("seconds", 321)))
    }

    @Test fun launchersRejectUserInfoQueriesFragmentsAndNonHttpsSchemes() {
        fun url(s: String) = DeviceCapabilityTools.exactUrl(JSONObject().put("url", s))
        assertEquals("https://example.com/info", url("https://example.com/info"))
        for (invalid in listOf("https://name@example.com", "https://example.com/?person=yes",
            "https://example.com/#private", "https://example.com:81/", "http://example.com", "file:///example.com")) {
            assertNull(invalid, url(invalid))
        }
        assertEquals("org.example.app", DeviceCapabilityTools.exactPackage(JSONObject().put("package", "org.example.app")))
        assertNull(DeviceCapabilityTools.exactPackage(JSONObject().put("package", "org.example/.HiddenActivity")))
    }
}
