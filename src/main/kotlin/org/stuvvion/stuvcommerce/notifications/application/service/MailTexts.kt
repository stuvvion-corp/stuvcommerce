package org.stuvvion.stuvcommerce.notifications.application.service

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.OrderNotice
import org.stuvvion.stuvcommerce.notifications.domain.model.MailContent
import org.stuvvion.stuvcommerce.notifications.domain.model.MailKind

/** Correos en el idioma de la tienda: inglés si empieza por «en»; si no, español. */
class MailTexts private constructor(private val english: Boolean, private val locale: Locale) {

    fun render(kind: MailKind, store: String, n: OrderNotice, canReply: Boolean): MailContent {
        val number = "#" + n.orderId.toString().take(8)
        val (subject, title, intro) = when (kind) {
            MailKind.CONFIRMED -> t("Recibimos tu pedido $number", "Gracias por tu compra", "Ya recibimos tu pago. Te avisaremos cuando enviemos tu pedido $number.",
                "We received your order $number", "Thank you for your order", "Your payment went through. We will let you know when order $number is on its way.")
            MailKind.SHIPPED -> t("Tu pedido $number va en camino", "Tu pedido va en camino", "Enviamos tu pedido $number.",
                "Your order $number is on its way", "Your order is on its way", "We shipped your order $number.")
            MailKind.DELIVERED -> t("Entregamos tu pedido $number", "Tu pedido llegó", "Tu pedido $number figura como entregado.",
                "Your order $number was delivered", "Your order has arrived", "Your order $number is marked as delivered.")
            MailKind.REFUNDED -> t("Reembolsamos tu pedido $number", "Tu reembolso está en camino", "Devolvimos ${money(n.totalCents, n.currency)} por tu pedido $number. Tu banco puede tardar unos días en mostrarlo.",
                "We refunded your order $number", "Your refund is on its way", "We refunded ${money(n.totalCents, n.currency)} for your order $number. Your bank may take a few days to show it.")
            MailKind.PASSWORD_RESET, MailKind.CART_REMINDER -> error("not an order mail")
            MailKind.NEW_ORDER -> t("Pedido nuevo $number por ${money(n.totalCents, n.currency)}", "Tienes un pedido nuevo", "${n.customerEmail} hizo el pedido $number. Ya está pagado.",
                "New order $number for ${money(n.totalCents, n.currency)}", "You have a new order", "${n.customerEmail} placed order $number. It is already paid.")
        }
        val rows = if (kind == MailKind.CONFIRMED || kind == MailKind.NEW_ORDER) summary(n) else emptyList()
        val tracking = if (kind == MailKind.SHIPPED) listOfNotNull(n.carrier?.let { s("Transportista", "Carrier") to it }, n.tracking?.let { s("Guía", "Tracking number") to it }) else emptyList()
        val link = n.trackingUrl?.takeIf { kind == MailKind.SHIPPED }
        val footer = if (kind == MailKind.NEW_ORDER) s("Responde a este correo para escribir al comprador.", "Reply to this email to write to the customer.")
        else if (canReply) s("¿Alguna duda? Responde a este correo.", "Any questions? Just reply to this email.")
        else s("Este correo se envía automáticamente; no lo respondas.", "This is an automated email; please do not reply.")

        return page(subject, store, title, intro, rows + tracking, totalRow = rows.isNotEmpty(), link = link, footer = footer)
    }

    fun passwordReset(store: String, code: String): MailContent = page(
        s("Tu código para cambiar la contraseña", "Your password reset code"), store, s("Cambia tu contraseña", "Change your password"),
        s("Escribe este código en la tienda. Vence en 30 minutos.", "Enter this code in the store. It expires in 30 minutes."), listOf(s("Código", "Code") to code),
        footer = s("Si no lo pediste, ignora este correo: tu contraseña no cambia.", "If you did not ask for it, ignore this email: your password stays the same."),
    )

    fun cartReminder(store: String, lines: List<NoticeLine>, currency: String): MailContent = page(
        s("Dejaste productos en tu carrito", "You left items in your cart"), store, s("Tu carrito te espera", "Your cart is waiting"),
        s("Guardamos lo que elegiste. Entra a la tienda con tu cuenta para terminar la compra.", "We saved what you picked. Sign in to the store to finish your purchase."),
        lines.map { "${it.quantity} × ${it.name}" to money(it.totalCents, currency) },
        footer = s("Puedes dejar de recibir estos avisos en tu cuenta de la tienda.", "You can turn these reminders off in your store account."),
    )

    private fun page(
        subject: String, store: String, title: String, intro: String, rows: List<Pair<String, String>>, footer: String, totalRow: Boolean = false, link: String? = null,
    ): MailContent {
        val text = buildString {
            appendLine(store).appendLine().appendLine(title).appendLine().appendLine(intro)
            rows.takeIf { it.isNotEmpty() }?.let { appendLine(); it.forEach { (a, b) -> appendLine("$a: $b") } }
            link?.let { appendLine().appendLine(s("Seguir el envío", "Track the shipment") + ": " + it) }
            appendLine().append(footer)
        }
        val html = buildString {
            append("<!doctype html><html lang=\"${s("es", "en")}\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\"></head>")
            append("<body style=\"margin:0;padding:24px 12px;background:#f5f6fa;font-family:Arial,Helvetica,sans-serif;color:#111827\"><table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\">")
            append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;background:#ffffff;border:1px solid #e5e7eb;border-radius:12px\"><tr><td style=\"padding:28px\">")
            append("<p style=\"margin:0 0 20px;font-size:14px;color:#4b5563\">${esc(store)}</p><h1 style=\"margin:0 0 12px;font-size:22px;line-height:28px\">${esc(title)}</h1><p style=\"margin:0 0 20px;font-size:15px;line-height:22px\">${esc(intro)}</p>")
            if (rows.isNotEmpty()) {
                append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"font-size:14px;line-height:20px\">")
                rows.forEachIndexed { i, (a, b) ->
                    val bold = if (totalRow && i == rows.lastIndex) ";font-weight:bold" else ""
                    append("<tr><td style=\"padding:8px 12px 8px 0;border-top:1px solid #e5e7eb$bold\">${esc(a)}</td><td align=\"right\" style=\"padding:8px 0;border-top:1px solid #e5e7eb$bold\">${esc(b)}</td></tr>")
                }
                append("</table>")
            }
            link?.let { append("<p style=\"margin:24px 0 0\"><a href=\"${esc(it)}\" style=\"display:inline-block;padding:12px 20px;border-radius:8px;background:#111827;color:#ffffff;text-decoration:none;font-size:15px\">${s("Seguir el envío", "Track the shipment")}</a></p>") }
            append("<p style=\"margin:24px 0 0;font-size:13px;line-height:19px;color:#4b5563\">${esc(footer)}</p></td></tr></table></td></tr></table></body></html>")
        }
        return MailContent(subject, html, text)
    }

    private fun summary(n: OrderNotice): List<Pair<String, String>> = buildList {
        n.lines.forEach { add("${it.quantity} × ${it.name}" to money(it.totalCents, n.currency)) }
        if (n.discountCents > 0) add(listOfNotNull(s("Descuento", "Discount"), n.discountCode).joinToString(" ") to "−" + money(n.discountCents, n.currency))
        n.shippingMethod?.let { add("${s("Envío", "Shipping")}: $it" to money(n.shippingCents, n.currency)) }
        add("Total" to money(n.totalCents, n.currency))
        if (n.giftCardCents > 0) add(s("Pagado con tarjeta regalo", "Paid by gift card") to money(n.giftCardCents, n.currency))
    }

    private fun money(cents: Long, currency: String): String {
        val iso = runCatching { Currency.getInstance(currency) }.getOrNull() ?: return "$currency ${"%.2f".format(Locale.ROOT, cents / 100.0)}"
        val f = NumberFormat.getCurrencyInstance(locale).apply { this.currency = iso; minimumFractionDigits = 2; maximumFractionDigits = 2 }
        return f.format(cents.toBigDecimal().movePointLeft(2))
    }

    private fun s(es: String, en: String) = if (english) en else es
    private fun t(es1: String, es2: String, es3: String, en1: String, en2: String, en3: String) = if (english) Triple(en1, en2, en3) else Triple(es1, es2, es3)

    companion object {
        fun of(locale: String?): MailTexts {
            val l = Locale.forLanguageTag(locale?.replace('_', '-') ?: "es-EC")
            return MailTexts(l.language == "en", l)
        }
        private fun esc(v: String) = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }
}
