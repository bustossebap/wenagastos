# Wenagastos

App Android **privada** (uso personal) para llevar el control de gastos, inspirada en el flujo de Kuanto pero con una diferencia de fondo: **todo ocurre en el teléfono**. Sin backend, sin cuentas en la nube y sin permiso de `INTERNET` en el manifest.

## Cómo funciona

```
Notificación push del banco o correo en Gmail (Santander, Banco Falabella, MercadoPago, MACH)
        │
        ▼  NotificationListenerService (local, solo paquetes permitidos)
   Parser por institución → monto, comercio, tarjeta, tipo de movimiento
        │
        ▼  deduplicación (hash + ventana temporal)
   Motor de reglas de comercio → regla aprendida del usuario, si no la semilla del catálogo
        │
        ▼
   Room (SQLite privado) → Dashboard · Reportes · Export · Respaldo
```

## Estado

| Fase | Alcance | Estado |
|---|---|---|
| 0 | Toolchain, esqueleto, APK debug instalable | ✅ |
| 1 | Room + cuentas + categorías + carga manual | ✅ |
| 2 | Captura por notificaciones + diagnóstico | ✅ |
| 2.1 | El diagnóstico dice si cada app de banco está instalada, habilitada y con avisos | ✅ |
| 3 | Reglas y aprendizaje | ✅ |
| 4 | Transferencias propias, reportes, presupuestos | ✅ |
| 5 | Export CSV/JSON, respaldo cifrado con contraseña, bloqueo al abrir | ✅ |
| 5.1 | Base cifrada en reposo con SQLCipher y llave en el Keystore | ✅ |
| 5.3 | Recordatorio de respaldo en Inicio cuando pasan 30 días | ✅ |
| 6 | Una cuenta por banco: la tarjeta de débito es un número de la cuenta (base v5) | ✅ |
| 6.2 | Transferencia recibida sin nombre: el correo de MACH completa el push del banco receptor | ✅ |
| 6.3 | La contraseña del respaldo deja de ser un PIN: mínimo 12 caracteres y no todos números | ✅ |
| 7 | Saldo por cuenta y por banco: último corte del banco + movimientos posteriores (base v6) | ✅ |
| 7.1 | Cupo y ciclo de la tarjeta de crédito: cupo, día de corte y de pago, disponible y compras del ciclo (base v7) | ✅ |
| 8 | Importar la cartola del banco en CSV, PDF o Excel: plantilla por institución, cruce con lo ya capturado y saldo del cierre | ✅ |
| 8.1 | Inicio y Movimientos dicen de qué mes hablan, el tab Inicio deja de aterrizar en Movimientos, el `+` flotante pasa a ser un bloque al final y cada banco muestra su logo con el saldo de cada cuenta | ✅ |
| 8.2 | La cartola en Excel (.xlsx): ZIP + XML leídos a mano, fechas de serie y el pago de la tarjeta como abono; el `.xls` viejo, que desde 8.6 se lee | ✅ |
| 8.3 | La cartola en PDF cuando el banco no dibuja la rejilla: columnas sacadas del texto, cabecera que miente y fuente propia (CMR) traducida con su tabla `ToUnicode` | ✅ |
| 8.4 | Deshacer la última cartola importada: borra lo que anotó y olvida el corte que dejó, sin tocar lo que se revisó después | ✅ |
| 8.5 | El estado de cuenta de la tarjeta cuando el banco no titula la tabla (fecha, comercio, monto y cuota reconocidos por el renglón) y la plantilla guardada del banco, que se comparte entre cuenta y tarjeta, ya no se come la tabla | ✅ |
| 8.6 | La cartola en el Excel de antes (.xls): contenedor OLE y registros BIFF8 leídos a mano, con los textos compartidos, el `RK` y las fechas por estilo de celda | ✅ |
| 9.1 | Un traspaso deja de tener categoría: se lee `↔️` y «Santander → Falabella», y el editor no pide clasificarlo | ✅ |
| 9.5a | Tipo de gasto (fijo / variable / ahorro / traspaso) antes de la categoría, categorías editables en Reportes → Presupuestos, Saldos separa efectivo de tarjetas y el patrimonio suma solo la plata (base v8) | ✅ |
| 9.5b | El mes de cada cuenta partido en **fijos** (las cuotas), **variables** (los débitos sueltos) y **ahorros** (los traspasos que salen), en *Saldos* y en *Reportes* | ✅ · pendiente A34 |
| 9.2 | El mes visto desde una cuenta: chips con el logo en Movimientos y «Movimientos» en cada cuenta de Saldos | ✅ |
| 9.3 | Compras en cuotas y «Cuotas por pagar»: la cartola lee la cuota de Santander y de Falabella, guarda la cuota del mes como monto y Reportes suma lo que falta por compra (base v9) | ✅ |
| 9.6 | La deuda, el cupo y las fechas de la tarjeta leídos de su estado de cuenta, el pago de la tarjeta como traspaso en vez de ingreso y las dos patas de un traspaso enlazadas aunque vengan en cartolas distintas | ✅ |

## Qué hace hoy (Fases 1 a 9.6)

- **Captura automática**: un `NotificationListenerService` local escucha solo los paquetes de Santander, Banco Falabella (`cl.android`), MercadoPago, Tenpo, Banco de Chile y Google Wallet; el resto se ignora sin guardar nada. La app de la tienda Falabella (`falabella.com`) queda fuera a propósito: avisa compras con CMR, no movimientos de cuenta. Al conectarse, el listener revisa además las notificaciones que siguen en la barra (de las últimas seis horas): así recupera lo que se publicó mientras el servicio estaba caído por un reinicio, una actualización o el sistema matando el proceso, que por `onNotificationPosted` no llega nunca.
- **Correos del banco cuando no hay push**: Banco Falabella no avisa una transferencia por push ni la deja en su buzón interno, así que Wenagastos lee también las notificaciones de **Gmail** (`com.google.android.gm`). El remitente va en el título: si no es `Banco Falabella` **no se guarda nada**, porque el descarte ocurre antes de tocar la base. El cuerpo se lee **por campo** (`Nombre destinatario`, `Monto transferencia`, `Cuenta de origen`, `Fecha`, `Hora`) y no con patrones sueltos: el RUT y el número de cuenta del destinatario son números largos que parecerían montos, y esa cuenta no es la del usuario (la propia es la de origen). Solo se aceptan correos que anuncien un movimiento y traigan monto en pesos; promociones, resúmenes y avisos de seguridad se descartan con el motivo anotado. La hora del movimiento sale del correo (`Fecha` + `Hora`), no de la notificación, que Gmail agrupa y republica tarde. También se lee el correo de **MACHBANK** (`machbank`, `machbank.cl`), que es el único lado que dice **quién** transfirió: MACH no pone el nombre en un campo sino en la frase (*"Recibiste una transferencia de Nicolás Bustos"*), y avisa el banco de destino (`Banco destino: Banco Falabella`) y el número de la cuenta que recibió (`Cuenta destino 19834048777` → `8777`), es decir la cuenta propia. Por eso ese correo se marca `isCounterpart`: se resuelve **solo por el número** —si esa cuenta no está configurada se rechaza con el motivo, nunca se elige "la primera"— y sirve para completar un movimiento, no para crear uno en el banco del remitente. Límites: Gmail solo notifica la **bandeja de entrada** (Spam, Promociones y Notificaciones no avisan) y la cuenta tiene que ser la sincronizada en el teléfono con notificaciones encendidas.
- **Un parser por banco**: obtiene monto en CLP, comercio o destinatario, últimos 4 dígitos, si la tarjeta es de crédito o débito, y si la plata entra o sale. Los avisos de saldo, claves, promociones y resúmenes vacíos se descartan con el motivo anotado.
- **Cuenta automática**: los 4 dígitos que trae el aviso (los de la tarjeta en una compra, los **últimos 4 del número de cuenta** en una transferencia: `cuenta 000095441483` → `1483`) se cruzan por número exacto con la cuenta configurada en Ajustes. La cuenta guarda **dos campos**: `accountLast4`, el número de la cuenta (uno solo), y `cardLast4`, los de sus tarjetas separados por coma. Una tarjeta de débito **no es otra cuenta**: la plata es la de la cuenta corriente, así que compras y transferencias caen en el mismo registro y suman una sola vez. Una tarjeta de crédito sí es una cuenta propia (tiene cupo y deuda), y ahí todo es número de tarjeta.
- **Confianza**: parseo completo + cuenta conocida → **Confirmado** (suma en los totales). Si falta el comercio, la tarjeta o la cuenta → **Por revisar**: no suma en los totales, se cuenta en la tarjeta *Por revisar* del inicio y el motivo queda escrito en las notas del movimiento (se ve al abrirlo y se borra al confirmarlo).
- **Traspasos entre cuentas propias**: "Transferencia hacia tu cuenta …" entra como ingreso y "… desde tu cuenta …" como gasto, aunque el aviso no traiga verbo. Se marcan con `isTransfer` y **sin categoría**, así **no suman** en gastos, ingresos, balance ni en el gráfico por categoría: la plata no se gastó, solo cambió de cuenta. Solo cuentan como traspaso si el aviso nombra la cuenta propia y **no** trae destinatario; `Transferiste $50.000 a MARIA SOTO` o `Recibiste una transferencia de JUAN PEREZ` siguen siendo gasto e ingreso normales.
- **Origen y destino del traspaso**: al marcar *Traspaso entre mis cuentas* el editor pide **origen** y **destino** en dos filas de chips (y renombra los chips de sentido a *Sale de mi cuenta* / *Entra a mi cuenta*), y esconde las categorías: un traspaso no se clasifica. La otra punta se guarda en `transferAccountId`, así la lista se lee **↔️ Santander Cta. Cte. → Falabella Cta. Cte.** desde cualquiera de las dos patas: la que sale y la que entra muestran el mismo par origen → destino, sin "Sin categoría" en ninguna. Si el banco avisó una sola pata, la casilla **Registrar la otra pata** (marcada por defecto cuando falta) anota el movimiento espejo en la cuenta de destino, con el sentido contrario, el mismo monto y la misma fecha, y las dos comparten `transferGroupId`. Si la otra pata ya existe (mismo monto, otra cuenta, ±6 h) se enlazan y no se duplica; un movimiento del mismo monto que no sea traspaso no se toca.
- **Reglas por comercio**: cuando la categoría sugerida no es la que quieres, el editor ofrece **Recordar para este comercio** (sin marcar por defecto). La regla se guarda en `merchant_rules` con la clave normalizada del comercio (`TextNorm.key`) **y el sentido**, así el mismo nombre puede ser gasto e ingreso con categorías distintas; volver a enseñarla actualiza la fila y suma un uso, nunca duplica. El motor resuelve primero el traspaso (que no lleva categoría), después la regla del usuario y al final la semilla de `MerchantCategories`; si la categoría de la regla se borró o archivó, la regla se ignora y vuelve la semilla. En **Ajustes → Reglas por comercio** se ven ordenadas por uso, se les cambia la categoría o se olvidan.
- **Cuentas**: en Ajustes se pueden **crear**, editar y **archivar**. El alta pide nombre, institución y tipo; el color sale de la institución. Los números de 4 dígitos no se pueden repetir entre cuentas activas (el cruce de los avisos es por número exacto). Una cuenta con movimientos no se borra: se **archiva** (deja de ofrecerse al anotar y sus avisos nuevos quedan en Por revisar), porque la FK `transactions.accountId` es `CASCADE` y borrarla se llevaría el historial; solo se borra de verdad cuando no tiene movimientos.
- **Duplicados**: hash SHA-256 (institución + monto + **sentido** + **número de cuenta** + comercio + ventana de 5 min) y búsqueda por monto y sentido en ±5 min. El sentido y la cuenta entran al hash porque un traspaso del mismo monto en el mismo minuto sale de una cuenta y entra a otra: son dos movimientos, no un duplicado. La fuente es la **institución** (`BankSource`), no el paquete: el mismo traspaso puede llegar por push (`cl.android`) y por el correo de Gmail, y no se duplica. La captura corre serializada (un `Mutex` en el motor), así dos avisos simultáneos no pasan los dos la revisión antes de guardarse. Si Google Wallet avisa primero, el aviso del banco **completa** ese movimiento (cuenta, comercio, estado, hash) en vez de duplicarlo; si el banco llega primero, Wallet se descarta y no lo pisa. Lo mismo vale entre el push del banco y el correo de la contraparte: si al movimiento que ya está le falta el nombre, el aviso que llega lo **completa** (nombre, categoría, estado, hash) aunque hayan pasado hasta 30 min —el correo puede demorar—, y si el que está tiene nombre, el nuevo se descarta. Esa ventana ancha solo se usa cuando a alguno de los dos le falta el nombre (lo dice `MerchantQuality`), así que dos compras iguales del mismo monto en la misma media hora siguen siendo dos movimientos.
- **Diagnóstico** (Ajustes → "Ver últimos avisos"): texto crudo, resultado (registrado / por revisar / duplicado / completado / otra app / no es un movimiento) y detalle. La bitácora se recorta sola a las últimas 200 filas. Arriba de la lista va **"Apps de los bancos"**: una fila por fuente con su paquete, si está instalada, si está habilitada y si puede publicar avisos (`AppOpsManager.POST_NOTIFICATION`; `MODE_DEFAULT` cuenta como permitido, que es lo que responde el teléfono cuando nadie lo tocó), más un botón que abre los ajustes de notificaciones de esa app. Se relee al volver a la pantalla, así que apagar y encender un permiso se ve sin reiniciar. Es la comprobación que faltó cuando el retiro de Falabella no apareció: la app del banco estaba instalada como `cl.android` y la de la tienda deshabilitada, y desde la app no se veía ninguna de las dos cosas. Verificado en el A34: Santander, Banco Falabella (`cl.android`), MercadoPago y Google Wallet salen **Lista**, y Banco de Chile **Deshabilitada** (Tenpo, medida como deshabilitada ese día, hoy sale **Lista**) —lo mismo que responde `adb shell pm list packages -d`—, con el botón abriendo la pantalla de notificaciones de esa app.
- **Aviso al anotar**: cuando la captura anota un movimiento, `MovementNotifier` lo publica en la barra (*Wenagastos · FARMACIA AHUMADA · Salud · -$7.890*: el título es el nombre de la app y no «Gasto anotado», porque en la cortina convive con el aviso del mismo banco; la descripción lleva comercio, categoría y el monto con signo, y termina en *· Por revisar* si el aviso venía incompleto). Sale por `CaptureEngine.onSaved`, así que avisa solo lo **nuevo**: un duplicado o un aviso que apenas completa una fila que ya estaba no avisan. En la pantalla de bloqueo manda el ajuste del teléfono, no la app: el aviso lleva una versión pública genérica (*Nuevo movimiento*) que sale cuando se elige *ocultar contenido sensible*, pero con *mostrar contenido sensible* encendido se lee la línea completa, monto incluido, y desde Android 11 la app no puede forzarlo. El permiso de avisos de Android 13+ se pide una vez al abrir la app, y solo si el acceso a notificaciones —el de la captura— ya está encendido.
- **Aviso en Inicio**: si el permiso de notificaciones está apagado aparece la tarjeta *La captura está apagada* con botón **Activar**; se va sola al volver de los Ajustes del sistema.
- **Inicio**: gasto total del mes, ingresos, balance, pendientes por revisar, saldo **por cuenta** con el logo de su banco, top 5 categorías con barra de proporción y los últimos movimientos del mes elegido. Navegación por mes (‹ ›); la cabecera de la lista dice qué se ve (*6 de 23 movimientos · Octubre de 2026*) y **Ver movimientos** abre la lista completa en ese mismo mes. Abajo, el bloque **+ Agregar movimiento**.
- **Movimientos**: lista del mes agrupada por día (formato chileno `vie 20 nov`), con total gastado por día; abre en el mes que le pasa Inicio y el bloque **+ Agregar movimiento** va debajo de los chips de cuenta y antes de la lista.
- **Los cuatro tabs**: Inicio, Movimientos, Reportes y Ajustes. Tocar el tab en el que ya se está no hace nada, y 🏠 siempre vuelve a Inicio —antes aterrizaba en Movimientos, ver Fase 8.1—.
- **Reportes** (cuarta pestaña 📊): dona de gastos por categoría con leyenda de porcentajes y el detalle al tocar una categoría (sus movimientos del mes, con acceso al editor), más un gráfico de barras de gastos e ingresos de los últimos 6 meses que sirve para saltar de mes. Arriba, gastos / ingresos / balance / **promedio diario** (en el mes en curso divide por los días corridos). Todo se calcula en Kotlin desde los movimientos del mes, con la misma regla del inicio: no cuentan los movimientos *Por revisar* ni los traspasos, y lo que no tiene categoría aparece como **Sin categoría** para que las partes sumen 100 %.
- **Presupuestos**: en Reportes se le pone un tope mensual a cualquier categoría de gasto (Guardar / Quitar / Cancelar), y la tarjeta muestra *Presupuestado vs gastado* con el total y cada categoría ordenada por avance. El semáforo es **OK** bajo el 80 %, **ámbar** desde el 80 % y **rojo** al llegar al 100 % ("Te quedan $X" / "Te pasaste $X"). El presupuesto vive en `categories.monthlyBudget`, que existe desde la versión 1 de la base (hoy v9).
- **Aviso de presupuesto en Inicio**: cuando alguna categoría del mes alcanza el 80 % del tope aparece la tarjeta *Presupuestos* con la barra y lo que queda, y un atajo a Reportes. El aviso se calcula en vivo (no se guarda estado), así que editar o borrar un movimiento lo corrige al instante, y si no hay presupuestos alcanzados la tarjeta no ocupa espacio.
- **Nuevo/editar movimiento**: monto, comercio, cuenta, categoría (chips filtrados por gasto/ingreso) y fecha con calendario Material 3. El interruptor **Traspaso entre mis cuentas** marca el movimiento como traspaso y cambia los chips a las categorías de traspaso; en ese caso la cuenta se elige dos veces (**origen** y **destino**) y aparece la casilla de la otra pata. Se puede eliminar al editar.
- **Ajustes**: permiso de captura, cuentas (crear, editar, archivar, **unir** y los números que aparecen en sus avisos), **Documentos de cuenta** (importar la cartola de la cuenta corriente, el estado de cuenta de la tarjeta o los últimos movimientos) y **Datos** (exportar, respaldar y restaurar), **bloqueo al abrir**, categorías y nota de privacidad.
- **Documentos de cuenta** (Ajustes → *Documentos de cuenta* → *Importar documento*): se elige la cuenta y el archivo del banco —CSV, **PDF** o **Excel** (`.xlsx` y el `.xls` de antes)—; lo que ya estaba se completa en vez de duplicarse y el saldo del cierre queda como corte de esa cuenta. Detalle en las Fases 8, 8.2 y 8.6.
- Datos iniciales: Santander Cta. Cte. (número `1483` + débito `4321`), Santander MC Platinum Latam (`5566`), Falabella Cta. Cte. (`8777`), Falabella CMR (`7788`) y MercadoPago + 18 categorías chilenas (Supermercado, Bencina, Delivery, Servicios básicos, Suscripciones, …). No hay cuentas de débito sueltas: la tarjeta vive adentro de su cuenta.
- Cifrado en reposo: la base va cifrada con **SQLCipher** (AES-256) y la llave vive en el Keystore de Android. Ver *Fase 5.1* más abajo.

## Compilar y probar

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home   # el `java` del sistema es 8 y Gradle pide 11 o más

./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew :app:testDebugUnitTest
```

Requisitos en el teléfono: Opciones de desarrollador + Depuración USB activadas.

Las pruebas de unidad corren en la JVM y no tocan la base. Las instrumentadas desinstalan la app y se llevan la base y su llave: solo con `ANDROID_SERIAL` apuntando a un **emulador**, nunca al teléfono.

Cada escenario —emulador, captura por aviso, exportar, importar la cartola, cifrado— tiene su receta en [docs/pruebas.md](docs/pruebas.md).

## Privacidad

- Sin permiso `INTERNET`: la app no puede enviar datos a ningún lado.
- `allowBackup="false"`: sin respaldos automáticos a la nube.
- Los datos viven en el almacenamiento privado de la app.
- La base va **cifrada con SQLCipher** y la llave (32 bytes al azar) está envuelta con una clave del **Android Keystore** que no se puede exportar: copiar `wenagastos.db` a otro lado no sirve de nada. La llave no se puede recuperar; si se pierde, solo queda restaurar un respaldo `.wena`.

## Convenciones

- Paquetes: `cl.wenasea.wenagastos.<feature>` (`ui`, `data`, `domain`, `capture`, `importexport`).
- Montos en `Long` en pesos chilenos, sin decimales (`TransactionEntity.amount`).
- Fechas: `epoch millis` en zona `America/Santiago`; se formatean con `java.time`.
- Esquemas Room exportados en `app/schemas/` (necesarios para las migraciones futuras). La versión 3 agrega `transactions.transferAccountId` + su índice con una `AutoMigration` 2 → 3; la versión 4 agrega `merchant_rules` (índice único `merchantKey + direction`, FK a `categories` con `SET_NULL`) con una `AutoMigration` 3 → 4. La **versión 5** (Fase 6) parte `accounts.last4` en `accountLast4` + `cardLast4` y cambia el índice a `institution + kind + accountLast4`: como `minSdk 26` no tiene `DROP COLUMN`, es una migración **manual** (`MIGRATION_4_5`) que recrea la tabla. La **versión 6** (Fase 7) agrega `account_snapshots` y su índice `accountId + asOf` con una `AutoMigration` 5 → 6. La **versión 7** (Fase 7.1) agrega `accounts.creditLimit`, `statementDay` y `paymentDay` (nullables) con una `AutoMigration` 6 → 7. La **versión 8** (Fase 9.5) agrega `categories.nature` con `DEFAULT 'VARIABLE'` y, en la misma `MIGRATION_7_8`, marca las fijas por nombre y agrega las categorías que faltaban con un `WHERE NOT EXISTS` por nombre. La **versión 9** (Fase 9.3) agrega `transactions.installmentNumber`, `installmentTotal` y `originAmount` (nullables) con una `AutoMigration` 8 → 9. El respaldo anota en `schema` la versión con la que se escribió y su propio `version` (hoy 6).
- La normalización de texto (`TextNorm`) vive en `domain`, porque la usan tanto `capture` como los repositorios.

## Problemas conocidos

- **Android 11 esconde los paquetes que la app no declara**: el diagnóstico nuevo mostró *No instalada* para los seis bancos del A34 aunque los seis estaban instalados, porque `getApplicationInfo` responde `NameNotFoundException` cuando el paquete no es visible. Se arregla declarándolos en `<queries>` del manifiesto —uno por uno, no `QUERY_ALL_PACKAGES`—, y sin esa lista cualquier pantalla que pregunte «¿está instalada?» miente. Es la versión en la app del mismo error que costó el retiro de Falabella, solo que esta vez lo dijo una pantalla en vez de un silencio.
- **El APK de release pesa 9,1 MB** (R8 + `shrinkResources`; el debug ronda los 18 MB): SQLCipher trae su SQLite compilado para `arm64-v8a`, `armeabi-v7a`, `x86` y `x86_64`. ABI splits o un App Bundle lo recortarían más el día que importe; hoy es un solo teléfono y el release todavía no está firmado.
- **Si se pierde la llave** (se borran los datos de la app, se cambia de teléfono sin respaldo, o el Keystore se resetea), la base cifrada no se puede abrir. La app lo detecta y ofrece *Empezar de cero* para después restaurar un `.wena`.
- **Avisos que nunca se registran**: la captura solo ve la notificación en el instante en que el sistema la publica. Si el teléfono estaba **apagado**, el permiso de acceso a notificaciones estaba revocado o la app estaba detenida, ese movimiento no existe para la app y **no hay forma de recuperarlo** (no hay `INTERNET`, no se leen SMS y no hay `getActiveNotifications`, `WorkManager` ni `BOOT_COMPLETED` que lo busquen después). Si el teléfono solo estaba sin señal, la push del banco llega al reconectar y sí se registra; un **SMS** del banco, en cambio, no se lee. Lo perdido se anota a mano con el botón **+**.
- **La app del banco puede tener un paquete que no nombra al banco**: la captura depende de que exista un canal, y buscar el canal por nombre de paquete engaña. Pasó en el A34 con un retiro de la tarjeta Falabella: se concluyó que **no estaba instalada la app de Banco Falabella** porque ningún paquete se llamaba así, pero estaba instalada desde agosto como **`cl.android`** (el id genérico que deja el framework Technisys; label `Banco Falabella`, v18.46), habilitada y con permiso de notificaciones. El fallo era de Wenagastos: `cl.android` no estaba en `BankSource` y el listener descartaba el aviso en el primer `return`, sin dejar rastro en Diagnóstico. **Se identifica la app por su label, no por el id**: `adb shell pm path <paquete>` + `adb pull` + `aapt2 dump badging` (`application-label:`). Y para que la push llegue, la app tiene que estar **con sesión iniciada**. El resto de las comprobaciones sigue igual: `adb shell pm list packages -u` (¿está?), `pm list packages -d` (¿deshabilitada?), `appops get <paquete> POST_NOTIFICATION` (¿puede avisar?) y `content query --uri content://sms/inbox` (¿hay SMS del banco? Banco Falabella no manda SMS de movimientos: en 2.620 de la bandeja solo 7 eran del banco y todos códigos de seguridad). La app de la tienda (`com.falabella.falabellaApp`, label `Falabella`) quedó **fuera de la captura**: solo avisa compras con CMR, no movimientos de cuenta, y confundirla con el banco fue el origen de todo este lío.
- **Una app deshabilitada se ve igual que un banco sin avisos**: si la app está **deshabilitada** o **sin permiso de notificaciones** — lo típico en apps preinstaladas que nunca se abrieron — el sistema descarta el aviso *antes* de que el listener lo vea, y en **Diagnóstico** no queda ni rastro. Se comprueba con `adb shell pm list packages -d` y `adb shell appops get <paquete> POST_NOTIFICATION`; se arregla abriendo la app una vez y aceptando sus notificaciones (`pm install-existing --user 0 <paquete>` y `pm grant <paquete> android.permission.POST_NOTIFICATIONS` también sirven por adb; en el A34 Knox rechaza `pm enable`, pero `pm install-existing` sí pasó). La app tiene que estar **con sesión iniciada** para que el banco le mande la push.
- **Las pruebas instrumentadas borran los datos del teléfono**: `connectedDebugAndroidTest` desinstala la app al terminar, y desinstalar se lleva la base cifrada y la llave del Keystore. En el emulador da lo mismo; en el A34 —el teléfono de verdad— es perder los movimientos, y no hay forma de recuperarlos salvo un `.wena` en *Descargas*. Correrlas siempre con `ANDROID_SERIAL=emulator-5554`.
- **Un banco con dos formatos comparte una sola plantilla**: la plantilla deducida se guarda **por institución** (`cartola_FALABELLA`), no por cuenta. Falabella tiene la cuenta corriente y la tarjeta de crédito bajo la misma institución, así que al importar una se olvida la otra y la siguiente importación vuelve a deducirla: se lee bien, pero pierde el atajo. Y ojo con lo que costó: la plantilla de la cuenta corriente (`Cargo`/`Abono`, sin monto) *calzaba* con la cabecera de la tarjeta por la fecha y la descripción, y dejaba sus 101 filas sin leer; por eso `matches` ahora exige también una columna de plata. Guardar dos plantillas por institución —una por tipo de cartola— queda para cuando moleste la re-deducción.
- **La CMR queda $1.415 arriba del banco** (23-11-2026): el disponible de las dos tarjetas suma **$1.749.487** contra los **$1.748.072** de la página de Falabella. La deuda de la CMR se reconstruye con sus movimientos —el corte del resumen es del 04-11— y da **$19.994** por encima de la cifra «al 21-11» del banco y **$21.409** por encima de la de hoy, o sea que hay **una compra de $1.415 posterior al 21-11** que ningún archivo importado trae. No es un error de importación: se cierra con la lista de últimos movimientos de la CMR o con los movimientos del 22 y 23 en un `.wena`.
- **Un aviso descartado no siempre deja rastro**: `CaptureEngine.process` vuelve `IGNORED`
  **antes** de escribir en la bitácora cuando el aviso llega sin texto o el paquete no está
  en `BankSource`, así que un fallo de captura se ve igual que «no hubo movimientos»: el
  28-11-2026 no se anotó ninguna compra con CMR y el 02-12-2026 una promo de Black Friday
  de MercadoPago se anotó como movimiento. El teléfono no ayuda después: `logcat` es un
  anillo de minutos y `dumpsys notification` archiva un par de días.
- **Gradle no ve los cambios de archivos** (el daemon cachea el sistema de archivos y responde `UP-TO-DATE` aunque el código cambió). Solución:

  ```bash
  ./gradlew --stop && ./gradlew :app:assembleDebug --no-daemon
  ```

## Siguiente

La hoja de ruta viva —R1–R4 con su contexto mínimo, backlog y dependencias— vive en
[docs/roadmap.md](docs/roadmap.md). La crónica de lo hecho está en
[docs/fases.md](docs/fases.md).

Ahora toca **R1, la puerta del A34**: cerrar los dos avisos perdidos (la compra CMR del
28-11 y la promo de MercadoPago del 02-12), revisar los 8 movimientos por revisar y
verificar 9.6, 9.5b, 9.3, el aviso de la barra y *Borrar movimientos*. Recetas en
[docs/pruebas.md](docs/pruebas.md).

## Documentos

| Documento | Qué guarda |
|---|---|
| `README.md` | Qué es Wenagastos, cómo se compila, la tabla de estado por fase y los problemas conocidos; resume y enlaza. |
| `docs/roadmap.md` | La hoja de ruta viva: R1–R4 con su contexto mínimo, backlog y dependencias. |
| `docs/estado.md` | El ahora: fase en curso, último verificado, hechos del código que cuestan redescubrir y pendientes vigentes. |
| `docs/fases.md` | La crónica: por qué cada fase existe y qué se verificó entonces. |
| `docs/pruebas.md` | Cómo probar cada escenario a mano. |
| `docs/diseno.md` | El sistema visual. |

Cada dato vive en un solo documento. Si algo se repite, se corrige el que lo posee y se borra la copia.
