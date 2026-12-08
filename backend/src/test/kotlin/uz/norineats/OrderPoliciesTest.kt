package uz.norineats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import uz.norineats.modules.orders.OrderAssignmentPolicy
import uz.norineats.modules.orders.OrderPrivacy
import uz.norineats.modules.orders.OrderRecipient
import uz.norineats.modules.orders.OrderStatus

class OrderPoliciesTest {
    @Test
    fun `driver assignment is blocked for terminal and problem orders`() {
        assertFalse(OrderAssignmentPolicy.canAssignDriver(OrderStatus.DELIVERED))
        assertFalse(OrderAssignmentPolicy.canAssignDriver(OrderStatus.CANCELLED))
        assertFalse(OrderAssignmentPolicy.canAssignDriver(OrderStatus.RESTAURANT_REJECTED))
        assertFalse(OrderAssignmentPolicy.canAssignDriver(OrderStatus.PROBLEM))
    }

    @Test
    fun `driver assignment is allowed only through state machine approved statuses`() {
        assertTrue(OrderAssignmentPolicy.canAssignDriver(OrderStatus.READY_FOR_PICKUP))
        assertFalse(OrderAssignmentPolicy.canAssignDriver(OrderStatus.AWAITING_RESTAURANT))
    }

    @Test
    fun `restaurant phone visibility defaults to masked`() {
        assertFalse(OrderPrivacy.canSeeSensitive(OrderRecipient.RESTAURANT, restaurantCanSeeFullPhone = false))
        assertEquals("+998 *** ** **", OrderPrivacy.maskPhone("+998901234567"))
    }

    @Test
    fun `admin customer and assigned driver can see sensitive order data`() {
        assertTrue(OrderPrivacy.canSeeSensitive(OrderRecipient.ADMIN, restaurantCanSeeFullPhone = false))
        assertTrue(OrderPrivacy.canSeeSensitive(OrderRecipient.CUSTOMER, restaurantCanSeeFullPhone = false))
        assertTrue(OrderPrivacy.canSeeSensitive(OrderRecipient.ASSIGNED_DRIVER, restaurantCanSeeFullPhone = false))
    }

    @Test
    fun `restaurant can see full phone only when explicitly enabled`() {
        assertTrue(OrderPrivacy.canSeeSensitive(OrderRecipient.RESTAURANT, restaurantCanSeeFullPhone = true))
        assertTrue(OrderPrivacy.canSeePreciseLocation(OrderRecipient.RESTAURANT, restaurantCanSeeFullPhone = true))
        assertFalse(OrderPrivacy.canSeePreciseLocation(OrderRecipient.RESTAURANT, restaurantCanSeeFullPhone = false))
    }
}
