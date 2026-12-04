# Roadmap — Wenagastos

Hoja de ruta viva del proyecto. Cada tarea lista **solo el contexto que necesita**: no hay
que leer documentos completos ni la auditoría histórica.

- Lo que está en curso y lo último verificado: [`docs/estado.md`](estado.md).
- La crónica de lo hecho, fase por fase: [`docs/fases.md`](fases.md).
- Recetas manuales: [`docs/pruebas.md`](pruebas.md).

## Estado de partida

- Auditoría de overengineering cerrada y commiteada: `19eb56b` en `main`, al día con
  `origin/main`.
- Suite JVM: **432 pruebas, 0 fallas**. Lint: **0 errores, 25 warnings** (03-12-2026;
  los tres del release —`StaticFieldLeak`, `DataExtractionRules` y `AppBundleLocaleChanges`—
  ya están cerrados).
- Release minificado (R8 + `shrinkResources`, 9,2 MB) y **unsigned**: el `signingConfig`
  ya lee `keystore.properties`, pero el keystore todavía no existe.
- Smoke visual aprobado en el emulador `wena36`, con importación `.xls` real y temas
  claro/oscuro.
- No rehacer los lotes 0–6 de la auditoría: el código ya los tiene.

## Inventario documental

| Documento | Rol | Regla |
|---|---|---|
| `README.md` | Entrada: qué es, cómo se compila, tabla de fases, problemas conocidos | Resumen y enlaces; no repite la crónica ni el roadmap |
| `docs/roadmap.md` | Este archivo: R1–R4, backlog y dependencias | Única fuente del orden de trabajo |
| `docs/estado.md` | El “ahora”: fase en curso, último verificado, hechos del código | Instantánea; techo de ~120 líneas |
| `docs/fases.md` | Crónica histórica y justificación de cada fase | No cargar por defecto; no reescribir su pasado |
| `docs/pruebas.md` | Recetas manuales por escenario | Se lee solo al probar ese escenario |
| `docs/diseno.md` | Sistema visual | Cambios de diseño, no de roadmap |

Cada dato vive en un solo documento. Si algo se repite, se corrige el que lo posee y se
borra la copia.

## Reglas de sesión

- Leer solo el bloque de la tarea asignada; no cargar la auditoría ni `docs/fases.md`
  completos.
- No mezclar tareas: documentación, A34, R1.5, 9.4, 9.7 y 9.8 son sesiones distintas.
- Antes de tocar código, correr `./gradlew :app:testDebugUnitTest` con JDK 21. Si Gradle
  responde `UP-TO-DATE` tras una edición: `./gradlew --stop && ./gradlew ... --no-daemon`.
- No commitear `.kilo/` ni planes de sesión.
- Si una tarea no se puede cerrar por falta de teléfono o por una decisión pendiente,
  detenerse y reportar.
- Nunca correr `connectedDebugAndroidTest` en el A34: desinstala la app y borra la base
  cifrada y la llave del Keystore. Solo en `emulator-5554`.

## Orden y contexto mínimo

### R0 — Cuadrar documentación (hecho)

Se corrigieron las once contradicciones de la auditoría y este archivo pasó a ser la hoja
de ruta canónica:

- **D1** `README.md`: 9.5b ya está en *Reportes*; solo falta verlo en el A34.
- **D2** `README.md`: el `.xls` viejo se lee desde 8.6; la conversión queda solo para
  BIFF5, libros con contraseña y fórmula de texto.
- **D3** `README.md`: el CMR en PDF sin cabecera se lee desde 8.5.
- **D4** `README.md`: `+ Agregar movimiento` va bajo los chips, no al final.
- **D5** `README.md`: release R8 de 9,1 MB; ABI splits sigue opcional.
- **D6** `docs/estado.md`: 8777 ya está importada; no falta ninguna cuenta.
- **D7** `docs/estado.md`: el release sale **unsigned**, no firmado con debug.
- **D8** `README.md`: se quitaron los conteos históricos; el actual es 378 y vive en
  `docs/estado.md` y `docs/pruebas.md`.
- **D9** `docs/estado.md`: `versionCode 7` / `versionName 0.6.1` se dejan como están a
  propósito; bump y firma se deciden en el release. **Superado:** el release fijó
  `0.7.0` / `8`.
- **D10** `README.md`: `## Siguiente` se recortó a un resumen con enlace a este archivo.
- **D11** `docs/fases.md`: la Fase 8.2 queda anotada como superada por la 8.6.

Aceptación cumplida: `docs/roadmap.md` existe, README y `docs/estado.md` apuntan a él, no
quedan contradicciones y no se tocó código.

### R1 — Puerta A34: captura y verificación (hecho)

**Contexto mínimo:** `docs/estado.md` → *Ahora*, *Pendientes vigentes*, *Próximos pasos*;
`docs/pruebas.md` → recetas de traspasos, desglose, cuotas y borrado. Código solo si hay
un fallo reproducible.

**Verificado en el A34 (03-12-2026):**

- **Promo de Black Friday:** el aviso real del 30-11 (`Black Friday ⚡` / `Point Smart 2
  a $39.900 con 60% OFF`) se anotó como pendiente con el APK viejo; ya no está en la
  cartola (buscar «Black Friday» en noviembre da 0 resultados) y el APK actual lo rechaza
  (`REJECTED`, «Aviso no transaccional», probado con `adb shell cmd notification post`).
- **Compra CMR del 28-11:** la única notificación de Banco Falabella de ese día es
  MOVIRED $795 a las 05:26, **Registrada** en Falabella CMR y visible en Movimientos. Las
  que faltaron no dejan fila: o el banco no avisó o vinieron de la app de tienda
  (`com.falabella.falabellaApp`), que sigue fuera de `BankSource` a propósito.
- **Pendientes:** «Por revisar» es 0 en noviembre y diciembre.
- **9.5b:** *Saldos* Fijos $0 / Variables $548.000 / Ahorros $846.873 (efectivo);
  *Reportes* Fijos $0 / Variables $710.177 / Ahorros $846.873 (todas las cuentas).
- **9.3:** *Cuotas por pagar* $390.744; Santander MC $212.915 y CMR **$177.829**.
- **9.6:** pago de tarjeta como traspaso enlazado (1483 → MC Platinum, +$248.258); el
  traspaso de $752.941 sigue sin pareja porque la cuenta origen «Cuenta Vista» no existe.
- **Aviso de la barra:** ya verificado en el teléfono el 26-11-2026.
- **Diagnóstico:** el listener ahora escribe `ignorada pkg=… title=… hora=…` para apps
  fuera de `BankSource` (título de hasta 60 caracteres, sin cuerpo, monto ni persistencia).

**Cierre:** R1 quedó verificado en el A34 el 03-12-2026 —captura, diagnóstico, 9.5b, 9.3 y
el pago de tarjeta del 9.6—. *Borrar movimientos* salió de R1 por ser destructivo y vive
en el backlog manual.

### R1.5 — Buscador de Movimientos (hecho)

**Contexto mínimo:** `ui/movements/MovementsScreen.kt`, `domain/MovementSearch.kt`,
`domain/TextNorm.kt`, `domain/Reports.kt`.

**Decisiones:** solo el mes y la cuenta ya seleccionados; texto en `merchantRaw` y `notes` sin
tildes ni mayúsculas; un monto puro compara el número exacto (`752.941` = `752941`, un parcial
no coincide); una categoría o «Sin categoría» combinada con AND; los resultados usan sus propios
conteos y totales. No se busca por cuenta ni por categoría: para eso están los filtros.

**Alcance:** `MovementSearch` puro en `domain`; el texto y la categoría viven en
`MovementsScreen` con `rememberSaveable`. No se toca `LedgerViewModel`, Inicio, el pareo de
traspasos ni el esquema.

**Aceptación:** el buscador recorta la lista, el conteo, el encabezado y los subtotales diarios;
el vacío filtrado ofrece «Limpiar filtros». `MovementSearchTest` cubre texto, monto, categoría y
orden. Smoke verificado en `emulator-5554` con texto, monto exacto, «Sin categoría», el vacío y el
cambio de mes. **Verificado en el A34** (03-12-2026): en noviembre de 2026, `752.941`
devuelve el traspaso sin pareja «Traspaso Internet de Cuent…», +$752.941.

### R2 — 9.4: saldo corrido del mes (hecho)

**Contexto mínimo:** `docs/estado.md` (9.4), `ui/ledger/LedgerViewModel.kt`,
`ui/movements/MovementsScreen.kt`, `domain/Ledger.kt`, `domain/Balances.kt`,
`data/local/dao/AccountSnapshotDao.kt`, `data/local/dao/TransactionDao.kt`,
`docs/pruebas.md`.

**Decisiones (cerradas):**

- Solo se muestra saldo **por cuenta**; “Todas” no tiene saldo.
- Corte: **ahora** en el mes en curso, **cierre completo** en un mes pasado y **sin saldo**
  en un mes futuro (`Balances.balanceCutoff`).
- Gana el último corte con `asOf < corte`, no el más nuevo global. Si no hay corte anterior,
  “Sin saldo” —nunca cero.
- Solo movimientos **confirmados**; pendientes e ignorados no mueven el saldo. Los traspasos
  **sí** mueven la cuenta (dejan de ser gasto, pero son plata que salió).
- En tarjeta de crédito el signo decide el texto: negativo = **Deuda**, positivo = **Saldo a
  favor**. En efectivo, “Saldo”.
- El buscador y el filtro de categoría de R1.5 **no** alteran el saldo: es de la cuenta y
  del mes, no del resultado filtrado.

**Alcance:** `Balances.balanceAt`/`balanceCutoff` puros en `domain`; `LedgerViewModel`
observa `account_snapshots` y `observeSinceSnapshotCutoffs()` **solo con una cuenta
elegida**, así Inicio y “Todas” no pagan esas consultas; `MovementsScreen` dibuja la línea
bajo el subtítulo. No duplica reglas de `domain/Spending.kt` ni toca el pareo de traspasos.

**Verificado:** `BalanceAtTest` (cortes, varios snapshots, pendientes/ignorados, traspaso,
tarjeta, cortes de mes) y `BalanceTextTest` (Deuda / Saldo a favor / Sin saldo); suite JVM
**408 pruebas, 0 fallas**. Smoke en `emulator-5554` (03-12-2026): *Saldo $840.634* en la
cuenta de efectivo en diciembre, *Sin saldo* en octubre (sin corte anterior) y en la
tarjeta sin corte, *Deuda $250.000* tras escribir la deuda de la MC Platinum, sin línea en
«Todas» ni en enero 2027, y el buscador no cambia el saldo. Receta manual en
`docs/pruebas.md` → *Probar el saldo corrido del mes*. **Verificado en el A34**
(03-12-2026): *Saldo $1.915* en la Cta. Cte. 1483 y *Deuda $1.147.430* en la MC Platinum
(noviembre), *Sin saldo* en Falabella 8777 (octubre), sin línea en «Todas» ni en enero 2027.

**Aceptación:** con una cuenta seleccionada, el encabezado muestra el saldo corrido del
mes; cambiar mes o movimiento lo actualiza; “Todas” no muestra saldo; la tarjeta muestra
deuda; sin snapshot muestra “Sin saldo”. Tests de dominio verdes; verificación manual en el
A34 hecha.

### R3 — 9.7: reportes por cuenta (hecho)

**Contexto mínimo:** `docs/estado.md` (9.7), `ui/reports/ReportsViewModel.kt`,
`ui/reports/ReportsScreen.kt`, `domain/Reports.kt`, `domain/Spending.kt`,
`domain/Ledger.kt`.

**Decisiones (cerradas):**

- Chips de cuenta con logo bajo el selector de mes, igual que Movimientos; “Todas” por
  defecto. Solo cuentas activas; las archivadas siguen sumando en “Todas”.
- El filtro recorta **todo** el reporte: hero, promedio, categorías y su detalle, tendencia
  de 6 meses, desglose y cuotas. Se aplica con `Ledger.scope` sobre las listas ya cargadas,
  sin consultas nuevas.
- Presupuestos: el tope es **global** (`Reports.totalBudget(allCategories)`); el gasto se
  calcula con las categorías de la cuenta y se rotula «Presupuesto global · gasto de
  {cuenta}». No se escala el tope.
- “Todas” conserva el comportamiento anterior sin cambios.

**Alcance:** `ReportsViewModel` con `accountId`/`selectAccount` y `reportsState` puro
(`buildReportsState`) testeable; `ui/common/AccountChip.kt` extraído de Movimientos;
`ReportsScreen` con chips, subtítulo y nota de presupuesto. Sin cambios de esquema ni DAO.

**Verificado:** `ReportsScopeTest` (Todas igual que hoy, gastos/ingresos/desglose/categorías
por cuenta, tarjeta, tendencia, cuotas, cuenta vacía y mes elegido); suite JVM **414
pruebas, 0 fallas**. Receta manual en `docs/pruebas.md` → *Probar Reportes por cuenta*.
**Verificado en el A34** (03-12-2026): al elegir la CMR cambian hero, categorías, tendencia
y cuotas (de $390.744 a $212.915); Presupuestos rotula «Presupuesto global · gasto de
Falabella CMR» y la cuenta elegida sobrevive al cambio de mes.

**Aceptación:** al elegir una cuenta todos los números de Reportes corresponden solo a esa
cuenta; “Todas” no cambia; Presupuestos dice que el tope es global; la cuenta elegida
sobrevive al cambio de mes; tests JVM verdes.

### R4 — 9.8: gastos fijos recurrentes y proyección (hecho)

**Contexto mínimo:** `docs/estado.md` (9.8), `domain/Reports.kt`, `domain/Spending.kt`,
`domain/Installments.kt`, `ui/reports/ReportsScreen.kt`,
`ui/reports/ReportsViewModel.kt`, `data/local/entity/Entities.kt`. Depende de 9.7.

**Decisiones (cerradas):**

- Fijo recurrente = categoría con `CategoryNature.FIXED` **activa**. No hay detección
  automática ni marcas por comercio.
- Base: el último mes completo, el anterior al mes actual. Solo suman débitos confirmados,
  sin cuota (`installmentTotal == null`) y sin traspaso, de esas categorías. La cuota no
  entra: ya tiene su tarjeta y así no se cuenta dos veces.
- Horizonte: el mes actual y los dos siguientes, todos con el mismo monto base. Es una
  estimación plana y la tarjeta lo dice.
- Solo se muestra cuando el mes visible es el actual; en meses pasados o futuros no aparece.
- Respeta el filtro de cuenta de R3: «Todas» suma todas; una cuenta, solo sus fijos.
- No altera 9.5b (`Spending.fixed` sigue siendo la cuota) ni la tendencia. Es una tarjeta
  aparte entre «Cuotas por pagar» y «Presupuestos».

**Alcance:** `Spending.recurringFixed` (sin tocar `fixed`); `Reports.FixedProjection` y
`Reports.fixedProjection` puros; `ReportsUiState.projection`, calculado en
`buildReportsState` solo con `yearMonth == currentMonth` y la ventana ya recortada por
cuenta; `FixedProjectionCard` en Reportes. `currentMonth` es parámetro de la función pura
para tests deterministas. Sin esquema nuevo ni migraciones.

**Verificado:** `ReportsProjectionTest` (matriz de la base con FIJO normal, cuota, variable,
ahorro, traspaso, pendiente, ignorado, ingreso y categoría archivada; sin fijos; «Todas» vs
una cuenta; cuenta sin fijos; mes actual vs pasado/futuro; 9.5b y tendencia intactos); suite
JVM **420 pruebas, 0 fallas**. **Verificado en el A34** (03-12-2026): en diciembre, la CMR
y «Todas» muestran «Proyección de fijos» con base noviembre **$34.432** repetido en dic,
ene y feb; coincide con las categorías FIJO de noviembre de la CMR (Servicios básicos
$23.432 + Suscripciones $11.000); en noviembre y enero la tarjeta no aparece.

**Aceptación:** en el mes actual, Reportes muestra una tarjeta con la base del último mes
cerrado y el mismo monto estimado para los 3 meses siguientes; solo suma fijos FIJO
confirmados, sin cuotas, traspasos ni pendientes; respeta la cuenta elegida; en otros meses
no aparece; tests JVM verdes y revisión manual en el A34 hecha.

### R5 — Ajustes: datos bancarios y borrado de documentos (hecho)

**Contexto mínimo:** `ui/settings/SettingsScreen.kt`, `ui/settings/StatementsCard.kt`,
`ui/common/Keys.kt` (`WenaButton`), `data/repo/StatementImportRepository.kt`.

**Decisiones:** «Documentos de cuenta» pasa a «Añadir historial financiero» con dos teclas
—«Importar documento» y «Borrar documento»—, y esa sección junto con «Cuentas» viven bajo
«Tus Datos Bancarios». «Cuentas» se parte en «Cuentas Corrientes/Vista» y «Tarjetas de
Crédito»: todo lo que no es `CREDIT` va al primer grupo, así ninguna cuenta desaparece del
listado. `SAVINGS` se rotula «Cuenta vista» —MercadoPago actúa como cuenta vista y su
rendimiento no se modela— y en Inicio el título «Efectivo» pasa a «Cuentas Bancarias».

**Borrar documento:** por importación, sin migración. Una importación no se guarda como tal:
se reconoce por el instante en que escribió sus filas (`source = 'CSV'`, ventana de 60 s),
igual que `undoLast`. A diferencia de «deshacer», **se lleva también lo que el usuario
corrigió después** y olvida el corte `CARTOLA` de esa ventana.

**Verificado:** `StatementImportRepositoryTest` suma el listado —dos documentos distintos—,
el borrado con filas editadas y que no toca la importación anterior; suite JVM **423
pruebas, 0 fallas**; lint 0 errores, 25 warnings. Revisado en `emulator-5554` con la 0.7.1
firmada: secciones, grupos y botones, y *Inicio* con «Cuentas Bancarias». Pendiente verlo en
el A34 y borrar una importación real.

### R6 — Entrenar categorías con el historial personal (hecho)

**Contexto mínimo:** `domain/HistoryTraining.kt`, `data/repo/HistoryTrainingRepository.kt`,
`ui/settings/TrainingScreen.kt`, `ui/settings/TrainingViewModel.kt`.

**Decisión clave:** la planilla vieja **no importa movimientos**. Aporta la categoría que el
usuario le daba a cada comercio, y se cruza con lo que ya está anotado: mismo monto, fecha
±5 días, y solo movimientos sin categoría y sin traspaso. Las reglas van a `merchant_rules`
(la tabla que ya existía): no hay tabla nueva ni migración.

**Flujo:** elegir planilla → detectar columnas por el encabezado (fecha, monto, descripción,
categoría) → agrupar comercios con sus conflictos → proponer por similitud de palabras la
categoría de la app, con opción de crear la que falte → vista previa (aplicadas, dudosas,
sin pareja) → aplicar.

**Reglas fijadas:** no se pisa una categoría existente; una regla necesita 2+ apariciones;
un cruce con más de un candidato queda dudoso y no se aplica solo.

**Verificado:** `HistoryTrainingTest` (columnas, filas ilegibles, agrupación y conflictos,
similitud, cruce por monto y fecha, dudosos, y que no toca categorizados ni traspasos);
suite JVM **432 pruebas, 0 fallas**; lint 0 errores, 25 warnings. La pantalla abre en el A34
con la 0.7.2. Pendiente probarla con la planilla real.

### R7 — Diseño: Ajustes agrupado, editor, fondo y revisión en lote (hecho)

**Ajustes:** tres grupos con título —*Tus Datos Bancarios*, *Categorías* (entrenar + reglas)
y *Aplicación* (datos, avisos, bloqueo, tema)—. Los títulos sueltos se fueron.

**Editor:** «Movimiento» con Gasto · Ingreso · Traspaso; «Tipo» (Fijo/Variable/Ahorro) solo
aparece en un gasto. Se fueron los chips «Sale/Entra de mi cuenta»: el sentido ya lo dicen
Origen y Destino. La fecha pasó de texto plano a tecla de ancho completo con el día grande.

**Revisión en lote:** `ReviewScreen` lista los pendientes y confirma con un toque de
categoría; se entra desde una tarjeta de Inicio cuando hay pendientes.

**Fondo:** el papel deja de ser plano (`WenagastosNavHost` pinta un degradé) y el borde
rasgado del bloque de marca se mueve en una vuelta de 26 s.

**Verificado:** 432 pruebas, lint 0 errores/25 warnings, y las pantallas revisadas en el A34
con la 0.7.3.

**0.7.4 (ajustes sobre lo anterior):** el texto negro del modo oscuro era
`Scaffold(containerColor = Transparent)` sin `contentColor`: Material caía en negro. Se fijó
`onBackground`. La noche pasó de la familia azul a verdes profundos (`Noche`, `NocheCapa1..4`,
`MarinoAlto`), con `ContrastTest` recalculado. La onda del bloque va a 9 s con el doble de
amplitud y el degradé se pinta en un `Box` raíz con tres paradas. Ajustes: «Tus Categorías»,
«Cuentas Bancarias» y las teclas **−**/**+** en «Cuentas (N)». «Por revisar» queda accesible
aunque no haya pendientes. `-PemptyAccounts=true` compila un APK sin cuentas sembradas para
compartir.

**0.7.5:** el filtro de promociones de `NotifParser` suma las frases de cashback («de vuelta»,
«cashback», «reintegro», «gana», «inscríbete», «válido hasta», «tope de reintegro») y sigue
siendo global, no por banco. No se agregaron «puntos» ni «participa»: los bancos los pegan al
aviso de una compra real. El borde rasgado del héroe usa el primer tono del degradé.

### R8 — Administración de cuentas y editor (hecho)

**Ajustes:** «Administración de Cuentas y Tarjetas» sin contador ni descripción; al pie
**Agregar cuenta** y **Editar**. En edición se reordena con pulsación larga y se borra con
**×** (confirmación por cuenta). El orden vive en `Prefs.accountOrder`, fuera del esquema y
del respaldo: es una preferencia de la instalación.

**Editor de cuenta:** institución en menú desplegable con `BankLogo`, sin «Efectivo»; tipos
solo corriente, vista y crédito; una única tarjeta de débito. Los siete bancos nuevos no
tienen PNG todavía: `Institution.emoji` guarda la inicial y `logoRes()` devuelve `null`.

**Modelo:** `Institution.CASH` y `AccountKind.CASH` se eliminaron; `AccountKind.DEBIT` queda
como histórico (no se ofrece) porque hay cuentas y pruebas que lo usan. `Converters` mapea
valores desconocidos a `OTHER`/`CHECKING` para que una base vieja no tumbe la app.

**Verificado:** 434 pruebas y revisión en el A34 con la 0.7.6.

### R9 — Arrastre de cuentas, sin fusión y con logos (hecho)

**Fusión fuera:** «Unir con otra cuenta» se eliminó completa —botón del diálogo, plan y
confirmación en `SettingsScreen`, `MergePlan.describe()`, `AccountMergeRepository` y su
prueba—. `TransactionRunner` se movió a `data/repo/TransactionRunner.kt` porque lo usan la
importación de cartolas y el entrenamiento.

**Arrastre, el bug real:** dos causas. La fila usaba `detectDragGesturesAfterLongPress`
**dentro** de un `LazyColumn`, así que el scroll de la lista se quedaba con el gesto; y el
intercambio se hacía con el vecino por **tipo exacto**, de modo que una cuenta vista
(MercadoPago) saltaba por encima de las corrientes. Ahora el gesto se toma en el asa **«≡»**
con arrastre inmediato (un paso cada 32 dp, `while` para los tirones largos), cada fila va en
`key(account.id)` para que el gesto no salte a la fila vecina al recomponer, y el grupo es el
que se ve en pantalla: cuentas contra tarjetas de crédito. `moved()` quedó `internal` y con
pruebas en `SettingsOrderTest`. El orden se guarda en cada paso, no solo al salir de edición.

**Logos:** los diez bancos del catálogo tienen marca empacada en `res/drawable-nodpi/`
(Santander, Falabella, MercadoPago, BancoEstado, BCI, Scotiabank y Security a 144 px; BICE a
128; Itaú a 32 y Banco de Chile a 16). Nadie se descarga nada: la app no pide `INTERNET`. Los
favicons de BancoEstado, BCI, Scotiabank y Security no sirven (403/404 en sus dominios y un
globo genérico en el servicio de Google), así que esas cuatro salen del emblema de su logo y
del ícono de su app en Play Store. Solo `Institution.OTHER` cae a la inicial con color.

**Verificado:** 434 pruebas, `lintDebug` sin errores y revisión en el A34 con la 0.7.7
(0.7.7 = `versionCode 15`).

**0.7.8:** el gesto del arrastre pasa del asa a **toda la fila** (logo y nombre incluidos) y
la fila agarrada se levanta con borde de marca de 2 dp, fondo más alto, sombra y 4 % de escala,
con háptico al empezar. El botón **Editar** lleva contorno (`WenaButton.outlineColor`).
Efecto lateral aceptado: con el gesto inmediato, tocar una fila en modo edición no desplaza la
lista; para eso está el resto de la pantalla y **Listo** para salir.

**0.7.9:** el reordenamiento deja de saltar. `onMove` devuelve si la lista cambió y el
desplazamiento se compensa con la altura real de la fila (`onSizeChanged`): el puesto se
intercambia al cruzar la mitad de la fila vecina y lo dibujado sigue al dedo sin brincos. El
asentado final y el realce son animaciones cortas (180 ms / 140 ms), y la escala baja de 4 % a
2 % con sombra de 6 dp.

### R10 — Traspaso contra transferencia de un tercero (hecho)

**El bug:** dos transferencias que mandaron otras personas ($6.600 el 03-12 y $7.040 el 04-12)
quedaron como traspaso. El aviso real de Santander es «El 04-12-2026 14:42:49 se realizó una
Transferencia hacia tu cuenta 000093987888 por $ 7.040. Saludos», **idéntico** al que manda
cuando la plata viene de otra cuenta del mismo dueño: no hay nombre ni remitente que los
distinga.

**La regla nueva:** solo la pata que **sale** se decide con el texto («desde tu cuenta» sin
destinatario = traspaso). La pata que **entra** con «hacia tu cuenta» se anota como ingreso
(`ParsedNotification.incomingTransfer`, comercio «Transferencia recibida», categoría de ingreso)
y se convierte en traspaso únicamente cuando aparece la que sale, del mismo monto, en otra
cuenta y dentro de la ventana de `findOppositeLeg`. `CaptureEngine.pairTransferLeg` hace el
emparejamiento en los dos sentidos y `TransactionRepository.linkTransfer` marca las dos patas y
les suelta la categoría: enlazar es la prueba de que la plata cambió de bolsillo.

**Costo asumido:** si la otra pata está en un banco que la app no lee, la plata que entra queda
como ingreso (antes quedaba como traspaso). Es el lado seguro: un ingreso de más se ve y se
corrige; un traspaso falso desaparece de los totales sin avisar.

**Verificado:** 436 pruebas (con el texto real de los dos avisos) y los dos movimientos
existentes reclasificados a mano a *Otros ingresos* en el A34.

### R11 — El correo del banco que manda la plata (hecho)

**Qué faltaba:** el push de Santander dice cuánto entró y en qué cuenta, pero no quién lo mandó.
El correo de BancoEstado —«Aviso de Transferencia de Fondos … Has recibido una Transferencia
Electrónica de nuestro(a) cliente Beatriz Amanda Salvo … Monto $7.040 … Fecha y hora
04/12/2026 14:42:48»— trae justo eso, y la app lo descartaba porque el remitente no estaba en la
lista de `MailSource`.

**Cómo entra:** `BankSource.BANCO_ESTADO` (solo correo, prioridad 2), remitentes `bancoestado` y
`bancoestado.cl`, frase `CLIENT_SENDER` en `MailParser` para leer el nombre del cliente y
`recibido/recibida` en `DirectionDetector`. El correo no dice en qué cuenta cayó la plata, así que
se marca `isCounterpart` y `CaptureEngine.completeCounterpart` lo usa solo para **completar** el
movimiento que el banco destino ya anotó —mismo monto, mismo sentido, ±15 min—: le pone el nombre
y lo deja confirmado. Sin ese movimiento el correo se descarta en vez de inventar una fila.

**Verificado:** 440 pruebas (dos del parser con el correo real y dos del motor: completa y no
inventa) y el +$7.040 del A34 quedó a nombre de Beatriz Amanda Salvo.

### R12 — Filtro por día en Movimientos y el rasgado sin techo (hecho)

**Movimientos:** tecla **Fecha** junto a la categoría, con calendario de un día. El selector de
**rango** de Material 3 se descartó: está pensado para pantalla completa y dentro de un diálogo el
encabezado («Fecha de inicio – finalización») se partía en cuatro renglones. El mes ya lo elige el
conmutador, así que lo que faltaba era el día. `MovementSearch.byDate` recorta por la fecha **del
movimiento** —la que dijo el banco—, incluidos los dos extremos, y `filtersActive` lo tiene en
cuenta para el estado vacío y «Limpiar filtros». El buscador dice «Nombre o monto exacto»: las
notas nunca se buscaron.

**El techo del rasgado:** `TornTopEdge` sumaba el vaivén (`height * 0.8f`) a los endpoints y a los
puntos de control, y los mandaba fuera del `Canvas`, que los recortaba en recto. Ahora cada tramo
reserva 15 % de margen arriba y abajo y el perfil se reparte en el 70 % restante: como los tres
puntos de una curva cuadrática están dentro, la curva también, y no hay nada que recortar. Para
más movimiento hay que subir `rasgado` en `HeroBlock`, no el vaivén.

**Verificado:** 444 pruebas y revisión en el A34 (el 4 de diciembre pasa de 13 a 6 movimientos y
«Quitar» los devuelve).

**0.8.3:** el arreglo anterior dejó el vaivén en ±1 dp y no se veía moverse. Ahora el perfil
**recorre** la franja en horizontal: `PerfilRasgado` se trata como un ciclo, se muestrea 48 veces
con un desfase que da una vuelta cada 9 s y los puntos se unen con curvas suaves. Todas las
alturas siguen en `[0, height]`, así que no hay recorte y el movimiento se nota. Comprobado
comparando capturas del borde en el A34.

## Backlog (no iniciar sin pedido)

- **Borrar movimientos (manual y destructivo):** con respaldo previo y solo a mano en el
  A34; confirmar que el saldo de la cuenta vuelve al cierre de la cartola y que las otras
  cuentas no cambian. `DeleteMovementsDialog` borra solo las filas de esa cuenta: el cierre
  de `account_snapshots` se queda y la otra pata de un traspaso sobrevive. Receta en
  `docs/pruebas.md`. Nunca desde una sesión automática.
- **7.1:** notificación local unos días antes del `paymentDay`.
- **5.2:** captura por SMS, solo si se confirma que el banco manda SMS de movimientos
  (Banco Falabella no los manda).
- **Release (casi cerrado):** `0.7.0` / `8`, locale split, `DataExtractionRules` y
  `StaticFieldLeak` hechos; keystore propio en `~/.wenagastos/` y APK firmado. La 0.7.0
  minificada corre en `emulator-5554` y en el A34 con los datos intactos (firmada con
  debug). Falta el único paso destructivo: pasar a la firma definitiva —desinstala y borra
  la base cifrada— y restaurar el `.wena`, que pide la contraseña del respaldo.
- **ABI splits / tamaño del APK**, solo si se distribuye a más dispositivos.
- **Auditoría opcional:** 3C tokenizer PDF, 4B dividir pantallas, E12 campos persistidos.
- **`.kilo/`:** commitear o ignorar; no afecta el roadmap.

## Dependencias

- R0, R1, R1.5, R2, R3 y R4 están cerrados en código y **verificados en el A34**
  (03-12-2026).
- R1 cubrió captura y diagnóstico; *Borrar movimientos* es destructivo, se hace a mano y
  vive en el backlog, no es un resto de R1.
- R4 depende de R3 y ya está cerrado en código.
- R0/R1 pueden ir en sesiones separadas; no mezclar con R2/R3/R4.

## Cómo empezar una sesión

Las sesiones nuevas leen este archivo, no la auditoría. Para una tarea concreta:

```text
Trabaja en /Users/wenasea/Documents/GitHub/wenagastos.
Lee docs/roadmap.md y ejecuta únicamente [R1|R1.5|R2|R3|R4].
No leas el informe de auditoría salvo que esta tarea lo indique.
Contexto mínimo: [pegar el bloque de la tarea].
No rehagas los lotes 0–6, no commitees .kilo/ y no avances a la tarea siguiente.
Al terminar reporta archivos, pruebas y bloqueos.
```
