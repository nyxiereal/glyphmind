// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class HangulRomanizerTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun romanizesReportedKoreanLyrics() {
        assertEquals("gachi georeulkka", romanizeHangul("같이 걸을까"))
        assertEquals("sillaui dalbam", romanizeHangul("신라의 달밤"))
        assertEquals("ganggangsullae", romanizeHangul("강강술래"))
    }

    // Examples from https://www.korean.go.kr/front_eng/roman/roman_01.do.
    @Test
    fun followsOfficialLiaisonAndLiquidExamples() {
        for ((input, expected) in listOf(
            "백암" to "baegam",
            "설악" to "seorak",
            "구리" to "guri",
            "칠곡" to "chilgok",
            "임실" to "imsil",
            "울릉" to "ulleung",
            "대관령" to "daegwallyeong",
        )) {
            assertEquals(expected, romanizeHangul(input), input)
        }
    }

    @Test
    fun followsOfficialConsonantAssimilationExamples() {
        for ((input, expected) in listOf(
            "백마" to "baengma",
            "신문로" to "sinmunno",
            "종로" to "jongno",
            "왕십리" to "wangsimni",
            "별내" to "byeollae",
            "신라" to "silla",
            "독립문" to "dongnimmun",
            "속리산" to "songnisan",
        )) {
            assertEquals(expected, romanizeHangul(input), input)
        }
    }

    @Test
    fun followsOfficialPalatalizationAndAspirationExamples() {
        for ((input, expected) in listOf(
            "해돋이" to "haedoji",
            "같이" to "gachi",
            "굳히다" to "guchida",
            "좋고" to "joko",
            "잡혀" to "japyeo",
            "놓다" to "nota",
            "낳지" to "nachi",
            "묵호" to "mukho",
            "집현전" to "jiphyeonjeon",
        )) {
            assertEquals(expected, romanizeHangul(input), input)
        }
    }

    @Test
    fun insertsNasalsAtCompoundBoundariesBeforeAssimilation() {
        assertEquals("baramibureo byeoribultaneun", romanizeHangul("바람이불어 별이불타는"))
        assertEquals("hwihwangchallan daehollan nollan", romanizeHangul("휘황찬란 대혼란 논란"))
        assertEquals("gukgagwollyeok gonggwonnyeok", romanizeHangul("국가권력 공권력"))
        assertEquals("hangnyeoul allyak", romanizeHangul("학여울 알약"))
        assertEquals("kkonnipi sollip hannyeoreum somnibul", romanizeHangul("꽃잎이 솔잎 한여름 솜이불"))
        assertEquals("kkochi manyak jeoryak han yeoreum", romanizeHangul("꽃이 만약 절약 한 여름"))
    }

    // Standard Pronunciation Rules, articles 10 to 12 and 20.
    @Test
    fun distinguishesNasalSuffixesFromLiquidAssimilation() {
        assertEquals("hoengdanno saengsannyang uigyeonnan", romanizeHangul("횡단로 생산량 의견란"))
        assertEquals("nallo jeonginallo sillyeok", romanizeHangul("난로 전기난로 실력"))
    }

    @Test
    fun aspiratesInflectedHiSuffixesAndPreservesTheFirstConsonantOfClusters() {
        assertEquals("japida japin japil japyeosseo", romanizeHangul("잡히다 잡힌 잡힐 잡혔어"))
        assertEquals("meokida balkida neolpida anchida kkochida", romanizeHangul("먹히다 밝히다 넓히다 앉히다 꽂히다"))
        assertEquals("japhwa jiphyeonjeon jap-hyeo", romanizeHangul("잡화 집현전 잡-혀"))
        assertEquals("japyeo", romanizeHangul("잡혀"))
    }

    @Test
    fun pronouncesYeoAfterAffricatesIncludingNewlyPalatalizedOnes() {
        assertEquals("ijeo micheo icheo mucheo", romanizeHangul("잊어 미쳐 잊혀 묻혀"))
        assertEquals("gajeo jjeo eo", romanizeHangul("가져 쪄 어"))
    }

    @Test
    fun resolvesClustersBeforeConsonantsInVerbStems() {
        assertEquals("ilgo malge balgi", romanizeHangul("읽고 맑게 밝기"))
        assertEquals("ikda dakgogi heukgil", romanizeHangul("읽다 닭고기 흙길"))
        assertEquals("bapgo bamneun balba balpyeo neolgo", romanizeHangul("밟고 밟는 밟아 밟혀 넓고"))
    }

    @Test
    fun keepsRrSpellingInsteadOfAddingPronunciationTensification() {
        assertEquals("apgujeong nakdonggang saetbyeol", romanizeHangul("압구정 낙동강 샛별"))
        assertEquals("ui kka tta ppa ssa jja", romanizeHangul("의 까 따 빠 싸 짜"))
    }

    @Test
    fun dropsFinalHBeforeSWithoutAddingPronunciationTensification() {
        assertEquals("daso naso joseumnida", romanizeHangul("닿소 낳소 좋습니다"))
    }

    @Test
    fun simplifiesFinalClustersAndSplitsThemForLiaison() {
        assertEquals("gap bak kkot anda ikda eopda", romanizeHangul("값 밖 꽃 앉다 읽다 없다"))
        assertEquals("ilgeo anja gapsi mana sireo", romanizeHangul("읽어 앉아 값이 많아 싫어"))
    }

    @Test
    fun composesModernConjoiningJamo() {
        assertEquals("arirang", romanizeHangul("\u110b\u1161\u1105\u1175\u1105\u1161\u11bc"))
        assertEquals("saranghae", romanizeHangul("\u1109\u1161\u1105\u1161\u11bc\u1112\u1162"))
        assertEquals("gachi", romanizeHangul("\u1100\u1161\u11c0\u110b\u1175"))
        assertEquals("gak seorak", romanizeHangul("가\u11a8 서\u11af악"))
    }

    @Test
    fun preservesOtherScriptsPunctuationAndUnsupportedJamo() {
        val foreign = "Café e\u0301 中文 カナ Привет 😀"
        val jamo = "ᄀ ᅡ ᆨ ㄱㅏㄴ \u1113\u1161 \u1100\u1176 \u11c3"
        assertEquals("$foreign, saranghae! $jamo", romanizeHangul("$foreign, 사랑해! $jamo"))
        assertEquals("seol-ak sin ra gachi\ndal bam!", romanizeHangul("설-악 신 라 같이\n달 밤!"))
        assertEquals("", romanizeHangul(""))
        assertEquals(" \n\t", romanizeHangul(" \n\t"))
    }
}
