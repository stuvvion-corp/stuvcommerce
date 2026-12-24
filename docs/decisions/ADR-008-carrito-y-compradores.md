# ADR-008 — Carrito en el servidor y cuentas de comprador
**Estado:** aceptada.
- **Carrito:** el id (UUID aleatorio) es la llave de un carrito anónimo; no contiene datos personales. En cuanto es de un comprador exige su sesión. No guarda precios: se calculan en cada lectura y se comparan con `expectedTotalCents` al pagar.
- **Un pago a la vez:** el carrito pasa a `CHECKOUT` en la misma transacción que crea la saga. La última compensación lo reabre; el último paso lo cierra. Con la saga en revisión sigue bloqueado, porque el cobro es incierto.
- **Compradores:** por organización, separados de los usuarios de la plataforma. Contraseña con BCrypt y sesión opaca de 30 días (solo se guarda su hash). El correo **no está verificado**: por eso las compras de invitado no aparecen en el historial de la cuenta.
- **Datos personales:** borrar un cliente elimina direcciones, cierra sesiones y deja la ficha anónima. Los pedidos conservan el correo por obligación contable.

**Recuperar la contraseña:** código de 8 caracteres al correo de la cuenta, válido 30 minutos, 5 intentos, uno por minuto; solo se guarda su hash y al usarlo se cierran las demás sesiones. Es un código y no un enlace porque la API no conoce la dirección de cada tienda. La petición responde igual exista o no la cuenta.

**Pendiente:** verificar el correo al registrarse y caducidad de carritos.
