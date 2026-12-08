# Finanzas (Android) v0.6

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

## Qué incluye
Dashboard, "¿cuánto puedo gastar?" (hoy/semana), ingresos y gastos, cuentas, transferencias, Mi plan (propuesta editable), bolsillos con presupuesto y alertas (50/75/90/100%), metas, deudas con pagos, calendario de vencimientos, estadísticas, cierre mensual, salud financiera, gastos hormiga, proyecciones (7/15/30/90 días), simulador de compras, registro en tarjetas con teclado numérico, edición y duplicado de movimientos, avisos de presupuesto (50/75/90/100%), widget adaptable (compacto, mediano y grande), presupuesto automático, escaneo de facturas con lectura automática (OCR), avisos en vivo al registrar gastos, recurrentes con confirmación, por cobrar (gastos compartidos), recordatorios, informe PDF, widget nativo, PIN + huella, respaldo/restauración JSON, exportación CSV.

## Pendiente
Informes Excel, asistente, retos y sincronización en la nube.

## Notas
- La base se recrea si cambia el esquema (etapa de desarrollo). Haz respaldo antes de actualizar el APK.
- El widget muestra saldos aunque haya PIN. El PIN no cifra la base ni el respaldo.
