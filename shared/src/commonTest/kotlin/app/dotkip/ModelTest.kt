package app.dotkip

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import io.github.goquati.qr.DataTooLongException

@OptIn(ExperimentalCoroutinesApi::class)
class ModelTest {
    @Test fun payloads() {
        assertEquals("  नमस्ते\n👋  ", Draft(text = "  नमस्ते\n👋  ").payload())
        val wifi = Draft(mode = Mode.Wifi, ssid = "a;,:\\\"", password = "p;wordAB")
        assertEquals("WIFI:T:WPA;S:a\\;\\,\\:\\\\\\\";P:p\\;wordAB;;", wifi.payload())
        assertEquals("WIFI:T:nopass;S:guest;;", wifi.copy(secured=false, ssid="guest").payload())
        assertNull(wifi.copy(password="123").payload())
        assertNull(Draft().payload())
        assertNull(Draft(mode=Mode.Link, link="file:///foo").payload())
    }

    @Test fun linkSafety() {
        listOf("https://dotkip.app/?a=b&c=%20", "HTTP://example.com:8080/path",
            "https://[::1]/", "http://192.168.1.1").forEach { assertTrue(browserLink(it), it) }
        listOf("http://", "https://a:b@evil.com", "https://good.com\\@evil.org", "javascript:alert(1)",
            "intent://example.com", "http://bad host", "http://-bad.io", "https://foo:65536",
            "https://good.com/%xy", "http://127.1", "https://evil.org/\u202e", "https://a..b",
            "https://fake%40host", "https://[::1", "https://001.002.003.004").forEach { assertFalse(browserLink(it), it) }
    }

    @Test fun emptyInputsAndInvalidLinks() {
        for (mode in Mode.entries) assertNull(Draft(mode = mode).payload())
        assertNull(Draft(Mode.Wifi, ssid = "Guest").payload())
        assertNull(Draft(Mode.Wifi, password = "abcdefgh").payload())
        assertEquals(" \n ", Draft(text = " \n ").payload())
        for (link in listOf(" ", "example.com", "https://", "https:///no-host", "ftp://example.org",
            "https://user:pass@example.org", "https://example.org:0", "https://256.1.2.3",
            "http://[1::2::3]", "https://a..b", "https://example.com/%", "https://example.com/\n")) {
            val draft = Draft(Mode.Link, link = link)
            assertEquals(Problem.Link, draft.validate(), link)
            assertNull(draft.payload())
        }
    }

    @Test fun wifiByteLimitsAndKeys() {
        val guest = Draft(Mode.Wifi, ssid = "Guest", password = "abcdefgh")
        for (ssid in listOf("a".repeat(32), "é".repeat(16), "🍕".repeat(8), ";".repeat(32))) {
            assertNotNull(guest.copy(ssid = ssid).payload())
            for (secured in listOf(true, false)) {
                val invalid = guest.copy(ssid = ssid + "x", secured = secured)
                assertEquals(Problem.NetworkName, invalid.validate())
                assertNull(invalid.payload())
            }
        }
        for (ssid in listOf("   ", "Cafe\u0000", "name\nhere")) {
            assertNull(guest.copy(ssid = ssid).payload())
        }
        for (key in listOf("1234567", "z".repeat(64), "a".repeat(65), "1234567\t", "🍕".repeat(4))) {
            assertEquals(Problem.Password, guest.copy(password = key).validate())
            assertNull(guest.copy(password = key).payload())
            assertEquals("WIFI:T:nopass;S:Guest;;", guest.copy(secured = false, password = key).payload())
        }
        for (key in listOf("12345678", " space !", "z".repeat(63), "Ab09".repeat(16))) {
            assertNotNull(guest.copy(password = key).payload())
        }
    }

    @Test fun capacity() {
        assertEquals(177, StandardQr.encode("x".repeat(2331)).size)
        assertFailsWith<DataTooLongException> { StandardQr.encode("x".repeat(2332)) }
        assertEquals(177, StandardQr.encode("9".repeat(5596)).size)
        assertFailsWith<DataTooLongException> { StandardQr.encode("9".repeat(5597)) }
        assertEquals(177, StandardQr.encode("🚀".repeat(582)).size)
        assertFailsWith<DataTooLongException> { StandardQr.encode("🚀".repeat(583)) }
    }

    @Test fun latestInputWinsAndErrorsRecover() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        try {
            val encoded = mutableListOf<String>()
            val model = DotkipModel(QrEncoder {
                encoded.add(it)
                if (it == "bad") error("test failure")
                StandardQr.encode(it)
            }, main)
            fun edit(text: String) = model.edit { Draft(text = text) }
            edit("first")
            advanceTimeBy(100)
            edit("second")
            advanceUntilIdle()
            assertEquals(listOf("second"), encoded)
            assertNotNull(model.state.value.preview)
            edit("bad")
            assertNull(model.state.value.preview)
            advanceUntilIdle()
            assertEquals(Problem.Encoding, model.state.value.problem)
            edit("x".repeat(2332))
            advanceUntilIdle()
            assertEquals(Problem.TooLong, model.state.value.problem)
            edit("ok")
            advanceUntilIdle()
            assertNotNull(model.state.value.preview)
            assertNull(model.state.value.problem)
            edit("")
            assertNull(model.state.value.preview)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun consecutiveWifiEditsPreserveBothFields() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        try {
            val encoded = mutableListOf<String>()
            val model = DotkipModel(QrEncoder { encoded.add(it); StandardQr.encode(it) }, main)
            model.edit { it.copy(mode = Mode.Wifi) }
            model.edit { it.copy(ssid = "Guest") }
            model.edit { it.copy(password = "hello1234") }
            advanceUntilIdle()
            assertEquals(listOf("WIFI:T:WPA;S:Guest;P:hello1234;;"), encoded)
            assertNotNull(model.state.value.preview)
            model.edit(Draft::cleared)
            assertTrue(model.state.value.draft.password.isEmpty())
            assertNull(model.state.value.preview)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun oneResultPerSession() {
        val model = DotkipModel()
        model.switch(true)
        val id = model.state.value.session
        model.finish(id, listOf("one","one","two"))
        model.finish(id, listOf("late"))
        assertEquals(listOf("one","two"), model.state.value.results)
        model.choose("two")
        assertEquals(listOf("two"), model.state.value.results)
        model.switch(true)
        model.finish(id, listOf("old"))
        assertTrue(model.state.value.results.isEmpty())
        model.finish(model.state.value.session, emptyList(), Problem.Permission)
        model.startImport()
        model.finish(model.state.value.session, emptyList())
        assertEquals(Problem.Permission, model.state.value.scanProblem)
        assertFalse(model.state.value.importing)
        model.startImport()
        model.finish(model.state.value.session, listOf("\u0000"))
        assertEquals(Problem.Binary, model.state.value.scanProblem)
        model.switch(false)
        assertNull(model.state.value.scanProblem)
    }
}
