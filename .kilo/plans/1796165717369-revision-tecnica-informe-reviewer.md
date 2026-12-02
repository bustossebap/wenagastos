# Auditoría de overengineering, code bloat y complejidad — Wenagastos

> Este documento es solo la auditoría. El roadmap canónico, con el contexto mínimo de cada
> sesión, está en `docs/roadmap.md`. No hace falta leer este archivo para ejecutar tareas.

## 1. Evaluación general

**Salud del código: aceptable, con deuda localizada.** El proyecto no sufre sobreingeniería estructural: hay un solo módulo Gradle, una sola Activity, Compose + Navigation, Room, DI manual (`AppContainer`/`VmFactories`) y ningún framework de casos de uso, Hilt, Koin, Retrofit ni serialización externa. Esa contención es correcta para una app offline de finanzas personales.

El problema no es “demasiadas capas”, sino:

- **Reglas financieras duplicadas** en `domain`, ViewModels y pantallas.
- **Dos pipelines de parseo** (notificación/correo) y **dos tokenizers PDF** que repiten política.
- **Estado y APIs muertas** diseminadas por los ViewModels.
- **Archivos gigantes** que mezclan varias responsabilidades.
- **Build de release sin minificar**, con dependencias transitivas no declaradas y tooling sin consumidores.
- **Arranque con migración de base en el hilo principal**, que es un riesgo de robustez más que de overengineering.

Los parsers PDF/XLS/XLSX/CSV/JSON escritos a mano son grandes (≈2.400 líneas solo en esos cinco archivos), pero están justificados: evitan dependencias pesadas y permiten probarlos en JVM. No son el objetivo de una simplificación ciega.

**Prioridad absoluta:** primero corregir dos inconsistencias funcionales detectadas al validar las reglas duplicadas; después limpiar sin cambiar comportamiento, y recién al final abordar extracciones arquitectónicas.

## 2. Método y evidencia

- Revisión estática de solo lectura; no se modificó código ni se ejecutó Gradle.
- Se auditaron 112 archivos Kotlin de `app/src/main` (≈20.000 líneas), tests, Gradle, manifiesto y recursos.
- Se verificaron referencias con búsqueda de texto y lectura directa antes de declarar código muerto.
- Los hallazgos se separan en **hechos** (verificados) y **sospechas** (requieren validación de producto o build).
- No se proponen módulos nuevos, interfaces nuevas ni dependencias nuevas salvo justificación concreta.

## 2b. Estado de ejecución observado en el árbol

La pestaña de implementación aplicó **Lote 0, Lote 1 y Lote 2** (según confirmación del
usuario); queda validarlo con la suite:

- [x] **F1:** `MovementsScreen` usa `Reports.expenses(dayTransactions)`; test en
  `ReportsTest`.
- [x] **F2/E2:** `BalancesViewModel` dejó de construir los mapas por cuenta; calcula
  `totalFixed/totalVariable/totalSavings` con `breakdownTotals()` sobre cuentas de efectivo.
  `BalancesSummaryCard` consume esos totales; test en `BalancesUiStateTest`.
- [x] **E1/E3/E4/E5/E6/E7/E8/E9/E10/E11/E13/E14:** eliminados el estado y las APIs muertas
  (categorías/captura en Ajustes, `loaded`, `formatCompact`, `BackupData.isEmpty`,
  `RawNotification.key`, `currentMonth`, `clearNotice`, alias `sources`, `WenaChip.enabled`,
  `dynamicColor`, `Csv.Sheet.delimiter`, `StatementFormats` y `StatementReport.balanceDate`).
- [x] **E15 parcial:** eliminados `Installments.label/remaining/pendingAmount` y
  `InstitutionBalance.unknown`.
- [x] **Lote 2:** `domain/Spending.kt` concentra `counted/expenses/income/fixed/variable/
  savings`; `Reports`, `Balances`, `Credit` y `LedgerViewModel` delegan. Tests en
  `SpendingTest`.
- [x] **Lote 3 (3A/3B):** `capture/ParseSupport.kt` comparte la política de captura;
  `TextDecoding` y `StatementGrid` comparten decoder/grilla; regex estáticas en
  `CardDetector`, `MerchantExtractor` y `TextNorm`. El tokenizer PDF quedó fuera (3C).
- [x] **Lote 4 (4A):** `ui/common/Formatting.kt` y `ui/common/ScreenBlocks.kt`; las
  pantallas ya los consumen. Falta el smoke visual en el emulador.
- [x] **Lote 5 (parcial):** `CategoryPick` pasó a `data.repo`; `MerchantCategories` y
  `MerchantQuality` a `domain`; el copy de `StatementReport`/`MergePlan` se movió a
  `ReportText`; `StatementImportRepository` extrajo `saveRows`/`linkTransferLegs`/
  `saveSnapshot`/`learnCardTerms`.
- [x] **Lote 6:** release con R8/`shrinkResources`, `lifecycle-runtime-compose` declarado,
  tooling retirado, configuration cache y limpieza de manifiesto.
- [ ] **E12:** `merchantNorm`, `isExpense` e `isReceivable` siguen en la base; no tocar sin
  migración.
- [ ] **Pendientes separados:** Lote 3C (tokenizer PDF), Lote 4B (dividir pantallas) y
  `assembleRelease`/lint, que no se ejecutaron.

**Validación observada:** suites nuevas (02:32 local) con **378 pruebas, 0 fallas, 0
errores**; el APK debug se regeneró a las 02:38, después de los cambios de fuente y build.
No se corrió lint, release/R8 ni el smoke visual de la UI.

El árbol también conserva los cambios de la fase anterior (Xls, tarjetas, borrado de
movimientos, héroe verde y documentación); no forman parte de esta ejecución del plan.

**Bloqueo de commit:** todavía no hay evidencia de que la suite compile/pase después de
estos borrados. Hay que correr `./gradlew :app:testDebugUnitTest` en la pestaña de
implementación. Los docs siguen diciendo **368 pruebas** y `docs/pruebas.md` **359**; hay
que actualizar el conteo después de la corrida. La afirmación de contraste “4,39:1, AA”
sigue pendiente y es un hallazgo anterior, no de esta auditoría.

## 3. Hallazgos funcionales colaterales (corregir antes de simplificar)

### F1. El subtotal diario de Movimientos incluye movimientos “Por revisar”

- **Ubicación:** `ui/movements/MovementsScreen.kt:202-204`.
- **Problema:** el subtotal del día suma `direction == DEBIT && !isTransfer` sin exigir `status == CONFIRMED`. El encabezado mensual sí usa `Reports.counted` (`domain/Reports.kt:66-70`), que excluye pendientes y traspasos.
- **Evidencia:** `TransactionDao.observeBetween` no filtra estado (`data/local/dao/TransactionDao.kt:14-21`); `LedgerViewModel.buildState` ya usa `Reports.counted` (`ui/ledger/LedgerViewModel.kt:128-131`). Por eso un día puede mostrar un subtotal mayor que el total del mes.
- **Por qué simplifica:** reemplazar el filtro local por `Reports.expenses(dayTransactions)` elimina una regla duplicada y alinea la pantalla con el dominio.
- **Alternativa:** usar `Reports.expenses` o, como mínimo, agregar `status == CONFIRMED` al filtro actual.
- **Beneficio:** consistencia visual y una sola definición de gasto.
- **Riesgo:** bajo; el total visible puede bajar si había pendientes, pero es la corrección esperada.
- **Prioridad:** alta. Agregar prueba de pantalla/dominio con un pendiente en el día.

### F2. El desglose “Efectivo” de Saldos incluye gastos de tarjetas de crédito

- **Ubicación:** `ui/balances/BalancesViewModel.kt:122-130` y `ui/balances/BalancesSummaryCard.kt:86-88`.
- **Problema:** `monthFixed`, `monthVariable` y `monthSavings` se construyen sobre `active` (todas las cuentas, incluidas tarjetas). La tarjeta suma los valores de esos mapas. `docs/pruebas.md:151` dice que el desglose de Saldos suma **solo cuentas de efectivo**.
- **Evidencia:** `BalancesUiState.totalFixed/totalVariable/totalSavings` (`:74-81`) ya existen y suman sobre `cash`, pero no se usan. Los mapas solo se consumen en esas tres sumas (`grep`); no hay lectura por cuenta.
- **Por qué simplifica:** usar los totales sobre `cash` corrige la semántica y elimina tres mapas y tres getters duplicados.
- **Alternativa:** reemplazar los mapas por `fixedTotal`, `variableTotal`, `savingsTotal` calculados sobre `cash`; o construir los mapas solo sobre `cash` si se prevé un desglose por cuenta (hoy no existe).
- **Beneficio:** cifra correcta, menos estado y menos cálculo.
- **Riesgo:** medio; cambia un número visible. Validar con una cuenta corriente y una tarjeta con compras.
- **Prioridad:** alta. Prueba de `BalancesViewModel`/`BalancesSummaryCard` con ambos tipos de cuenta.

## 4. Código eliminable

La evidencia de estos hallazgos es ausencia de referencias en `app/src/main` (verificada con búsqueda) y, cuando aplica, presencia solo en tests. Salvo indicación, son eliminaciones de bajo riesgo.

| ID | Archivo y ubicación | Problema / evidencia | Alternativa | Beneficio | Riesgo | Prioridad |
|---|---|---|---|---|---|---|
| E1 | `ui/settings/SettingsViewModel.kt:43-46,71-72,82-94` | `SettingsUiState.categories` y `capturedCount` no se leen; `categories`/`captureLogs` solo alimentan esos campos | Quitar campos, dependencias y flows del `combine` | Dos observaciones de base menos y estado más chico | Bajo | P1 |
| E2 | `ui/balances/BalancesViewModel.kt:28-32,74-81,122-136` | `monthFixed/monthVariable/monthSavings` y `totalFixed/totalVariable/totalSavings` duplican la misma información; los getters no se usan | Dejar solo tres totales sobre `cash` (ver F2) | Menos estado y una sola ruta de cálculo | Bajo/medio por F2 | P1 |
| E3 | `ui/ledger/LedgerViewModel.kt:45,157`; `ui/reports/ReportsViewModel.kt:53,191` | `loaded` se asigna pero nunca se lee | Eliminarlo o usarlo para un estado de carga real | Menos estado muerto | Bajo | P3 |
| E4 | `domain/Money.kt:31-40` | `formatCompact` no tiene referencias | Eliminar; si se necesita para ejes, escribirla cuando exista el consumidor | Menos API y código de formato sin uso | Bajo | P3 |
| E5 | `importexport/Backup.kt:28-34` | `BackupData.isEmpty` no se usa | Eliminar la propiedad | Menos superficie | Bajo | P3 |
| E6 | `capture/RawNotification.kt:16`; `WenagastosNotificationListener.kt:69` | `key` se asigna desde `sbn.key` pero ningún parser/motor lo lee | Quitar el campo y el plumbing | Menos estado | Bajo | P3 |
| E7 | `ui/ledger/LedgerViewModel.kt:105-107`; `ui/settings/SettingsViewModel.kt:300-302` | `currentMonth()` y `clearNotice()` no tienen llamadas | Eliminar ambos | API más chica | Bajo | P3 |
| E8 | `ui/capture/CaptureDiagnosticsViewModel.kt:29-32` | `sources` es un alias público de `statuses` | Exponer `statuses` directamente o renombrar el flow | Menos indirección | Bajo | P3 |
| E9 | `ui/common/Keys.kt:83-124` | `WenaChip.enabled` nunca se pasa; las ramas `!enabled` son inalcanzables | Quitar el parámetro y las ramas | Menos código y API | Bajo | P3 |
| E10 | `ui/theme/Theme.kt:103,108-112` | `dynamicColor` se conserva “por compatibilidad” pero ningún llamador lo activa | Eliminar parámetro, imports y rama | Menos código muerto | Bajo | P3 |
| E11 | `importexport/Csv.kt:36`; `Xls.kt:56`, `Xlsx.kt:65`, `Pdf.kt:82` | `Csv.Sheet.delimiter` solo se lee en tests; los otros formatos fijan `';'` artificialmente | Quitar `delimiter` del modelo; si se necesita, exponerlo solo desde `Csv.read` | Modelo más honesto | Bajo; actualizar tests | P3 |
| E12 | `data/local/entity/Entities.kt:133-138` | `merchantNorm`, `isExpense`, `isReceivable` se escriben y respaldan, pero no se leen en consultas ni UI; `isExpense` es derivable de `direction`/`isTransfer` | No borrar aún: requiere migración y compatibilidad de respaldos. Dejar de escribirlos o documentar que son legacy | Evita datos duplicados a futuro | Alto si se elimina sin migración | P3, no ahora |
| E13 | `data/local/StatementFormats.kt:12-19` | Envuelve dos llamadas a `Prefs` y un JSON; único consumidor `SettingsViewModel` | Integrar en `Prefs` o en el ViewModel | Una capa menos | Bajo | P3 |
| E14 | `data/repo/StatementImportRepository.kt:32,465` | `StatementReport.balanceDate` se escribe pero no se lee en producción | Verificar tests; si no se usa, quitar | Menos campo | Bajo | P3 |
| E15 | `domain/Installments.kt:51,58-62,82-83`; `domain/Balances.kt:42` | Varias APIs solo aparecen en tests | Mantener si fijan contrato; si no, eliminar | Menos superficie | Bajo | P3 |

**No eliminar por inercia:** `TransactionRunner`, `PoolKey`, `DocumentFiles`, `VmFactories`, `LocalContainer`, `BackupStamp`, `DbHeader`/`DbHex` y la capa de repositorios tienen justificación real (tests, transacciones, despacho por contenido o uniformidad). Se revisaron y no son sobreingeniería.

## 5. Código simplificable y duplicación

### S1. Las reglas de “gasto” están implementadas en cuatro lugares

- **Ubicación:** `domain/Reports.kt:66-70,188-221`; `domain/Balances.kt:118-168`; `domain/Credit.kt:159-174`; `ui/ledger/LedgerViewModel.kt:128-144`.
- **Problema:** `Reports.counted/expenses/fixedExpenses/variableExpenses/savings`, `Balances.*ByAccount`, `Credit.spent` y `LedgerViewModel` repiten filtros de estado, traspaso, dirección y cuota. Ya hubo un bug por esto en `BalancesViewModel.kt:120-121` (ahorros en cero).
- **Por qué simplifica:** una sola definición de “débito confirmado que cuenta” y de “cuota” evita que Reportes, Saldos y Tarjetas diverjan.
- **Alternativa:** objeto de dominio `Spending` con predicados (`isCounted`, `isInstallment`) y `breakdown(transactions, accountId: Long?)`; `Reports` lo usa con `accountId = null`, `Balances` por cuenta, `Credit` para compras del ciclo. `LedgerViewModel` consume `Reports.expenses/income/byCategory`.
- **Beneficio:** una sola fuente de verdad para cifras financieras; menos código repetido; pruebas más pequeñas.
- **Riesgo:** medio; los alcances no son idénticos (Saldos solo efectivo, Reportes todas las cuentas; tarjetas tienen su ciclo). Hay que parametrizar, no fusionar a ciegas.
- **Prioridad:** alta.

### S2. `NotifParser` y `MailParser` repiten la política de aceptación

- **Ubicación:** `capture/NotifParser.kt:46-121` y `capture/MailParser.kt:50-161`.
- **Problema:** listas `NOISE` solapadas, mismo `AmountExtractor.find` + `looksLikeBalanceOnly`, mismos mensajes de rechazo, misma dirección por defecto y misma regla de traspaso.
- **Alternativa:** un `ParseSupport`/`CaptureRules` con `rejectNoise`, `amountOrReject`, `directionOrDefault` y `transferMerchant`; cada parser conserva solo la extracción específica.
- **Beneficio:** una política única; un arreglo de ruido/monto no queda solo en una fuente.
- **Riesgo:** medio; hay tests extensos de captura, pero cambia el punto de decisión.
- **Prioridad:** alta.

### S3. `Pdf.runs` y `Pdf.rules` son dos escáneres del mismo content stream

- **Ubicación:** `importexport/Pdf.kt:679-757` y `:891-938`.
- **Problema:** ambos recorren comentarios, whitespace, literales, números y delimitadores; solo cambian los operadores interpretados (`Tm/Td/Tj` vs `m/l`).
- **Alternativa:** tokenizer único que entregue operandos + operador; `runs` y `rules` consumen el mismo flujo.
- **Beneficio:** menos duplicación y un solo lugar para escapes/paréntesis.
- **Riesgo:** medio; una regresión afecta columnas y montos. `PdfTest` cubre bastante.
- **Prioridad:** media-alta.

### S4. Lectura de montos fragmentada

- **Ubicación:** `domain/Money.kt:24-28`; `ui/balances/BalancesViewModel.kt:201-207`; `domain/Credit.kt:119-122`; `capture/AmountExtractor.kt:70-88`; `importexport/StatementImport.kt:592-611`; `importexport/Pdf.kt:127-132`.
- **Problema:** cinco contratos distintos de signo/cero/decimales. `Money.parse("-200.000")` devuelve `+200000`; `parseBalance` conserva el signo. Hoy cada llamada usa el parser correcto, pero nada impide el uso cruzado.
- **Alternativa:** en `Money`, separar `parsePositive`, `parseSigned` y `parseDecimal` con contratos explícitos; `Credit`/`Balances` delegan. Mantener el parser de cartola como capa aparte.
- **Beneficio:** una semántica de signo/cero y menos duplicación.
- **Riesgo:** medio; los formatos de banco y de UI no son idénticos.
- **Prioridad:** media.

### S5. Fechas y cuotas con lectores paralelos

- **Ubicación:** `importexport/StatementImport.kt:544-576`; `importexport/Pdf.kt:941-949,1066-1074`; `capture/MailParser.kt:106-107,264-285`; `domain/Installments.kt:92-108`.
- **Problema:** cada fuente tiene su propio parser de fecha; `Pdf.INSTALLMENT` solo reconoce `02/03`, mientras `Installments.parseCell` acepta más formas.
- **Alternativa:** `Dates.parseDdMmYyyy`/`parseStatementDate` reutilizables; `Pdf` usa `Installments.parseCell` para la columna de cuota.
- **Beneficio:** menos casos perdidos y una política de año consistente.
- **Riesgo:** medio; conservar overloads por fuente.
- **Prioridad:** media.

### S6. Formato de monto inline en `CaptureEngine`

- **Ubicación:** `capture/CaptureEngine.kt:348`.
- **Problema:** reconstruye el formato con `reversed().chunked(3)` en vez de `Money.format`.
- **Alternativa:** `Money.format(parsed.amount)`.
- **Beneficio:** una sola regla de separador y signo.
- **Riesgo:** bajo.
- **Prioridad:** baja-media.

### S7. Decodificación UTF-8/windows-1252 duplicada

- **Ubicación:** `importexport/DocumentFiles.kt:112-123`; `importexport/Pdf.kt:860-874,956`.
- **Problema:** misma secuencia de decoder estricto con fallback.
- **Alternativa:** `TextDecoding.decode(bytes)` compartido.
- **Beneficio:** un solo criterio para CSV/PDF/correo.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### S8. Construcción de grilla duplicada entre XLS y XLSX

- **Ubicación:** `importexport/Xls.kt:205-256`; `importexport/Xlsx.kt:187-207`.
- **Problema:** ambos usan `HashMap<fila, HashMap<columna, texto>>`, ancho máximo, orden y filtrado de filas vacías.
- **Alternativa:** `StatementGrid.fromCells()` compartido.
- **Beneficio:** comportamiento idéntico entre formatos y menos código.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### S9. Dos definiciones de “traspaso propio”

- **Ubicación:** `importexport/StatementImport.kt:446-450`; `capture/TransferDetector.kt:28-30`.
- **Problema:** la cartola marca cualquier “traspaso” o pago de tarjeta; la notificación exige verbo + “hacia/desde/entre tus cuentas”. Un “Traspaso a Juan Pérez” sería traspaso en cartola y gasto en aviso.
- **Alternativa:** mover la regla a `domain` y usarla en ambos caminos, o al menos hacer que la cartola consulte `TransferDetector`.
- **Beneficio:** una semántica de plata que no se gasta.
- **Riesgo:** medio; validar fixtures de cartola.
- **Prioridad:** media.

### S10. Unicidad de categorías distinta del matching

- **Ubicación:** `domain/CategoryEdit.kt:59`; `capture/CategoryPick.kt:37-38`.
- **Problema:** se rechazan duplicados con `equals(ignoreCase)`, pero el matching usa `TextNorm.plain` (quita tildes). “Educación” y “Educacion” pueden coexistir y la captura elige una.
- **Alternativa:** comparar también con `TextNorm.plain` en `CategoryEdit`.
- **Beneficio:** evita categorías gemelas.
- **Riesgo:** bajo; usuarios con variantes deliberadas son improbables.
- **Prioridad:** media.

### S11. `LedgerViewModel` reimplementa `Reports`

- **Ubicación:** `ui/ledger/LedgerViewModel.kt:128-144`.
- **Problema:** recalcula gastos/ingresos y agrupa por categoría en vez de usar `Reports.expenses/income/byCategory`.
- **Alternativa:** usar las funciones de dominio y mapear a `CategorySlice`.
- **Beneficio:** misma definición de gasto y reparto porcentual.
- **Riesgo:** bajo; cuidar la fila “sin categoría”.
- **Prioridad:** media.

### S12. Componentes de UI duplicados

- **Ubicación:** cabecera de subpantalla en `BalancesScreen.kt:77-98`, `CreditCardsScreen.kt:67-88`, `MerchantRulesScreen.kt:60-86`, `CaptureDiagnosticsScreen.kt:72-100`; aviso de tarea en `DataCard.kt:118-140` y `StatementsCard.kt:117-138`; desglose en `BalancesSummaryCard.kt:80-101` y `ReportsScreen.kt:511-515`; ciclo de tarjeta en `BalancesScreen.kt:362-394` y `CreditCardsScreen.kt:307-330`; fila de presupuesto en `DashboardScreen.kt:255-292` y `ReportsScreen.kt:731-784`.
- **Problema:** misma estructura visual con pequeñas variantes; riesgo de divergencia.
- **Alternativa:** extraer `SubscreenHeader`, `TaskNotice`, `BreakdownFigures`, `CreditCycleLines`, `BudgetStatusRow` a `ui/common`.
- **Beneficio:** consistencia y menos código.
- **Riesgo:** bajo; validar diferencias de layout.
- **Prioridad:** baja-media.

### S13. Pluralización y filtros numéricos dispersos

- **Ubicación:** `SettingsViewModel.kt:374`; `SettingsScreen.kt:174`; `AccountEditDialog.kt:412-413`; `MovementsScreen.kt:155-159`; `DashboardScreen.kt:75-80`; filtros `isDigit().take(n)` en varias pantallas.
- **Alternativa:** helpers `plural(...)` y `digitsOnly(max)` en `ui/common`.
- **Beneficio:** textos consistentes.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### S14. Validación de cuotas duplicada

- **Ubicación:** `ui/editor/EditorViewModel.kt:116-128`; `ui/editor/TransactionEditorScreen.kt:627-633`.
- **Problema:** misma validación de rango en guardado y en hint.
- **Alternativa:** `Installments.validate(number, total): String?`.
- **Beneficio:** hint y guardado no se contradicen.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### S15. Campos de plantilla repetidos

- **Ubicación:** `importexport/StatementTemplate.kt:71-83,118-132,145-157`; `importexport/StatementImport.kt:210-220`.
- **Problema:** los mismos nueve campos se enumeran en serialización, detección, deserialización y construcción.
- **Alternativa:** mapa canónico de columnas y constructores derivados.
- **Beneficio:** agregar una columna deja de exigir cuatro ediciones.
- **Riesgo:** bajo-medio.
- **Prioridad:** baja-media.

### S16. Regex recompiladas en caminos calientes

- **Ubicación:** `capture/CardDetector.kt:65-71`; `capture/MerchantExtractor.kt:87-88`; `domain/TextNorm.kt:10-15`.
- **Problema:** se crean `Regex` en cada llamada de notificación.
- **Alternativa:** `private val` estáticas.
- **Beneficio:** menos allocaciones, sin cambiar comportamiento.
- **Riesgo:** bajo.
- **Prioridad:** baja.

## 6. Abstracciones innecesarias

Además de E8/E9/E10/E13:

- **`Ledger.scope` y `Ledger.selectable`** (`domain/Ledger.kt:17-25`) son one-liners con un consumidor cada uno; `selectable` repite el filtro de `Balances.accounts`. Se pueden convertir en helpers privados o unificar “cuenta visible/seleccionable” en una regla compartida. Prioridad baja.
- **`StatementFormats`** es un wrapper de 20 líneas sobre `Prefs` + JSON; no aporta una responsabilidad propia. Prioridad baja.
- **`CaptureDiagnosticsViewModel.sources`** es un alias; eliminar la indirección.
- **`WenaChip.enabled`** y **`dynamicColor`** son parámetros preventivos sin consumidores.
- **No son innecesarios:** `TransactionRunner` (seam de pruebas), `PoolKey` (evita consultas repetidas), `DocumentFiles` (detección por contenido), `VmFactories`/`LocalContainer` (DI manual coherente), `BackupStamp` (fecha + recordatorio), `DbHeader`/`DbHex` (unidades pequeñas y testeadas).

## 7. Problemas arquitectónicos

### A1. Ciclos de dependencia entre paquetes

- **Ubicación:** `data/repo/StatementImportRepository.kt:3-4` importa `capture.CategoryPick` y `capture.MerchantQuality`; `capture/CaptureEngine.kt:11-15` y `capture/CategoryPick.kt:4-5` importan `data.repo`. `data/local/StatementFormats.kt:5` importa `importexport.StatementTemplate`, mientras `importexport/Backup.kt`, `Export.kt` y `StatementImport.kt` importan `data.local.entity`.
- **Problema:** las capas no son unidireccionales; `data` depende de `capture`/`importexport`.
- **Alternativa acotada:** mover `MerchantQuality` y `MerchantCategories` a `domain` (solo dependen de `TextNorm`/`Direction`). Mover `CategoryPick` a `data.repo` o a un paquete neutral que acepte repos; no moverlo a `domain` sin resolver su dependencia de repositorios. Mover `StatementTemplate` a `domain` o `StatementFormats` a `importexport`.
- **Beneficio:** dependencias en un solo sentido y tests de `data` sin compilar `capture`.
- **Riesgo:** bajo si se limita a mover archivos; medio si se intenta purificar todo de una vez.
- **Prioridad:** baja-media; hacerlo solo al tocar esos archivos.

### A2. `SettingsViewModel` es un god object

- **Ubicación:** `ui/settings/SettingsViewModel.kt:68-387` (9 dependencias, 387 líneas).
- **Problema:** mezcla CRUD de cuentas, fusión, exportación CSV/JSON, respaldo cifrado/restauración, importación/deshacer cartolas y avisos. El estado `busy/notice` es compartido por flujos distintos.
- **Alternativa:** no dividir por reflejo. Primero eliminar estado/dependencias muertas (E1). Si el archivo sigue creciendo, extraer un `FileTaskRunner` pequeño o separar `BackupViewModel`/`StatementsViewModel`; no crear tres capas nuevas.
- **Beneficio:** menor superficie de estado y pruebas por flujo.
- **Riesgo:** medio-alto si se divide la pantalla completa; alto costo de recablear DI/navegación.
- **Prioridad:** media, opcional; hacer solo si se siguen agregando flujos de archivo.

### A3. `AppContainer` prepara la base en el hilo principal

- **Ubicación:** `WenagastosApp.kt:51-70,175-177`; `data/local/DbEncryption.kt:41-89`.
- **Problema:** `System.loadLibrary`, `DbKey.load()` y `DbEncryption.migrateIfNeeded()` ocurren en `Application.onCreate`. En la primera apertura tras una migración de texto plano a cifrado se copia la base completa antes de `setContent`.
- **Alternativa:** extraer `DbBootstrap` (llave + migración + creación de Room) y ejecutarlo en `appScope`, con un estado `base lista/error` que consuma `MainActivity`/`DbBrokenScreen`. No cambiar el orden de negocio, solo el hilo.
- **Beneficio:** evita ANR en la primera apertura y achica `AppContainer`.
- **Riesgo:** medio-alto; `dbProblem` y la pantalla de error dependen del orden de inicialización. Requiere prueba de arranque con base vieja.
- **Prioridad:** media-alta; es robustez, no estética.

### A4. `StatementImportRepository.import` concentra demasiadas reglas

- **Ubicación:** `data/repo/StatementImportRepository.kt:240-480` (≈240 líneas) y `:550-573`.
- **Problema:** recorre filas, deduplica, categoriza, decide traspaso/pago, enlaza patas, guarda snapshot, aprende cupo/fechas y arma el reporte.
- **Alternativa acotada:** extraer privadas `saveRows`, `linkTransferLegs`, `saveSnapshot`, `learnCardTerms`; mover `StatementReport.describe()` y `UndoReport.describe()` (~120 líneas de copy) a `ui/settings` o `domain` de presentación. No reescribir el núcleo.
- **Beneficio:** legibilidad y pruebas aisladas; `data` deja de contener copy de pantalla.
- **Riesgo:** medio si se mueve lógica; bajo si solo se extraen privadas y copy.
- **Prioridad:** media.

### A5. Pantallas Compose gigantes

- **Ubicación:** `ui/reports/ReportsScreen.kt` (866), `ui/editor/TransactionEditorScreen.kt` (667), `ui/balances/BalancesScreen.kt` (559), `ui/settings/AccountEditDialog.kt` (413).
- **Problema:** múltiples secciones y estados en un solo composable; el editor concentra 15 `rememberSaveable`.
- **Alternativa:** extraer secciones (`CategoriesCard`, `TrendCard`, `BudgetsCard`, `InstallmentsCard`; editor: monto/fecha, cuotas, traspaso, categoría/regla; cuenta: formulario vs acciones destructivas).
- **Beneficio:** lectura y pruebas de UI más simples.
- **Riesgo:** bajo si es mecánico; validar navegación/estado.
- **Prioridad:** media-baja.

### A6. Copy de presentación en la capa de datos

- **Ubicación:** `StatementImportRepository.kt:73-168,182-194`; `AccountMergeRepository.kt:19-37`.
- **Problema:** ~120 líneas de frases en español dentro de repositorios; los consumidores son UI.
- **Alternativa:** mover `describe()` a `ui/settings` o a un formateador de dominio de presentación.
- **Beneficio:** `data` deja de contener copy; facilita traducción y pruebas.
- **Riesgo:** bajo (movimiento mecánico).
- **Prioridad:** media-baja.

### A7. `ReportsViewModel` mezcla reportes y CRUD de categorías

- **Ubicación:** `ui/reports/ReportsViewModel.kt:110-163`.
- **Problema:** además de reportes, crea/edita/archiva categorías y presupuestos.
- **Alternativa:** mover ese CRUD a `CategoryRepository`/un VM de categorías; no urge.
- **Beneficio:** responsabilidades más claras.
- **Riesgo:** medio; la UI de categorías vive dentro de Reportes.
- **Prioridad:** baja-media, opcional.

## 8. Dependencias, build y recursos

### B1. Release sin minificar ni reducir recursos

- **Ubicación:** `app/build.gradle.kts:23-31`; `proguard-rules.pro`.
- **Problema:** `isMinifyEnabled = false`, sin `shrinkResources`; R8 no se usa. Para una app con SQLCipher (JNI) y Compose, el APK/AAB de release queda innecesariamente grande.
- **Alternativa:** activar R8 + `shrinkResources` en release, con keep-rules para SQLCipher/reflexión de Room y prueba instrumentada.
- **Beneficio:** reducción típica de tamaño y mejor arranque; impacto alto si el APK importa.
- **Riesgo:** medio; SQLCipher/JNI y Room pueden requerir reglas. Probar release y migración.
- **Prioridad:** alta si se distribuye APK; media si se usa App Bundle con ABI splits.

### B2. `lifecycle-runtime-compose` se usa sin declararse

- **Ubicación:** `gradle/libs.versions.toml:19`; `app/build.gradle.kts:59-86`; imports `androidx.lifecycle.compose.*` en 12 archivos.
- **Problema:** hoy resuelve por tránsito; una actualización de Activity/ViewModel puede quitarlo del classpath.
- **Alternativa:** agregar `implementation(libs.androidx.lifecycle.runtime.compose)`.
- **Beneficio:** build reproducible.
- **Riesgo:** bajo.
- **Prioridad:** media.

### B3. Dependencias sin consumidor directo

- **Ubicación:** `app/build.gradle.kts:61` (`lifecycle-runtime-ktx`), `:68` (`ui-tooling-preview`), `:79` (`ui-tooling`).
- **Problema:** no hay `lifecycleScope` directo; no hay `@Preview` en el repo. `ui-tooling` solo está en debug.
- **Alternativa:** retirar `lifecycle-runtime-ktx` si el build compila con `lifecycle-runtime`; retirar `ui-tooling-preview`/`ui-tooling` hasta que existan previews, o agregar previews que las justifiquen.
- **Beneficio:** grafo y build más chicos.
- **Riesgo:** bajo; verificar compilación.
- **Prioridad:** baja-media.

### B4. ABI, App Bundle y configuración de release

- **Ubicación:** `app/build.gradle.kts` (sin bloque `ndk`/`splits`; sin `signingConfig`).
- **Problema:** SQLCipher trae JNI para varias ABI; un APK universal pesa más. No hay firma de release declarada.
- **Alternativa:** publicar AAB (separa ABI) o `abiFilters` si se conocen los dispositivos; definir firma en CI o Gradle si no existe.
- **Beneficio:** tamaño y distribución.
- **Riesgo:** medio; excluir una ABI rompe instalaciones.
- **Prioridad:** media/informativa.

### B5. `dynamicColor`, `supportsRtl` y textos hardcodeados

- **Ubicación:** `ui/theme/Theme.kt:103`; `AndroidManifest.xml:37`; `res/values/strings.xml` (solo `app_name`).
- **Problema:** `dynamicColor` muerto; `supportsRtl=true` sin traducciones; casi todo el texto está en Kotlin.
- **Alternativa:** quitar `dynamicColor`; si no habrá árabe/hebreo, evaluar `supportsRtl`; migrar a `strings.xml` solo si se planea i18n.
- **Beneficio:** menos configuración preventiva.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### B6. Configuración de build menor

- **Ubicación:** `gradle.properties:4` (configuration cache off); `themes.xml:5-6` (status/navigation bar colors con edge-to-edge).
- **Alternativa:** evaluar configuration cache; quitar atributos obsoletos.
- **Beneficio:** builds más rápidos y tema más limpio.
- **Riesgo:** bajo.
- **Prioridad:** baja.

### 8b. Mejoras opcionales (no son deuda actual)

- **Strings/i18n:** migrar textos a `strings.xml` solo si se planea otro idioma; hoy todo está en Kotlin y funciona.
- **Previews de Compose:** si se agregan `@Preview`, conservar `ui-tooling`; si no, retirarlo.
- **Firma de release:** configurar si se publica fuera de CI; no es sobreingeniería, es completitud.
- **ABI splits:** decidir según distribución; no agregar si se publica AAB.
- **`formatCompact`:** conservar solo si se planea un gráfico que lo use; hoy es código preventivo.
- **APIs de dominio usadas solo por tests:** conservar si fijan contratos; eliminar si son variantes abandonadas.
- **Campos persistidos sin lectura:** planificar migración solo si se decide limpiar el esquema; no es una tarea de esta auditoría.

### 8c. Sospechas que requieren validación

- **`lifecycle-runtime-ktx`:** no hay `lifecycleScope`; puede ser transitiva. Confirmar con build antes de retirarla.
- **Mover `CategoryPick` a `data.repo`:** rompe el ciclo actual, pero puede crear otro si se mueve a `domain` sin resolver sus repositorios. Validar el grafo antes de mover.
- **Dividir `SettingsViewModel`:** puede mejorar responsabilidades, pero también agregar DI/navegación; no hacerlo sin una necesidad concreta.
- **Bootstrap asíncrono:** es la intervención de mayor riesgo; requiere prueba de migración y de la pantalla de error.
- **`StatementReport.balanceDate`:** solo se lee en tests; confirmar que no se usa en una pantalla antes de borrarlo.

## 9. Priorización

### P0 — Corrección funcional antes de refactorizar

1. **F1:** subtotal diario sin pendientes.
2. **F2:** desglose de Saldos solo con cuentas de efectivo.
3. **S1:** unificar las reglas de gasto para que F1/F2 no reaparezcan.

### P1 — Simplificación de alto valor y bajo riesgo

4. **E1/E2/E3/E7/E8/E9/E10/E11:** barrido de estado/APIs muertas.
5. **S2:** política compartida de `NotifParser`/`MailParser`.
6. **S3:** tokenizer único de PDF.
7. **A6:** mover copy de presentación fuera de `data`.

### P2 — Consistencia y legibilidad

8. **S4/S5:** contratos de monto y fecha (sin fusionar formatos de banco a ciegas).
9. **S9/S10/S11:** traspaso, unicidad de categorías y `LedgerViewModel` sobre `Reports`.
10. **A4:** extraer privadas de `StatementImportRepository`.
11. **S12/S13/S14/S15/S16:** helpers y componentes compartidos.
12. **A5:** dividir pantallas gigantes por secciones.

### P3 — Arquitectura y build opcionales

13. **A3:** bootstrap de base asíncrono (solo con prueba de arranque y migración).
14. **A2:** separar `SettingsViewModel` solo si sigue creciendo.
15. **A1:** romper ciclos moviendo piezas puras cuando se toquen esos archivos.
16. **B1/B2/B3/B4/B5/B6:** R8, dependencias directas, tooling, ABI, configuración.

## 10. Arquitectura mínima recomendada

No hace falta agregar capas; hace falta **respetar las que ya existen**:

- **Un solo módulo Gradle**, una Activity, Compose + Navigation, Room y DI manual. No introducir Hilt/Koin, módulos por feature ni una capa de casos de uso.
- **`domain`**: cálculos y políticas puras (Money, Dates, Spending, Transfers, Installments, Reports, Credit, Balances). Debe concentrar las reglas que hoy están duplicadas.
- **`data`**: entidades, DAOs, repositorios y transacciones. No debe contener copy de UI ni depender de `capture`/`importexport`; si hay ciclos, mover solo piezas puras.
- **`importexport` y `capture`**: adaptadores de entrada. Comparten helpers de texto, monto, fecha, grilla y tokenización, pero conservan sus parsers específicos.
- **`ui`**: pantallas, ViewModels y componentes. Los ViewModels consumen repositorios/dominio; no reimplementan reglas financieras.
- **Build**: R8 + `shrinkResources` en release, dependencias directas declaradas, AAB/ABI si se distribuye.
- **Parsers**: mantener los escritos a mano; no reemplazarlos por POI/iText/serialización. La inversión ya está hecha y permite tests JVM.

## 11. Impacto y riesgo por intervención

| Intervención | Impacto | Riesgo | Validación |
|---|---|---|---|
| F1 subtotal diario | Alto (corrección visible) | Bajo | Test con pendiente en el día |
| F2 desglose efectivo | Alto (cifra visible) | Medio | Test con cuenta + tarjeta; revisar docs |
| S1 reglas de gasto | Alto (consistencia) | Medio | Tests de Reports/Balances/Credit/Ledger |
| E1–E15 muertos | Bajo/medio (limpieza) | Bajo | Compilar; revisar tests-only antes de borrar |
| S2 captura compartida | Medio (mantenibilidad) | Medio | Tests de Notif/Mail/CaptureEngine |
| S3 tokenizer PDF | Medio (mantenibilidad) | Medio | PdfTest completo + fixture real |
| A6 copy fuera de data | Bajo | Bajo | Tests de mensajes/UI |
| S4/S5 montos/fechas | Medio | Medio | Tests de formatos y años límite |
| A4 extraer privadas | Bajo (legibilidad) | Bajo/medio | Tests de importación existentes |
| A5 dividir pantallas | Bajo/medio | Bajo | Revisión visual y navegación |
| A3 bootstrap async | Alto (ANR) | Alto | Prueba de arranque con base vieja |
| A2 dividir Settings | Medio | Medio/alto | Pruebas de cada flujo y DI |
| B1 R8/shrink | Alto (tamaño) | Medio | Release instalado + migración SQLCipher |
| B2/B3 dependencias | Bajo | Bajo | Compilación |
| B4 ABI/AAB | Medio (tamaño) | Medio | Instalación en ABI soportadas |
| E12 campos persistidos | Bajo (limpieza) | Alto | Migración + respaldos; diferir |

## 12. Plan de simplificación por lotes

1. **Lote 0 — Corrección funcional (hecho):** F1 y F2, con tests de dominio/VM y revisión de la documentación que fija el alcance de Saldos. Queda validar la suite.
2. **Lote 1 — Barrido muerto (siguiente):** E1–E11 y E13–E15. Compilar y ejecutar tests después de cada grupo. No tocar E12.
3. **Lote 2 — Reglas financieras:** extraer `Spending` y hacer que `Reports`, `Balances`, `Credit`, `LedgerViewModel` lo consuman. Mantener los alcances actuales (Saldos solo efectivo, Reportes todas las cuentas).
4. **Lote 3 — Captura/importación:** S2 (política compartida), S7 (decoder), S8 (grilla), S16 (regex). Después S3 (tokenizer PDF) y S4/S5 (monto/fecha) en incrementos separados.
5. **Lote 4 — UI:** S12/S13/S14/S15 y A5. Extraer solo bloques repetidos; no reescribir pantallas completas.
6. **Lote 5 — Arquitectura:** A4 (privadas de importación) y A6 (copy). A1 solo al tocar esos archivos. A3 y A2 solo si hay presupuesto de riesgo y pruebas de arranque/flujo.
7. **Lote 6 — Build:** B1, B2, B3, B4, B5, B6. R8/SQLCipher primero, con prueba de release.

**Orden recomendado:** 0 → 1 → 2 → 3 → 4 → 6 (build puede ir en paralelo si no toca código) → 5.

### Lote 2 — Reglas de gasto compartidas (siguiente)

**Objetivo:** una sola definición de “movimiento que cuenta”, “gasto”, “ingreso”, “fijo”,
“variable” y “ahorro”, sin cambiar los alcances actuales: Saldos suma solo efectivo; Reportes
suma todas las cuentas; Tarjetas conserva su ciclo.

**Archivos:** `domain/Reports.kt`, `domain/Balances.kt`, `domain/Credit.kt`,
`ui/ledger/LedgerViewModel.kt`, nuevo `domain/Spending.kt`; tests
`domain/ReportsTest.kt`, `domain/BalancesTest.kt`, `domain/CreditTest.kt`,
`domain/LedgerTest.kt`.

**Diseño propuesto:**

- `internal object Spending` en `domain/Spending.kt` con:
  - `counted(txs)` = `CONFIRMED && !isTransfer`.
  - `expenses(txs)` / `income(txs)` = `counted` filtrado por dirección.
  - `fixed(txs)` = débitos confirmados con `installmentTotal != null`.
  - `variable(txs)` = débitos confirmados sin cuota y sin traspaso.
  - `savings(txs)` = débitos confirmados con `isTransfer`.
  - `confirmedDebits(txs)` privado, para que no vuelva a aparecer la combinación
    `status`/`direction` en otros archivos.
- `Reports` conserva su API pública y delega: `counted`, `expenses`, `income`,
  `fixedExpenses`, `variableExpenses`, `savings`. `series` y `byCategory` usan
  `Spending.counted`.
- `Balances.monthSpend`, `fixedExpensesByAccount`, `variableExpensesByAccount` y
  `savingsByAccount` filtran por `accountId` y delegan en `Spending`; no repiten el filtro.
- `Credit.spent` usa `Spending.counted` y luego el filtro de cuenta/fecha del ciclo.
- `LedgerViewModel.buildState` deja de filtrar a mano: usa `Reports.expenses`,
  `Reports.income` y `Reports.byCategory`, mapeando `CategoryTotal` a `CategorySlice`.
- No se agregan interfaces, use cases ni un `SpendingSlice`; las funciones bastan.

**Decisión tomada:** conservar el comportamiento actual. Si un traspaso trae
`installmentTotal`, sigue sumando en `fixed` y en `savings`. Este lote es un refactor puro:
no cambia números. La corrección de esa superposición queda para otro cambio con un fixture
real.

**Tareas ordenadas:**

1. Crear `domain/Spending.kt` con los predicados y sumas, sin cambiar fórmulas.
2. Hacer que `Reports` delegue y que `series`/`byCategory` usen `Spending.counted`.
3. Hacer que `Balances` filtre por cuenta y delegue; borrar filtros locales.
4. Hacer que `Credit.spent` use `Spending.counted` y conserve el filtro de ciclo.
5. Reemplazar los filtros de `LedgerViewModel` por `Reports.expenses/income/byCategory`.
6. Agregar `SpendingTest` y el cross-check Reports/Balances/Credit.
7. Ejecutar `./gradlew :app:testDebugUnitTest`; no tocar UI ni datos.

**Pruebas:**

- Nuevo `SpendingTest`: matriz con `CONFIRMED`/`PENDING`, débito/crédito, traspaso/no,
  cuota/no y dos cuentas; cada cubo y `counted/expenses/income`.
- Cross-check: para un mismo mes y cuentas, `Reports.expenses ==
  sum(Balances.monthSpendByAccount)`; ídem fijos, variables y ahorros.
- `CreditTest`: `Credit.spent` coincide con `Spending` para el ciclo de una tarjeta.
- `ReportsTest`/`BalancesTest`/`LedgerTest` existentes deben pasar sin cambios.

**Criterio de aceptación:** no cambia ningún número visible; las cuatro rutas usan las
mismas funciones; no quedan filtros duplicados de `CONFIRMED`/`isTransfer` en
`Reports`/`Balances`/`Credit`/`LedgerViewModel`; suite JVM verde.

**Riesgos:** el filtro de fecha del ciclo de tarjeta no es el mismo que el del mes; mantenerlo
en `Credit`; `byCategory` de Ledger no necesita presupuesto, pero mapear `CategoryTotal` es
más simple que duplicar el agrupamiento; los tests actuales fijan la mayoría de los totales.

### Lote 3 — Captura e importación: helpers compartidos (hecho)

**Objetivo:** quitar duplicación de bajo riesgo sin cambiar ningún resultado. Este lote es
deliberadamente conservador; el tokenizer PDF y los contratos de monto/fecha van en sub-lotes
separados.

**3A. Captura compartida**

- Nuevo `capture/ParseSupport.kt` con:
  - `rejectNoise(normalized, noise: List<Regex>): String?` (devuelve el motivo o `null`).
  - `amountOrReject(text, body): Pair<Long, String?>?` o equivalente, reutilizando
    `AmountExtractor.find` + `looksLikeBalanceOnly` y los mismos mensajes.
  - `directionOrDebit(body, text)` para la cadena de fallback de `NotifParser`.
  - `isOwnTransfer(text, hasTarget)` para la regla común.
- `NotifParser` conserva su `NOISE`, su fallback de comercio y su `ParsedNotification`.
- `MailParser` conserva su `NOISE`, su lista `MOVEMENT` obligatoria, sus campos y su
  `occurredAt`.
- No se unifican parsers ni se comparte el fallback de comercio.

**3B. Importación compartida (sin PDF todavía)**

- Nuevo `importexport/TextDecoding.kt` con el decoder estricto UTF-8 → windows-1252; usarlo
  en `DocumentFiles` y `Pdf`.
- Nuevo `importexport/StatementGrid.kt` para la grilla `fila -> columna -> texto`, ancho,
  orden y filas vacías; usarlo en `Xls` y `Xlsx`.
- Convertir en `private val` estáticas las regex de `CardDetector`, `MerchantExtractor` y
  `TextNorm` que hoy se compilan por llamada.

**3C. PDF (decisión pendiente)**

- Unificar `Pdf.runs` y `Pdf.rules` en un tokenizer de operandos + operador. Es más riesgoso
  porque toca columnas y montos; si no entra en este lote, va como `Lote 3C` separado con
  `PdfTest` y el fixture real.

**Pruebas:**

- `NotifParserTest`, `MailParserTest`, `CaptureEngineTest` sin cambios de expectativas.
- `CsvTest`, `XlsTest`, `XlsxTest` y `DocumentFiles`/`PdfTest` para decoder/grilla.
- `PdfTest` completo + fixture real si se hace 3C.
- Comparar salidas antes/después con fixtures existentes; no aceptar cambios de texto/monto.

**Tareas ordenadas:**

1. Crear `capture/ParseSupport.kt` y migrar `NotifParser` sin cambiar sus mensajes ni su
   fallback de comercio.
2. Migrar `MailParser` conservando `MOVEMENT` obligatorio, campos y `occurredAt`.
3. Correr `NotifParserTest`, `MailParserTest` y `CaptureEngineTest`.
4. Crear `TextDecoding` y migrar `DocumentFiles`/`Pdf`; correr `PdfTest`.
5. Crear `StatementGrid` y migrar `Xls`/`Xlsx`; correr `XlsTest`/`XlsxTest`.
6. Convertir regex por llamada en `private val` en `CardDetector`, `MerchantExtractor` y
   `TextNorm`; correr la suite de captura.
7. No tocar el tokenizer PDF en este lote.

**Criterio de aceptación:** mismos resultados en todos los tests; menos filtros/decoders
duplicados; `NotifParser` y `MailParser` conservan sus diferencias (MOVEMENT obligatorio,
fallback de comercio, `isCounterpart`); no se toca UI ni datos.

**Riesgos:** unificar listas de ruido o exigir MOVEMENT al notificador cambiaría capturas;
compartir el decoder debe conservar el fallback exacto; la grilla Xls/Xlsx debe mantener
filas vacías y ancho; el tokenizer PDF es el cambio de mayor riesgo y por eso se separa.

**Decisión tomada:** el Lote 3 incluye solo 3A y 3B. El tokenizer PDF queda como **Lote 3C**
separado, con `PdfTest` y el fixture real.

### Lote 4 — UI: componentes y helpers compartidos (siguiente)

**Objetivo:** quitar duplicación visual y de validación sin rediseñar pantallas ni cambiar
textos. Las pantallas grandes se dividen solo si el cambio es mecánico y no altera estado.

**4A. Componentes/helpers compartidos**

- `SubscreenHeader`: título, subtítulo y flecha de volver en `BalancesScreen`,
  `CreditCardsScreen`, `MerchantRulesScreen` y `CaptureDiagnosticsScreen`.
- `TaskNotice`: bloque de “Trabajando…”/aviso en `DataCard` y `StatementsCard`.
- `BreakdownFigures`: filas Fijos/Variables/Ahorros en `BalancesSummaryCard` y `ReportsScreen`.
- `CreditCycleLines`: ciclo/corte/vencimiento en `BalancesScreen` y `CreditCardsScreen`.
- `BudgetStatusRow`: fila de presupuesto en `DashboardScreen` y `ReportsScreen`.
- Helpers puros `plural(...)` y `digitsOnly(max)` en `ui/common`; reemplazar los usos de
  `SettingsViewModel`, `SettingsScreen`, `AccountEditDialog`, `MovementsScreen` y
  `DashboardScreen`.
- Mover la validación de cuotas a `Installments.validate(number, total): String?` y usarla
  tanto en el ViewModel como en el hint del editor.
- Unificar la lista canónica de columnas de `StatementTemplate` para no repetir los nueve
  campos en serialización, detección, deserialización y construcción.

**4B. Pantallas grandes (opcional, no en este lote salvo decisión)**

- `ReportsScreen` (866), `TransactionEditorScreen` (667) y `BalancesScreen` (559) se pueden
  dividir por secciones (`CategoriesCard`, `TrendCard`, `BudgetsCard`; monto/fecha, cuotas,
  traspaso, categoría; cuentas vs acciones). Es churn mecánico y no reduce complejidad de
  estado; mejor en un lote separado.

**Tareas ordenadas:**

1. Extraer `plural`/`digitsOnly` y migrar usos; correr tests existentes.
2. Extraer `Installments.validate` y usarlo en editor/hint; test unitario.
3. Extraer `SubscreenHeader` y migrar las cuatro pantallas; revisión visual.
4. Extraer `TaskNotice` y migrar las dos tarjetas de Ajustes.
5. Extraer `BreakdownFigures`, `CreditCycleLines` y `BudgetStatusRow`; comparar capturas.
6. Unificar la lista de columnas de `StatementTemplate`; correr `StatementImportTest`.
7. No dividir pantallas grandes en este lote.

**Criterio de aceptación:** mismos textos, números y navegación; componentes compartidos
usados por al menos dos pantallas; tests unitarios de helpers/validación verdes; revisión
visual en claro/oscuro.

**Riesgos:** las variantes de layout pueden no ser idénticas; no forzar un componente si
una pantalla necesita otra estructura. No hay tests Compose, así que la validación visual es
manual. Dividir pantallas ahora aumenta el diff sin reducir estado.

**Decisión tomada:** el Lote 4 incluye solo 4A. Dividir pantallas (4B) queda como lote
separado y opcional; no entra en esta ejecución.

## 13. Qué no cambiar

- No dividir en módulos Gradle ni introducir Hilt/Koin/use cases.
- No reemplazar los parsers escritos a mano por librerías pesadas: el costo de dependencias y la pérdida de tests JVM superan el beneficio.
- No eliminar `TransactionRunner`, `PoolKey`, `DocumentFiles`, `VmFactories`, `LocalContainer`, `BackupStamp` ni la capa de repositorios: tienen justificación concreta.
- No borrar `merchantNorm`, `isExpense` o `isReceivable` sin una migración de Room y compatibilidad de respaldos; hoy son deuda, no un bug funcional.
- No fusionar las reglas de Saldos y Reportes sin conservar sus alcances distintos.
- No cambiar la semántica de montos/formatos de banco solo para “unificar”; separar contratos primero.
- No modificar la base, migraciones ni respaldos en este diagnóstico.

## 14. Conclusión

La arquitectura es proporcionada al producto: un módulo, DI manual, Room y parsers propios. El sobrepeso está en **duplicación de reglas y estado muerto**, no en capas innecesarias. La intervención de mayor retorno es pequeña: corregir F1/F2, unificar las reglas de gasto y borrar el estado/API que nadie consume. Las extracciones grandes (`SettingsViewModel`, bootstrap asíncrono, división de pantallas) deben ser opcionales y posteriores; el proyecto no necesita una reescritura.

No se modificó ningún archivo. Este documento es el entregable de auditoría y la base para un plan de simplificación por lotes.

## 15. Preview local sin teléfono

El SDK y un AVD ya existen en esta máquina; no hace falta el teléfono:

- SDK: `/Users/wenasea/Library/Android/sdk`
- AVD: `wena36` (arm64, Android 36 Google APIs, Pixel 7)
- `adb` y `emulator` no están en `PATH`; usar rutas absolutas.
- No hay Android Studio instalado; el emulador por línea de comandos es suficiente.

```bash
export ANDROID_SDK_ROOT="$HOME/Library/Android/sdk"
export PATH="$ANDROID_SDK_ROOT/platform-tools:$ANDROID_SDK_ROOT/emulator:$PATH"

emulator -avd wena36 -gpu swiftshader_indirect
# En otra terminal, cuando termine de bootear:
adb wait-for-device
./gradlew :app:installDebug
adb shell am start -n cl.wenasea.wenagastos/.MainActivity
```

- Si el AVD no arranca por un snapshot viejo: `emulator -avd wena36 -no-snapshot -wipe-data`.
  Eso borra **solo** el emulador, no el teléfono.
- Captura de pantalla: `adb exec-out screencap -p > /tmp/wenagastos.png`.
- El APK debug existente es del 27-11; `installDebug` lo reconstruye.
- No hay `@Preview` en el repo. Para previsualizar composables sin emulador habría que agregar
  previews (trabajo de implementación); hoy el camino real es el emulador.
- Pruebas instrumentadas, si se necesitan: con el emulador arriba,
  `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest`. Esa tarea
  desinstala la app y borra su base al terminar; usarla solo en el emulador.

## 16. Checklist para commitear

**Estado actual:** la suite JVM ya pasó (**378 pruebas, 0 fallas, 0 errores**, 02:32
local), el APK debug se regeneró a las 02:38 y `git diff --check` está limpio. Los docs ya
dicen 378 y el contraste del héroe quedó corregido (Tinta 5,08:1 para texto normal; Marino
4,39:1 solo para la cifra grande).

1. **Validación pendiente, no bloqueante para commitear:**
   - `./gradlew :app:lintDebug` (no se corrió).
   - `./gradlew :app:assembleRelease` / `:app:bundleRelease` (no se corrió; R8 y SQLCipher
     recién se estrenan en release).
   - smoke visual en `wena36`: Inicio, Saldos, Ajustes → Documentos, tema claro/oscuro.
2. **Revisar el diff:** confirmar que no haya artefactos de build ni bases; `.kilo/` no se
   commitea.
3. **Stage:** `git add -A app README.md docs` incluye los nuevos `Xls.kt`,
   `CreditCardsScreen.kt`, `StatementsCard.kt`, `ScreenBlocks.kt`, `Formatting.kt`,
   `ReportText.kt`, `Spending.kt`, `ParseSupport.kt`, `TextDecoding.kt`, `StatementGrid.kt`,
   tests nuevos, archivos movidos y la eliminación de `StatementFormats.kt`. **No** stagear
   `.kilo/`; si se quiere ignorar, agregar `.kilo/` a `.gitignore` en un cambio aparte.
4. **Verificar** `git status --short` antes de commitear: no debe quedar ningún archivo
   nuevo del plan ni `.apk`.
5. **Dividir el commit** si se busca historia limpia:
   - `feat(import): leer .xls` + tarjetas + borrado + héroe (fase anterior).
   - `fix(balances): subtotal diario y desglose de efectivo` + `refactor: limpiar estado/API
     muerta + Spending` (esta auditoría).
   - `build: R8/dependencias` + `docs: estado, pruebas y recetas`.
   Si el branch es de trabajo y se prefiere un solo commit, usar un mensaje `feat(...)` o
   `fix(...)` que mencione las dos partes.
6. **Commit y push:** el branch está 4 commits adelante de `origin/main` y los cambios
   actuales aún no están staged. Hacer push después del commit; el release puede validarse
   después sin bloquear el commit.

**Nota de diseño antes de commitear:** `SettingsViewModel` ahora recibe `Context` y
`AppContainer.app` pasó a ser público para sostener `Prefs`. Compila, pero conviene que el
implementador confirme que está conforme con esa dependencia; la alternativa sería un
pequeño store de plantillas, que reintroduce la capa que se acaba de quitar. No es un
bloqueo de commit.

## 17. Post-commit

**Hecho:** commit `19eb56b` en `main`, pusheado a `origin/main`; el árbol queda limpio salvo
`.kilo/` sin trackear. Validación ya ejecutada: **378 pruebas, 0 fallas, 0 errores**; lint
**0 errors, 28 warnings**; APK release **unsigned** generado. La suite y el APK son
posteriores a los cambios de fuente/build.

**Smoke visual en emulador:** hecho (2026-12-02) en `wena36`, con importación `.xls` real y
tema claro/oscuro. Sin defectos visuales.

**Pendientes operativos y de release:** movidos al roadmap
(`.kilo/plans/1796165717369-roadmap-wenagastos.md`). La auditoría queda cerrada en código y
validación; el roadmap decide el orden de lo que sigue.

## 18. Cruce README / docs / auditoría (2026-12-02)

### Fuente de verdad

- **Código y tests actuales** mandan para el comportamiento.
- **`docs/estado.md`** manda para el “ahora” y lo pendiente operativo.
- **`README.md` → `## Siguiente`** manda para el orden del roadmap, pero hoy mezcla hoja de
  ruta con crónica de fases.
- **`docs/fases.md`** es crónica histórica: los números de pruebas de cada fase (325, 346,
  348, 368) no son el estado actual; el actual es **378** en `docs/estado.md` y
  `docs/pruebas.md`.
- **`docs/pruebas.md`** manda para recetas manuales; coincide con el código actual en `.xls`,
  Spending, 9.5b y 9.6.
- **`docs/diseno.md`** no tiene contradicciones con la auditoría; sus pendientes son ideas de
  diseño (logo), no roadmap.

### Contradicciones y resolución propuesta

| # | Documento | Dice | Estado real | Acción |
|---|---|---|---|---|
| D1 | `README.md:47` | 9.5b “🟡 Falta en *Reportes*” | `README.md:162`, `docs/estado.md:20-21` y el código ya tienen el desglose en Reportes; falta verlo en el A34 | Cambiar a ✅ con “pendiente A34”, no “falta en Reportes” |
| D2 | `README.md:40,149` | El `.xls` viejo se rechaza y se convierte | `README.md:44,154` (8.6) y `docs/estado.md:80-84` lo leen; solo quedan BIFF5, contraseña y fórmula de texto | Actualizar 8.2 como “8.6 lo lee”; dejar la conversión solo para los casos no soportados |
| D3 | `README.md:150` | “Pendiente: CMR en PDF, tabla sin cabecera” | `README.md:152` y Fase 8.5 lo leen por renglón | Quitar el “pendiente” |
| D4 | `README.md:68` | El botón `+ Agregar movimiento` “cierra la lista” | El código y `docs/estado.md:27-28` lo ponen bajo los chips | Actualizar la descripción de Movimientos |
| D5 | `README.md:113` | El APK pesa ~10 MB más y se puede recortar con ABI splits | `docs/estado.md:66-69`: release R8/`shrinkResources` de 9,1 MB; ABI splits sigue opcional | Actualizar el “problema conocido”; mantener ABI splits como opcional |
| D6 | `docs/estado.md:31-33` | “falta Falabella 8777” | `docs/estado.md:80-84`, `README.md:154`: 8777 quedó importado y ya no falta | Quitar “falta 8777”; el estado base del A34 está completo |
| D7 | `docs/estado.md:66-69` | Release “firmada con la llave de debug” y abierta en `wena36` | `docs/pruebas.md:15` y `app/build/outputs/apk/release/app-release-unsigned.apk`: el release sale **sin firma** | Corregir: release minificado pero unsigned; firma/A34 pendiente |
| D8 | `README.md:152,154,161,162` | 325/368/346/348 pruebas | Suite actual `docs/estado.md:55`: 378 | Dejar esos conteos en la crónica de fases; en README usar 378 o no repetir |
| D9 | `docs/estado.md:3-5` | `versionName 0.6.1` / `versionCode 7` “por confirmar” | `app/build.gradle.kts:18-19` sigue 7/0.6.1, aunque el roadmap va en 9.6 | Decidir bump de versión antes de release; no bloquea el roadmap |
| D10 | `README.md:133-163` | `## Siguiente` repite la crónica de 5.1/5.2/7.1/8.x/9.x | `docs/estado.md:199-201` ya lo señala | Recortar README a roadmap + enlace a `docs/fases.md` |
| D11 | `docs/fases.md:91,111` | Fase 8.2 rechaza el `.xls` | Fase 8.6 (más abajo en el mismo archivo) lo lee | Es histórico; agregar “superado por 8.6” para que no se lea como estado actual |

### Cosas que la auditoría descartó y su reflejo en docs

No encontré referencias documentales a APIs eliminadas:

- `StatementFormats`, `Money.formatCompact`, `dynamicColor`, `WenaChip.enabled`,
  `Csv.Sheet.delimiter`, `LedgerUiState.loaded`, `SettingsUiState.categories/capturedCount`,
  `StatementReport.balanceDate`, `Installments.label/remaining/pendingAmount` y los mapas
  `monthFixed/monthVariable/monthSavings`: **sin menciones** en README/docs.
- `MerchantCategories`, `MerchantQuality` y `CategoryPick` siguen existiendo, solo cambiaron
  de paquete; las menciones por nombre en README/docs siguen siendo válidas.
- `Csv.Sheet` sigue existiendo; solo se quitó `delimiter`. `TotalFixed` y compañía siguen
  existiendo y `docs/estado.md:129-132` los describe correctamente.
- Los pendientes diferidos de la auditoría (**3C** tokenizer PDF, **4B** dividir pantallas,
  **E12** campos persistidos) no están prometidos en README/docs; se mantienen fuera del
  roadmap.

**Conclusión del cruce:** no hay que reabrir la auditoría. Hay que corregir README/estado
(D1–D11) y, recién entonces, tomar el roadmap como fuente única.

### Roadmap

La ejecución, el orden, las dependencias y el contexto mínimo de cada sesión viven en
`.kilo/plans/1796165717369-roadmap-wenagastos.md`. Este documento no los repite.
