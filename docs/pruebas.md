# Probar a mano — Wenagastos

Recetas por escenario: compilar, emulador, captura por aviso, exportar, importar la cartola y cifrado. Se lee solo al probar ese escenario.

La advertencia que vale para todas: las tareas instrumentadas desinstalan la app al terminar y se llevan la base y su llave, así que nunca se apuntan al teléfono.

## Compilar y correr las pruebas

```bash
# El `java` del sistema en el Mac es 8 y Gradle lo rechaza ("requires at least JVM runtime
# version 11"): hay que apuntar al JDK completo, con su archivo `release` adentro.
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home

./gradlew :app:assembleDebug          # genera app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease        # R8 + shrinkResources; el APK sale sin firma (no se instala tal cual)
./gradlew :app:installDebug           # instala en el dispositivo conectado por adb
./gradlew :app:testDebugUnitTest      # 420 pruebas: parsers, montos, categorías, traspasos, cuotas, reglas, motor, reportes, reportes por cuenta, proyección de fijos, saldos, saldo corrido del mes, cupo, ciclo y deuda de la tarjeta, export/respaldo, cartolas en CSV, en PDF y en Excel, cabecera/llave de la base, estado de las apps de banco, recordatorio de respaldo, rutas de navegación, logos de banco, texto del aviso de la barra, contraste de la paleta y modo de color
# Con el teléfono y el emulador conectados a la vez hay que elegir uno: `ANDROID_SERIAL=<serial>`
# (los seriales salen de `adb devices -l`). Sin él, Gradle instala el APK y corre las pruebas en
# los dos, y el `adb` de los otros comandos se niega a adivinar.
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest  # 6 pruebas instrumentadas: migraciones 6 -> 7, 7 -> 8 y 8 -> 9 sobre bases reales y la migración a SQLCipher (necesita API 31 o más). Nunca en el teléfono: la tarea desinstala la app al terminar y se lleva la base y su llave.
adb shell am start -n cl.wenasea.wenagastos/.MainActivity
```

Requisitos en el teléfono: Opciones de desarrollador + Depuración USB activadas.

### Emulador

```bash
export ANDROID_SDK_ROOT=$HOME/Library/Android/sdk
$ANDROID_SDK_ROOT/emulator/emulator -avd wena36 &
```

AVD `wena36`: Pixel 7, Android 16 (API 36), `google_apis`, arm64-v8a (sin Play Store).

### Probar la captura sin gastar plata

```bash
adb shell 'cmd notification post -S bigtext -t Santander tag_compra "Compraste \$7.890 en FARMACIA AHUMADA con tu tarjeta de débito terminada en 4321"'
```

El aviso lo publica `com.android.shell`, así que el resultado depende del texto:

- sin los 4 dígitos en el aviso (o con un número que no está asociado a ninguna cuenta) el movimiento queda **Por revisar**, con la nota del número que hay que asignar (no suma en los totales y el motivo se ve al abrir el movimiento);
- con `terminada en 4321` y ese número asociado a una cuenta entra como **Confirmado** en ella y mueve los totales.
- si la cuenta tiene varios números (`"1483,4321"`: el de la cuenta y el de su tarjeta de débito) un aviso de compra con `4321` y una transferencia con `1483` caen en la misma cuenta.

Ojo con el `$`: hay que escaparlo dentro de la comilla que recibe el teléfono, si no el shell local lo
come y el aviso llega cortado (`text=Compraste`), lo que termina como *no es un movimiento* en el
diagnóstico. Los caminos difíciles (duplicados, traspaso Wallet → banco) están cubiertos por los tests.

Si el aviso se anotó, además aparece en la barra: **Wenagastos · FARMACIA AHUMADA · Salud · -$7.890**
(canal *Movimientos anotados*, `MovementNotifier`). El título es el nombre de la app, no «Gasto
anotado»: en la cortina este aviso convive con el del mismo banco y hay que distinguirlos de un
vistazo. La descripción lleva el signo (`-` gasto, `+` ingreso) y, si quedó por revisar, termina en
*· Por revisar*. Se anuncia solo lo nuevo: repetir el mismo
`cmd notification post` sale *duplicado* en el diagnóstico y la barra no cambia. En Android 13 o más
el permiso de avisos se pide una vez al abrir la app, y solo si el acceso a notificaciones ya está
encendido; si se negó, la captura sigue anotando en silencio y el permiso se vuelve a conceder en
los Ajustes del sistema. En la pantalla de bloqueo lo decide **el teléfono**, no la app: el aviso
lleva las dos versiones (`vis=0`, la privada, y la pública con título *Nuevo movimiento*), pero desde
Android 11 `setLockscreenVisibility` no tiene efecto. Con *Mostrar contenido sensible* encendido —el
ajuste del A34, `lock_screen_allow_private_notifications=1`— se lee la línea completa **con el
monto**; el texto genérico aparece solo con *Ocultar contenido sensible*. La captura de la pantalla
de bloqueo sigue **NO VERIFICADA**: el A34 en AOD no despierta desde `adb` (`input keyevent 26` no
enciende la pantalla con el sensor de proximidad tapado), así que hay que encenderlo con el botón, a
mano, y mirar.

```bash
adb shell dumpsys notification --noredact | grep -A4 'movimientos'   # canal y último texto
```

### Probar export y respaldo

En el emulador (o en el teléfono) se hace a mano, en **Ajustes → Datos**:

1. **Exportar CSV / JSON** y guardar en *Descargas*; con `adb` se revisa el contenido:

   ```bash
   adb shell ls -l /sdcard/Download/
   adb shell cat /sdcard/Download/wenagastos-AAAA-MM-DD.csv | head
   ```

2. **Crear respaldo** con una contraseña de 12+ caracteres que no sea solo números y guardarlo; el archivo debe medir más que el JSON (lleva cabecera y sello de GCM) y no debe contener texto legible:

   ```bash
   adb shell head -c 40 /sdcard/Download/wenagastos-AAAA-MM-DD.wena | xxd | head -2   # WENABK1 + versión + iteraciones
   adb shell grep -c Wenagastos /sdcard/Download/wenagastos-AAAA-MM-DD.wena            # 0
   ```

3. **Restaurar** primero con una contraseña equivocada (tiene que aparecer *La contraseña no es la de este respaldo* y la base quedar intacta) y después con la correcta. Con la base cifrada ya no se puede mirar por dentro con `sqlite3`, así que el conteo se compara en la app (Movimientos del mes y Ajustes → Cuentas) o con el JSON exportado antes del respaldo.

### Probar la importación de un documento de cuenta

Los documentos tienen nombre propio en Chile y la app usa el del banco: **cartola** es la de la
cuenta corriente con el ciclo ya cerrado, **estado de cuenta** es la de la tarjeta con el ciclo
facturado y **últimos movimientos** es el ciclo que corre, en ambas. Para la app los tres son lo
mismo: un archivo con fecha, descripción y monto.

Sin una cartola real se arma una con la forma que tienen las chilenas —punto de miles, fecha `dd/mm/aaaa`, cargo y abono en columnas separadas, saldo en la última— y se deja en *Descargas* del teléfono:

```bash
cat > /tmp/cartola.csv <<'CSV'
Fecha;Descripción;Cargo;Abono;Saldo
01/11/2026;LIDER EXPRESS;12.990;;350.000
02/11/2026;SUELDO NOVIEMBRE;;1.200.000;1.550.000
03/11/2026;TRANSFERENCIA A JUAN PEREZ;50.000;;1.500.000
CSV
adb push /tmp/cartola.csv /sdcard/Download/cartola.csv
```

La cartola que el banco entrega en **PDF** se importa igual, sin convertirla: se copia al teléfono y se elige con el mismo botón.

```bash
adb push ~/Downloads/cartola-26.pdf /sdcard/Download/cartola-26.pdf
```

Si el banco entrega la planilla en el **`.xls` viejo** (el Excel 97-2003 de Falabella), se importa igual, sin convertirla: se copia al teléfono y se elige con el mismo botón. La cartola 8777 de noviembre (`reportCollection.xls`) tiene que entrar con **20 movimientos** y el cierre de **$840.634** al 26-11-2026, con `Transf para Pago Tarjeta CMR` ($415.773) como **traspaso** y sin filas salteadas. El aviso lo dice: *«Anoté 20 movimientos. 1 movimiento era un traspaso entre tus cuentas: no suma en gastos ni en ingresos… El saldo que informa quedó como cierre de la cuenta.»* Ojo con la cifra que muestran *Inicio* y *Saldos*: es el cierre **más lo que llegó después**, así que puede ser menor que el cierre y no es un error —el 27-11-2026 la cuenta quedó en **$819.634** porque entró por aviso un cargo de $21.000 del 27 que la cartola no trae—. Quedan afuera los `.xls` de Excel 95 y los que tienen contraseña: ahí el aviso dice que no pudo leer la tabla, y el camino es abrirlo en Excel y guardarlo como `.xlsx` o CSV —en ese caso, dejarlo en orden **cronológico** (el banco lo lista al revés) y **comprobar el saldo corrido** fila a fila, porque una fila perdida en la conversión no se nota al importar y deja el cierre mal.

Si el archivo no trae una tabla con fecha y monto —un escaneo, por ejemplo— el aviso dice que no pudo leer la tabla y no anota nada, que es preferible a anotar montos al azar.

Con el teléfono y el emulador conectados a la vez, todo lo de arriba lleva `-s <serial>` (`adb -s emulator-5554 push …`): sin `-s`, `adb` contesta *more than one device/emulator* y no hace nada.

En **Ajustes → Documentos de cuenta → Importar documento** se elige la cuenta y el archivo, y el aviso de la tarjeta tiene que decir *Anoté 3 movimientos. El saldo que informa quedó como cierre de la cuenta.* En **Saldos** esa cuenta muestra *saldo al 03-11-2026 (cartola), sin movimientos después* —si la cuenta ya tenía movimientos posteriores al cierre, la leyenda dice cuántos en vez de *sin movimientos después*—. Volver a importar el mismo archivo dice *Nada nuevo: los movimientos ya estaban anotados* —el saldo se informa pero no se guarda, porque el cierre que ya tiene es igual de nuevo— y la cuenta sigue con **un solo** cierre. Con la base cifrada, el conteo se compara en la app y no con `sqlite3`.

La tarjeta **Documentos de cuenta** vive arriba de *Datos* y el aviso de la importación sale ahí, no en *Datos*. En el selector, cada cuenta dice qué documento pide —cartola, estado de cuenta o últimos movimientos; el efectivo no tiene— y **el orden de importación es del más viejo al más nuevo**, porque el cierre solo avanza: un documento viejo importado al final suma sus movimientos pero no corrige el saldo. En el A34 los documentos viven en `/sdcard/Documents/Bancos/` con una subcarpeta por banco, y se copian desde el Mac con `adb push` (`md5 -q` local contra `md5sum` en el teléfono para confirmar).


### Probar los traspasos y el desglose del mes

Esto fija tres cosas que **no** se pueden probar en la JVM: la segunda mitad de la Fase 9.6 (las dos patas del traspaso), el desglose fijo / variable / ahorro de *Saldos* y el de *Reportes* (Fase 9.5b), y de paso la tarjeta *Cuotas por pagar* (9.3). Se prueba con las cartolas reales del teléfono, a mano: las pruebas instrumentadas desinstalan la app y se llevan la base cifrada, así que acá no se corre ninguna.

Primero el respaldo, porque reimportar toca la base de verdad: **Ajustes → Datos → Crear respaldo**, y se copia el `.wena` al computador.

```bash
adb -s <serial> pull /sdcard/Download/<el-que-sea>.wena
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Anotar el punto de partida en *Reportes* (gastos, ingresos, balance del mes) y en *Saldos* (Fijos · Variables · Ahorros). Después, en **Ajustes → Documentos de cuenta → Importar documento**, reimportar la cartola de noviembre de cada cuenta: Santander `8777`, Santander `1483` y el estado de cuenta de la CMR. Reimportar no duplica nada — lo que ya estaba se reclama y lo que faltaba entra.

**Movimientos.** Los traspasos que escribe el banco —«Traspaso Internet de Cta.Cte.», «Transf para Pago Tarjeta CMR», «Pago T. Crédito»— tienen que aparecer como **una sola fila** con `↔️` y «Santander → Falabella», no como dos movimientos sueltos con el mismo monto y sentido contrario. Una transferencia **a un nombre** (un tercero) se queda como movimiento normal: esa no es entre cuentas propias.

**Los totales.** Ninguno de esos traspasos suma en gastos ni en ingresos. En la cartola real de noviembre sumaban **$675.109 de gastos y $1.101.291 de ingresos que no existían**; si el mes los sigue sumando, el enlace no está funcionando. El pago de la CMR (**$208.960**) deja de aparecer como «ingreso». En la tarjeta, la deuda del estado de cuenta queda como corte a la fecha de facturación (**$1.125.363** en el archivo real) con su cupo y su vencimiento.

**El desglose en *Reportes*.** Bajo el gasto del mes aparece la tarjeta *Cómo se compuso el mes*:

- **Fijos + Variables = el gasto del encabezado**, exacto. Si no cuadra, hay un débito que no es ni cuota ni suelto.
- **Ahorros** cuenta cada traspaso **una vez**: la pata que sale. Se contrasta con la cartola —la suma de los traspasos que salen de esa cuenta—; el doble sería el error, y $0 sería el otro.
- Al cambiar de mes con las flechas, los tres números siguen al mes elegido.

**El desglose en *Saldos*.** Fijos · Variables · Ahorros bajo el patrimonio. Suma **solo las cuentas de efectivo**, así que no tiene por qué coincidir con *Reportes* cuando hay compras con tarjeta: es la misma clasificación con otro alcance.

**Cuotas por pagar.** Las 6 compras en cuotas de la CMR tienen que sumar **$177.829** por pagar.

Si algo sale mal, *Ajustes → Documentos de cuenta → Deshacer la última* borra lo que escribió la última importación y su cierre; se corrige y se vuelve a importar.

### Probar el saldo corrido del mes (9.4)

Con una cuenta elegida, *Movimientos* muestra una línea bajo el subtítulo: **Saldo** en una
cuenta de efectivo, **Deuda** o **Saldo a favor** en una tarjeta. Es el último cierre anterior
al mes visible más lo confirmado después de ese cierre; el buscador y la categoría no la
alteran.

1. *Inicio → Ver cuentas* → abrir **Santander 8777** → *Movimientos*. En el mes en curso la
   línea dice *Saldo $X*: el cierre de la cartola más los avisos posteriores (el 27-11-2026
   daba **$819.634 = $840.634 − $21.000**).
2. Retroceder a un mes **anterior al primer corte** de esa cuenta: dice **Sin saldo**; no toma
   prestado el cierre de noviembre. Volver al mes con corte: el número reaparece.
3. Elegir **Todas**: la línea desaparece. Avanzar a un mes futuro: tampoco aparece.
4. Escribir en el buscador y elegir una categoría: la lista se recorta, el saldo no cambia.
5. En una tarjeta (CMR o MC Platinum): una deuda se lee **Deuda $X** y un saldo a favor,
   **Saldo a favor $X**. Sin corte anterior, **Sin saldo**.

Los casos de cálculo están fijados en la JVM por `BalanceAtTest` (varios cortes, corte
posterior al límite, pendientes/ignorados, traspaso, tarjeta y cortes de mes) y el texto por
`BalanceTextTest`.

### Probar Reportes por cuenta (9.7)

*Reportes* tiene los mismos chips de cuenta que *Movimientos*, bajo el selector de mes. Al
elegir una cuenta, **todo** el reporte se recorta a esa cuenta: hero, promedio, categorías y
su detalle, tendencia de 6 meses, desglose fijo/variable/ahorro y cuotas. “Todas” conserva el
reporte completo.

1. Abrir *Reportes* en el mes en curso con **Todas**: anotar gastos, ingresos, balance y el
   total de *Cuotas por pagar*.
2. Elegir **Santander 8777**: los gastos/ingresos tienen que coincidir con *Movimientos* y
   *Saldos* de esa cuenta para el mismo mes; la tendencia y las cuotas se recortan también.
3. En *Presupuestos* tiene que leerse **«Presupuesto global · gasto de Santander 8777»**: el
   tope no se achica, solo cambia el gasto comparado. Volver a “Todas” y comprobar que no se
   perdió nada.
4. Cambiar de mes con la cuenta elegida: la cuenta se conserva y los números siguen al mes.
5. Elegir una cuenta sin movimientos en el mes: el hero y el desglose no se rompen; quedan en
   cero y las categorías se ven vacías.
6. Una cuenta archivada no aparece como chip, pero sigue sumando en “Todas”.

El alcance está fijado en la JVM por `ReportsScopeTest`.

### Probar la proyección de fijos (9.8)

En el **mes actual**, *Reportes* muestra «Proyección de fijos» entre «Cuotas por pagar» y
«Presupuestos». Toma los gastos fijos del último mes cerrado y repite el mismo monto en el
mes actual y los dos siguientes. Solo suma débitos confirmados, sin cuota y sin traspaso, de
categorías con naturaleza **Fijo** y activas; una categoría archivada no entra.

1. En el mes actual, con **Todas**, anotar el monto mensual y los 3 meses que lista (actual,
   +1 y +2). Tiene que coincidir con la suma de las categorías FIJO del mes anterior, sin
   cuotas ni traspasos.
2. Elegir una cuenta: el monto baja a sus fijos; las cuotas siguen aparte en «Cuotas por
   pagar».
3. Elegir una cuenta sin fijos en el mes anterior: la tarjeta no aparece.
4. Retroceder un mes o avanzar al siguiente: la tarjeta desaparece; volver al actual la trae
   de vuelta.
5. Confirmar que «Cómo se compuso el mes» no cambió: sus *Fijos* siguen siendo las cuotas y
   la tendencia de 6 meses sigue igual.

El cálculo está fijado en la JVM por `ReportsProjectionTest`.

### Probar el borrado por cuenta y el detalle de las tarjetas

En la JVM solo está fijado el contrato de `TransactionDao.deleteForAccount`
(`DeleteMovementsForAccountTest`): borra lo de esa cuenta y deja lo demás. Las pantallas son
Compose y se miran en el teléfono.

Antes de tocar *Borrar movimientos*, **Ajustes → Datos → Crear respaldo**: el borrado no se
deshace, y *Deshacer la última* no lo recupera —esa solo mira lo que escribió la última
importación, y acá se van también los avisos—.

1. **Inicio.** El bloque de arriba dice *Efectivo* con *Ver cuentas* y la cifra alineada a la
   derecha, sobre la columna de los saldos. Abajo, *Tarjetas de crédito* con el cupo total en
   azul y *Ver tarjetas*; cada fila muestra el **disponible** en negro y *Deuda $X* en rojo.
   Un disponible negativo va en rojo, no en negro.
2. ***Ver tarjetas*.** Una tarjeta por tarjeta: deuda, disponible, cupo, el ciclo que corre con
   su corte y su vencimiento, y qué dijo el último estado de cuenta. Los números tienen que
   coincidir con la cartola real del 26-11.
3. **El héroe.** *Gastos del mes* queda en verde salvia **solo con el tema claro**; en oscuro
   el bloque sigue en marino. Sobre el salvia, el rótulo y los valores van en tinta (5,08:1,
   AA para texto normal) y la cifra grande en marino (4,39:1, suficiente para texto grande).
   Si el rótulo o los valores se leen en marino, o si alguno queda lavado, es que volvió el
   velo o el color viejo.
4. **Movimientos.** El botón de agregar va justo debajo de los chips de cuenta, no al final de
   la lista.
5. **El borrado.** *Saldos* → la tarjeta de la cuenta → *Borrar movimientos*: dice cuántos son
   y no deja confirmar en 0; *Cancelar* no toca nada. Al confirmar, esa cuenta queda sin
   movimientos, su saldo vuelve al cierre del banco, las otras cuentas no cambian y la otra
   pata de un traspaso sigue en su cuenta. Para dejar la cuenta como estaba:
   *Ajustes → Documentos de cuenta → Importar documento*.

### Probar las compras en cuotas de la tarjeta Santander

El estado de cuenta de esa tarjeta imprime **la fecha de compra** en la columna de la cuota
(`05/06/2026`), así que la cuota se deduce del precio y de lo que se cobró (`Installments.total`).
En la cartola de noviembre son **8 compras** —de $26.990 a $134.990— que antes entraban con el
precio completo y sin cuota.

1. **Los fantasmas primero.** En *Movimientos* de la tarjeta están las 8 compras dos veces: una con
   el precio completo (`MERCADO PAGO 4 TCOM 26.990`, `CHILE VAPO SPA 134.990`, …) y otra con lo que
   se cobró (`4.498`, `11.249`, …). Reimportar no borra la del precio completo, porque el monto no
   calza: se van con **Ajustes → Documentos de cuenta → Deshacer la última**, una vez por cada importación vieja
   (borra en bloque solo lo que escribió esa importación —filas `CSV` de ese minuto— y su cierre
   de saldo; lo que entró por aviso y lo corregido a mano no se toca). Borrar la cuenta no sirve: la FK
   `transactions.accountId` es `CASCADE`, así que se lleva el historial, y por eso la app archiva la
   cuenta en vez de borrarla cuando tiene movimientos.
2. **Importar el estado de cuenta**: las 8 quedan con su cuota —«en 6 cuotas», «en 12 cuotas»— y el
   precio de la compra a la vista. Del estado de cuenta el banco **solo deja descargar el PDF**, y ese
   pierde la fila del pago porque viene desalineada; el `.xlsx` que sí la trae lo arma uno a mano
   copiando la tabla de *Últimos movimientos* del sitio, así que la app depende de esa copia.
3. *Cuotas por pagar* suma **$256.811** por esas 8 después del primer cargo.
4. Importar el mismo estado de cuenta otra vez deja el mes igual: los cargos ya anotados se
   reclaman y solo se les agrega la cuota que les faltaba.

### Probar el Excel de «últimos movimientos» de la CMR

Ese `.xlsx` no lo entrega el banco: lo arma uno a mano copiando la tabla del sitio. Al copiarla
**no** se copia el bloque *Pendientes de confirmación* de arriba: son avisos con el monto antes de
confirmarse. En el archivo del 26-11, cinco de las ocho filas se cruzan solas al importar (Microsoft
9.990, Bicicletas 2.960 y 1.390, Minimarket 2.200, Uber Eats 8.534), pero las tres de **Red
Movilidad** entraron a **700** y la buena es **815**: el cruce de la cartola exige monto exacto, así
que copiar el bloque deja **$2.130 de más** (3 × 700 *además* de 3 × 815) y reimportar no lo
corrige. Se copia solo el bloque confirmado.

### Probar el cifrado

La primera vez que se abre la versión 5.1 con una base de texto plano, la migración corre sola. En el `logcat` queda una línea:

```bash
adb logcat -s WenagastosDb   # I WenagastosDb: Base cifrada: 29 filas, versión 4
```

Y el archivo deja de ser un SQLite normal:

```bash
# Cabecera: ya no dice "SQLite format 3", son 16 bytes de sal al azar.
adb exec-out run-as cl.wenasea.wenagastos cat databases/wenagastos.db | head -c 16 | xxd
# En la carpeta no quedan .new ni .old (la migración los borra al terminar).
adb shell run-as cl.wenasea.wenagastos ls databases/
# Y con sqlite3 de escritorio no abre:
adb exec-out run-as cl.wenasea.wenagastos cat databases/wenagastos.db > /tmp/wena.db
sqlite3 /tmp/wena.db 'select count(*) from transactions;'   # Error: file is not a database
```

Antes de migrar un teléfono con datos reales conviene guardar la base en claro y un `.wena`:

```bash
adb exec-out run-as cl.wenasea.wenagastos cat databases/wenagastos.db > /tmp/antes-de-cifrar.db
```

