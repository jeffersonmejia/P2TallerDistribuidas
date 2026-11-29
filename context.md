# Contexto del proyecto para elaborar el informe

> Handoff de requisitos y hechos del proyecto. Este archivo no es el informe académico ni una matriz de evidencias. El estudiante elaborará el informe con ayuda de ChatGPT y aportará el ZIP del código y las capturas que se le soliciten.

## Instrucciones para el siguiente ChatGPT

- Ayuda al estudiante a preparar el informe en español. Primero propone un índice breve y trabaja sección por sección.
- Cuando necesites evidencia visual, pide **una captura concreta por vez**. Indica qué pantalla abrir, qué estado debe aparecer y qué afirmación permitirá respaldar. No inventes capturas ni describas como observada una imagen que no recibiste.
- El estudiante entregará el código en un ZIP. Usa ese ZIP para comprobar rutas y seleccionar fragmentos literales; pide solo el archivo o fragmento necesario para la sección en curso. No inventes código ni reproduzcas fragmentos no verificados.
- Distingue claramente: requisitos del profesor, implementación comprobable en el código, pruebas observadas, resultados históricos del reporte de validación y evidencia visual que el estudiante todavía debe aportar.
- No inventes nombres, fechas de entrega, normas APA/IEEE, extensión, citas, resultados, bases de datos, capturas ni autorizaciones. Pregunta por la plantilla institucional, formato de citas y demás datos de portada antes de cerrar el documento.
- Describe `DEMO_OPERATOR` como un actor fijo de auditoría académica; no es una cuenta autenticada. El simulador de pagos no mueve dinero real.
- El estudiante se encarga del informe y del envío a Moodle. Este handoff proporciona contexto factual, no respuestas preparadas para copiar ni una narración final.

## Identidad y ubicación

- Proyecto: **Restaurant DBMS / Taller de consistencia y patrones distribuidos**, ampliado con el laboratorio de gestión de errores en servicios distribuidos.
- Repositorio indicado por el enunciado: [P2TallerDistribuidas](https://github.com/jeffersonmejia/P2TallerDistribuidas).
- Código local inspeccionado: `C:\Users\jeffe\Downloads\P2Taller1MejiaJefferson_distribuidas`.
- Rama observada: `main`; remote `origin` apunta al repositorio anterior. El árbol de trabajo local tiene numerosos cambios y archivos nuevos/eliminados. **No afirmar que esté limpio, comprometido o sincronizado con GitHub** sin volver a comprobarlo.
- El archivo `requirements.md` no está en la raíz del repositorio de código. El enunciado y otro `AGENTS.md` están en la carpeta hermana `C:\Users\jeffe\Downloads\P2Lab1MejiaJefferson_distribuidas`; esa carpeta contiene las instrucciones, no el código. El resumen de la rúbrica está incluido aquí para que el contexto siga siendo útil aunque el ZIP se abra en otro entorno.

## Qué pide el profesor

### Objetivo y alcance

Extender la aplicación Restaurant DBMS existente para gestionar errores de forma segura, coherente y trazable en servicios distribuidos, preservando la base PostgreSQL, los flujos de negocio y los patrones Proxy, Observer, Adapter y Circuit Breaker del taller previo.

### Identificación y tratamiento de errores

El informe debe cubrir las categorías de entrada/validación, autenticación, autorización, reglas de negocio, persistencia/transacciones, dependencias externas y errores inesperados. El proyecto debe incluir mecanismos equivalentes a excepciones específicas para validación, recursos inexistentes, conflictos y fallos de dependencias; manejo centralizado; validación de campos y reglas; respuestas seguras al cliente; logs técnicos con operación, hora, tipo de error e identificador de solicitud; rollback transaccional; y manejo de fallos, respuestas inválidas, indisponibilidad y timeout de dependencias.

Las respuestas al cliente no deben exponer stack traces, SQL, credenciales, cadenas de conexión, rutas internas ni información sensible. El formato uniforme observado en el proyecto es `status`, `code`, `message` y `requestId` (el contrato también puede incluir `timestamp`). El identificador debe correlacionar respuesta HTTP y log.

### Diez escenarios HTTP obligatorios

El enunciado pide solicitudes HTTP reales y comportamiento coherente para:

| HTTP | Escenario que se debe demostrar |
| --- | --- |
| 400 | Entrada inválida o incompleta; identificar el dato inválido. |
| 401 | Credenciales ausentes o inválidas. |
| 403 | Credenciales válidas sin permiso suficiente. |
| 404 | Recurso inexistente. |
| 409 | Conflicto con las reglas o estado del negocio. |
| 429 | Límite de solicitudes excedido. |
| 500 | Error inesperado con respuesta segura. |
| 502 | Respuesta inválida de un upstream. |
| 503 | Servicio temporalmente no disponible. |
| 504 | Timeout de dependencia externa. |

Los casos 502 y 504 deben proceder de fallos reales del intermediario/dependencia, no de estados codificados para aparentar éxito.

### Cuatro pruebas de PostgreSQL y transacciones

1. Violación real de una restricción aplicable; respuesta segura sin filtrar el error SQL.
2. Excepción después de escrituras parciales; comprobar rollback y tablas afectadas.
3. Concurrencia sobre el flujo anterior; conservar las reglas de negocio y explicar conflicto o recuperación.
4. Interrupción temporal de PostgreSQL en entorno de prueba; comprobar respuesta/log seguros y restaurar conectividad.

La matriz de evidencia del informe debe tener por lo menos 14 filas (10 escenarios HTTP y 4 casos PostgreSQL/transacción). El profesor solicita evidencias reales: respuestas HTTP, logs relevantes y consultas/estado de PostgreSQL. La integración de Sheets va como evidencia adicional, no sustituye esas 14 filas. No considerar una captura o toast por sí solos como prueba de persistencia.

### Requisito adicional comunicado verbalmente: Google Sheets

El instructor pidió además una integración real con Google Apps Script y Google Sheets. El enunciado escrito reconoce que este requisito fue verbal. La hoja debe complementar PostgreSQL, no reemplazarlo ni debilitar sus transacciones. Deben documentarse los datos elegidos, dirección de sincronización y justificación; la forma exacta de la hoja y la operación no fueron especificadas por el profesor. Credenciales fuera de Git, código Apps Script editable, instrucciones reproducibles, manejo seguro de fallos y evidencia auténtica. Nunca afirmar despliegue/autorización/intercambio sin verificación directa.

### Siete preguntas de análisis que debe responder el informe

1. Por qué es incorrecto devolver 500 para cualquier excepción; explicar dos escenarios que requieren respuestas distintas.
2. Diferencias entre validación de entrada en API/controlador, reglas de negocio en el servicio y restricciones PostgreSQL.
3. Efecto de una excepción tras modificar dos tablas pero antes del commit, relacionado con atomicidad.
4. Diferencias entre fallo inesperado del servidor, indisponibilidad temporal de dependencia y timeout.
5. Qué información recibe el cliente ante una excepción inesperada y qué información queda en los logs técnicos.
6. Relación del manejo de errores con Circuit Breaker y comportamiento cuando está OPEN.
7. Riesgos de ignorar una excepción, devolver éxito o continuar una operación incompleta.

El siguiente ChatGPT debe construir estas respuestas con el código, pruebas y evidencia que el estudiante comparta; este archivo no las responde.

### Contenido y entregables que pide el profesor

El PDF académico debe incluir, según los dos documentos de instrucciones disponibles:

- Portada y base de datos asignada; tecnologías, arquitectura, tablas y flujo de negocio.
- Descripción breve de modificaciones y arquitectura de manejo de errores.
- Evidencia de CRUD y de las propiedades ACID: commit, rollback/atomicidad, consistencia, aislamiento/concurrencia y durabilidad.
- Los cinco principios SOLID (SRP, OCP, LSP, ISP, DIP) y cuatro patrones: Proxy, Observer, Adapter y Circuit Breaker.
- Fallo externo simulado, tabla/matriz de pruebas, resultados verificables, estado PostgreSQL y logs técnicos relevantes.
- Respuestas individualizadas a las siete preguntas de análisis, conclusiones y URL del repositorio.
- Capturas auténticas; el código citado debe aparecer como texto editable y resaltado, no como captura de código.

El ZIP debe contener código fuente editable, pruebas necesarias, README actualizado, migraciones, SQL originales, simulador, fuente Apps Script y archivos necesarios para ejecutar. Excluir dependencias descargables, binarios de construcción, temporales y credenciales. El backup PostgreSQL debe ir **dentro del ZIP**; Moodle recibe dos archivos: PDF y ZIP, no el backup como tercer archivo. La publicación/repositorio y la carga a Moodle corresponden al estudiante.

Puntaje total: 20 puntos — clasificación HTTP 4; excepciones y manejo centralizado 3; validación/protección de datos 3; PostgreSQL/transacciones 3; dependencias externas 2; pruebas/evidencia 3; análisis/documentación 2. El enunciado indica como fecha límite **30 de noviembre de 2026, 07:00 (hora de Ecuador)**; confirmar en Moodle si aún aplica.

## Proyecto que existe

### Tecnología y estructura

- Backend Java 25, Spring Boot 3.5.6, Spring Data JPA/Hibernate, PostgreSQL y Flyway.
- Frontend React 19 y Vite 7, con CSS Modules y tokens MD3.
- Simulador HTTP local de pagos en Node.js; no usa proveedor real ni cobra.
- Docker Compose ejecuta PostgreSQL. Backend, frontend y simulador corren localmente.
- Paquetes backend organizados por feature y capas `domain`, `application`, `infrastructure` y `presentation`.
- Flyway: V1 esquema original, V2 seeds originales y V3 extensión de auditoría. Hibernate usa `ddl-auto=validate`; el SQL fuente permanece archivado sin cambios. `003_queries_examples.sql`, que contiene operaciones destructivas, no se ejecuta como bootstrap.

### Funcionalidad y arquitectura implementadas

- Órdenes: consulta/búsqueda paginada, alta, detalle, edición de líneas mientras está pendiente, cancelación lógica antes del pago y pago simulado.
- El servidor calcula importes con `BigDecimal`; la operación externa se autoriza antes de la transacción SQL breve, luego se vuelve a leer/bloquear la orden y se guarda pago + estado completado dentro del commit.
- `Payments.order_id` conserva restricción única; el bloqueo y la restricción impiden doble pago concurrente. La simulación es idempotente.
- Proxy explícito registra intento/actor/correlación; Observer cuenta con auditores/notificadores independientes `AFTER_COMMIT`; rollback no debe producir confirmación post-commit.
- Adapter traduce el puerto de pago al contrato HTTP distinto del simulador. Resilience4j Circuit Breaker usa estados reales y controles del simulador solo para demo.
- Laboratorio visual `Laboratorio` con pruebas reproducibles y consultas/evidencia PostgreSQL. El perfil `demo` habilita fallos controlados locales; el perfil normal no expone el laboratorio. El usuario de auditoría `DEMO_OPERATOR` no es inicio de sesión.
- Errores centralizados en español, identificador `X-Correlation-ID`/`requestId`, validación, autenticación/roles para el laboratorio, CSRF en solicitudes de cambio y limitador de tasa en memoria.
- Google Sheets: Apps Script editable en `integrations/google-apps-script/Code.gs`; un evento `ORDER_COMPLETED` se manda después del commit y se inserta/actualiza idempotentemente por ID de orden. Solo se envían orderId, paymentId, amount, occurredAt y requestId; PostgreSQL sigue siendo el registro principal.

### Integración Google Sheets verificada al 29-11-2026

- El usuario ejecutó `initializeOrderSync` en Apps Script; la captura compartida muestra “Execution completed”. La pestaña `CompletedOrders` quedó creada/inicializada.
- Propiedades verificadas en la captura: `SPREADSHEET_ID` y `SYNC_TOKEN`; el token coincide con `GOOGLE_SHEETS_SYNC_TOKEN` local y la URL del web app está configurada. No incluir valores secretos en el informe ni en ningún ZIP.
- Se descubrió y corrigió el seguimiento de redirect de Apps Script en Java y se elevó el timeout predeterminado a 15 segundos. Se agregó prueba de redirect.
- Con el código actualizado, el pago simulado de la orden 36 se sincronizó automáticamente; la repetición devolvió `ok:true` y `action:"updated"`. La hoja real `CompletedOrders` tiene órdenes de prueba 32–36. El simulador no movió dinero.
- La hoja `server_less_lab_mejia` se estilizó: encabezado azul oscuro, filas alternadas, filtro, fila superior congelada, líneas de cuadrícula ocultas, importes USD a dos decimales y anchos de columnas ajustados. Los valores se verificaron intactos tras el formato.
- URL de la hoja: https://docs.google.com/spreadsheets/d/1FZpkN7riemtZPI02pbwjiY3OiYaQ1ouYr7jze6dY5ME/edit
- El token se expuso en la conversación/captura previa. No repetirlo ni incluirlo. Tratarlo como comprometido y rotarlo antes de compartir archivos o hacer demostraciones públicas; `.env` y archivos locales de `clasp` están ignorados por Git.

### Pruebas y estado real

- Verificación reciente (29-11-2026): `mvn -f app/pom.xml test` pasó con **47 pruebas, 0 fallos, 0 errores**; las pruebas de integración usaron PostgreSQL Testcontainers con Docker.
- `pnpm sheets:test`: **2 pruebas, 0 fallos**.
- Prueba funcional en vivo: backend y simulador respondieron UP; se creó/pagó una orden de laboratorio y se confirmó intercambio real con la hoja.
- `docker compose up -d postgres` se ejecutó y PostgreSQL quedó saludable. El backend local y el simulador se dejaron ejecutándose para poder inspeccionar el estado.
- La validación anterior `docs/04_VALIDATION_REPORT.md` informa AT-01 a AT-14 aprobados y 27 pruebas backend en la corrida del 22-11-2026. Esa cifra corresponde a aquella validación; la última corrida local es 47 pruebas. Para la narración final, distinguir lo que informa ese reporte de lo que las capturas y el ZIP que el estudiante aporte puedan demostrar.
- Hay cuatro capturas locales previas en `docs/evidence/`: `AT-laboratory.png`, `AT01-orders.png`, `AT02-commit.png`, `AT03-rollback.png` (fechadas 22-11-2026). También existe en el chat una captura de la ejecución Apps Script. No están todas las capturas de los diez casos HTTP; el profesor puede pedir reproducción en vivo de cualquier escenario.
- No se generó informe nuevo en esta sesión. No volver a crear las respuestas de análisis ni una matriz final sin evidencia y participación del estudiante.

## Entregables locales que requieren cautela

- Existen `output/pdf/Taller_Consistencia_MejiaChavezJeffersonPaul.pdf`, `output/zip/Proyecto_MejiaChavezJeffersonPaul.zip` y `database/backup/BD_MejiaChavezJeffersonPaul.backup`, con fecha de modificación **22-11-2026**.
- El PDF y ZIP son anteriores al arreglo reciente de Google Sheets y al cambio de timeout; no afirmar que representan el código actual ni usarlos como entrega final sin reconstruir/actualizar y volver a verificar. El estudiante dijo que aportará el ZIP de código por separado.
- `docs/` y `output/` están en `.gitignore`; las guías de etapas, los informes anteriores, las capturas y los entregables están en el árbol local, pero no forman parte del seguimiento Git normal. No asumir que se incluirán en el ZIP.
- No hay `requirements.md` en la raíz del proyecto de código. El archivo de requisitos está en la carpeta hermana mencionada arriba; sus requisitos esenciales están resumidos en este contexto.

## Árbol del proyecto de código

```text
P2Taller1MejiaJefferson_distribuidas/
├── AGENTS.md                         # alcance, reglas del proyecto y verificaciones
├── README.md                         # setup local, API y escenarios
├── contracts.md                      # contratos de órdenes, pago y simulador
├── compose.yaml                      # PostgreSQL solamente
├── .env.example                      # variables placeholder; no secretos reales
├── package.json                      # scripts pnpm y clasp
├── pnpm-lock.yaml
├── pnpm-workspace.yaml
├── app/
│   ├── pom.xml
│   └── src/
│       ├── main/java/edu/restaurant/
│       │   ├── RestaurantApplication.java
│       │   ├── features/
│       │   │   ├── orders/            # reglas, casos de uso, REST, JPA, observers
│       │   │   ├── payments/          # gateway, Adapter, Proxy, Circuit Breaker
│       │   │   ├── audit/             # eventos/observer de auditoría persistente
│       │   │   ├── demonstrations/    # casos AT, controles y evidencia de PostgreSQL
│       │   │   ├── customers/         # consulta de clientes
│       │   │   └── catalog/           # consulta de menú
│       │   └── shared/                # errores, correlación, rate limit, seguridad demo
│       ├── main/resources/
│       │   ├── application*.properties
│       │   └── db/migration/          # V1 esquema, V2 seeds, V3 auditoría
│       └── test/java/                 # unitarias, HTTP, Testcontainers, arquitectura
├── client/
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── app/                       # aplicación y shell
│       ├── features/orders/           # flujo visual de órdenes
│       ├── features/audit/            # consulta de auditoría
│       ├── features/demonstrations/   # laboratorio de escenarios
│       ├── shared/api/                # cliente HTTP
│       └── styles/                    # tokens MD3
├── payment-simulator/
│   ├── package.json
│   ├── src/server.js
│   └── test/simulator.test.js
├── database/
│   ├── original/                      # SQL original, fuente y hashes
│   ├── backup/                        # instrucciones y dump PostgreSQL
│   ├── README.md
│   └── migration-notes.md
├── integrations/google-apps-script/
│   ├── Code.gs
│   ├── Code.test.js
│   ├── appsscript.json
│   └── README.md
├── scripts/
│   ├── start-backend.ps1
│   └── build_stage04_deliverables.py
├── docs/                              # guías e informes locales, ignorados por Git
├── output/                            # PDF/ZIP anteriores, ignorados por Git
├── INSTRUCCION.md                     # instrucciones locales para report writer, ignorado
└── context.md                         # este handoff
```

## Datos que todavía debe confirmar el estudiante

- Plantilla oficial, idioma final exigido, normas de citación, extensión y datos exactos de portada.
- Capturas actuales y/o reproducción en vivo de los escenarios que el profesor exija. Pedirlas individualmente, no inventarlas ni reutilizar una captura vieja como si fuera actual.
- El ZIP de código actualizado que el estudiante enviará. Inspeccionarlo y cotejar rutas/versiones antes de citar código o asegurar que el ZIP contiene el estado actual.
