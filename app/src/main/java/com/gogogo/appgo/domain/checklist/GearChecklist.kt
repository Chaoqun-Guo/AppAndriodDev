package com.gogogo.appgo.domain.checklist

import org.json.JSONArray
import org.json.JSONObject

enum class GearTemplate { DAY_HIKE, OVERNIGHT, WINTER_ALPINE }

data class GearItem(
    val id: String,
    val label: String,
    val checked: Boolean = false,
)

/**
 * Pure offline pre-hike gear & supplies checklist with JSON serialization and scene templates.
 */
object GearChecklist {

    fun defaultItems(template: GearTemplate, isZh: Boolean): List<GearItem> = when (template) {
        GearTemplate.DAY_HIKE -> if (isZh) {
            listOf(
                "手机满电 + 充电宝",
                "饮水 (≥1.5L) + 路餐",
                "离线地图与轨迹已缓存",
                "冲锋衣 / 防风层",
                "头灯 / 手电（含备用电）",
                "急救包 + 保温毯",
                "防晒帽 / 太阳镜 / 防晒霜",
                "登山杖 / 护膝",
            )
        } else {
            listOf(
                "Phone charged + power bank",
                "Water (≥1.5L) + trail snacks",
                "Offline maps & GPX cached",
                "Rain / wind shell jacket",
                "Headlamp + spare battery",
                "First-aid kit + space blanket",
                "Sun hat / sunglasses / SPF",
                "Trekking poles / knee brace",
            )
        }
        GearTemplate.OVERNIGHT -> if (isZh) {
            listOf(
                "帐篷 + 地钉 + 防潮垫",
                "睡袋（适配夜间最低温）",
                "炉头 + 气罐 + 套锅",
                "过滤水具 + 2L 水袋",
                "高热量晚/早餐 + 电解质",
                "保暖抓绒 / 羽绒内胆",
                "头灯 + 营地灯 + 充电宝",
                "急救包 + 应急哨 + 保温毯",
                "垃圾袋（无痕山林）",
            )
        } else {
            listOf(
                "Tent + stakes + sleeping pad",
                "Sleeping bag (temp-rated)",
                "Stove + fuel + pot",
                "Water filter + 2L bladder",
                "Dinner/breakfast + electrolytes",
                "Fleece / down mid-layer",
                "Headlamp + lantern + power bank",
                "First-aid + whistle + blanket",
                "Trash bag (Leave No Trace)",
            )
        }
        GearTemplate.WINTER_ALPINE -> if (isZh) {
            listOf(
                "冰爪 / 防滑链 + 雪套",
                "硬壳冲锋衣裤 + 羽绒服",
                "速干排汗内层（勿穿纯棉）",
                "防风手套 + 保暖帽 + 魔术头巾",
                "保温杯（热水 ≥1L）",
                "护目镜 / 雪镜",
                "高能量应急干粮 + 暖宝宝",
                "充电宝（贴身防低温掉电）",
                "急救包 + 保温毯 + 求生哨",
            )
        } else {
            listOf(
                "Microspikes / crampons + gaiters",
                "Hardshell + down belay jacket",
                "Moisture-wicking base layer",
                "Windproof gloves + beanie + buff",
                "Insulated thermos (≥1L hot)",
                "Goggles / glacier glasses",
                "Emergency rations + hand warmers",
                "Power bank (kept warm)",
                "First-aid + blanket + whistle",
            )
        }
    }.mapIndexed { idx, label ->
        GearItem(id = "${template.name.lowercase()}_$idx", label = label, checked = false)
    }

    fun toggle(items: List<GearItem>, id: String): List<GearItem> =
        items.map { if (it.id == id) it.copy(checked = !it.checked) else it }

    fun resetAll(items: List<GearItem>): List<GearItem> =
        items.map { it.copy(checked = false) }

    fun addCustom(items: List<GearItem>, label: String, idSeed: Long = System.currentTimeMillis()): List<GearItem> {
        val clean = label.trim()
        if (clean.isEmpty()) return items
        return items + GearItem(id = "custom_$idSeed", label = clean, checked = false)
    }

    fun remove(items: List<GearItem>, id: String): List<GearItem> =
        items.filterNot { it.id == id }

    fun progress(items: List<GearItem>): Pair<Int, Int> =
        items.count { it.checked } to items.size

    fun toJson(items: List<GearItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("checked", item.checked)
            )
        }
        return arr.toString()
    }

    fun fromJson(raw: String?): List<GearItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val label = obj.optString("label").trim()
                if (label.isEmpty()) null else GearItem(
                    id = obj.optString("id").ifBlank { "item_$i" },
                    label = label,
                    checked = obj.optBoolean("checked", false),
                )
            }
        }.getOrDefault(emptyList())
    }
}
