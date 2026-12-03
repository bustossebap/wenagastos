# Estado — Wenagastos

actualizado: 2026-12-03 · base **v9** (`app/schemas` tiene `1.json` … `9.json`) ·
`versionName 0.6.1` / `versionCode 7` en `app/build.gradle.kts`: **no se han bumpeado a
propósito**; la decisión y la firma se toman antes del release.

Instantánea, no historial: lo que se cierra se borra. Techo: ~120 líneas.

**Cuándo se actualiza:** solo si cambia la fase, el objetivo, la arquitectura, un
comportamiento no obvio del código, un bug, un resultado verificado o los próximos
pasos. Un arreglo menor no toca este archivo. La hoja de ruta vive en
`docs/roadmap.md`; aquí solo lo que está en curso.

## Ahora
- **Dos fallos de captura abiertos** (02-12-2026): las compras con CMR del sábado 28-11
  no se anotaron y una promo de Black Friday de MercadoPago entró como movimiento. El
  acceso a notificaciones sigue concedido, el listener respondió el 01-12 a las 19:03 y
  los tres canales de `cl.android` están en importancia 3, ninguno bloqueado. La causa
  pide leer la bitácora en el A34, desbloqueado.
- Cerradas en código: **9.6, segunda mitad** (las dos patas del traspaso) y **9.5b** (el
  desglose fijo / variable / ahorro en *Saldos* y en *Reportes*), sin verificar en el
  A34.
- **R1.5 buscador de Movimientos** cerrado: `domain/MovementSearch.kt` y la pantalla
  filtran por nombre, nota, monto exacto y categoría sobre el mes ya cargado, sin tocar
  Inicio ni el pareo. Smoke en `emulator-5554` (02-12-2026): buscar `lider` y `12.340`
  recorta lista, conteo y subtotales; «Sin categoría» muestra el traspaso de $415.773;
  `zzz` da «Sin resultados» con «Limpiar filtros»; cambiar de mes devuelve la categoría
  a «Todas». **Verificado en el A34** (03-12-2026): buscar `752.941` en noviembre de 2026
  devuelve el traspaso sin pareja «Traspaso Internet de Cuent…», +$752.941.
- **La base del A34** se reconstruyó tras el borrado del 26-11-2026: el 27-11 quedaron
  importados 1483, 7888, la MC Platinum, la CMR y **Falabella Cta. Cte. 8777** (`.xls`);
  **no queda ninguna cuenta sin saldo**. Se importa **por cuenta y del más viejo al más
  nuevo**, porque el cierre solo avanza (`latest.asOf < asOf`): un documento viejo
  importado después suma sus movimientos pero no corrige el saldo. Receta en
  `docs/pruebas.md` → *Probar la importación de un documento de cuenta*.
- La importación vive en la tarjeta **Documentos de cuenta**
  (`ui/settings/StatementsCard.kt`), arriba de *Datos*, con el nombre que el banco le da
  a cada archivo y una pista por tipo de cuenta.
- **R2 / 9.4 saldo corrido del mes** cerrado en código: `Balances.balanceAt` toma el
  último corte anterior al límite y suma lo confirmado; el encabezado de *Movimientos*
  muestra saldo/deuda con una cuenta elegida y «Sin saldo» si no hay corte. «Todas» y los
  meses futuros no muestran línea; el buscador no lo altera. Smoke en `emulator-5554`
  (03-12-2026): *Saldo $840.634*, *Sin saldo* en octubre y en la tarjeta sin corte, *Deuda
  $250.000* tras escribir la deuda de la MC Platinum. **Verificado en el A34**
  (03-12-2026): *Saldo $1.915* en la Cta. Cte. 1483 y *Deuda $1.147.430* en la MC Platinum
  (noviembre); *Sin saldo* en Falabella 8777 (octubre, sin corte anterior); sin línea en
  «Todas» ni en enero de 2027.
- **R3 / 9.7 reportes por cuenta** cerrado en código: chips de cuenta bajo el mes (mismo
  `AccountChip` que Movimientos) que recortan hero, categorías, tendencia de 6 meses,
  desglose y cuotas con `Ledger.scope`; el presupuesto sigue siendo global y se rotula
  «Presupuesto global · gasto de {cuenta}». “Todas” no cambia. **Verificado en el A34**
  (03-12-2026): elegir la CMR recorta hero, categorías, tendencia y cuotas (la tarjeta baja
  de $390.744 a $212.915), rotula «Presupuesto global · gasto de Falabella CMR» y la
  cuenta elegida sobrevive al cambio de mes.
- **R4 / 9.8 proyección de fijos** cerrado en código: `Spending.recurringFixed` suma los
  débitos confirmados, sin cuota ni traspaso, de categorías FIJO activas del último mes
  cerrado; `Reports.fixedProjection` repite ese monto en el mes actual y los dos siguientes.
  La tarjeta «Proyección de fijos» aparece solo en el mes actual, respeta el filtro de
  cuenta y no cambia 9.5b (fijo = cuota) ni la tendencia. **Verificado en el A34**
  (03-12-2026): en diciembre la CMR y «Todas» muestran base noviembre **$34.432** repetido
  en dic/ene/feb; ese monto es la suma de las categorías FIJO de noviembre de la CMR
  (Servicios básicos $23.432 + Suscripciones $11.000); la tarjeta desaparece en noviembre
  y en enero de 2027.

## Último verificado
- Suite completa (03-12-2026): **420 pruebas en la JVM, 0 fallas, 0 errores**
  (`:app:testDebugUnitTest` con JDK 21). Sin `JAVA_HOME` al JDK 21 la corrida
  ni configura: el `java` del sistema es 8. Incluye `XlsTest`, `SpendingTest`,
  `BalancesUiStateTest`, `MovementSearchTest`, `BalanceAtTest`, `BalanceTextTest`,
  `ReportsScopeTest`, `ReportsProjectionTest` y la validación de cuota compartida en
  `InstallmentsTest`.
- **Roadmap R1.5/R2/R3/R4 verificado en el A34** (03-12-2026): buscador con el traspaso de
  $752.941; saldo/deuda por cuenta y «Sin saldo»; chips, alcance y presupuesto rotulado en
  *Reportes*; tarjeta «Proyección de fijos» solo en el mes actual. Detalle en cada punto de
  *Ahora*.
- La **release sale minificada** (R8 + `shrinkResources`, con los *keep* de los enums):
  **9,1 MB** contra ~18 MB del debug. **No está firmada**: no hay `signingConfig` y el
  artefacto es `app-release-unsigned.apk`. Antes de distribuir hay que firmarla y
  repetir la verificación en el A34.
- El `.xls` de Falabella 8777, **importado en el A34** (27-11-2026): *«Anoté 20
  movimientos…»*, cierre **$840.634** al 26-11; la cuenta pesa **$819.634** porque
  después entró un cargo de $21.000 del 27. El pago CMR se lee
  `↔️ Traspaso 8777 → CMR` y no suma en gastos.
- Aviso de la barra verificado **en el teléfono** (26-11-2026): un aviso de prueba queda
  *Por revisar* y publica *Wenagastos · FARMACIA AHUMADA · Salud · -$7.890 · Por
  revisar*; repetirlo sale duplicado, el toque abre `MainActivity` y *Ver últimos
  avisos* llega a la bitácora.
- **Vistas en el A34** (26-11-2026, `install -r`, base cifrada intacta): *Inicio* con
  «Efectivo $858.634» y cupo total $1.727.882, deuda de tarjetas $1.882.118, el bloque
  `+ Agregar movimiento` bajo los chips y el diálogo *Borrar movimientos* contando 37
  (se canceló). *Cuotas por pagar* en JVM (24-11-2026): CMR facturada **6 compras,
  $177.829**; «últimos movimientos» **7, $197.823**; Santander **8, $256.811**.
- **Nada del 9.6 segunda mitad ni del 9.5b está verificado en el A34**: falta reimportar
  la cartola de noviembre y ver los traspasos, las patas enlazadas y los tres números
  del desglose.

## Hechos del código que cuestan redescubrir
- El saldo no se guarda: es el último cierre (`account_snapshots`) más los movimientos
  confirmados posteriores. Un traspaso mueve el saldo de las dos cuentas pero no el
  patrimonio y no lleva categoría; la deuda de una tarjeta no resta del patrimonio.
- En *Movimientos* (9.4) el saldo se corta al **cierre del mes visible**: el mes en curso
  corta a ahora, uno pasado a su cierre y uno futuro no tiene saldo. Gana el último corte
  con `asOf < corte` —nunca uno posterior—; sin corte anterior, «Sin saldo». Pendientes e
  ignorados no lo mueven; el traspaso sí. «Todas» y el buscador no lo alteran.
- El aviso del trabajo de archivo sale en la tarjeta que lo provocó
  (`SettingsUiState.noticeFromDocuments`): importar y deshacer avisan en *Documentos de
  cuenta*; exportar y restaurar, en *Datos*.
- La captura por aviso y la cartola comparten la deduplicación; la cartola cruza por
  cuenta + monto + sentido en el día, no por `dedupeHash`.
- Al **reengancharse el servicio** de escucha —por ejemplo al reinstalar el APK— la
  captura vuelve a leer los avisos vivos en la barra; si pasaron más de 5 min, el sello
  cambia de ventana y el mismo texto se anota otra vez. No es un duplicado del banco.
- Las reglas de gasto viven en `domain/Spending.kt`: `counted`, `expenses`, `income`,
  `fixed`, `variable` y `savings` reciben movimientos ya recortados por alcance y no
  repiten el filtro de estado/traspaso. *Reportes*, *Saldos*, *Tarjetas* y el
  `LedgerViewModel` delegan ahí. El desglose parte de `confirmedDebits` (privado):
  filtrar el resultado de `counted` daría ahorros en $0, el bug que apareció dos veces.
- Clasifican igual y **suman distinto**: *Reportes* todas las cuentas (tarjetas
  incluidas, es el mes del encabezado) y *Saldos* solo `cash`
  (`BalancesViewModel.totalFixed` y compañía), porque acompañan al patrimonio. Los
  números no tienen por qué coincidir; la clasificación, sí.
- Un traspaso importado se guarda **sin pareja** y se enlaza al final de la importación
  (`findUnlinkedLeg`: mismo monto, sentido contrario, otra cuenta, ±3 días).
- La columna de cuotas de la tarjeta Santander trae **la fecha de compra**
  (`05/06/2026`): el total sale de `MONTO ORIGEN / VALOR CUOTA` con
  `Installments.total` —tolera dos pesos de redondeo— y el número de cuota queda `null`
  antes que inventarlo.
- La misma cartola en PDF **pierde la fila del pago** (326.759): viene desalineada y
  `StatementImport` la descarta (`filas=26 salto=1`). El `.xlsx` se arma a mano desde
  «últimos movimientos»: no hay uno oficial.
- Reimportar una cartola **completa la cuota** de un movimiento ya anotado
  (`StatementImportRepository.complete`).
- Del Excel manual **no se copia el bloque «Pendientes de confirmación»**: las tres filas
  de Red Movilidad entraron a **700** y la buena era **815**; el cruce exige monto exacto
  y copiarlas deja **$2.130 de más** que ninguna reimportación corrige.
- La captura **anuncia lo que anota** (`CaptureEngine.onSaved` → `MovementNotifier`):
  solo movimientos nuevos, nunca duplicados ni `MERGED`. La pantalla de bloqueo decide
  qué se ve; el título es la app y la descripción lleva `comercio · categoría · monto`.
- *Ver últimos avisos* volvió a **Ajustes**: con la captura encendida no había otra forma
  de alcanzarlo.
- Las promociones se filtran **por frase, no por palabra suelta**: «de regalo»,
  «ganaste», «cupón» y «obtén $»; «regalo» a secas no rechaza.
- Las gráficas y las teclas son dibujo a mano: no hay librería de gráficos.
- *Borrar movimientos* (`ui/balances/BalancesScreen.kt`, `DeleteMovementsDialog`) se
  lleva **solo** las filas de esa cuenta: el cierre de `account_snapshots` se queda y la
  otra pata de un traspaso sobrevive. No es «deshacer la última importación».
- El detalle de tarjeta muestra **deuda** y **disponible** como la misma resta al revés:
  la deuda viene del corte, el disponible es cupo menos deuda —puede quedar negativo y no
  se inventa un cero— y las compras del ciclo salen de los avisos, así que pueden faltar.

## Pendientes vigentes
- Verificar en el A34, con `docs/pruebas.md`: 9.6 segunda mitad, el desglose de *Saldos*
  y el de *Reportes*, y la tarjeta de cuotas del 9.3 ($177.829 por pagar). Límites
  conocidos del desglose: «fijo» es la **cuota**, no la naturaleza FIJO de la categoría,
  y el pago de la tarjeta cae en **Ahorros** porque también es un traspaso.
- La calibración de avisos de los seis bancos sigue en curso: ver `docs/roadmap.md` → R1.
- **Un aviso descartado casi no deja rastro**: `process` vuelve `IGNORED` *antes* de
  `log()` cuando el aviso llega sin texto o el paquete no está en `BankSource`: esos dos
  casos no escriben fila. Los otros —ruido del parser, cuenta desconocida— sí la dejan
  con el motivo en *Ver últimos avisos*. El filtro por frase deja pasar «Black Friday»:
  falta el texto literal de la promo.

## Próximos pasos
1. Captura: desbloquear el A34 y leer *Ajustes → Avisos de los bancos → Ver últimos
   avisos* (filas del 28-11 y la de la promo). Sin filas del banco pero con filas de
   otros → no avisó; con filas rechazadas → patrón del parser; nada de nadie → el
   listener estuvo caído.
2. A34: revisar los **8 movimientos por revisar** —las seis cuentas ya tienen saldo—.
   Después, recorrer la receta de traspasos: cierra 9.6, 9.5b, la pantalla de cuotas y
   el aviso de la barra. Ahí mismo, el paso que falta de *Borrar movimientos*: respaldo
   primero y, con la tarjeta Santander, el saldo vuelve al cierre de la cartola y las
   otras cuentas quedan iguales.
R1.5, R2, R3 y R4 quedaron **verificados en el A34** el 03-12-2026; lo que resta del
roadmap es la captura real de R1 (pasos 1 y 2).

## Archivos calientes (solo si la tarea es de esta fase)
- `ui/balances/`: `BalancesViewModel.kt`, `BalancesSummaryCard.kt`,
  `BalancesScreen.kt`, `CreditCardsScreen.kt` · `ui/reports/`: `ReportsViewModel.kt`,
  `ReportsScreen.kt` (`MonthBreakdownCard`).
- `domain/Spending.kt` (la regla única) · `domain/Balances.kt` · `domain/Reports.kt`
  (las tres del desglose).
- Pruebas que fijan el contrato: `domain/BalancesTest.kt`, `domain/ReportsTest.kt`.
