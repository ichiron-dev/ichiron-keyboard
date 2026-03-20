// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.settings

import android.content.Context
import helium314.keyboard.latin.utils.prefs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Model สำหรับเก็บกฎการแสดงผลลัพธ์ของ Scanner สำหรับแต่ละแอป
 */
@Serializable
data class ScannerOutputRule(
    val name: String,
    @SerialName("package")
    val packageName: String,
    val format: String,
    val enabled: Boolean = true
)

/**
 * ตัวจัดการการแปลงข้อความที่สแกนได้ (Barcode/QR)
 * ให้เป็นไปตามรูปแบบที่ตั้งค่าไว้ใน Rules
 */
object ScannerOutputManager {
    fun getFormattedOutput(input: String, packageName: String?, context: Context): String {
        val prefs = context.prefs()
        val rulesJson = prefs.getString(PREF_SCANNER_RULES, Defaults.PREF_SCANNER_RULES_DEFAULT)
            ?: Defaults.PREF_SCANNER_RULES_DEFAULT

        val rules = try {
            Json.decodeFromString<List<ScannerOutputRule>>(rulesJson)
        } catch (e: Exception) {
            emptyList()
        }

        // ค้นหากฎ: 1. ตรงตามแอปปัจจุบัน 2. ใช้กฎ Default
        val rule = rules.find { it.packageName == packageName && it.enabled }
            ?: rules.find { it.packageName == "default" }
            ?: return input // ถ้าไม่เจอเลย ให้ส่งค่าดิบกลับไป

        // แทนที่ตัวแปร: ${INPUT} เป็นข้อความ, ${ENTER} เป็นการขึ้นบรรทัดใหม่
        return rule.format
            .replace("\${INPUT}", input)
            .replace("\${ENTER}", "\n")
            .replace("\${SEARCH}", "\u0001")
    }
}
