/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ThaiRomanizerTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun woWaenFormsUaBeforeAFinalConsonant() {
        assertEquals("duang chai", romanizeThai("ดวงใจ"))
        assertEquals("puat chai", romanizeThai("ปวดใจ"))
        assertEquals("phuak rao", romanizeThai("พวกเรา"))
        assertEquals("kuan khuan suai chuai", romanizeThai("กวน ควร สวย ช่วย"))
        assertEquals("huang huang wan wang", romanizeThai("ห่วง หวง หวาน หวัง"))
    }

    @Test
    fun woWaenStillFormsOnsetsAndFinalGlides() {
        assertEquals("khwam rak", romanizeThai("ความรัก"))
        assertEquals("kwang khwan khwaen waen", romanizeThai("กวาง ควัน แขวน แหวน"))
        assertEquals("kwai wai", romanizeThai("ไกว ไหว"))
        assertEquals("ta lot pai", romanizeThai("ตลอดไป"))
        assertEquals("keo kaeo kao", romanizeThai("เกว แกว กาว"))
    }

    @Test
    fun completeVowelsLeaveTheNextOnset() {
        assertEquals("thua lok", romanizeThai("ทั่วโลก"))
        assertEquals("tua ton", romanizeThai("ตัวตน"))
        assertEquals("hua na", romanizeThai("หัวหน้า"))
        assertEquals("kham top", romanizeThai("คำตอบ"))
        assertEquals("rao song", romanizeThai("เราสอง"))
        assertEquals("khue khon", romanizeThai("คือคน"))
        assertEquals("phuean rak", romanizeThai("เพื่อนรัก"))
    }

    @Test
    fun requiredFinalsTakePrecedenceOverPossibleClusters() {
        assertEquals("nak rong", romanizeThai("นักร้อง"))
        assertEquals("thuk wan", romanizeThai("ทุกวัน"))
        assertEquals("kep rak", romanizeThai("เก็บรัก"))
        assertEquals("rak luang", romanizeThai("รักลวง"))
        assertEquals("rak ok", romanizeThai("รักออก"))
    }

    @Test
    fun oAngCanSupplyTheNextVowelOrPrecedeALeadingVowel() {
        assertEquals("ro khoi", romanizeThai("รอคอย"))
        assertEquals("kho rong", romanizeThai("ขอร้อง"))
        assertEquals("kho hai", romanizeThai("ขอให้"))
        assertEquals("ro thoe", romanizeThai("รอเธอ"))
        assertEquals("kot", romanizeThai("กอด"))
        assertEquals("khon uen", romanizeThai("คนอื่น"))
        assertEquals("mong ok", romanizeThai("มองออก"))
        assertEquals("mong yu", romanizeThai("มองอยู่"))
    }

    @Test
    fun yoYakCanEndAiOrBeginTheNextSyllable() {
        assertEquals("thai rak thai", romanizeThai("ไทยรักไทย"))
        assertEquals("pai yang", romanizeThai("ไปยัง"))
        assertEquals("mai yom", romanizeThai("ไม่ยอม"))
        assertEquals("mai yok", romanizeThai("ไม่ยก"))
    }

    @Test
    fun doubleRoHasAnImplicitNOnlyWithoutAPronouncedFinal() {
        assertEquals("khuan ro yu", romanizeThai("ควรรออยู่"))
        assertEquals("khuan rak khuan ru khuan ro khuan rong", romanizeThai("ควรรัก ควรรู้ ควรรอ ควรร้อง"))
        assertEquals("kam tham phak", romanizeThai("กรรม ธรรม พรรค"))
        assertEquals("kan krai", romanizeThai("กรรไกร"))
        assertEquals("san", romanizeThai("สรรค์"))
        assertEquals("kradan", romanizeThai("กระดาน"))
    }
}
