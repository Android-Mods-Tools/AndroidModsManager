# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · Español

Android Mods Manager te permite buscar, instalar y actualizar las aplicaciones de Android Mods Tools desde una sola pantalla.

- **Requisitos** — Solo Android 15 (API 35) o posterior en ARM64 (`arm64-v8a`). No requiere root ni Vector para su uso normal.
- **Descarga** — Consigue el APK en [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases).

## Catálogo público

Puedes actualizar el [catálogo público](../catalog/apps.json) mientras la aplicación está en ejecución. El APK incluye una copia generada a partir del mismo archivo al compilar, por lo que puedes consultar la lista de aplicaciones incluso sin conexión.

Actualmente el catálogo incluye nueve aplicaciones:

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## Funciones principales

- **Búsqueda** — Busca por nombre de la aplicación, descripción o nombre del paquete, y filtra según su estado de instalación (instaladas o no instaladas).
- **Comprobación de versiones** — Comprueba lanzamientos públicos de GitHub en paralelo: hasta 4 a la vez sin autenticación o hasta 6 con un token de acceso personal de GitHub (opcional). Usa ETags para detectar cambios, reutiliza los datos en caché ante respuestas HTTP 304 y ajusta el ritmo de reintentos según los límites de solicitudes.
- **Actualizaciones** — En la pestaña **Actualizaciones**, descarga actualizaciones por lotes e instala los APK preparados en orden. Usa **Incluir versiones preliminares** en **Ajustes** para decidir si las versiones preliminares aparecen como candidatas a actualización.
- **Verificación de APK** — Antes de instalar, comprueba el nombre del paquete, el certificado de firma, el hash SHA-256, la versión y la compatibilidad del APK descargado con la versión de Android del dispositivo (`minSdk`). Rechaza APK depurables (`debuggable`) y exclusivos para pruebas (`test-only`).
- **Migración** — En las aplicaciones compatibles que han cambiado de nombre de paquete, la pantalla de detalles muestra instrucciones de migración al detectar el paquete anterior.
- **Apariencia e idioma** — La interfaz Material 3 admite temas claro y oscuro y permite cambiar entre los 10 idiomas compatibles.
- **Licencias** — En **Ajustes → Licencias**, busca en la lista de componentes y abre cada entrada para leer el texto de su licencia y los avisos de derechos de autor.

## Selección del instalador

En **Ajustes → Instalador**, puedes elegir el instalador predeterminado de Android, Shizuku, root, Sui o un instalador de APK de terceros. Con instaladores de terceros, puedes asignar una aplicación específica o elegir una cada vez.

- Shizuku y Sui solo aparecen como opciones cuando se detectan. Si el instalador seleccionado deja de detectarse, permanece en la lista marcado como “no disponible”.
- Al seleccionar root, Shizuku o Sui, el gestor comprueba los permisos de inmediato y solo guarda la selección si se concede el acceso.

## Idiomas compatibles

La aplicación es compatible con 10 idiomas:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Puedes cambiar el idioma de visualización tanto desde el selector integrado en la aplicación (idioma del sistema más los 10 idiomas) como desde los ajustes de idioma por aplicación de Android 13 o posterior (`locales_config.xml`).

## Compilaciones de lanzamiento

Las compilaciones de lanzamiento utilizan R8 para optimizar el código (`minifyEnabled`) y eliminar recursos sin usar (`shrinkResources`). Para mantener el tamaño del APK reducido, la compilación apunta únicamente a la ABI `arm64-v8a`, conserva solo los recursos de los 10 idiomas compatibles y excluye información de compilación y metadatos innecesarios de bibliotecas.

[Instrucciones de compilación y firma](releasing.md) · [MIT License](../LICENSE)

## Apoya el desarrollo

Si este proyecto te resulta útil, puedes apoyar mi trabajo a través de [GitHub Sponsors](https://github.com/sponsors/ryuya0124).

[![Apoya el desarrollo](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
