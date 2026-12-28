package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EdgeAnalysisPresentationTest {
    @Test fun multipleCardsAndNewHeadingLevelsPreserveUnknownSections() {
        val result = EdgeAnalysis.parse("""<div id="wt"><div class="d-box"><h5>新分類</h5><div>A:60% / B:40%</div></div><div class="d-box"><h6>追加分析</h6><div>未知の説明</div></div></div>""")
        assertEquals(listOf("新分類", "追加分析"), result.sections.map { it.title })
        assertTrue(result.sections[1].body.contains("未知の説明"))
    }

    @Test fun completeSiteDistributionKeepsEachLabelAndZeroWithoutDuplicateRows() {
        val section = EdgeAnalysis.parse("""
            <div id="wt"><div class="d-box"><h3>投稿分類</h3>
            <div><span>感想:<b>40%</b></span> / <span>批判:<b>25%</b></span> /
            <span>その他:<b>35%</b></span> / <span>新項目:<b>0%</b></span></div>
            </div></div>
        """.trimIndent()).sections.single()
        val distribution = EdgeAnalysisPresentation.items(section.body).single()
            as EdgeAnalysisPresentation.Distribution
        assertEquals(listOf("感想", "批判", "その他", "新項目"), distribution.metrics.map { it.label })
        assertEquals(listOf(40, 25, 35, 0), distribution.metrics.map { it.percent })
    }

    @Test fun incompleteOrInvalidDistributionsAreNotNormalized() {
        for (body in listOf("A:42% / B:11%", "A:101% / B:0%", "A:100%")) {
            val items = EdgeAnalysisPresentation.items(body)
            assertTrue(items.all { it is EdgeAnalysisPresentation.Metric })
            assertEquals(body.count { it == '%' }, items.size)
        }
    }

    @Test fun manyUnknownMetricsPreserveOrderAndZeroValues() {
        val labels = (1..10).map { "新項目$it" }
        val body = labels.mapIndexed { i, label -> "$label:${if (i == 0) 100 else 0}%" }.joinToString(" / ")
        val distribution = EdgeAnalysisPresentation.items(body).single() as EdgeAnalysisPresentation.Distribution
        assertEquals(labels, distribution.metrics.map { it.label })
        assertEquals(listOf(360f) + List(9) { 0f }, EdgeAnalysisPresentation.distributionSweeps(distribution.metrics))
        assertTrue(DistributionPalette.slots(labels).all { it in 0..6 })
    }

    @Test fun roundedAndDecimalDistributionsKeepReportedValues() {
        for (body in listOf("A:33% / B:33% / C:33%", "A:50.5％ / B:49.5%", "A:51% / B:50%")) {
            val distribution = EdgeAnalysisPresentation.items(body).single() as EdgeAnalysisPresentation.Distribution
            assertEquals(360f, EdgeAnalysisPresentation.distributionSweeps(distribution.metrics).sum(), .001f)
            assertEquals(body.count { it == '%' || it == '％' }, distribution.metrics.size)
        }
    }

    @Test fun narrativeAndGradeSeparateIndependentDistributions() {
        val items = EdgeAnalysisPresentation.items(
            "A:60% / B:40%\n追加説明です\nC:0% / D:100%\n文章力: B\n未知の補足"
        )
        assertEquals(5, items.size)
        assertTrue(items[0] is EdgeAnalysisPresentation.Distribution)
        assertEquals(EdgeAnalysisPresentation.Narrative("追加説明です"), items[1])
        assertTrue(items[2] is EdgeAnalysisPresentation.Distribution)
        assertEquals(EdgeAnalysisPresentation.Metric("文章力", "B"), items[3])
        assertEquals(EdgeAnalysisPresentation.Narrative("未知の補足"), items[4])
    }

    @Test fun unrecognizedRankingAndTextRemainVisible() {
        val items = EdgeAnalysisPresentation.items("文章力: C / 総合順位: 1 / 757 (上位0.1%)")
        assertEquals(EdgeAnalysisPresentation.Metric("文章力", "C"), items[0])
        assertEquals(EdgeAnalysisPresentation.Narrative("総合順位: 1 / 757 (上位0.1%)"), items[1])
    }
    @Test fun rankingBarUsesOnlyValidReportedTopPercent() {
        assertEquals(3.2f, EdgeAnalysisPresentation.topPercent("上位3.2%"))
        assertEquals(0f, EdgeAnalysisPresentation.topPercent("上位 0％"))
        assertNull(EdgeAnalysisPresentation.topPercent("上位101%"))
        assertNull(EdgeAnalysisPresentation.topPercent("集計中"))
    }

    @Test fun splitOnlyTrailingTrendAfterGradesAndKeepUnknownHeadings() {
        val items = EdgeAnalysisPresentation.items("文章力: B / 雑談:68% / その他:32%")
        assertTrue(EdgeAnalysisPresentation.splitTrend("投稿診断", items))
        assertFalse(EdgeAnalysisPresentation.splitTrend("新しい分類", items))
        assertFalse(EdgeAnalysisPresentation.splitTrend("投稿診断", items.reversed()))
    }

    @Test fun onlyEmptyPickupUsesShortLayout() {
        assertTrue(EdgeAnalysisPresentation.compactPickup("投稿ピックアップ", "今回は選出なし"))
        assertFalse(EdgeAnalysisPresentation.compactPickup("投稿ピックアップ", "今回は選出なし 追加情報"))
    }

    @Test fun meaningSurvivesReorderingAndNewLabels() {
        assertEquals(listOf(2, 3, 0, 1), DistributionPalette.slots(listOf("否定的", "追加", "好意的", "中立的")))
        assertEquals(listOf(0, 1, 2, 3), DistributionPalette.slots(listOf("有益", "雑談", "攻撃", "中身なし")))
    }

    @Test fun separatorsKeepTinySlicesAndSingleCategoryIntact() {
        assertEquals(0f, DistributionPalette.gap(360f))
        assertEquals(0f, DistributionPalette.gap(0f))
        assertTrue(DistributionPalette.gap(3.6f) in 0.1f..1.3f)
    }

    @Test fun pullRequiresFullThresholdAfterTouchSlop() {
        assertEquals(0f, PullDistance.fraction(-12f, 8, 1f))
        assertEquals(.5f, PullDistance.fraction(96f, 8, 2f))
        assertEquals(1f, PullDistance.fraction(184f, 8, 2f))
        assertEquals(1f, PullDistance.fraction(500f, 8, 2f))
    }
}
