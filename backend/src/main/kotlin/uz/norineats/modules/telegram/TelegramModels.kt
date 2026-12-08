package uz.norineats.modules.telegram

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TelegramUpdate(
    @SerialName("update_id") val updateId: Long,
    val message: TelegramMessage? = null,
    @SerialName("callback_query") val callbackQuery: TelegramCallbackQuery? = null,
)

@Serializable
data class TelegramApiResponse<T>(
    val ok: Boolean,
    val result: T? = null,
    val description: String? = null,
)

@Serializable
data class TelegramUser(
    val id: Long,
    @SerialName("is_bot") val isBot: Boolean = false,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val username: String? = null,
    @SerialName("language_code") val languageCode: String? = null,
)

@Serializable
data class TelegramChat(
    val id: Long,
    val type: String,
)

@Serializable
data class TelegramMessage(
    @SerialName("message_id") val messageId: Long,
    val from: TelegramUser? = null,
    val chat: TelegramChat,
    val text: String? = null,
    val contact: TelegramContact? = null,
    val location: TelegramLocation? = null,
    val voice: TelegramVoice? = null,
    val photo: List<TelegramPhotoSize> = emptyList(),
)

@Serializable
data class TelegramContact(
    @SerialName("phone_number") val phoneNumber: String,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("user_id") val userId: Long? = null,
)

@Serializable
data class TelegramLocation(
    val longitude: Double,
    val latitude: Double,
    @SerialName("live_period") val livePeriod: Int? = null,
)

@Serializable
data class TelegramVoice(@SerialName("file_id") val fileId: String)

@Serializable
data class TelegramPhotoSize(
    @SerialName("file_id") val fileId: String,
    val width: Int,
    val height: Int,
)

@Serializable
data class TelegramCallbackQuery(
    val id: String,
    val from: TelegramUser,
    val message: TelegramMessage? = null,
    val data: String? = null,
)

@Serializable
data class SendMessageRequest(
    @SerialName("chat_id") val chatId: Long,
    val text: String,
    @SerialName("parse_mode") val parseMode: String? = null,
    @SerialName("reply_markup") val replyMarkup: kotlinx.serialization.json.JsonElement? = null,
)

@Serializable
data class AnswerCallbackQueryRequest(
    @SerialName("callback_query_id") val callbackQueryId: String,
    val text: String? = null,
    @SerialName("show_alert") val showAlert: Boolean = false,
)
