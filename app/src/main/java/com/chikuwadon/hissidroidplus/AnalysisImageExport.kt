package com.chikuwadon.hissidroidplus

import androidx.core.graphics.createBitmap

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.min

/** Dedicated provider: never expose any other application cache directory. */
class AnalysisImageProvider : FileProvider()

/** One bitmap at a time, UI-thread drawing and background PNG encoding. */
internal class AnalysisImageExport(private val activity: CheckerActivity) {
    private val executor = Executors.newSingleThreadExecutor()
    private val cache = File(activity.cacheDir, "analysis-images")
    private var busy = false
    private var closed = false
    private var pending: List<File> = emptyList()
    private val directory = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val files = pending
        pending = emptyList()
        if (tree == null || files.isEmpty() || closed) {
            files.forEach { it.delete() }
            busy = false
        } else save(tree, files)
    }

    companion object {
        internal fun pageHeight(width: Int, byteLimit: Long): Int =
            if (width <= 0 || byteLimit < width.toLong() * 4) 0
            else min(4096L, byteLimit / (width.toLong() * 4)).toInt()
    }

    fun close() {
        closed = true
        executor.shutdown()
        pending.forEach { it.delete() }
        pending = emptyList()
    }

    fun start(view: View, valid: () -> Boolean = { true }, sensitive: Boolean = false) {
        if (busy || closed || !valid()) return
        val width = view.width
        val height = view.height
        val runtime = Runtime.getRuntime()
        val remaining = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
        val step = pageHeight(width, min(24L * 1024 * 1024, remaining / 4))
        if (step <= 0 || height <= 0) {
            message("画像を生成できません。画面の表示や空きメモリを確認してください")
            return
        }
        val pages = ((height.toLong() + step - 1) / step).toInt()
        val notice = (if (sensitive) "画像には表示中の識別情報が含まれる場合があります。共有先に注意してください。\n" else "") +
            "PNG画像を ${pages}枚生成します。保存先または共有先を選択できます。"
        MaterialAlertDialogBuilder(Expressive.themed(activity)).setTitle("分析画像の出力").setMessage(notice)
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("生成") { _, _ ->
                if (!busy && !closed && valid() && view.width == width && view.height == height)
                    generate(view, width, height, step, valid)
            }.show()
    }

    private fun generate(view: View, width: Int, height: Int, step: Int, valid: () -> Boolean) {
        busy = true
        val files = ArrayList<File>()
        val runId = UUID.randomUUID().toString()
        var cancelled = false
        var y = 0
        val progress = MaterialAlertDialogBuilder(Expressive.themed(activity)).setTitle("画像を生成中")
            .setMessage("しばらくお待ちください")
            .setNegativeButton("中止") { _, _ -> cancelled = true }
            .setCancelable(false).create()
        progress.show()
        fun fail(reason: String?) {
            files.forEach { it.delete() }
            busy = false
            if (!closed) {
                progress.dismiss()
                if (reason != null) message(reason)
            }
        }
        fun next() {
            if (closed || cancelled || !valid() || view.width != width || view.height != height) {
                fail(null)
                return
            }
            if (y >= height) {
                progress.dismiss()
                choose(files.toList())
                return
            }
            val rows = min(step, height - y)
            var allocated: Bitmap? = null
            val bitmap = try {
                createBitmap(width, rows, Bitmap.Config.ARGB_8888).also {
                    allocated = it
                    val canvas = Canvas(it)
                    canvas.drawColor(ThemeColors.color(activity, R.color.surface))
                    canvas.translate(0f, -y.toFloat())
                    view.draw(canvas)
                }
            } catch (_: OutOfMemoryError) {
                allocated?.recycle()
                fail("空きメモリが不足しています")
                return
            } catch (_: Exception) {
                allocated?.recycle()
                fail("画像を描画できませんでした")
                return
            }
            val file = File(cache, "analysis-$runId-${files.size + 1}.png")
            files.add(file)
            executor.execute {
                val ok = try {
                    cache.mkdirs()
                    if (y == 0) {
                        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                        cache.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
                    }
                    val stored = cache.listFiles()?.sumOf { it.length() } ?: 0L
                    if (stored >= 128L * 1024 * 1024) false else
                        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } &&
                            stored + file.length() <= 128L * 1024 * 1024
                } catch (_: Exception) {
                    false
                } catch (_: OutOfMemoryError) {
                    false
                } finally {
                    bitmap.recycle()
                }
                activity.runOnUiThread {
                    if (!ok) fail("PNG画像を保存できませんでした")
                    else {
                        y += rows
                        next()
                    }
                }
            }
        }
        next()
    }

    private fun choose(files: List<File>) {
        MaterialAlertDialogBuilder(Expressive.themed(activity)).setTitle("分析画像 ${files.size}枚")
            .setItems(arrayOf("保存先を選択", "共有")) { _, which ->
                if (which == 0) {
                    pending = files
                    try {
                        directory.launch(null)
                    } catch (_: Exception) {
                        pending = emptyList()
                        files.forEach { it.delete() }
                        busy = false
                        message("保存先を開けませんでした")
                    }
                } else share(files)
            }
            .setNegativeButton("キャンセル") { _, _ -> files.forEach { it.delete() }; busy = false }
            .setOnCancelListener { files.forEach { it.delete() }; busy = false }
            .show()
    }

    private fun share(files: List<File>) {
        try {
            val uris = ArrayList(files.map {
                FileProvider.getUriForFile(activity, activity.packageName + ".analysis-images", it)
            })
            val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/png"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(activity.contentResolver, "PNG", uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
                if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
                else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            activity.startActivity(Intent.createChooser(intent, "分析画像を共有"))
        } catch (_: Exception) {
            files.forEach { it.delete() }
            message("画像を共有できませんでした")
        } finally {
            busy = false
        }
    }

    private fun save(tree: Uri, files: List<File>) {
        executor.execute {
            val resolver = activity.contentResolver
            val created = ArrayList<Uri>()
            var success = false
            try {
                val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                for (file in files) {
                    val uri = DocumentsContract.createDocument(resolver, folder, "image/png", file.name)
                        ?: error("createDocument")
                    created.add(uri)
                    resolver.openOutputStream(uri, "w")?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    } ?: error("openOutputStream")
                }
                success = true
            } catch (_: Exception) {
                created.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            } finally {
                files.forEach { it.delete() }
            }
            activity.runOnUiThread {
                busy = false
                if (!closed) message(if (success) "画像を ${files.size}枚保存しました" else "画像の保存に失敗しました")
            }
        }
    }

    private fun message(value: String) {
        Toast.makeText(activity, value, Toast.LENGTH_SHORT).show()
    }
}
