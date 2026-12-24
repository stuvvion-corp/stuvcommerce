package org.stuvvion.stuvcommerce.shared.domain

/** Cómo se cobró en el mostrador. En las compras en línea no hay: cobra la pasarela. */
enum class Tender { CASH, CARD_TERMINAL, TRANSFER }
