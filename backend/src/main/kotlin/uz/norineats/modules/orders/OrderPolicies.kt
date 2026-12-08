package uz.norineats.modules.orders

object OrderAssignmentPolicy {
    private val blockedForAssignment = setOf(
        OrderStatus.DELIVERED,
        OrderStatus.CANCELLED,
        OrderStatus.RESTAURANT_REJECTED,
        OrderStatus.PROBLEM,
    )

    fun canAssignDriver(currentStatus: OrderStatus): Boolean =
        currentStatus !in blockedForAssignment &&
            OrderStateMachine.canMove(currentStatus, OrderStatus.DRIVER_ASSIGNED)
}

object OrderPrivacy {
    fun canSeeSensitive(recipient: OrderRecipient, restaurantCanSeeFullPhone: Boolean): Boolean =
        when (recipient) {
            OrderRecipient.ADMIN,
            OrderRecipient.CUSTOMER,
            OrderRecipient.ASSIGNED_DRIVER -> true
            OrderRecipient.RESTAURANT -> restaurantCanSeeFullPhone
        }

    fun canSeePreciseLocation(recipient: OrderRecipient, restaurantCanSeeFullPhone: Boolean): Boolean =
        recipient != OrderRecipient.RESTAURANT || restaurantCanSeeFullPhone

    fun maskPhone(value: String): String =
        if (value.length <= 4) "****" else value.take(4) + " *** ** **"
}

