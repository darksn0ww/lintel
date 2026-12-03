package io.github.darksn0ww.lintel

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HaCameraTest {
    private fun edit(vararg cameras: JSONObject) =
        applyEdit(JSONObject(), JSONObject().put("cameras", JSONArray(cameras.toList()))).getJSONArray("cameras")

    @Test fun aCameraCanComeFromHomeAssistantAlone() {
        val out = edit(JSONObject().put("name", "Garden").put("entity", "camera.garden")).getJSONObject(0)
        assertEquals("camera.garden", out.getString("entity"))
        assertFalse(out.has("url"))
        assertTrue(Camera("Garden", entity = "camera.garden").fromHomeAssistant)
        assertFalse(Camera("Front", "rtsp://cam/1", entity = "camera.front").fromHomeAssistant)
    }

    @Test fun itStillNeedsANameAndASource() {
        assertThrows(Refused::class.java) { edit(JSONObject().put("name", "Nothing").put("entity", "")) }
        assertThrows(Refused::class.java) { edit(JSONObject().put("entity", "camera.garden")) }
        assertThrows(Refused::class.java) { edit(JSONObject().put("name", "Odd").put("entity", "switch.heater")) }
    }

    @Test fun thePageIsToldWhichKindEachIs() {
        val cameras = forPage(
            JSONObject("""{"cameras":[{"name":"A","url":"rtsp://u:SECRET@cam/1"},{"name":"B","entity":"camera.b"}]}"""),
        ).getJSONArray("cameras")
        assertTrue(cameras.getJSONObject(0).getBoolean("hasUrl"))
        assertFalse(cameras.getJSONObject(1).getBoolean("hasUrl"))
        assertFalse(cameras.toString().contains("SECRET"))
    }

    @Test fun aLinkIsPlayedAsItIsAndWithoutHomeAssistantThereIsNoStream() {
        assertEquals("rtsp://cam/hd", videoLink(Camera("A", "rtsp://cam/low", "rtsp://cam/hd"), fullSize = true, home = null))
        assertNull(videoLink(Camera("B", entity = "camera.b"), fullSize = true, home = null))
    }

    @Test fun anAtInAPasswordIsEncodedForTheVideoLibrary() {
        assertEquals("rtsp://u:pa%40ss@192.0.2.1:554/s", encodedLogin("rtsp://u:pa@ss@192.0.2.1:554/s"))
        assertEquals("rtsp://me%40x:p%40%40@cam/s", encodedLogin("rtsp://me@x:p@@@cam/s"))
        for (same in listOf("rtsp://u:pa%40ss@192.0.2.1/s", "rtsp://u:p@cam/s", "rtsp://cam/a@b", "rtsp://cam/s?x=@", "", "nonsense")) {
            assertEquals(same, encodedLogin(same))
        }
        assertEquals("rtsp://u:a%40b@cam/low", Camera("A", "rtsp://u:a@b@cam/low").streamUrl)
        assertEquals("192.0.2.1", hostOf("rtsp://u:pa@ss@192.0.2.1/s"))
        val raw = JSONObject("""{"cameras":[{"name":"A","url":"rtsp://u:SECRET@WORD@192.0.2.1/s"}]}""")
        assertFalse(redact("a SECRET@WORD b", raw).contains("SECRET"))
        assertEquals("rtsp://u:a%40b@cam/hd", Camera("A", "rtsp://u:a@b@cam/low", "rtsp://u:a@b@cam/hd").hdStreamUrl)
    }

    @Test fun anEmptyLinkSkipsThatCameraAndKeepsTheRest() {
        val file = java.io.File.createTempFile("cfg", ".json").apply { writeText("""{"cameras":[{"name":"a","url":""}],"place":"X"}""") }
        val stored = java.io.File.createTempFile("old", ".json")
        assertTrue(Config.accept(file, stored))
    }

    @Test fun anOldOddEntityDoesNotBlockSaving() {
        val saved = JSONObject("""{"cameras":[{"name":"A","url":"rtsp://cam/1","entity":"Camera.Front"}]}""")
        val out = applyEdit(saved, JSONObject().put("place", "X").put("cameras", forPage(saved).getJSONArray("cameras")))
        assertEquals("Camera.Front", out.getJSONArray("cameras").getJSONObject(0).getString("entity"))
    }

    @Test fun aNewerPictureReplacesTheSavedOne() {
        assertEquals("/art/new.jpg", newerArt("/art/old.jpg", "/art/new.jpg"))
        assertEquals("/art/old.jpg", newerArt("/art/old.jpg", ""))
        assertEquals("/art/first.jpg", newerArt("", "/art/first.jpg"))
        assertEquals("https://found.example/p.jpg", newerArt("https://found.example/p.jpg", "content://app/p"))
    }
}

class SetupGuideTest {
    private val token = "t".repeat(32)
    private var stored = JSONObject()
    private val app = SetupApp(
        token, "tv", { ByteArray(0) }, { stored }, { stored = it }, { JSONArray() },
        places = { town -> JSONArray().put(town) },
    )
    private val headers = mapOf("host" to "tv", "x-token" to token, "content-type" to "application/json")

    @Test fun theTvSearchesForTownsOnlyWithTheCode() {
        val body = """{"q":"  Exampleton "}""".toByteArray()
        assertEquals(403, app.handle("POST", "/places", mapOf("host" to "tv"), body).status)
        assertEquals("""["Exampleton"]""", app.handle("POST", "/places", headers, body).body.decodeToString())
        assertEquals("[]", app.handle("POST", "/places", headers, """{"q":" "}""".toByteArray()).body.decodeToString())
    }

    @Test fun eachStepSavesAndTheGuideIsRemembered() {
        app.handle("POST", "/config", headers, """{"place":"Exampleton"}""".toByteArray())
        app.handle("POST", "/config", headers, """{"setupDone":true}""".toByteArray())
        assertEquals(2, app.saves)
        assertEquals("Exampleton", stored.getString("place"))
        assertTrue(forPage(stored).getBoolean("setupDone"))
    }

    @Test fun townsAreReadFromTheSearchReply() {
        val towns = placesFrom("""{"results":[{"name":"A","admin1":"B","country":"C","latitude":1.5,"longitude":-2.0,"id":9}]}""")
        val town = towns.getJSONObject(0)
        assertEquals("A", town.getString("name"))
        assertEquals("B, C", town.getString("region"))
        assertEquals(1.5, town.getDouble("latitude"), 0.0)
        assertEquals(-2.0, town.getDouble("longitude"), 0.0)
        assertEquals(0, placesFrom("{}").length())
    }
}

class AlertSensorsTest {
    @Test fun onlyTheDoorbellUnlessMotionIsAsked() {
        assertEquals(listOf("event.bell" to false), Alert("event.bell", "Front").sensors)
        assertEquals(
            listOf("event.bell" to false, "binary_sensor.person" to true),
            Alert("event.bell", "Front", motion = "binary_sensor.person").sensors,
        )
        assertEquals(1, Alert("event.bell", "Front", motion = "event.bell").sensors.size)
    }
}

class RtspAddressTest {
    @org.junit.Test
    fun onlyACamerasOwnLinkIsKnockedOn() {
        org.junit.Assert.assertEquals("camera.test" to 554, rtspAddress("rtsp://user:p@ss@camera.test/stream2"))
        org.junit.Assert.assertEquals("camera.test" to 7447, rtspAddress("rtsp://camera.test:7447/abc"))
        org.junit.Assert.assertNull(rtspAddress("http://ha.test:8123/api/hls/x.m3u8"))
    }
}
