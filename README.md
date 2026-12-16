# Finanzas (Android) v1.1

Kotlin + Jetpack Compose + Room. COP por defecto, tema negro y azul. Funciona 100% offline, sin cuenta.

## Paso a paso: obtener el APK con GitHub
1. Crea cuenta en github.com (gratis) y un repositorio nuevo llamado `finanzas` (privado está bien).
2. Sube TODO el contenido de esta carpeta al repositorio (arrastrar y soltar en "uploading an existing file"). La carpeta oculta `.github` debe subirse también.
3. Abre la pestaña **Actions**. Si pide habilitar workflows, acepta. El workflow **Build APK** corre solo (o pulsa *Run workflow*).
4. Espera 5–8 minutos. Si sale verde, entra a esa ejecución y baja **Finanzas-debug-apk** desde *Artifacts*.
5. Descomprime el ZIP descargado, pasa `app-debug.apk` al teléfono e instálalo (permite "instalar apps desconocidas").
6. Si sale rojo: abre el paso que falló, copia el error y pásamelo para corregirlo.

## Probar el widget
Mantén pulsada la pantalla de inicio → Widgets → Finanzas. Sus botones "− Gasto" y "+ Ingreso" abren un formulario rápido que actualiza saldo, bolsillos y límites.

## Qué incluye (v1.1)
Ingresos y gastos por categorías, gastos fijos con botón «Pagar» (al registrar un ingreso eliges cuáles pagar y se descuentan de tu dinero disponible), dinero disponible y límite diario, cuentas y transferencias, metas, deudas con simulador de pago, por cobrar, calendario, escaneo de facturas, widget de tres tamaños, asistente local, análisis, PIN y huella, respaldo, importación CSV, informes PDF y Excel.
Límites opcionales por categoría (solo avisan). Se eliminaron el presupuesto, el plan de distribución y los bolsillos.
