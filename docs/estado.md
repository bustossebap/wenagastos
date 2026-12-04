# Estado — Wenagastos

actualizado: 2026-12-04 · base **v9** (`app/schemas` tiene `1.json` … `9.json`) ·
`versionName 0.8.3` / `versionCode 21` en `app/build.gradle.kts`. La firma ya está
cableada: sale firmada si existe `keystore.properties` (gitignorado) y unsigned si no.

Instantánea, no historial: lo que se cierra se borra. Techo: ~120 líneas.

**Cuándo se actualiza:** solo si cambia la fase, el objetivo, la arquitectura, un
comportamiento no obvio del código, un bug, un resultado verificado o los próximos
pasos. Un arreglo menor no toca este archivo. La hoja de ruta vive en
`docs/roadmap.md`; aquí solo lo que está en curso.

## Ahora
- **El rasgado ahora sí se mueve 0.8.3** (04-12-2026): al meter la onda dentro de la franja para
  que no se cortara, el vaivén quedó en ±1 dp y no se notaba. Ahora el perfil **recorre** la
  franja en horizontal (el perfil es cíclico y se muestrea con un desfase que da una vuelta cada
  9 s) y se une con curvas suaves. Todas las alturas siguen entre 0 y `height`, así que el
  `Canvas` no tiene nada que recortar. Verificado comparando capturas del borde.
- **Filtro por día y rasgado sin corte 0.8.2** (04-12-2026): Movimientos estrena una tecla
  **Fecha** al lado de la categoría. Abre un calendario de un día (el rango de Material pide
  pantalla completa: en diálogo el encabezado se parte en cuatro renglones) y recorta el mes
  visible con `MovementSearch.byDate`, que mira la fecha **del movimiento**, no la de carga. La
  tecla dice «Fecha: todo» o «Fecha: 04-12», y «Quitar» suelta el filtro. El buscador ya no
  promete buscar en las notas. En el héroe, el vaivén del borde rasgado se salía de la franja y
  el `Canvas` lo cortaba en recto contra el techo; ahora los tres puntos de cada curva viven
  dentro de la franja, así que no hay nada que recortar.
- **Correo de BancoEstado 0.8.1** (04-12-2026): el aviso «Aviso de Transferencia de Fondos» que
  BancoEstado manda a quien **recibe** la plata trae lo que el push del banco destino no dice: el
  nombre de quien la mandó («de nuestro(a) cliente Beatriz Amanda Salvo»). Se agregó
  `BankSource.BANCO_ESTADO`, su remitente en `MailSource` y la frase del cliente en `MailParser`.
  Como el correo no dice en qué cuenta cayó, se marca `isCounterpart` y no crea nada: completa por
  monto, sentido y ±15 min el movimiento ya anotado (`CaptureEngine.completeCounterpart`), le pone
  el nombre y lo confirma. `DirectionDetector` aprende «recibido/recibida» y `MailParser` lee los
  segundos de la hora (04/12/2026 14:42:48), que es lo que permite reconocer la pareja.
- **Traspaso solo con la otra pata 0.8.0** (04-12-2026): dos transferencias de terceros de $6.600
  y $7.040 entraron como traspaso. Los avisos de Santander eran «se realizó una **Transferencia
  hacia tu cuenta** 000093987888 por $ 7.040»: el banco usa **la misma frase** para un traspaso
  propio y para una transferencia de otra persona, así que el texto no alcanza. Ahora la pata que
  **entra** se anota como ingreso (`ParsedNotification.incomingTransfer`) y solo se vuelve
  traspaso cuando aparece la que **sale** del mismo monto en otra cuenta, cerca en el tiempo: al
  enlazar, `linkTransfer` marca las dos y les suelta la categoría. La pata que sale se sigue
  decidiendo con el texto («desde tu cuenta» sin destinatario). Consecuencia asumida: si la otra
  pata vive en un banco que la app no lee, la plata que entra queda como ingreso.
- **Arrastre sin saltos 0.7.9** (04-12-2026): al cambiar de puesto la fila se movía la altura
  entera de golpe, y eso se veía como un brinco. Ahora `onMove` dice si la lista cambió y el
  desplazamiento se compensa con la altura medida de la fila (`onSizeChanged`): dibujada queda
  donde estaba y sigue al dedo, y el puesto cambia al cruzar la mitad de la fila vecina. Al
  soltar, el resto se acomoda con 180 ms de `FastOutSlowInEasing`; el realce (borde, fondo,
  sombra y 2 % de escala) entra y sale con 140 ms.
- **Arrastre por toda la fila 0.7.8** (04-12-2026): el gesto ya no vive en el asa «≡» sino en la
  fila entera, así que se agarra por el logo o por el nombre. Al agarrar, la fila se levanta
  —borde de marca de 2 dp, fondo `surfaceContainerHighest`, sombra y 4 % más grande, con háptico—
  para que se vea cuál se mueve. Como el gesto es inmediato, en modo edición la lista no se
  desplaza al tocar una fila; se sale con **Listo**. **Editar** estrena contorno
  (`outlineColor = outline`): es la acción secundaria al lado de *Agregar cuenta*.
- **Arrastre de cuentas y logos 0.7.7** (04-12-2026): «Unir con otra cuenta» **se eliminó**
  entera (pantalla, diálogo, `AccountMergeRepository` y su prueba); `TransactionRunner` pasó a
  `data/repo/TransactionRunner.kt` para que lo sigan usando la importación y el entrenamiento.
  El arrastre no funcionaba porque el `detectDragGesturesAfterLongPress` de la fila lo ganaba el
  scroll de la lista y porque el intercambio se hacía por tipo exacto (`SAVINGS` no es
  `CHECKING`, así que una cuenta vista saltaba a las corrientes). Ahora se arrastra **desde el
  asa «≡»** (arrastre inmediato, un paso cada 32 dp), las filas van con `key(account.id)`, el
  grupo es el que se ve —cuentas contra tarjetas— y el orden se guarda al mover. Los **diez**
  bancos del catálogo tienen logo empacado: Santander, Falabella y MercadoPago a 144 px, BICE a
  128, Itaú a 32 y Banco de Chile a 16; BancoEstado sale del emblema de su logo y **BCI,
  Scotiabank y Security del ícono de su app** —sus dominios no dan favicon usable—. Solo «Otra»
  queda con la inicial.
- **Administración de cuentas 0.7.6** (04-12-2026): la sección pierde el contador y la
  descripción, y al pie van **Agregar cuenta** y **Editar**. En edición cada fila se arrastra
  (pulsación larga) y tiene **×** para eliminarla; el orden se guarda en `Prefs`, no en el
  esquema ni en el respaldo. El alta usa menú desplegable de institución con logo, solo tres
  tipos (corriente, vista, crédito) y una única tarjeta de débito. **«Efectivo» ya no existe**
  como institución ni como tipo; `DEBIT` queda solo para cuentas históricas y el converter
  mapea valores desconocidos para no romper bases viejas. Los bancos nuevos sin PNG muestran
  inicial y color.
- **Filtro de promociones 0.7.5** (03-12-2026): una promo de Santander de $4.000 se anotó
  como gasto. El aviso real decía «$4.000 para ti y tu amigo» / «¡Gana hasta $100.000 al mes
  invitando a tus amigos…»; lo delataba «Gana», que el filtro no cubría. `NotifParser.NOISE`
  suma frases que no aparecen en un aviso real —«de vuelta», «cashback», «reintegro», «gana»
  como verbo, «inscríbete», «válido hasta», «tope de reintegro»— y se aplica igual para todos
  los bancos. «puntos» y «participa» quedan fuera a propósito: los bancos los pegan al aviso
  de una compra real. El borde rasgado del bloque se pinta con el tono del degradé.
- **Ajustes de diseño 0.7.4** (03-12-2026): el modo oscuro estrena noche verde y arregla el
  texto negro —era el `Scaffold` transparente sin `contentColor`—. La onda del bloque va a
  9 s y el fondo tiene degradé real. «Por revisar» se alcanza aunque no haya pendientes y
  «Cuentas (N)» usa teclas **−**/**+**. `-PemptyAccounts=true` deja un APK sin cuentas para
  compartir.
- **Diseño 0.7.3** (03-12-2026): Ajustes en tres grupos (*Tus Datos Bancarios*,
  *Categorías*, *Aplicación*); el editor abre con «Movimiento» —Gasto · Ingreso · Traspaso—
  y «Tipo» solo en un gasto; la fecha es una tecla con el día grande. La revisión en lote
  confirma pendientes con un toque desde una tarjeta de Inicio. El fondo tiene degradé y el
  borde rasgado del bloque se mueve en 26 s.
- **Entrenar categorías (0.7.2)** (03-12-2026): pantalla que lee una planilla vieja del
  usuario —Excel o CSV— y aprende qué categoría le daba a cada comercio. No importa
  movimientos: cruza cada fila con uno ya anotado (mismo monto, ±5 días, sin categoría y sin
  traspaso) y guarda reglas en `merchant_rules` con 2+ apariciones. Lo dudoso y lo que no
  encuentra pareja se muestra antes de aplicar; las categorías que faltan se pueden crear.
- **Ajustes reorganizado (0.7.1)** (03-12-2026): «Documentos de cuenta» pasó a «Añadir
  historial financiero» con dos teclas —«Importar documento» y «Borrar documento»—, y esa
  sección más «Cuentas» viven bajo «Tus Datos Bancarios». «Cuentas» se parte en *Cuentas
  Corrientes/Vista* y *Tarjetas de Crédito*; `SAVINGS` se rotula «Cuenta vista» (MercadoPago)
  y en *Inicio* «Efectivo» pasó a «Cuentas Bancarias». «Borrar documento» saca una
  importación entera —movimientos y cierre—, incluidas las filas corregidas a mano.
- **R1 cerrado: captura y diagnóstico verificados en el A34** (03-12-2026): la promo de
  Black Friday de MercadoPago del 30-11 (`Point Smart 2 a $39.900 con 60% OFF`) ya no está
  en la cartola (buscar «Black Friday» en noviembre da 0 resultados) y el APK actual la
  rechaza (`REJECTED`, «Aviso no transaccional»). La única notificación de Banco
  Falabella del 28-11 en la bitácora es una compra CMR de $795 en MOVIRED a las 05:26,
  **Registrada** en Falabella CMR; las compras que faltaron no dejan fila: o el banco no
  avisó o vinieron de la app de tienda (`com.falabella.falabellaApp`), que sigue fuera
  de `BankSource` a propósito. «Por revisar» es 0 en noviembre y diciembre.
- **Diagnóstico de apps no listadas** (03-12-2026): el listener ahora escribe en logcat
  `ignorada pkg=… title=… hora=…` (título de hasta 60 caracteres, sin cuerpo ni monto,
  sin persistencia); antes un aviso de una app fuera de `BankSource` no dejaba rastro.
- **9.5b y 9.3 verificados en el A34** (03-12-2026): *Saldos* muestra Fijos $0,
  Variables $548.000 (solo efectivo) y Ahorros $846.873; *Reportes* muestra Fijos $0,
  Variables $710.177 y Ahorros $846.873 (todas las cuentas); *Cuotas por pagar* suma
  **$390.744**, con Santander MC $212.915 y Falabella CMR **$177.829**. **9.6** muestra
  el pago de tarjeta como traspaso enlazado (1483 → MC Platinum, +$248.258); el
  traspaso de $752.941 sigue sin pareja porque la cuenta origen «Cuenta Vista» no
  existe.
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
- **A34 (03-12-2026)**: R1 captura y diagnóstico verificados (promo de Black Friday
  rechazada, CMR del 28-11 registrada, sin pendientes); R1.5, R2, R3 y R4 verificados
  (buscador, saldo/deuda por cuenta, chips de *Reportes*, «Proyección de fijos»); también
  9.5b, 9.3 y el pago de tarjeta del 9.6. El borrado con respaldo pasó al backlog manual
  de `docs/roadmap.md`. Detalle en cada punto de *Ahora*.
- La **release sale minificada** (R8 + `shrinkResources`, con los *keep* de los enums),
  **9,2 MB** contra ~18 MB del debug, y **firmada**: keystore propio en `~/.wenagastos/`
  (alias `wenagastos`, `CN=Wenagastos`, SHA-256 `796cc634…70d7`). `keystore.properties`
  vive fuera del repo y la contraseña solo está ahí: **si se pierde, no hay más
  actualizaciones**. El lint quedó en **0 errores y 25 warnings**.
- **Release minificada probada en `emulator-5554`** (03-12-2026): arrancó en frío en 1,1 s,
  creó la base cifrada y mostró *Inicio*, *Movimientos* y *Ajustes* sin `FATAL`;
  `libsqlcipher.so` cargó y la app reporta `0.7.0` (8).
- **0.7.0 minificada corriendo en el A34** (03-12-2026): se instaló con `install -r` sobre
  la versión debug —misma firma— y **conservó la base cifrada**; *Inicio* muestra el mes en
  $710.177, Efectivo $303.549 y «Por revisar» 0, y *Movimientos* y *Ajustes* cargan sin
  `FATAL`. El primer render muestra el estado vacío ~2 s mientras Room abre la base: es
  previo a R8, no una regresión.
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
- **La pata faltante del traspaso de $752.941 es un dato**: la cuenta origen «Cuenta
  Vista» no existe en la base; por eso el buscador lo encuentra pero no lo enlaza.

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
- Del 9.6 queda la pata faltante del traspaso de $752.941 (dato: «Cuenta Vista» no
  existe); el pago de tarjeta enlazado, el 9.5b y el 9.3 quedaron verificados el
  03-12-2026. Límites conocidos del desglose: «fijo» es la **cuota**, no la naturaleza
  FIJO de la categoría, y el pago de la tarjeta cae en **Ahorros** porque también es un
  traspaso.
- R1 quedó cerrado el 03-12-2026 (ver `docs/roadmap.md`): la promo de Black Friday se
  rechaza, la compra CMR del 28-11 que avisó el banco está registrada y «Por revisar» es 0
  en noviembre y diciembre. No queda tarea abierta de captura; los avisos nuevos se siguen
  observando con el log `ignorada pkg=…`.
- **Un aviso de una app fuera de `BankSource` no deja fila**: el listener la descarta
  antes del motor. Ahora escribe en logcat `ignorada pkg=… title=… hora=…` (título de
  hasta 60 caracteres, sin cuerpo ni monto y sin persistencia). Los avisos con ruido o
  cuenta desconocida sí dejan fila con el motivo en *Ver últimos avisos*.

## Próximos pasos
1. Elegir la próxima prioridad del backlog de `docs/roadmap.md`: borrado manual con
   respaldo, release firmado y verificado en el A34, locale split con `DataExtractionRules`
   y el `StaticFieldLeak`, ABI splits, 7.1, 5.2 o la auditoría 3C/4B/E12. No hay fase
   abierta: se espera pedido.
R0, R1, R1.5, R2, R3 y R4 quedaron **verificados en el A34** el 03-12-2026; 9.5b, 9.3 y el
pago de tarjeta del 9.6 también. El borrado con respaldo es destructivo y vive en el
backlog manual; el traspaso de $752.941 sin pareja es un dato faltante, no un bug.

## Archivos calientes (solo si la tarea es de esta fase)
- `ui/balances/`: `BalancesViewModel.kt`, `BalancesSummaryCard.kt`,
  `BalancesScreen.kt`, `CreditCardsScreen.kt` · `ui/reports/`: `ReportsViewModel.kt`,
  `ReportsScreen.kt` (`MonthBreakdownCard`).
- `domain/Spending.kt` (la regla única) · `domain/Balances.kt` · `domain/Reports.kt`
  (las tres del desglose).
- Pruebas que fijan el contrato: `domain/BalancesTest.kt`, `domain/ReportsTest.kt`.
