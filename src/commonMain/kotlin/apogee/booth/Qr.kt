package apogee.booth

import qrcode.raw.ErrorCorrectionLevel
import qrcode.raw.QRCodeProcessor

/** QR module matrix (true = dark). Uses only the raw encoder so it runs on both the JVM and in the browser. */
object Qr {
    fun matrix(text: String): Array<BooleanArray> {
        val squares = QRCodeProcessor(text, ErrorCorrectionLevel.LOW).encode()
        return Array(squares.size) { r -> BooleanArray(squares[r].size) { c -> squares[r][c].dark } }
    }
}
