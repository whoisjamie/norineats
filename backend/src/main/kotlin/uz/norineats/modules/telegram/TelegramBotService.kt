package uz.norineats.modules.telegram

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import uz.norineats.core.config.AppConfig
import uz.norineats.core.errors.validationError
import uz.norineats.modules.customer.AddressRepository
import uz.norineats.modules.customer.CreateAddressRequest
import uz.norineats.modules.customer.UserRepository
import uz.norineats.modules.orders.DriverRepository
import uz.norineats.modules.orders.OrderRepository
import java.util.UUID

class TelegramBotService(
    private val config: AppConfig,
    private val telegramClient: TelegramClient,
    private val telegramRepository: TelegramRepository,
    private val userRepository: UserRepository,
    private val addressRepository: AddressRepository,
    private val orderRepository: OrderRepository,
    private val driverRepository: DriverRepository,
) {
    private val logger = LoggerFactory.getLogger(TelegramBotService::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun process(rawPayload: String) {
        val update = json.decodeFromString<TelegramUpdate>(rawPayload)
        logger.info("Telegram update received updateId={} hasMessage={} hasCallback={}", update.updateId, update.message != null, update.callbackQuery != null)
        val shouldProcess = telegramRepository.beginUpdateProcessing(update.updateId, rawPayload)
        if (!shouldProcess) {
            logger.info("Telegram update skipped updateId={} reason=duplicate_or_in_progress", update.updateId)
            return
        }

        try {
            update.message?.let { handleMessage(it, rawPayload) }
            update.callbackQuery?.let { handleCallback(it) }
            telegramRepository.markUpdateProcessed(update.updateId)
            logger.info("Telegram update processed updateId={}", update.updateId)
        } catch (error: Throwable) {
            telegramRepository.markUpdateFailed(update.updateId, error.message ?: "Telegram update processing failed")
            logger.warn("Telegram update failed updateId={} error={}", update.updateId, error.message)
            throw error
        }
    }

    private suspend fun handleMessage(message: TelegramMessage, rawPayload: String) {
        val from = message.from ?: return
        val user = userRepository.upsertTelegramUser(
            telegramId = from.id,
            username = from.username,
            firstName = from.firstName,
            lastName = from.lastName,
            language = from.languageCode,
        )
        telegramRepository.upsertSession(user.id, message.chat.id, user.role, message.text, message.messageId)
        telegramRepository.logInbound(user.id, message.chat.id, message.messageId, messageType(message), message.text, rawPayload)
        logger.info("Telegram message handling messageId={} chatId={} userId={} role={} type={}", message.messageId, message.chat.id, user.id, user.role, messageType(message))

        when {
            message.text?.startsWith("/start") == true -> handleStart(message, user.id)
            message.text == "/order" || message.text == "🍽 Buyurtma berish" -> sendCustomerMenu(message.chat.id)
            message.text == "/online" || message.text == "🟢 Ishni boshlash" -> setDriverOnline(message.chat.id, user.id, from)
            message.text == "/offline" || message.text == "🔴 Ishni tugatish" -> setDriverOffline(message.chat.id, user.id)
            message.text == "🇺🇿 O'zbekcha" || message.text == "🇺🇿 O‘zbekcha" -> {
                userRepository.updateLanguage(user.id, "uz")
                telegramClient.sendMessage(message.chat.id, "Buyurtma berish uchun telefon raqamingiz kerak.", TelegramMarkups.contactKeyboard())
            }
            message.text == "🇷🇺 Русский" -> {
                userRepository.updateLanguage(user.id, "ru")
                telegramClient.sendMessage(message.chat.id, "Для заказа нужен ваш номер телефона.", TelegramMarkups.contactKeyboard())
            }
            message.contact != null -> {
                userRepository.updatePhone(user.id, message.contact.phoneNumber)
                telegramClient.sendMessage(
                    message.chat.id,
                    "Yetkazish manzilini tanlang. GPS joylashuv yuborishingiz yoki manzilni qo'lda kiritishingiz mumkin.",
                    TelegramMarkups.locationKeyboard(),
                )
            }
            message.location != null && user.role == "DRIVER" -> {
                driverRepository.saveLocation(user.id, null, message.location.latitude, message.location.longitude, "TELEGRAM_LOCATION")
                telegramClient.sendMessage(message.chat.id, "Joylashuvingiz qabul qilindi.")
            }
            message.location != null -> {
                addressRepository.create(
                    user.id,
                    CreateAddressRequest(
                        label = "Telegram manzil",
                        latitude = message.location.latitude,
                        longitude = message.location.longitude,
                        locationSource = "TELEGRAM_LOCATION",
                        isDefault = true,
                    ),
                )
                telegramClient.sendMessage(
                    message.chat.id,
                    "Tayyor. Endi Norin Eats orqali buyurtma berishingiz mumkin.",
                    TelegramMarkups.customerMenu(config.miniAppUrl),
                )
            }
            message.text == "✍️ Qo'lda kiritish" -> {
                telegramClient.sendMessage(
                    message.chat.id,
                    "Manzilni Mini App ichida saqlang yoki operatorga mo'ljalni yozing: masjid yonida, maktab orqasi, ko'k darvoza.",
                    TelegramMarkups.customerMenu(config.miniAppUrl),
                )
            }
            message.text == "/support" || message.text == "☎️ Yordam" || message.text == "☎️ Operator" -> {
                telegramClient.sendMessage(message.chat.id, "Operator tez orada javob beradi. Muammo tafsilotlarini shu chatga yozing.")
            }
            else -> {
                when (user.role) {
                    "DRIVER" -> telegramClient.sendMessage(message.chat.id, "Haydovchi paneli:", TelegramMarkups.driverMenu())
                    else -> sendCustomerMenu(message.chat.id)
                }
            }
        }
    }

    private suspend fun handleStart(message: TelegramMessage, userId: UUID) {
        val param = message.text?.substringAfter("/start", "")?.trim().orEmpty()
        if (param == "driver_apply") {
            telegramClient.sendMessage(message.chat.id, "Haydovchi bo'lish uchun arizangiz qabul qilindi. Admin tasdiqlagandan keyin /online ishlaydi.")
            return
        }

        telegramClient.sendMessage(
            message.chat.id,
            "Assalomu alaykum! Norin Eats — yaqin atrofdagi oshxona va kafelardan ovqat yetkazib berish xizmati.\n\nTilni tanlang:",
            TelegramMarkups.languageKeyboard(),
        )
    }

    private suspend fun setDriverOnline(chatId: Long, userId: UUID, from: TelegramUser) {
        val user = userRepository.getById(userId)
        val driver = driverRepository.findByUserId(userId)
        if (driver == null || driver.status == "SUSPENDED") {
            telegramClient.sendMessage(chatId, "Haydovchi akkauntingiz admin tomonidan tasdiqlanmagan. Operator bilan bog'laning.")
            return
        }
        if (user.role != "DRIVER") userRepository.markRole(userId, "DRIVER")
        driverRepository.setStatus(userId, "ONLINE")
        telegramClient.sendMessage(chatId, "Ish boshlandi. Yangi yetkazmalar shu yerga keladi.", TelegramMarkups.driverMenu())
    }

    private suspend fun setDriverOffline(chatId: Long, userId: UUID) {
        driverRepository.setStatus(userId, "OFFLINE")
        telegramClient.sendMessage(chatId, "Ish tugatildi.", TelegramMarkups.driverMenu())
    }

    private suspend fun sendCustomerMenu(chatId: Long) {
        telegramClient.sendMessage(chatId, "Norin Eats menyusi:", TelegramMarkups.customerMenu(config.miniAppUrl))
    }

    private suspend fun handleCallback(callbackQuery: TelegramCallbackQuery) {
        val user = userRepository.upsertTelegramUser(
            telegramId = callbackQuery.from.id,
            username = callbackQuery.from.username,
            firstName = callbackQuery.from.firstName,
            lastName = callbackQuery.from.lastName,
            language = callbackQuery.from.languageCode,
        )
        val data = callbackQuery.data.orEmpty()
        logger.info("Telegram callback received callbackId={} userTelegramId={} dataPrefix={}", callbackQuery.id, callbackQuery.from.id, data.take(3))
        if (!data.startsWith("ne:")) {
            telegramClient.answerCallbackQuery(callbackQuery.id, "Noma'lum amal.", showAlert = true)
            return
        }
        try {
            val order = telegramRepository.processCallback(data, user.id, user.role) { record ->
                val orderId = record.orderId ?: validationError("Callback has no order.")
                orderRepository.updateStatusFromTelegramCallback(this, user.id, user.role, orderId, record.action)
            }
            if (order == null) {
                telegramClient.answerCallbackQuery(callbackQuery.id, "Bu amal eskirgan yoki ruxsat yo'q.", showAlert = true)
                return
            }
            telegramClient.answerCallbackQuery(callbackQuery.id, "Yangilandi: ${order.status}")
            callbackQuery.message?.chat?.id?.let { chatId ->
                telegramClient.sendMessage(chatId, "Buyurtma #${order.orderNumber}: ${order.status}")
            }
        } catch (error: Throwable) {
            logger.warn("Telegram callback failed", error)
            telegramClient.answerCallbackQuery(callbackQuery.id, error.message ?: "Amal bajarilmadi.", showAlert = true)
        }
    }

    private fun messageType(message: TelegramMessage): String =
        when {
            message.contact != null -> "CONTACT"
            message.location != null -> "LOCATION"
            message.voice != null -> "VOICE"
            message.photo.isNotEmpty() -> "PHOTO"
            else -> "TEXT"
        }
}
