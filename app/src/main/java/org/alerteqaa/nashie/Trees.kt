package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * The five trees the Quran names, one for each juz kept: an olive, a fig, a pomegranate, a palm and a vine, and again, in the
 * order of the garden and the site. Drawn flat, lit from the left as the figures are (assets/trees.json, for a height of a
 * hundred, their foot at nothing). Only a whole juz bears fruit; the one still growing is smaller, by how much of it is held.
 */
internal val KINDS = listOf("olive", "fig", "pomegranate", "palm", "vine")
internal class Trees(private val whole: List<Drawing>, private val bare: List<Drawing>) { fun of(i: Int, full: Boolean): Drawing = (if (full) whole else bare)[i % KINDS.size] }
private fun treesFrom(context: Context): Trees? { val whole = KINDS.mapNotNull { Arts.of(context, "tree-$it") }; val bare = KINDS.mapNotNull { Arts.of(context, "tree-$it-bare") }; return if (whole.size == KINDS.size && bare.size == KINDS.size) Trees(whole, bare) else null }
private fun treesReady(): Trees? { val whole = KINDS.mapNotNull { Arts.ready("tree-$it") }; val bare = KINDS.mapNotNull { Arts.ready("tree-$it-bare") }; return if (whole.size == KINDS.size && bare.size == KINDS.size) Trees(whole, bare) else null }
/** Read off the main thread: null until then. */
@Composable internal fun rememberTrees(): Trees? {
    val context = LocalContext.current
    val trees by produceState(treesReady()) { if (value == null) value = withContext(Dispatchers.Default) { treesFrom(context) } }
    return trees
}
/** How large a tree is against a whole one: the growing one from a third up. */
internal fun treeSize(part: Float): Float = if (part >= 1f) 1f else 0.34f + 0.62f * part.coerceIn(0f, 1f)
private val TreeShade = Brand.blueDeep.copy(alpha = 0.16f)
/** One tree with its foot at [at]; [high]: how high a whole one is, in pixels. */
private fun DrawScope.tree(trees: Trees, i: Int, part: Float, at: Offset, high: Float) {
    val k = high / 100f * treeSize(part); if (k <= 0f) return
    drawOval(TreeShade, Offset(at.x + 3 * k - 26 * k, at.y - 6 * k), Size(52 * k, 12 * k))
    withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero) }) { curves(trees.of(i, part >= 1f)) }
}
/** A tree that stands on a hill, its foot at [x] and [y]: it rises by itself. */
@Composable internal fun BoxScope.Tree(trees: Trees, i: Int, part: Float, tall: Dp, x: Dp, y: Dp, rise: () -> Float) {
    val k = tall * (treeSize(part) / 100f)
    Canvas(at(x - k * 48f, y - k * 108f).size(k * 96f, k * 116f).risen(rise, 14.dp)) { tree(trees, i, part, Offset(size.width / 2, k.toPx() * 108f), tall.toPx()) }
}
/** «أربع أشجار، لكلّ جزءٍ شجرة». */
internal fun treesSaid(whole: Int, part: Float): String {
    val grows = if (part > 0f) "شجرةٌ تنمو، ${(part * 100).roundToInt().ar()}٪ من جزئها" else null
    return if (whole == 0) grows ?: "" else listOfNotNull("${said(whole, TREE)}، لكلّ جزءٍ شجرة", grows?.let { "و$it" }).joinToString("، ")
}
private val TREE = Noun("شجرةٌ واحدة", "شجرتان", "أشجار", "أشجارٍ", "شجرةً", "شجرة", true)
