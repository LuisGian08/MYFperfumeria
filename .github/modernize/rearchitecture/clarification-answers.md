---
schema: clarification-answers/v1
status: submitted
generated_at: "2026-11-16T20:20:42.367Z"
scope: [frontend, backend, generic]
questions_file: clarification-questions.json
---

# Rearchitecture Clarification Answers

## 🖥️ Frontend

- **F1** ¿Qué framework frontend y versión mayor deben quedar en el proyecto exterior? Puede indicar que se conserve exactamente el framework y la versión actuales, si esa es la decisión.
  - answer: Conservar el framework y la versión actuales del proyecto exterior
  - source: user
- **F2** ¿Qué librería de componentes/UI y versión mayor debe usar el frontend exterior? Si no se debe cambiar la interfaz tecnológica, indique el nombre y versión actuales que deben conservarse.
  - answer: Conservar la librería y versión actuales del proyecto exterior
  - source: user
- **F3** ¿Qué capturas/grabaciones o URL de entorno representan la interfaz que debe conservarse o corregirse? Adjunte rutas, enlaces o indique que no hay referencias disponibles.
  - answer: no hay referencias disponibles
  - source: user
- **F4** ¿Qué referencia define colores, tipografía, espaciado y estilo de la interfaz exterior? Puede indicar que se iguale la interfaz existente usando sus tokens/CSS.
  - answer: Igualar la interfaz existente usando las propiedades/tokens CSS actuales
  - source: user
- **F5** ¿Qué estándar de accesibilidad debe cumplir el frontend?
  - answer: WCAG 2.1 AA
  - source: user
- **F6** ¿Qué navegadores y versiones deben ser compatibles?
  - answer: modern evergreen (Chrome, Firefox, Safari, Edge — latest 2 major versions)
  - source: user
- **F7** ¿Qué estrategia responsive o breakpoints deben conservarse/implementarse?
  - answer: Conservar los breakpoints existentes detectados y priorizar móvil
  - source: user
- **F8** ¿Qué idiomas/locales entran en el alcance?
  - answer: Conservar los idiomas actuales y la librería i18n existente
  - source: user
- **F9** ¿Qué estrategia de estado del cliente debe seguir el frontend?
  - answer: Conservar el patrón existente; si no es identificable, usar el mínimo necesario
  - source: user
- **F10** ¿Qué librería/estrategia de rutas debe usar el frontend exterior?
  - answer: Conservar el enrutamiento existente
  - source: user

## ⚙️ Backend

- **B1** ¿Qué framework backend y versión mayor deben quedar en el proyecto exterior? Puede indicar que se conserve exactamente el framework y la versión actuales.
  - answer: Conservar el framework y versión actuales del backend exterior
  - source: user
- **B2** ¿Qué política debe aplicarse a las APIs existentes (rutas, payloads y códigos de estado) durante la consolidación?
  - answer: must preserve
  - source: user
- **B3** ¿Qué estrategia debe usarse para la base de datos y los datos persistentes durante la consolidación?
  - answer: no migration
  - source: user
- **B4** ¿Qué framework/política de autenticación debe conservarse o aplicarse?
  - answer: Conservar el mecanismo de autenticación existente y detectarlo en el código
  - source: user
- **B5** ¿Qué SLA/objetivos no funcionales deben preservarse?
  - answer: Igualar la línea base de producción actual, sin regresiones
  - source: user

## 📋 General

- **G1** ¿Qué resultado verificable define que esta consolidación está terminada?
  - answer: El árbol exterior queda como única raíz/proyecto ejecutable; conserva los cambios necesarios y funciona con sus servicios, APIs, frontend, monitoreo e integración validados antes de eliminar el duplicado interior.
  - source: user
- **G2** ¿Qué componentes o cambios deben quedar explícitamente fuera del alcance?
  - answer: Ninguna exclusión adicional; inferir límites desde la estructura del proyecto
  - source: user
- **G3** ¿Qué política de aprobación aplica a las pruebas existentes tras la consolidación?
  - answer: must pass
  - source: user
- **G5** ¿Hay requisitos, exclusiones, dependencias, reglas de cumplimiento u otras restricciones no cubiertas arriba?
  - answer: None beyond the decisions listed in this specification.
  - source: user
