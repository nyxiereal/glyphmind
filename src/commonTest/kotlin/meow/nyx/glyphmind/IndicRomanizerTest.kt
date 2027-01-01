/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class IndicRomanizerTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun hindiDropsInternalSchwasWithoutRemovingAdjacentVowels() {
        assertEquals("behtar bechnaa belnaa", romanizeIndic("बेहतर बेचना बेलना", punjabi = false))
        assertEquals("bevafaa bepanaah beqaraar indradhanush", romanizeIndic("बेवफ़ा बेपनाह बेक़रार इंद्रधनुष", punjabi = false))
        assertEquals("apnaa sapnaa bachpan", romanizeIndic("अपना सपना बचपन", punjabi = false))
        assertEquals("samajhnaa saphaltaa", romanizeIndic("समझना सफलता", punjabi = false))
        assertEquals("larkii larkii", romanizeIndic("लड़की लड़की", punjabi = false))
        assertEquals("kamal kamlaa, ka!", romanizeIndic("कमल कमला, क!", punjabi = false))
    }

    @Test
    fun hindiKeepsVowelsAroundConjunctsAndBeforeIndependentVowels() {
        assertEquals("namaste zindagii barhaii", romanizeIndic("नमस्ते ज़िंदगी बढ़ई", punjabi = false))
        assertEquals("priya chaay satya mitra dard", romanizeIndic("प्रिय चाय सत्य मित्र दर्द", punjabi = false))
        assertEquals("apnaa।maataram apnaa", romanizeIndic("अपना।मातरम् अपना", punjabi = false))
    }

    @Test
    fun hindiReadsGyaAcrossJoinersAndPreservesOtherConjuncts() {
        assertEquals("gyaan vigyaan agya", romanizeIndic("ज्ञान विज्ञान अज्ञ", punjabi = false))
        assertEquals("gyaan gyaan", romanizeIndic("ज्\u200dञान ज्\u200cञान", punjabi = false))
        assertEquals("jvar janm", romanizeIndic("ज्वर जन्म", punjabi = false))
    }

    @Test
    fun nasalMarksAssimilateToLabialsWithinTheWord() {
        assertEquals("ambar sambhav rang maan main", romanizeIndic("अंबर संभव रंग माँ मैं", punjabi = false))
        assertEquals("amb ammaa pind main", romanizeIndic("ਅੰਬ ਅੰਮਾ ਪਿੰਡ ਮੈਂ", punjabi = true))
        assertEquals("saanp haan bhii", romanizeIndic("साँप हाँ भी", punjabi = false))
    }

    @Test
    fun punjabiSchwaDeletionRespectsAddakAndWrittenVowels() {
        assertEquals("zindagii bandagii janglii ranglaa", romanizeIndic("ਜ਼ਿੰਦਗੀ ਬੰਦਗੀ ਜੰਗਲੀ ਰੰਗਲਾ", punjabi = true))
        assertEquals("karnaa kardaa", romanizeIndic("ਕਰਨਾ ਕਰਦਾ", punjabi = true))
        assertEquals("sajjan sajjnaa muhabbat", romanizeIndic("ਸੱਜਣ ਸੱਜਣਾ ਮੁਹੱਬਤ", punjabi = true))
        assertEquals("pataa pattaa", romanizeIndic("ਪਤਾ ਪੱਤਾ", punjabi = true))
    }
}
