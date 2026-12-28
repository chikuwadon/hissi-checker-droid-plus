package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.pow

class AnalysisDev12Test {
    private fun source(name: String) = File("src/main/java/com/chikuwadon/hissidroidplus/$name.kt").readText()

    @Test fun sixFixedTabsKeepFullLabelsAndStableNavigation() {
        val dashboard = source("AnalysisDashboard")
        val layout = File("src/main/res/layout/analysis_category_tabs.xml").readText()
        assertEquals(listOf("概要","トピックス","投稿活動","文章","スレッド","リンク"), AnalysisDashboard.CATEGORIES)
        assertEquals(listOf(0,5,1,2,3,4), AnalysisDashboard.CATEGORY_ORDER)
        assertTrue(dashboard.contains("TabLayout.MODE_FIXED"))
        assertTrue(dashboard.contains("TabLayout.GRAVITY_FILL"))
        assertTrue(layout.contains("app:tabPaddingStart=\"0dp\""))
        assertTrue(layout.contains("app:tabPaddingEnd=\"0dp\""))
        assertTrue(dashboard.contains("setAutoSizeTextTypeUniformWithConfiguration"))
        assertTrue(dashboard.contains("setHorizontallyScrolling(false)"))
        assertTrue(dashboard.contains("setContentDescription(title)"))
        assertTrue(dashboard.contains("CATEGORY_ORDER.indexOf(selected)"))
        assertTrue(dashboard.contains("tabs.getTabAt(CATEGORY_ORDER.indexOf(previous))"))
    }

    @Test fun timelineConnectsRowsWithoutChangingNodeColorsOrGroups() {
        val content = source("AnalysisContent")
        val node = source("AnalysisInfographic").substringAfter("Kind.NODE -> {")
        assertTrue(content.contains("paged(session.withIndex().toList(),12,gap=0)"))
        assertTrue(content.contains("LinearLayout.LayoutParams(dp(24),-1)"))
        assertTrue(node.contains("val from=if(values[0]>0) 0f else y"))
        assertTrue(node.contains("val to=if(values[1]>0) h else y"))
        assertTrue(node.contains("p.color=muted;p.strokeWidth=dp(2)"))
        assertTrue(node.contains("c.drawLine(cx,from,cx,to,p)"))
        assertTrue(node.contains("p.color=values[2].toInt()"))
    }

    @Test fun sharedTilePutsIconAndLabelInSameHorizontalRow() {
        val content=source("AnalysisContent")
        val tile=content.substringAfter("private fun tile(").substringBefore("private fun LinearLayout.tileRow")
        assertTrue(tile.contains("orientation = LinearLayout.HORIZONTAL"))
        assertTrue(tile.contains("gravity = Gravity.CENTER_VERTICAL"))
        assertTrue(tile.contains("marginEnd=dp(4)"))
        assertTrue(tile.contains("LinearLayout.LayoutParams(0,-2,1f)"))
        assertTrue(tile.contains("background = tinted(color)"))
        assertTrue(tile.contains("setPadding(dp(12),dp(12),dp(12),dp(12))"))
        assertTrue(content.contains("tile(topic.label, topic.value, color, topic.icon, topic.description)"))
    }

    @Test fun timelineConnectorHasAtLeastThreeToOneContrastOnTintedCards() {
        fun colors(folder:String):Map<String,List<Double>> = Regex("<color name=\"([^\"]+)\">#([0-9A-Fa-f]{6})</color>")
            .findAll(File("src/main/res/$folder/colors.xml").readText()).associate { match ->
                match.groupValues[1] to match.groupValues[2].chunked(2).map { it.toInt(16)/255.0 }
            }
        fun luminance(rgb:List<Double>) = rgb.zip(listOf(.2126,.7152,.0722)).sumOf { (c,w) ->
            w * if(c<=.04045) c/12.92 else ((c+.055)/1.055).pow(2.4)
        }
        val day=colors("values"); val night=colors("values-night")
        for ((palette,panel) in listOf(day to day.getValue("panel"),night to night.getValue("panel"),night to day.getValue("amoled_panel"))) {
            val tint=panel.zip(palette.getValue("accent")).map { (a,b)->a*.87+b*.13 }
            val a=luminance(tint);val b=luminance(palette.getValue("text_secondary"))
            val ratio=(maxOf(a,b)+.05)/(minOf(a,b)+.05)
            assertTrue(ratio>=3.0,"connector contrast $ratio")
        }
    }
}
