package org.stuvvion.stuvcommerce.shared.domain

/** Cómo se paga lo que no cobra la pasarela: en el mostrador o, con ACCOUNT, a crédito. */
enum class Tender {
    CASH, CARD_TERMINAL, TRANSFER, ACCOUNT;

    /** Venta de mostrador: el comprador se lleva la compra, no hay envío ni avisos de pedido. */
    val atCounter get() = this != ACCOUNT
}
