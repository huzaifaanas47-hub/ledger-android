package pk.ledger.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Simple line icons drawn for this app (tinted by Icon like any other). */
object LedgerIcons {
    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block
            ).build()

    /** Bound register with ruled lines. */
    val Khata = icon("Khata") {
        moveTo(5f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f); lineTo(5f, 20.5f); close()
        moveTo(8f, 3.5f); lineTo(8f, 20.5f)
        moveTo(10.5f, 8f); lineTo(15.5f, 8f)
        moveTo(10.5f, 12f); lineTo(15.5f, 12f)
        moveTo(10.5f, 16f); lineTo(13.5f, 16f)
    }

    val Wallet = icon("Wallet") {
        moveTo(3.5f, 7f); lineTo(18.5f, 7f); lineTo(18.5f, 19.5f); lineTo(3.5f, 19.5f); close()
        moveTo(3.5f, 7f); lineTo(15f, 4f); lineTo(15.5f, 7f)
        moveTo(14f, 11f); lineTo(20.5f, 11f); lineTo(20.5f, 15.5f); lineTo(14f, 15.5f); close()
    }

    /** Receipt with a torn bottom edge. */
    val Bill = icon("Bill") {
        moveTo(5.5f, 3.5f); lineTo(18.5f, 3.5f); lineTo(18.5f, 20.5f)
        lineTo(16.3f, 19f); lineTo(14.2f, 20.5f); lineTo(12f, 19f); lineTo(9.8f, 20.5f); lineTo(7.7f, 19f); lineTo(5.5f, 20.5f); close()
        moveTo(8.5f, 8f); lineTo(15.5f, 8f)
        moveTo(8.5f, 11.5f); lineTo(15.5f, 11.5f)
        moveTo(8.5f, 15f); lineTo(12.5f, 15f)
    }

    /** Carton box. */
    val Stock = icon("Stock") {
        moveTo(12f, 3f); lineTo(20f, 7f); lineTo(20f, 17f); lineTo(12f, 21f); lineTo(4f, 17f); lineTo(4f, 7f); close()
        moveTo(4f, 7f); lineTo(12f, 11f); lineTo(20f, 7f)
        moveTo(12f, 11f); lineTo(12f, 21f)
    }

    val Grid = icon("More") {
        moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
        moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
        moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
        moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
    }

    val People = icon("People") {
        moveTo(9f, 4f); curveTo(11.2f, 4f, 12.5f, 5.6f, 12.5f, 7.5f); curveTo(12.5f, 9.4f, 11.2f, 11f, 9f, 11f)
        curveTo(6.8f, 11f, 5.5f, 9.4f, 5.5f, 7.5f); curveTo(5.5f, 5.6f, 6.8f, 4f, 9f, 4f); close()
        moveTo(3f, 20f); curveTo(3f, 16f, 5.5f, 14f, 9f, 14f); curveTo(12.5f, 14f, 15f, 16f, 15f, 20f)
        moveTo(15f, 4.5f); curveTo(17f, 4.8f, 18f, 6.2f, 18f, 7.7f); curveTo(18f, 9.2f, 17f, 10.5f, 15.5f, 10.8f)
        moveTo(17.5f, 14.2f); curveTo(19.8f, 14.8f, 21f, 16.8f, 21f, 20f)
    }

    val Chart = icon("Chart") {
        moveTo(4f, 20f); lineTo(20f, 20f)
        moveTo(6.5f, 20f); lineTo(6.5f, 13f)
        moveTo(11f, 20f); lineTo(11f, 8f)
        moveTo(15.5f, 20f); lineTo(15.5f, 11f)
        moveTo(20f, 20f); lineTo(20f, 5f)
    }

    val Store = icon("Store") {
        moveTo(4f, 9f); lineTo(5.5f, 4f); lineTo(18.5f, 4f); lineTo(20f, 9f); close()
        moveTo(5f, 9f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 9f)
        moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
    }

    val WhatsApp = icon("Chat") {
        moveTo(4f, 20f); lineTo(5.3f, 16.2f)
        curveTo(4.5f, 14.9f, 4f, 13.5f, 4f, 12f)
        curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
        curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(10.5f, 20f, 9.1f, 19.6f, 7.9f, 18.9f); close()
    }

    val Pdf = icon("Pdf") {
        moveTo(6f, 3.5f); lineTo(14f, 3.5f); lineTo(18.5f, 8f); lineTo(18.5f, 20.5f); lineTo(6f, 20.5f); close()
        moveTo(14f, 3.5f); lineTo(14f, 8f); lineTo(18.5f, 8f)
        moveTo(9f, 13f); lineTo(15.5f, 13f)
        moveTo(9f, 16.5f); lineTo(15.5f, 16.5f)
    }

    val Backup = icon("Backup") {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(8f, 11f); lineTo(12f, 15f); lineTo(16f, 11f)
        moveTo(4.5f, 16f); lineTo(4.5f, 20f); lineTo(19.5f, 20f); lineTo(19.5f, 16f)
    }
}
