package uz.norineats

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import uz.norineats.modules.orders.OrderStateMachine
import uz.norineats.modules.orders.OrderStatus

class OrderStateMachineTest {
    @Test
    fun `restaurant can accept a new order`() {
        assertTrue(OrderStateMachine.canMove(OrderStatus.AWAITING_RESTAURANT, OrderStatus.PREPARING))
    }

    @Test
    fun `delivered order cannot move backwards`() {
        assertFalse(OrderStateMachine.canMove(OrderStatus.DELIVERED, OrderStatus.ON_THE_WAY))
    }
}

