# Estado — Wenagastos

actualizado: 2026-12-02 · base **v9** (`app/schemas` tiene `1.json` … `9.json`) ·
`versionName 0.6.1` / `versionCode 7` en `app/build.gradle.kts`, por confirmar si
van retrasados respecto de las fases 9.x.

Instantánea, no historial: lo que se cierra se borra. Techo: ~120 líneas.

**Cuándo se actualiza:** solo si cambia la fase, el objetivo, la arquitectura, un
comportamiento no obvio del código, un bug, un resultado verificado o los
próximos pasos. Un arreglo menor no toca este archivo. La hoja de ruta acordada
vive en el README (`## Siguiente`); aquí solo lo que está en curso.

## Ahora
- Cerradas en código: **9.6, segunda mitad** (las dos patas del traspaso) y **9.5b** (el
  desglose fijo / variable / ahorro en *Saldos* y en *Reportes*), todavía sin verificar
  en el A34.
- Las cinco pantallas de esta vuelta quedaron **vistas en el A34** el 26-11-2026 (APK
  debug con `install -r`, datos intactos): el detalle **Tarjetas de crédito** (ruta
  `cards`, `ui/balances/CreditCardsScreen.kt`), los bloques de *Inicio* («Efectivo» con
  «Ver cuentas», cupo total y «Ver tarjetas», disponible en negro y deuda en rojo), el
  botón de agregar movimiento pegado a los chips de *Movimientos*, el héroe de *Gastos
  del mes* en salvia dentro del tema claro y el diálogo **Borrar movimientos** de la
  tarjeta Santander, que contó 37 movimientos y se canceló: el borrado en sí no se
  ejecutó sobre los datos reales.
- **La base del A34 quedó vacía** el 26-11-2026 y el historial se está reconstruyendo:
  el 27-11-2026 quedaron importados 1483, 7888, la MC Platinum y la CMR (98 + 65
  movimientos), y **falta Falabella Cta. Cte. 8777**. La regla que ordena el resto sigue
  siendo importar **por cuenta y del más viejo al más nuevo**, porque el cierre solo
  avanza (`latest.asOf < asOf`): un documento viejo importado después suma sus
  movimientos pero no corrige el saldo. Qué documento pide cada cuenta y en qué orden,
  en `docs/pruebas.md` → *Probar la importación de un documento de cuenta*.
- La importación dejó de vivir dentro de «Datos»: ahora es la tarjeta **Documentos de
  cuenta** (`ui/settings/StatementsCard.kt`), arriba de «Datos», con el nombre que le
  da el banco a cada archivo —cartola, estado de cuenta, últimos movimientos— y una
  pista por tipo de cuenta en el selector.
- El siguiente paso de la hoja de ruta es **9.4**, el saldo corrido del mes. No hay
  código: el flujo de *Movimientos* no observa `account_snapshots`
  (`ui/ledger/LedgerViewModel.kt`) y falta decidir qué es «saldo» en una tarjeta de
  crédito y qué pasa con el filtro «Todas».
- La vuelta al A34 ya tiene receta: `docs/pruebas.md` → *Probar los traspasos y el
  desglose del mes*.

## Último verificado
- Importación del `.xls` en el A34 (27-11-2026, APK debug con `install -r` sobre los
  datos): 8777 avisa *«Anoté 20 movimientos… el saldo que informa quedó como cierre»*,
  *Saldos* pasa a «3 de 3 cuentas con saldo» y la fila queda *saldo al 26-11-2026
  (cartola), 1 movimiento después* en **$819.634**; el pago CMR se lee
  `↔️ Traspaso 8777 → CMR` y no suma en gastos.
- Suite completa (02-12-2026): **378 pruebas en la JVM, 0 fallas, 0 errores**
  (`:app:testDebugUnitTest` con JDK 21, 39 clases). Sin `JAVA_HOME` apuntando al
  JDK 21 la corrida ni siquiera configura: el `java` del sistema es 8. Las nuevas de
  esta vuelta incluyen `importexport/XlsTest` (el Excel viejo leído byte por byte:
  una cartola de cinco columnas de punta a punta, la mini cadena, los `RK` y las
  fechas por estilo, la celda vacía, el texto con formato y el texto partido en un
  `CONTINUE`, y los libros que no se leen),
  `domain/SpendingTest` (la regla única del gasto), `ui/balances/BalancesUiStateTest`
  (el desglose suma solo efectivo) y la validación de cuota compartida en
  `domain/InstallmentsTest`. Las pantallas nuevas no tienen prueba: son Compose y se
  miran en el A34.
- La **release ya sale minificada** (R8 + `shrinkResources`, con los *keep* de los
  enums porque Room y `SharedPreferences` los guardan por nombre): **9,1 MB** contra
  ~18 MB del debug. Firmada con la llave de debug y **abierta en `wena36`**
  (02-12-2026): la base SQLCipher y Room abren y **Inicio, Saldos y Ajustes** cargan igual.
  Antes de distribuirlo hay que repetir esa instalación en el A34. `gradle.properties` activa
  la *configuration cache* (reutiliza el grafo en ~1 s).
- La tarjeta **Documentos de cuenta**, **vista en el A34** (27-11-2026, APK debug con el
  teléfono desbloqueado): queda arriba de *Datos*, el selector lista las cinco cuentas
  con su pista («Cartola o últimos movimientos» en corrientes, «Estado de cuenta o
  últimos movimientos» en tarjetas) y el aviso sale **en esa tarjeta**, no en *Datos*.
  En la misma pasada se importaron cinco documentos desde `/sdcard/Documents/Bancos`
  (`1483` y `7888` de Santander, `6614` de la MC Platinum, y los dos `8400` de la CMR)
  y cada aviso fue el esperado: 17, 8, ninguno nuevo, 98 y 65 movimientos; los cortes
  de tarjeta quedaron en $1.147.430 y $1.125.363.
  El `.xls` de Falabella 8777 (`reportCollection.xls`, contenedor OLE de los noventa)
  ya se lee (Fase 8.6) y **quedó importado en el A34** el 27-11-2026: *«Anoté 20
  movimientos. 1 movimiento era un traspaso…»*, cierre **$840.634** al 26-11 y la
  cuenta pesa **$819.634** porque después del cierre entró un cargo de $21.000 del 27
  que la cartola no trae. Ya no queda ninguna cuenta sin saldo.
- Aviso de la barra verificado **en el teléfono** (26-11-2026, APK debug): un aviso
  de prueba de Santander queda *Por revisar* y publica *Wenagastos · FARMACIA
  AHUMADA · Salud · -$7.890 · Por revisar*; repetir el mismo aviso sale *duplicado*
  y la barra no cambia; el toque abre `MainActivity`; y **Ajustes → Avisos de los
  bancos → Ver últimos avisos** llega a la bitácora. En la misma pasada un aviso real
  de Santander (*¡Subiste de nivel! … Puntos Rewards*) quedó *no es un movimiento*.
- Las cinco pantallas nuevas, **vistas en el A34** (26-11-2026, APK debug con
  `install -r`; la base cifrada quedó intacta y `logcat -b crash` vacío): *Inicio* con
  «Efectivo **$858.634**» = 18.000 + 0 + 840.634 de las tres cuentas y el bloque de
  tarjetas con cupo total **$1.727.882** = 1.390.795 + 337.087 de disponible;
  *Tarjetas de crédito* con deuda total **$1.882.118** = 1.109.205 + 772.913, cupo total
  **$3.610.000** y por tarjeta el corte del banco (Santander: dice cupo utilizado
  1.435.964 y la deuda es 1.109.205 por el pago posterior); el diálogo *Borrar
  movimientos* de la Santander contando **37 movimientos** —se canceló, no se borró—; y
  `+ Agregar movimiento` a ancho completo bajo los chips, sin tapar el último renglón.
- Cartolas reales importadas en la JVM (24-11-2026), suma de *Cuotas por pagar*:
  CMR facturada **6 compras, $177.829**; Excel de «últimos movimientos» de la CMR
  **7 compras, $197.823**; estado de cuenta de la tarjeta Santander **8 compras,
  $256.811**. Los dos pagos de la CMR entran como traspaso (`pagos=2`).
- **Nada del 9.6 segunda mitad ni del 9.5b está verificado en el A34**: falta
  reimportar la cartola de noviembre y ver los traspasos como traspasos, las patas
  enlazadas y los tres números del desglose.

## Hechos del código que cuestan redescubrir
- El saldo no se guarda: se calcula con el último cierre (`account_snapshots`) más
  los movimientos confirmados posteriores.
- Un traspaso mueve el saldo de las dos cuentas pero no el patrimonio, y no lleva
  categoría; la deuda de una tarjeta no resta del patrimonio.
- El aviso del trabajo de archivo sale en la tarjeta que lo provocó
  (`SettingsUiState.noticeFromDocuments`): importar y deshacer avisan en «Documentos de
  cuenta»; exportar y restaurar, en «Datos». Sin eso, el aviso queda lejos del botón.
- La captura por aviso y la cartola comparten la deduplicación; la cartola cruza
  por cuenta + monto + sentido en el día, no por `dedupeHash`.
- Al **reengancharse el servicio** de escucha —lo que pasa al reinstalar el APK—, la
  captura vuelve a leer los avisos que siguen vivos en la barra. Si entre uno y otro
  pasaron más de 5 min, el sello cambia de ventana y el mismo texto del banco se
  anota **otra vez**, con la hora del reenganche y no la del aviso. No es un
  duplicado del banco: es una segunda pasada.
- Las reglas de gasto viven en `domain/Spending.kt`: `counted`, `expenses`, `income`,
  `fixed`, `variable` y `savings` reciben movimientos ya recortados por alcance y no
  repiten el filtro de estado/traspaso. *Reportes*, *Saldos*, *Tarjetas* y el
  `LedgerViewModel` delegan ahí. El desglose parte de los débitos confirmados crudos
  (`confirmedDebits`, privado): `counted` descarta los traspasos y filtrar su
  resultado daría ahorros en $0, el bug que apareció dos veces.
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
- *Borrar movimientos* (`ui/balances/BalancesScreen.kt`, `DeleteMovementsDialog`) se lleva
  **solo** las filas de `transactions` de esa cuenta: el cierre de `account_snapshots` se
  queda —el saldo vuelve a lo que dijo el banco— y la otra pata de un traspaso sobrevive en
  su cuenta. No es «deshacer la última importación», que además respeta lo corregido a mano.
  El diálogo cuenta al abrirse y no deja confirmar en 0.
- El detalle de tarjeta muestra **deuda** y **disponible** como la misma resta al revés: la
  deuda viene del corte, el disponible es cupo menos deuda —puede quedar negativo y no se
  inventa un cero— y las compras del ciclo salen de los avisos, así que pueden faltar. El
  cupo va arriba en azul porque es límite, no deuda. En *Inicio* los dos números caben en una
  línea; acá cada tarjeta tiene su bloque.

## Pendientes vigentes
- Los fantasmas de cuotas de la tarjeta Santander (`VALOR CUOTA` conviviendo con el
  precio completo) y los dos «Ingreso» de la CMR («PAGO TARJETA CMR») **ya no
  están**: se los llevó el borrado de datos del 26-11-2026. Si reaparecen al
  reimportar, se deshacen con *Deshacer la última*, una vez por cada importación
  vieja. Borrar la cuenta sigue sin ser salida: la FK `transactions.accountId` es
  `CASCADE` y se lleva el historial, así que la app archiva en vez de borrar cuando
  hay movimientos.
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
1. A34: revisar los **8 movimientos por revisar** —las seis cuentas ya tienen saldo—.
   Después, recorrer la receta de traspasos: cierra 9.6, 9.5b, la pantalla de cuotas y
   el aviso de la barra. Ahí mismo, el paso que falta de *Borrar movimientos*: respaldo
   primero y, con la tarjeta Santander, el saldo tiene que volver al cierre de la cartola
   y las otras cuentas quedar iguales.
2. 9.4 saldo corrido del mes: decidir alcance (solo por cuenta, tarjeta = deuda,
   «Todas» sin saldo) antes de escribir código.
3. Después: 9.7 reportes por cuenta —el desglose de 9.5b con un parámetro— y 9.8
   gastos fijos recurrentes con proyección.

## Archivos calientes (solo si la tarea es de esta fase)
- `ui/balances/`: `BalancesViewModel.kt`, `BalancesSummaryCard.kt`,
  `BalancesScreen.kt`, `CreditCardsScreen.kt` · `ui/reports/`: `ReportsViewModel.kt`,
  `ReportsScreen.kt` (`MonthBreakdownCard`).
- `domain/Spending.kt` (la regla única) · `domain/Balances.kt` · `domain/Reports.kt`
  (las tres del desglose).
- Pruebas que fijan el contrato: `domain/BalancesTest.kt`,
  `domain/ReportsTest.kt`.
