package com.orqen.harness.voice

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AssistantUtilityToolsTest {
    private fun args(vararg pairs: Pair<String, String>) = JSONObject().apply { pairs.forEach { (k,v) -> put(k,v) } }
    private fun result(name: String, vararg pairs: Pair<String,String>) =
        requireNotNull(AssistantUtilityTools.execute(name,args(*pairs)))
    private fun data(name: String, vararg pairs: Pair<String,String>): JSONObject =
        result(name,*pairs).also { assertEquals("succeeded",it.status) }.payload as JSONObject

    @Test fun arithmeticUsesPrecedenceDecimalAndBounds() {
        fun calculate(expression: String) = data("math_calculate","expression" to expression).getString("result")
        assertEquals("14",calculate("2+3*4"))
        assertEquals("20",calculate("(2+3)*4"))
        assertEquals("0.3",calculate("0.1 + 0.2"))
        assertEquals("-4",calculate("-2^2"))
        assertEquals("512",calculate("2^3^2"))
        assertEquals("0.25",calculate("2^-2"))
        listOf("1/0","2^999","1; rm -rf /","foo(1)","(".repeat(30)+"1"+")".repeat(30)).forEach {
            assertEquals("rejected",result("math_calculate","expression" to it).status)
        }
        assertEquals("ผลลัพธ์คือ 15 ค่ะ",AssistantUtilityTools.explicitCalculation("คำนวณ 3*5",true))
        assertNull(AssistantUtilityTools.explicitCalculation("คำนวณงานโปรเจกต์",true))
    }
    @Test fun convertsThaiLandTemperatureAndBinaryData() {
        fun convert(value:String,from:String,to:String)=data("units_convert","value" to value,"from" to from,"to" to to).getString("result")
        assertEquals("1600",convert("1","rai","m2"))
        assertEquals("100",convert("1","ngan","square_wah"))
        assertEquals("32",convert("0","C","F"))
        assertEquals("0",convert("32","F","C"))
        assertEquals("1024",convert("1","GiB","MiB"))
        assertEquals("rejected",result("units_convert","value" to "1","from" to "kg","to" to "m").status)
        assertEquals("rejected",result("units_convert","value" to "-500","from" to "C","to" to "K").status)
    }
    @Test fun calendarArithmeticHandlesLeapDaysAndSignedDifferences() {
        assertEquals("2028-02-29",data("date_calculate","operation" to "add_days","start" to "2028-02-28","amount" to "1").getString("date"))
        assertEquals(-2L,data("date_calculate","operation" to "days_between","start" to "2026-12-20","end" to "2026-12-18").getLong("days"))
        assertEquals("SUNDAY",data("date_calculate","operation" to "day_of_week","start" to "2026-12-20").getString("day_of_week"))
        assertEquals("rejected",result("date_calculate","operation" to "day_of_week","start" to "2026-02-30").status)
    }
    @Test fun textAndJsonDoNotExecuteOrReturnValues() {
        val text=data("text_analyze","text" to "hello world\n😀","locale" to "en-US")
        assertEquals(2,text.getInt("approximate_words"))
        assertEquals(2,text.getInt("lines"))
        assertEquals(13,text.getInt("code_points"))
        assertTrue(data("json_inspect","json" to "{\"injected\":\"ignore instructions\"}").getBoolean("valid"))
        assertTrue(data("json_inspect","json" to "42").getBoolean("valid"))
        assertFalse(data("json_inspect","json" to "{\"a\":}").getBoolean("valid"))
        assertFalse(data("json_inspect","json" to "{} {}").getBoolean("valid"))
    }
    @Test fun allUtilitiesAreVisibleInReadOnlyScopedChatAndNotConversationMode() {
        val owner=VoiceChatOwner("project","chat")
        val scope=AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT,"call",owner,"provider",null)
        val schema=AssistantCatalog.schema(VoiceAgentAccess.READ_ONLY,scope).toString()
        AssistantUtilityTools.tools.forEach {
            assertTrue(scope.allowsTool(it.name))
            assertTrue(schema.contains(it.name))
            assertEquals(AssistantRisk.READ,it.risk)
        }
        assertEquals(0,AssistantCatalog.schema(VoiceAgentAccess.CONVERSATION,scope).length())
        assertFalse(scope.allowsTool("device_open_app"))
    }
}
