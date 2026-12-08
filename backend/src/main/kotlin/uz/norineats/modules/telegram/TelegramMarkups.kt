package uz.norineats.modules.telegram

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object TelegramMarkups {
    fun languageKeyboard(): JsonObject = replyKeyboard(
        listOf(listOf(textButton("🇺🇿 O'zbekcha"), textButton("🇷🇺 Русский"))),
        resize = true,
        oneTime = true,
    )

    fun contactKeyboard(): JsonObject = replyKeyboard(
        listOf(listOf(textButton("☎️ Telefon raqamni yuborish", requestContact = true))),
        resize = true,
        oneTime = true,
    )

    fun locationKeyboard(): JsonObject = replyKeyboard(
        listOf(
            listOf(textButton("📍 Joylashuvni yuborish", requestLocation = true)),
            listOf(textButton("✍️ Qo'lda kiritish")),
        ),
        resize = true,
        oneTime = true,
    )

    fun customerMenu(miniAppUrl: String): JsonObject = replyKeyboard(
        listOf(
            listOf(webAppButton("🍽 Buyurtma berish", miniAppUrl)),
            listOf(textButton("📦 Buyurtmalarim"), textButton("📍 Manzillarim")),
            listOf(textButton("🔁 Qayta buyurtma"), textButton("☎️ Yordam")),
        ),
        resize = true,
    )

    fun driverMenu(): JsonObject = replyKeyboard(
        listOf(
            listOf(textButton("🟢 Ishni boshlash"), textButton("🔴 Ishni tugatish")),
            listOf(textButton("📦 Faol yetkazmalar"), textButton("📍 Joylashuv yuborish")),
            listOf(textButton("💰 Bugungi hisob"), textButton("☎️ Operator")),
        ),
        resize = true,
    )

    fun restaurantOrderKeyboard(acceptData: String, rejectData: String): JsonObject = inlineKeyboard(
        listOf(
            listOf(inlineButton("✅ Qabul qilish", acceptData), inlineButton("❌ Rad etish", rejectData)),
        ),
    )

    fun prepTimeKeyboard(readyData: String): JsonObject = inlineKeyboard(
        listOf(
            listOf(inlineButton("15 daqiqa", readyData), inlineButton("20 daqiqa", readyData), inlineButton("30 daqiqa", readyData)),
            listOf(inlineButton("🍱 Tayyor", readyData)),
        ),
    )

    fun driverTaskKeyboard(acceptData: String, rejectData: String): JsonObject = inlineKeyboard(
        listOf(listOf(inlineButton("✅ Qabul qilaman", acceptData), inlineButton("❌ Ololmayman", rejectData))),
    )

    fun driverStatusKeyboard(actions: Map<String, String>): JsonObject = inlineKeyboard(
        listOf(
            listOf(inlineButton("🚗 Restoranga ketdim", actions.getValue("TO_RESTAURANT"))),
            listOf(inlineButton("🍱 Ovqatni oldim", actions.getValue("PICKED_UP")), inlineButton("🛵 Yo'ldaman", actions.getValue("ON_THE_WAY"))),
            listOf(inlineButton("📍 Yaqinlashdim", actions.getValue("NEARBY")), inlineButton("✅ Yetkazdim", actions.getValue("DELIVERED"))),
            listOf(inlineButton("⚠️ Muammo bor", actions.getValue("PROBLEM"))),
        ),
    )

    private fun replyKeyboard(rows: List<List<JsonObject>>, resize: Boolean, oneTime: Boolean = false): JsonObject =
        buildJsonObject {
            put("keyboard", JsonArray(rows.map { JsonArray(it) }))
            put("resize_keyboard", resize)
            put("one_time_keyboard", oneTime)
        }

    private fun inlineKeyboard(rows: List<List<JsonObject>>): JsonObject =
        buildJsonObject {
            put("inline_keyboard", JsonArray(rows.map { JsonArray(it) }))
        }

    private fun textButton(text: String, requestContact: Boolean = false, requestLocation: Boolean = false): JsonObject =
        buildJsonObject {
            put("text", text)
            if (requestContact) put("request_contact", true)
            if (requestLocation) put("request_location", true)
        }

    private fun webAppButton(text: String, url: String): JsonObject =
        buildJsonObject {
            put("text", text)
            put("web_app", buildJsonObject { put("url", url) })
        }

    private fun inlineButton(text: String, callbackData: String): JsonObject =
        buildJsonObject {
            put("text", text)
            put("callback_data", callbackData)
        }
}

