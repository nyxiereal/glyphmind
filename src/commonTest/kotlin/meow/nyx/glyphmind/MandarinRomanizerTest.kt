// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MandarinRomanizerTest {
    @BeforeTest
    fun installDictionaries() = prepareTestDictionaries()

    @Test
    fun romanizesChineseLyricsWithBundledDictionary() =
        runTest {
            val line = "音乐，重庆！Hello世界"
            assertEquals(
                "yīn yuè，chóng qìng！Hello shì jiè",
                testRomanizer.romanize(line, line, setOf("Chinese"), false),
            )
            assertNull(testRomanizer.romanize(line, line, emptySet(), false))
        }

    @Test
    fun romanizesChineseWordsWithoutChangingTimestamps() =
        runTest {
            val words = listOf(WordTimestamp("你好", 1.0, 2.0), WordTimestamp("世界", 2.0, 3.0))
            val result =
                assertNotNull(
                    testRomanizer.romanizeWords("你好世界", "你好世界", words, setOf("Chinese"), false),
                )

            assertEquals("nǐ hǎo shì jiè", result.first)
            assertEquals(listOf(words[0].copy(text = "nǐ hǎo"), words[1].copy(text = "shì jiè")), result.second)
        }

    @Test
    fun usesTheSamePhraseReadingsInBothScripts() {
        val pairs =
            listOf(
                "长大 长夜 漫长 天长地久" to "長大 長夜 漫長 天長地久",
                "乐队 乐团 乐谱 快乐" to "樂隊 樂團 樂譜 快樂",
                "还好 还钱 还给 归还" to "還好 還錢 還給 歸還",
                "以为 成为 为了 重复 重现 重温" to "以為 成為 為了 重複 重現 重溫",
                "一个人 不一样 淹没" to "一個人 不一樣 淹沒",
                "睡觉 觉得 记得 听得见" to "睡覺 覺得 記得 聽得見",
            )
        pairs.forEach { (simplified, traditional) ->
            assertEquals(testRomanizer.romanizeMandarin(simplified), testRomanizer.romanizeMandarin(traditional), traditional)
        }
    }

    @Test
    fun distinguishesParticlesFromVerbsAndNouns() {
        val corpus =
            listOf(
                "拿著 忍著 照著 閃著 追著" to "ná zhe rěn zhe zhào zhe shǎn zhe zhuī zhe",
                "期待著 沉默著 流浪著 下著雨" to "qī dài zhe chén mò zhe liú làng zhe xià zhe yǔ",
                "醒著 隔著 哼著 數著 圍著" to "xǐng zhe gé zhe hēng zhe shǔ zhe wéi zhe",
                "執著" to "zhí zhuó",
                "顯著 原著 土著 名著" to "xiǎn zhù yuán zhù tǔ zhù míng zhù",
                "唱著歌 看著你 愛著他" to "chàng zhe gē kàn zhe nǐ ài zhe tā",
                "牵着手 牽著手 流着眼泪" to "qiān zhe shǒu qiān zhe shǒu liú zhe yǎn lèi",
                "着手 著眼 著作 著名 名著" to "zhuó shǒu zhuó yǎn zhù zuò zhù míng míng zhù",
                "睡著 睡不着 睡得著 找不著" to "shuì zháo shuì bù zháo shuì de zháo zhǎo bù zháo",
                "睡不著覺 睡得着觉 感覺" to "shuì bù zháo jiào shuì de zháo jiào gǎn jué",
                "你唱得好 我得走了 我得到" to "nǐ chàng de hǎo wǒ děi zǒu le wǒ dé dào",
                "愛得太深 變得陌生 看得見" to "ài de tài shēn biàn de mò shēng kàn de jiàn",
                "我得病 得知 不得不 得，走" to "wǒ dé bìng dé zhī bù dé bù dé，zǒu",
                "長髮 长路 长裙 有多長 成長" to "cháng fà cháng lù cháng qún yǒu duō cháng chéng zhǎng",
                "重来 重來 重回 重要" to "chóng lái chóng lái chóng huí zhòng yào",
            )
        corpus.forEach { (input, expected) -> assertEquals(expected, testRomanizer.romanizeMandarin(input), input) }
    }

    @Test
    fun preservesPinyinReadingsWithTraditionalPhraseAndUnicodeCorrections() {
        // PinyinHelper fixtures with corrected traditional readings and intact foreign text.
        val corpus =
            listOf(
                "" to "",
                "   " to "",
                "你好世界" to "nǐ hǎo shì jiè",
                "我们一起唱歌" to "wǒ men yì qǐ chàng gē",
                "君" to "jūn",
                "女儿 绿水 略微" to "nǚ ér lǜ shuǐ lüè wēi",
                "音乐 快乐 乐队" to "yīn yuè kuài lè yuè duì",
                "重庆 重复 重要" to "chóng qìng chóng fù zhòng yào",
                "银行 行走 行长" to "yín háng xíng zǒu xíng zhǎng",
                "长大 长江 长发" to "zhǎng dà cháng jiāng cháng fà",
                "着急 看着 睡着" to "zháo jí kàn zhe shuì zháo",
                "还好 还钱" to "hái hǎo huán qián",
                "朝阳 朝代" to "cháo yáng cháo dài",
                "单独 单于 单田芳" to "dān dú chán yú dān tián fāng",
                "薄荷 薄弱" to "bò he bó ruò",
                "便宜 方便" to "pián yí fāng biàn",
                "一不小心 不对 不是" to "yí bù xiǎo xīn bú duì bú shì",
                "什么 我的 朋友" to "shén me wǒ de péng yǒu",
                "地上 土地 地方" to "dì shàng tǔ dì dì fāng",
                "中国人你好" to "zhōng guó rén nǐ hǎo",
                "中华人民共和国" to "zhōng huá rén mín gòng hé guó",
                "你好，世界！再见。" to "nǐ hǎo，shì jiè！zài jiàn。",
                "Hello世界123!你好,world." to "Hello shì jiè 123!nǐ hǎo,world.",
                "hello-world don't C++ foo_bar" to "hello - world don't C + + foo _ bar",
                "你好（世界）《音乐》；再见：好？" to "nǐ hǎo （ shì jiè ） 《 yīn yuè 》 ； zài jiàn ： hǎo？",
                "繁體中文 臺灣 重慶 銀行 音樂" to "fán tǐ zhōng wén tái wān chóng qìng yín háng yīn yuè",
                "乾坤 乾燥 頭髮 發現" to "qián kūn gān zào tóu fà fā xiàn",
                "㐀〇鿿\ud840\udc00\ud83d\ude00" to "qiū líng 鿿 \ud840\udc00\ud83d\ude00",
                "かなカナ 한글 café Привет" to "かなカナ 한글 café Привет",
                "中文\u0009歌词" to "zhōng wén gē cí",
                " A  B " to "A B",
                "你好 世界" to "nǐ hǎo   shì jiè",
                "嗯 呣 哟 唉 哪吒" to "ń ḿ yō āi né zhā",
                "曾经 曾国藩 解放 解缙" to "céng jīng céng guó fān jiě fàng jiě jìn",
                "不一样 一个人 看一看" to "bù yí yàng yí gè rén kàn yī kàn",
                "得到了 跑得快 必须得" to "dé dào le pǎo de kuài bì xū děi",
                "大夫 丈夫 头发 似的" to "dài fū zhàng fū tóu fà shì de",
            )
        corpus.forEach { (input, expected) -> assertEquals(expected, testRomanizer.romanizeMandarin(input), input) }
    }
}
