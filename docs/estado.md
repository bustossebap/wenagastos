# Estado — Wenagastos

actualizado: 2026-11-24 · base **v9** (`app/schemas` tiene `1.json` … `9.json`) ·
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
- Suite completa (24-11-2026): **348 pruebas en la JVM, 0 fallas, 0 errores**
  (`:app:testDebugUnitTest` con JDK 21, 34 clases; las dos nuevas de
  `ReportsTest` se agregaron con 9.5b). Sin `JAVA_HOME` apuntando al JDK 21 la
  corrida ni siquiera configura: el `java` del sistema es 8.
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
- `Balances.monthSpendByAccount` **descarta los traspasos**: el desglose del mes no
  puede salir de filtrar su resultado, o los ahorros dan $0 (era el bug). De ahí
  `fixedExpensesByAccount` / `variableExpensesByAccount` / `savingsByAccount`, cada
  una con su criterio y su KDoc.
- `Reports.counted` descarta los traspasos por la misma razón, así que
  `Reports.savings` —escrita como `counted(...).filter { it.isTransfer }`— daba $0
  siempre: el mismo bug, la segunda vez. Las tres del desglose miran los débitos
  crudos con `Reports.confirmedDebits` (privado) y deciden caso por caso.
- Los dos desgloses clasifican igual y **suman distinto**: *Reportes* todas las
  cuentas (tarjetas incluidas, es el mismo mes del encabezado) y *Saldos* solo
  `cash` (`BalancesViewModel.totalFixed` y compañía), porque ahí acompañan al
  patrimonio. Los números no tienen por qué coincidir; la clasificación, sí.
- Un traspaso importado se guarda **sin pareja** y se enlaza al final de la
  importación con `TransactionRepository.findUnlinkedLeg` (mismo monto, sentido
  contrario, otra cuenta, ±3 días; `PAIR_WINDOW`); una pata cuya pareja no está
  anotada nunca se enlaza.
- Las gráficas y las teclas son dibujo a mano: no hay librería de gráficos.

## Pendientes vigentes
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
1. A34: reimportar noviembre y recorrer `docs/pruebas.md` —cierra 9.6, 9.5b y la
   pantalla de cuotas—.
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
