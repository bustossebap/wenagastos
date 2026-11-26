# Estado — Wenagastos

actualizado: 2026-11-26 · base **v9** (`app/schemas` tiene `1.json` … `9.json`) ·
`versionName 0.6.1` / `versionCode 7` en `app/build.gradle.kts`, por confirmar si
van retrasados respecto de las fases 9.x.

Instantánea, no historial: lo que se cierra se borra. Techo: ~120 líneas.

**Cuándo se actualiza:** solo si cambia la fase, el objetivo, la arquitectura, un
comportamiento no obvio del código, un bug, un resultado verificado o los
próximos pasos. Un arreglo menor no toca este archivo. La hoja de ruta acordada
vive en el README (`## Siguiente`); aquí solo lo que está en curso.

## Ahora
- Cerradas en código: **9.6, segunda mitad** (las dos patas del traspaso) y
  **9.5b** (el desglose fijo / variable / ahorro en *Saldos* y en *Reportes*).
  Ninguna de las dos está verificada en el A34.
- El siguiente paso de la hoja de ruta es **9.4**, el saldo corrido del mes. No
  hay código: el flujo de *Movimientos* no observa `account_snapshots`
  (`ui/ledger/LedgerViewModel.kt`) y falta decidir qué es «saldo» en una tarjeta
  de crédito y qué pasa con el filtro «Todas».
- La vuelta al A34 ya tiene receta: `docs/pruebas.md` → *Probar los traspasos y
  el desglose del mes*.

## Último verificado
- Suite completa (26-11-2026): **359 pruebas en la JVM, 0 fallas, 0 errores**
  (`:app:testDebugUnitTest` con JDK 21, 35 clases). Sin `JAVA_HOME` apuntando al
  JDK 21 la corrida ni siquiera configura: el `java` del sistema es 8.
- Aviso de la barra verificado **en el teléfono** (26-11-2026, APK debug): un aviso
  de prueba de Santander queda *Por revisar* y publica *Wenagastos · FARMACIA
  AHUMADA · Salud · -$7.890 · Por revisar*; repetir el mismo aviso sale *duplicado*
  y la barra no cambia; el toque abre `MainActivity`; y **Ajustes → Avisos de los
  bancos → Ver últimos avisos** llega a la bitácora. En la misma pasada un aviso real
  de Santander (*¡Subiste de nivel! … Puntos Rewards*) quedó *no es un movimiento*.
- Cartolas reales importadas en la JVM (24-11-2026), suma de *Cuotas por pagar*:
  CMR facturada **6 compras, $177.829**; Excel de «últimos movimientos» de la CMR
  **7 compras, $197.823**; estado de cuenta de la tarjeta Santander **8 compras,
  $256.811**. Los dos pagos de la CMR entran como traspaso (`pagos=2`).
- **Nada del 9.6 segunda mitad ni del 9.5b está verificado en el A34**: falta
  reimportar la cartola de noviembre y ver los traspasos como traspasos, las patas
  enlazadas y los tres números del desglose.

## Hechos del código que cuestan redescubrir
- El saldo no se guarda: se calcula con el último corte (`account_snapshots`) más
  los movimientos confirmados posteriores.
- Un traspaso mueve el saldo de las dos cuentas pero no el patrimonio, y no lleva
  categoría; la deuda de una tarjeta no resta del patrimonio.
- La captura por aviso y la cartola comparten la deduplicación; la cartola cruza
  por cuenta + monto + sentido en el día, no por `dedupeHash`.
- Al **reengancharse el servicio** de escucha —lo que pasa al reinstalar el APK—, la
  captura vuelve a leer los avisos que siguen vivos en la barra. Si entre uno y otro
  pasaron más de 5 min, el sello cambia de ventana y el mismo texto del banco se
  anota **otra vez**, con la hora del reenganche y no la del aviso. No es un
  duplicado del banco: es una segunda pasada.
- Los dos desgloses —`fixedExpensesByAccount` / `variableExpensesByAccount` /
  `savingsByAccount` en *Saldos* y las tres de *Reportes*— miran los débitos crudos
  con `Reports.confirmedDebits` (privado), no `counted` ni `monthSpendByAccount`:
  esos dos descartan los traspasos, y filtrarlos después daba ahorros en $0. El
  mismo bug, dos veces.
- Clasifican igual y **suman distinto**: *Reportes* todas las cuentas (tarjetas
  incluidas, es el mismo mes del encabezado) y *Saldos* solo `cash`
  (`BalancesViewModel.totalFixed` y compañía), porque ahí acompañan al patrimonio.
  Los números no tienen por qué coincidir; la clasificación, sí.
- Un traspaso importado se guarda **sin pareja** y se enlaza al final de la
  importación (`TransactionRepository.findUnlinkedLeg`: mismo monto, sentido
  contrario, otra cuenta, ±3 días); sin pareja anotada, nunca se enlaza.
- La columna de cuotas del estado de cuenta de la **tarjeta Santander** trae **la
  fecha de compra** (`05/06/2026`), no un `05/06`: el total sale de
  `MONTO ORIGEN / VALOR CUOTA` con `Installments.total` —tolera dos pesos por cuota
  de redondeo— y el número de cuota queda `null` («en 6 cuotas») antes que
  inventarlo. Sin eso, cada compra entraba con el precio completo, mes tras mes.
- La misma cartola en PDF **pierde la fila del pago** (326.759): viene desalineada y
  `StatementImport` la descarta (`filas=26 salto=1`). El `.xlsx` que se importa lo
  arma el usuario a mano desde «últimos movimientos»: no hay uno oficial.
- Reimportar una cartola **completa la cuota** de un movimiento ya anotado
  (`StatementImportRepository.complete`); sin eso, reimportar no cambiaba nada.
- Del Excel manual **no se copia el bloque «Pendientes de confirmación»**: son
  avisos con el monto de antes de confirmar. Cinco de las ocho filas del 26-11 se
  cruzan solas al reimportar, pero las tres de Red Movilidad entraron a **700** y la
  buena es **815**: el cruce exige monto exacto (`findAllNearbyIn`), así que
  copiarlas deja **$2.130 de más** y ninguna reimportación lo corrige.
- La captura **anuncia lo que anota** (`CaptureEngine.onSaved` →
  `MovementNotifier`, canal *Movimientos anotados*): solo movimientos nuevos, nunca
  duplicados ni `MERGED`. Lleva `VISIBILITY_PRIVATE` con una versión pública
  genérica, pero eso **no** esconde el monto en la pantalla de bloqueo: cuál se ve
  lo decide el ajuste del teléfono, y con «mostrar contenido sensible» encendido
  (el A34) sale la línea completa. El título es el nombre de la app y no «Gasto
  anotado»: la descripción lleva `comercio · categoría · monto` con signo, para no
  confundirse con el aviso del mismo banco en la cortina. El permiso de avisos de
  Android 13+ se pide en `MainActivity` una vez por arranque y solo si el acceso a
  notificaciones ya está encendido.
- *Ver últimos avisos* volvió a **Ajustes**: desde que Ajustes perdió su sección de
  captura, la pantalla solo se alcanzaba desde Inicio y solo **con la captura
  apagada**, así que con todo funcionando no había cómo mirarla.
- Las promociones se filtran **por frase, no por la palabra suelta**: se agregó «de
  regalo» (MercadoPago anotaba «$3.000 de regalo…» como gasto), «ganaste», «cupón»
  y «obtén $». «Regalo» a secas no rechaza: una tienda de regalos es un gasto real.
- Las gráficas y las teclas son dibujo a mano: no hay librería de gráficos.

## Pendientes vigentes
- En la base del A34 las compras en cuotas de la tarjeta Santander están
  **duplicadas**: la fila buena (`VALOR CUOTA`, 4.498 / 11.249 / …) y un fantasma
  con el precio completo (26.990, 134.990, …) que dejó la importación vieja.
  Reimportar no borra el fantasma —otro monto—: se van con *Ajustes → Datos →
  Deshacer la última*, repetido por cada importación vieja. Borrar la cuenta no es
  salida: la FK `transactions.accountId` es `CASCADE` y se lleva el historial, así
  que la app archiva en vez de borrar cuando hay movimientos.
- Los dos «Ingreso» de la CMR (**214.084** y **415.773**, «PAGO TARJETA CMR»)
  vienen de una importación anterior al arreglo del pago de la tarjeta: la cartola
  real ya entra como traspaso (`pagos=2`). Reimportar noviembre los convierte.
- Verificar en el A34, con `docs/pruebas.md`: 9.6 segunda mitad, el desglose de
  *Saldos* y el de *Reportes*, y la tarjeta de cuotas del 9.3 ($177.829 por pagar).
  Límites conocidos del desglose: «fijo» es la **cuota**, no la naturaleza FIJO de
  la categoría, y el pago de la tarjeta cae en **Ahorros** porque también es un
  traspaso.
- Avisos reales de los seis bancos: la calibración sigue en curso según el README.
- El README (`## Siguiente`) repite, condensada, la crónica de las fases 5.1, 5.2,
  7.1, 8.x y 9.x que ahora vive en `docs/fases.md`. Falta decidir si se recorta a
  la hoja de ruta.

## Próximos pasos
1. A34: limpiar los fantasmas con *Deshacer la última*, reimportar noviembre y recorrer
   `docs/pruebas.md`: cierra 9.6, 9.5b, la pantalla de cuotas y el aviso de la barra.
2. 9.4 saldo corrido del mes: decidir alcance (solo por cuenta, tarjeta = deuda,
   «Todas» sin saldo) antes de escribir código.
3. Después: 9.7 reportes por cuenta —el desglose de 9.5b con un parámetro— y 9.8
   gastos fijos recurrentes con proyección.

## Archivos calientes (solo si la tarea es de esta fase)
- `ui/balances/`: `BalancesViewModel.kt`, `BalancesSummaryCard.kt`,
  `BalancesScreen.kt` · `ui/reports/`: `ReportsViewModel.kt`, `ReportsScreen.kt`
  (`MonthBreakdownCard`).
- `domain/Balances.kt` · `domain/Reports.kt` (`confirmedDebits` y las tres del
  desglose).
- Pruebas que fijan el contrato: `domain/BalancesTest.kt`,
  `domain/ReportsTest.kt`.
