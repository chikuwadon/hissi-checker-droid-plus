package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.jupiter.api.Test

/** Preserve result actions, text selection and menu ordering across Kotlin migration. */
class ResultMenuContractTest {
    private fun activity(): String {
        return String(Files.readAllBytes(Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/ResultActivity.kt")),
            StandardCharsets.UTF_8)
    }

    @Test fun selectionIsEnabledBeforeTheLongPressGesture() {
        val code = activity()
        val layout = String(Files.readAllBytes(Paths.get(
            "src/main/res/layout/item_row.xml")),StandardCharsets.UTF_8)
        // Native selectable TextViews receive the gesture directly.
        assertFalse(code.contains("setOnItemLongClickListener"))
        assertFalse(code.contains("performLongClick"))
        assertFalse(code.contains("beginTextSelection"))
        for (id in arrayOf("item_title","item_subtitle","item_body")){
            assertTrue(layout.contains("android:id=\"@+id/"+id+"\" android:textIsSelectable=\"true\""))
        }
        assertEquals(3,layout.split("<com.chikuwadon.hissidroidplus.SelectableResultTextView").size-1)
        assertTrue(code.contains(
            "list.setOnItemClickListener { _, _, index, _ -> showEntryAfterRipple(index) }"))
        assertTrue(code.contains("val showActions = View.OnClickListener { showEntryAfterRipple(index) }"))
        assertTrue(code.contains("title.setOnClickListener(showActions)"))
        assertTrue(code.contains("subtitle.setOnClickListener(showActions)"))
        assertTrue(code.contains("body.setOnClickListener(showActions)"))
        assertTrue(code.contains("list.postOnAnimation {"))
        assertTrue(code.contains("if (!isFinishing && !isDestroyed && hasWindowFocus() && tappedTab == tab) showEntry(index)"))
    }

    @Test fun longPressHasComfortableDelayAndTapHandling() {
        assertEquals(700,SelectableResultTextView.selectionDelayMs(500))
        assertEquals(950,SelectableResultTextView.selectionDelayMs(800))
        val code = String(Files.readAllBytes(Paths.get(
                "src/main/java/com/chikuwadon/hissidroidplus/SelectableResultTextView.kt")),
                StandardCharsets.UTF_8)
        assertTrue(code.contains("MotionEvent.obtain(event)"))
        assertTrue(code.contains("cancel.action = MotionEvent.ACTION_CANCEL"))
        assertTrue(code.contains("performClick()"))
        assertTrue(code.contains("MotionEvent.ACTION_CANCEL"))
        assertTrue(code.contains("touchSlop"))
        assertTrue(code.contains("clearPending()"))
    }

    @Test fun selectionSurvivesRecycledRowsAndUnchangedData() {
        val code = activity()
        val selectable = String(Files.readAllBytes(Paths.get(
                "src/main/java/com/chikuwadon/hissidroidplus/SelectableResultTextView.kt")),
                StandardCharsets.UTF_8)
        assertTrue(code.contains("view.tag = identity"))
        assertTrue(code.contains("!TextUtils.equals(target.text, content)"))
        assertTrue(code.contains("refreshSelectionAfterRebind()"))
        assertTrue(selectable.contains("onAttachedToWindow()"))
        assertTrue(selectable.contains("onDetachedFromWindow()"))
        assertTrue(selectable.contains("generation != selectionRefreshGeneration"))
        assertTrue(selectable.contains("!isAttachedToWindow || touchActive"))
        assertTrue(selectable.contains("setTextIsSelectable(false)"))
        assertTrue(selectable.contains("setTextIsSelectable(true)"))
    }

    @Test fun resultMenuHasOnlyResultActionsInBothSites() {
        assertEquals(java.util.Arrays.asList(ResultMenuAction.ANALYSIS, ResultMenuAction.BROWSER,
            ResultMenuAction.COPY_URL, ResultMenuAction.COPY_ID, ResultMenuAction.COPY_THREADS,
            ResultMenuAction.COPY_POSTS), ResultMenuAction.forSite(true))
        assertEquals(java.util.Arrays.asList(ResultMenuAction.BROWSER, ResultMenuAction.COPY_URL,
            ResultMenuAction.COPY_ID, ResultMenuAction.COPY_THREADS, ResultMenuAction.COPY_POSTS),
            ResultMenuAction.forSite(false))
        for (action in ResultMenuAction.entries) {
            assertFalse(java.util.Arrays.asList("ホーム画面に戻る", "検索履歴", "タブ切替アニメーション", "閉じる")
                .contains(action.label))
        }
        val code =  activity()
        assertTrue(code.contains("ResultMenuAction.forSite(edge).filter { it != ResultMenuAction.ANALYSIS }"))
        assertTrue(code.contains("ThemedMenu.showOverflow(this, anchor, labels.toTypedArray())"))
        assertTrue(code.contains("val labels = actions.map { it.label }"))
        assertFalse(code.contains("ThemedMenu.showOverflowToggle(this, anchor"))
        assertFalse(code.contains("独自分析（選択中）"))
        assertTrue(code.contains("MaterialButtonToggleGroup(theme)"))
        assertTrue(code.contains("if (checked && id == buttons[1].id && live())"))
        assertTrue(code.contains("PostIndex.threadKey(it.key) to it.value"))
        assertTrue(code.contains("ResultMenuAction.BROWSER -> openExternalBrowser(resultUrl())"))
        assertTrue(code.contains("ResultMenuAction.COPY_URL -> copyResultUrl()"))
        assertTrue(code.contains("ResultMenuAction.COPY_ID -> copySearchedId()"))
        assertTrue(code.contains("ResultMenuAction.COPY_THREADS -> copyWrittenThreads()"))
        assertTrue(code.contains("ResultMenuAction.COPY_POSTS -> copyAllVisible()"))
        assertTrue(code.contains("Intent.FLAG_ACTIVITY_NEW_TASK or"))
        assertTrue(code.contains("if (MainNavigation.backToPrevious(this, MainNavigation.Destination.RESULT)) return"))
        assertTrue(code.contains("MainNavigation.exitFromResult(this)"))
    }
    @Test fun allThreadCopyActionsUseOriginalLinkFormatting() {
        val code = activity()
        assertTrue(code.contains("1 -> copy(PostFormatter.withThread(post), false)"))
        assertTrue(code.contains("4 -> copy(PostFormatter.withThread(post), true)"))
        assertTrue(code.contains("7 -> copy(PostFormatter.threadLink(post.link), false)"))
        assertTrue(code.contains("2 -> copy(PostFormatter.threadLink(entry.key), false)"))
        assertTrue(code.contains("3 -> copy(entry.value + \"\\n\" + PostFormatter.threadLink(entry.key), false)"))
        assertTrue(code.contains("4 -> copy(entry.value + \"\\n\" + PostFormatter.threadLink(entry.key), true)"))
        assertTrue(code.contains("builder.append(if (first) PostFormatter.withThread(post) else PostFormatter.full(post))"))
        assertTrue(code.contains("ResultMenuAction.COPY_URL -> copyResultUrl()"))
    }
}

