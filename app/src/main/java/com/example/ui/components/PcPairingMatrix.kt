package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.security.MessageDigest

/**
 * Pure Kotlin deterministic 25x25 2D pairing matrix generator & Compose Canvas renderer
 * for PC <-> Phone companion pairing.
 */
object PcPairingMatrix {
    const val GRID_SIZE = 25

    fun buildMatrix(payload: String): List<BooleanArray> {
        val matrix = Array(GRID_SIZE) { BooleanArray(GRID_SIZE) }
        drawFinderPattern(matrix, 0, 0)
        drawFinderPattern(matrix, 0, GRID_SIZE - 7)
        drawFinderPattern(matrix, GRID_SIZE - 7, 0)

        // Timing strips between finders
        for (i in 8 until GRID_SIZE - 8) {
            val dark = i % 2 == 0
            matrix[6][i] = dark
            matrix[i][6] = dark
        }

        // Deterministic hash stream from payload so matrix visually encodes each code/device uniquely
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hashExpanded = ByteArray(128)
        for (block in 0 until 4) {
            val roundHash = MessageDigest.getInstance("SHA-256")
                .digest(digest + byteArrayOf(block.toByte()))
            System.arraycopy(roundHash, 0, hashExpanded, block * 32, 32)
        }

        var bitIdx = 0
        for (r in 0 until GRID_SIZE) {
            for (c in 0 until GRID_SIZE) {
                if (isReservedModule(r, c)) continue
                val byteVal = hashExpanded[(bitIdx / 8) % hashExpanded.size].toInt() and 0xFF
                val bit = (byteVal ushr (bitIdx % 8)) and 1
                matrix[r][c] = bit == 1
                bitIdx++
            }
        }
        return matrix.toList()
    }

    private fun drawFinderPattern(matrix: Array<BooleanArray>, rowStart: Int, colStart: Int) {
        for (r in 0 until 7) {
            for (c in 0 until 7) {
                val isBorder = r == 0 || r == 6 || c == 0 || c == 6
                val isCenter = r in 2..4 && c in 2..4
                matrix[rowStart + r][colStart + c] = isBorder || isCenter
            }
        }
    }

    private fun isReservedModule(r: Int, c: Int): Boolean {
        val topLeft = r < 8 && c < 8
        val topRight = r < 8 && c >= GRID_SIZE - 8
        val bottomLeft = r >= GRID_SIZE - 8 && c < 8
        val timing = (r == 6 && c in 8 until GRID_SIZE - 8) || (c == 6 && r in 8 until GRID_SIZE - 8)
        return topLeft || topRight || bottomLeft || timing
    }
}

@Composable
fun PcPairingQrCode(
    payload: String,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    moduleColor: Color = Color(0xFF162447),
    backgroundColor: Color = Color.White
) {
    val modules = remember(payload) { PcPairingMatrix.buildMatrix(payload) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(backgroundColor)
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cellSize = this.size.minDimension / PcPairingMatrix.GRID_SIZE
            for (r in 0 until PcPairingMatrix.GRID_SIZE) {
                for (c in 0 until PcPairingMatrix.GRID_SIZE) {
                    if (modules[r][c]) {
                        drawRect(
                            color = moduleColor,
                            topLeft = Offset(c * cellSize, r * cellSize),
                            size = Size(cellSize * 0.96f, cellSize * 0.96f)
                        )
                    }
                }
            }
        }
    }
}
