# Data Architecture & Persistence Layer

The persistence layer uses six SQL Server databases and JPA/Hibernate entities, with separate databases for authentication, products, inventory, alerts, sales, and reporting. SQL creation scripts define the physical schema; Hibernate validates that schema and does not generate it.

> **Scope and source of truth:** This document is derived from the checked-in SQL scripts, JPA mappings, application configuration, and Docker Compose file. It is not a live schema dump from the Google Cloud VM; the deployed database can differ if it has drifted or has not received later migrations. For a diagram of the deployed schema, compare with SQL Server catalog metadata.

## Database Configuration

| Service/Module | Database | Type / Driver | Connection in the application | Schema management / seed |
|---|---|---|---|---|
| Auth | `MYF_Auth_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `auth-db:1433`; local fallback `localhost\SQLEXPRESS` | SQL script `database/Create_Auth_Database.sql`; Hibernate validates. Programmatic role/admin initialization. |
| Product | `MYF_Producto_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `product-db:1433`; local fallback `localhost\SQLEXPRESS` | SQL script `database/Create_Product_Database.sql`; Hibernate validates. |
| Inventory | `MYF_Inventario_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `inventory-db:1433`; local fallback `localhost\SQLEXPRESS` | SQL script `database/Create_Inventory_Database.sql`; Hibernate validates. |
| Alerts | `MYF_Alerta_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `alert-db:1433`; configured as a secondary data source in the inventory application | SQL script `database/Create_Alert_Database.sql`; Hibernate validates. |
| Sales | `MYF_Venta_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `sales-db:1433`; local fallback `localhost\SQLEXPRESS` | SQL script `database/Create_Sales_Database.sql`; Hibernate validates. |
| Reporting | `MYF_Reporte_DB` | SQL Server 2022 / Microsoft JDBC Driver | Docker host `report-db:1433`; configured as a secondary data source in the sales application | SQL script `database/Create_Report_Database.sql`; Hibernate validates. |

The Java modules use Spring Data JPA and Hibernate. The SQL Server JDBC driver version is managed in the root Maven POM. Spring Boot's default connection pool is HikariCP; no explicit pool sizing or timeout overrides were found. No Flyway or Liquibase configuration was found. The `db-init-*` Compose jobs execute the idempotent SQL scripts using `sqlcmd`.

The six databases run in separate SQL Server containers. Their host-published ports are loopback-only: Auth `14331`, Product `14332`, Inventory `14333`, Sales `14334`, Alerts `14335`, and Reporting `14336`. Application containers use Compose DNS names and port `1433`, not those host-published ports. SQL credentials are supplied through `.env` variables (`DB_USER` and `DB_PASSWORD`); secrets are intentionally omitted here. The application JDBC URLs enable encryption and trust the SQL Server certificate; do not treat `trustServerCertificate=true` as certificate identity validation.

## Data Ownership per Service

| Active runtime | Tables owned | ORM | Caching | Notes |
|---|---|---|---|---|
| Auth service | `Usuario`, `Rol`, `UsuarioRol` | Spring Data JPA / Hibernate | No application cache found | Owns credentials, user profile and role membership. |
| Product service | `Categoria`, `Marca`, `Producto`, `PresentacionProducto` | Spring Data JPA / Hibernate | No application cache found | Product catalogue and presentation prices. |
| Inventory runtime | `Inventario`, `MovimientoInventario`, `StockAtomizador`, `PedidoCompra`, `DetallePedidoCompra`, `MovimientoAtomizador` | Spring Data JPA / Hibernate | No application cache found | Inventory database is primary; same runtime also hosts the alert persistence package and secondary data source. |
| Alert persistence package | `AlertaStock` | Spring Data JPA / Hibernate | No application cache found | `com.myf.alert` is scanned by the inventory application; it is not a separately declared module in the root Maven reactor. |
| Sales runtime | `Venta`, `DetalleVenta` | Spring Data JPA / Hibernate | No application cache found | Owns transaction/order records and line snapshots. |
| Reporting persistence package | `ReporteVentaDiaria`, `ReporteProductoVendido`, `EventoVentaProcesado` | Spring Data JPA / Hibernate | No application cache found | `com.myf.report` is scanned by the sales application and uses a secondary report data source. It is not a separate root Maven module. |
| Gateway | None | None | No application cache found | Routes requests; no relational database mapping found. |

The repository contains older `alert-service` and `report-service` directories, but the root Maven reactor includes only Gateway, Auth, Product, Inventory, and Sales. The active alert and reporting packages are under Inventory and Sales respectively. Confirm actual deployed image/build configuration before treating the legacy directories as active services.

## Physical Relational Structure

The physical model below shows only foreign keys declared inside the same SQL Server database. Cross-database identifiers such as `ProductoId` and `UsuarioId` are deliberately not drawn as physical foreign keys.

<!-- mermaid-checked: every attribute is `<type> <name> [<key>] ["<description>"]` with at most one of PK/FK/UK, no \n in descriptions, no {} in descriptions, every relationship label is double-quoted -->
```mermaid
erDiagram
    Usuario ||--o{ UsuarioRol : "membership"
    Rol ||--o{ UsuarioRol : "membership"
    Categoria o|--o{ Producto : "categorizes"
    Marca o|--o{ Producto : "brands"
    Producto ||--o{ PresentacionProducto : "has presentations"
    Venta ||--o{ DetalleVenta : "contains lines"
    PedidoCompra ||--o{ DetallePedidoCompra : "contains lines"
    PedidoCompra o|--o{ MovimientoAtomizador : "purchase movements"
    Usuario {
        bigint Id PK
        string Usuario UK
        string DNI UK
        string Correo UK
        string PasswordHash
    }
    Rol {
        bigint Id PK
        string Nombre UK
    }
    UsuarioRol {
        bigint UsuarioId PK "also FK to Usuario"
        bigint RolId PK "also FK to Rol"
    }
    Categoria {
        bigint Id PK
        string Nombre UK
    }
    Marca {
        bigint Id PK
        string Nombre UK
    }
    Producto {
        bigint Id PK
        bigint CategoriaId FK
        bigint MarcaId FK
        string Codigo UK
        string Nombre
        decimal CostoBotella "nullable for legacy products"
    }
    PresentacionProducto {
        bigint Id PK
        bigint ProductoId FK
        string Tipo
        decimal VolumenMl
        decimal Precio
    }
    Venta {
        bigint Id PK
        string NumeroVenta UK
        bigint UsuarioId
        datetime2 FechaVenta
        decimal Total
    }
    DetalleVenta {
        bigint Id PK
        bigint VentaId FK
        bigint ProductoId
        bigint PresentacionId
        int Cantidad
        decimal Subtotal
    }
    Inventario {
        bigint Id PK
        bigint ProductoId UK
        int StockActual
        int StockDecant10
        int StockDecant5
    }
    MovimientoInventario {
        bigint Id PK
        bigint ProductoId
        bigint ReferenciaVentaId
        bigint UsuarioId
        int Cantidad
    }
    StockAtomizador {
        bigint Id PK
        string Tipo UK
        int Cantidad
        bigint Version
    }
    PedidoCompra {
        bigint Id PK
        datetime2 FechaPedido
        decimal CostoEnvio
        decimal TotalCosto
        decimal MermaPorcentaje
        bigint UsuarioId
    }
    DetallePedidoCompra {
        bigint Id PK
        bigint PedidoCompraId FK
        string Tipo
        bigint ProductoId
        bigint PresentacionId
        int Cantidad
        decimal CostoUnitario
        decimal CostoEnvioAsignado
        decimal CostoTotal
    }
    MovimientoAtomizador {
        bigint Id PK
        string Tipo
        string TipoMovimiento
        int Cantidad
        decimal CostoUnitario
        bigint PedidoCompraId FK
        bigint UsuarioId
    }
    AlertaStock {
        bigint Id PK
        bigint ProductoId
        string Tipo
        string Estado
    }
    ReporteVentaDiaria {
        bigint Id PK
        date Fecha UK
        int CantidadVentas
        decimal TotalVentas
    }
    ReporteProductoVendido {
        bigint Id PK
        date Fecha
        bigint ProductoId
        bigint PresentacionId
        int CantidadVendida
    }
    EventoVentaProcesado {
        bigint Id PK
        bigint VentaId UK
        datetime FechaProcesado
    }
```

### Physical tables and columns

Types and constraints below follow the checked-in `database/Create_*_Database.sql` scripts. `IDENTITY` is noted for generated integer keys. SQL defaults and checks are summarized after the column lists.

#### `MYF_Auth_DB`

| Table | Columns |
|---|---|
| `dbo.Usuario` | `Id bigint PK IDENTITY`; `Nombre nvarchar(100) NOT NULL`; `Apellido nvarchar(100) NOT NULL` on fresh creation (compatibility migration adds it nullable); `DNI nvarchar(8) NOT NULL UNIQUE`; `Correo nvarchar(150) NOT NULL UNIQUE`; `Telefono nvarchar(9) NULL`; `Direccion nvarchar(500) NULL`; `Usuario nvarchar(32) NOT NULL UNIQUE`; `PasswordHash nvarchar(100) NOT NULL`; `IntentosFallidos int NOT NULL DEFAULT 0`; `BloqueadoHasta datetimeoffset(7) NULL`. |
| `dbo.Rol` | `Id bigint PK IDENTITY`; `Nombre nvarchar(30) NOT NULL UNIQUE`; `Descripcion nvarchar(100) NULL`. |
| `dbo.UsuarioRol` | `UsuarioId bigint PK, FK -> Usuario.Id`; `RolId bigint PK, FK -> Rol.Id`; composite primary key `(UsuarioId, RolId)`. |

`Usuario.DNI` has an eight-digit check constraint. The join table implements the many-to-many role membership. Note: JPA declares `Rol.Nombre` length 50 and `Descripcion` length 150, while the SQL creation script defines lengths 30 and 100. Verify deployed metadata and ORM validation when changing these fields.

#### `MYF_Producto_DB`

| Table | Columns |
|---|---|
| `dbo.Categoria` | `Id bigint PK IDENTITY`; `Nombre nvarchar(255) NOT NULL UNIQUE`; `Descripcion nvarchar(255) NULL`; `Estado nvarchar(20) NOT NULL DEFAULT 'ACTIVO'`. |
| `dbo.Marca` | `Id bigint PK IDENTITY`; `Nombre nvarchar(255) NOT NULL UNIQUE`; `PaisOrigen nvarchar(255) NULL`; `Estado nvarchar(20) NOT NULL DEFAULT 'ACTIVO'`. |
| `dbo.Producto` | `Id bigint PK IDENTITY`; `CategoriaId bigint NULL FK -> Categoria.Id`; `MarcaId bigint NULL FK -> Marca.Id`; `Codigo nvarchar(80) NOT NULL UNIQUE`; `Nombre nvarchar(160) NOT NULL`; `Descripcion nvarchar(1200) NULL`; `NotasSalida nvarchar(1000) NULL`; `NotasCorazon nvarchar(1000) NULL`; `NotasFondo nvarchar(1000) NULL`; `Genero nvarchar(20) NOT NULL DEFAULT 'UNISEX'`; `ImagenUrl nvarchar(1000) NULL`; `Estado nvarchar(20) NOT NULL DEFAULT 'ACTIVO'`. |
| `dbo.PresentacionProducto` | `Id bigint PK IDENTITY`; `ProductoId bigint NOT NULL FK -> Producto.Id ON DELETE CASCADE`; `Tipo nvarchar(20) NOT NULL`; `VolumenMl decimal(10,2) NOT NULL`; `Precio decimal(12,2) NOT NULL`; unique `(ProductoId, Tipo)`. |

Checks restrict product gender/status, presentation type and volume, and non-negative price. The service layer requires the three product presentation types on product creation; the physical schema's presentation table does not itself enforce the count of three.

#### `MYF_Inventario_DB`

| Table | Columns |
|---|---|
| `dbo.Inventario` | `Id bigint PK IDENTITY`; `ProductoId bigint NOT NULL UNIQUE`; `StockActual int NOT NULL DEFAULT 0`; `StockDecant10 int NOT NULL DEFAULT 0`; `StockDecant5 int NOT NULL DEFAULT 0`; `VolumenDecantMl int NOT NULL DEFAULT 0`; `Version bigint NOT NULL DEFAULT 0`; `FechaActualizacion datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`. |
| `dbo.MovimientoInventario` | `Id bigint PK IDENTITY`; `ProductoId bigint NOT NULL`; `TipoMovimiento nvarchar(30) NOT NULL`; `Cantidad int NOT NULL`; `Unidad nvarchar(3) NOT NULL`; `CostoUnitario decimal(12,2) NULL`; `PresentacionId bigint NULL`; `Motivo nvarchar(1000) NULL`; `ReferenciaVentaId bigint NULL`; `UsuarioId bigint NULL`; `FechaMovimiento datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`. |
| `dbo.StockAtomizador` | `Id bigint PK IDENTITY`; `Tipo nvarchar(20) NOT NULL UNIQUE`; `Cantidad int NOT NULL DEFAULT 0`; `Version bigint NOT NULL DEFAULT 0`. |
| `dbo.PedidoCompra` | `Id bigint PK IDENTITY`; `FechaPedido datetime2 NOT NULL DEFAULT SYSDATETIME()`; `CostoEnvio decimal(12,2) NOT NULL`; `TotalCosto decimal(14,2) NOT NULL`; `MermaPorcentaje decimal(5,2) NOT NULL DEFAULT 5.00`; `Observacion nvarchar(1000) NULL`; `UsuarioId bigint NULL`. |
| `dbo.DetallePedidoCompra` | `Id bigint PK IDENTITY`; `PedidoCompraId bigint NOT NULL FK -> PedidoCompra.Id`; `Tipo nvarchar(20) NOT NULL`; `ProductoId bigint NULL`; `NombreProducto nvarchar(160) NOT NULL`; `PresentacionId bigint NULL`; `VolumenMl decimal(8,2) NULL`; `Cantidad int NOT NULL`; `CostoUnitario decimal(12,2) NOT NULL`; `CostoEnvioAsignado decimal(12,2) NOT NULL DEFAULT 0`; `CostoTotal decimal(14,2) NOT NULL`. |
| `dbo.MovimientoAtomizador` | `Id bigint PK IDENTITY`; `Tipo nvarchar(20) NOT NULL`; `TipoMovimiento nvarchar(30) NOT NULL`; `Cantidad int NOT NULL`; `CostoUnitario decimal(12,2) NOT NULL`; `PedidoCompraId bigint NULL FK -> PedidoCompra.Id`; `UsuarioId bigint NULL`; `Motivo nvarchar(1000) NOT NULL`; `FechaMovimiento datetime2 NOT NULL DEFAULT SYSDATETIME()`. |

Stock and decant quantities are constrained to non-negative values; movement type/unit/cantidad/cost have checks. Atomizer type and quantity are constrained to the two supported bottle sizes and non-negative stock. Purchase detail type, quantity and costs are checked; atomizer movement type, movement kind, quantity and cost are checked. Indexes: `IX_Movimiento_Producto_Fecha (ProductoId, FechaMovimiento DESC)`, `IX_Movimiento_ReferenciaVenta (ReferenciaVentaId)`, `IX_DetallePedidoCompra_Pedido (PedidoCompraId)`, `IX_DetallePedidoCompra_Producto (ProductoId)`, and `IX_MovimientoAtomizador_Tipo_Fecha (Tipo, FechaMovimiento DESC)`. `Inventario.ProductoId`, purchase detail product/presentation IDs, and movement IDs referring to Product, Sale, Presentation, and User have no cross-database foreign keys.

#### `MYF_Alerta_DB`

| Table | Columns |
|---|---|
| `dbo.AlertaStock` | `Id bigint PK IDENTITY`; `ProductoId bigint NOT NULL`; `Tipo nvarchar(40) NOT NULL`; `StockActual int NOT NULL`; `StockMinimo int NOT NULL`; `Unidad nvarchar(3) NOT NULL`; `Mensaje nvarchar(1000) NOT NULL`; `Estado nvarchar(20) NOT NULL DEFAULT 'PENDIENTE'`; `FechaAlerta datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`; `FechaAtendida datetime2 NULL`. |

Checks restrict alert types and units. Index: `IX_Alerta_Estado_Fecha (Estado, FechaAlerta DESC)`. `ProductoId` references the product database only at the application/event level, not via a SQL foreign key.

#### `MYF_Venta_DB`

| Table | Columns |
|---|---|
| `dbo.Venta` | `Id bigint PK IDENTITY`; `NumeroVenta nvarchar(255) NOT NULL UNIQUE`; `UsuarioId bigint NOT NULL`; `ClienteNombre nvarchar(100) NULL`; `ClienteApellido nvarchar(100) NULL`; `ClienteDni nvarchar(8) NULL`; `ClienteCorreo nvarchar(150) NULL`; `ClienteDireccion nvarchar(500) NULL`; `FechaVenta datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`; `Subtotal decimal(19,2) NOT NULL`; `Descuento decimal(19,2) NOT NULL DEFAULT 0`; `Total decimal(19,2) NOT NULL`; `MetodoPago nvarchar(255) NOT NULL`; `EstadoPago nvarchar(255) NOT NULL DEFAULT 'PENDIENTE'`; `TipoEntrega nvarchar(255) NOT NULL DEFAULT 'RECOJO'`; `DireccionEntrega nvarchar(500) NULL`; `ComprobanteUrl nvarchar(500) NULL`; `Estado nvarchar(255) NOT NULL DEFAULT 'REGISTRADA'`; `Canal nvarchar(255) NOT NULL DEFAULT 'ADMIN'`; `Observacion nvarchar(800) NULL`; `StockReintegrado bit NOT NULL DEFAULT 0`; `FechaCreacion datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`. |
| `dbo.DetalleVenta` | `Id bigint PK IDENTITY`; `VentaId bigint NOT NULL FK -> Venta.Id ON DELETE CASCADE`; `ProductoId bigint NOT NULL`; `PresentacionId bigint NOT NULL`; `NombreProducto nvarchar(255) NOT NULL`; `TipoPresentacion nvarchar(20) NOT NULL`; `VolumenMl decimal(10,2) NOT NULL`; `Cantidad int NOT NULL`; `PrecioUnitario decimal(19,2) NOT NULL`; `Subtotal decimal(19,2) NOT NULL`. |

Checks constrain sale amounts and detail type, quantity, volume, and price. Indexes: `IX_Venta_Fecha (FechaVenta DESC)`, `IX_Venta_Usuario (UsuarioId, FechaVenta DESC)`, `IX_DetalleVenta_Venta (VentaId)`, and `IX_DetalleVenta_Presentacion (PresentacionId)`. Detail product/presentation IDs and sale user ID have no physical FK to other databases; product name, type, volume, and price are stored as historical line snapshots.

#### `MYF_Reporte_DB`

| Table | Columns |
|---|---|
| `dbo.ReporteVentaDiaria` | `Id bigint PK IDENTITY`; `Fecha date NOT NULL UNIQUE`; `CantidadVentas int NOT NULL DEFAULT 0`; `UnidadesVendidas int NOT NULL DEFAULT 0`; `BotellasVendidas int NOT NULL DEFAULT 0`; `DecantsVendidos int NOT NULL DEFAULT 0`; `TotalVentas decimal(19,2) NOT NULL DEFAULT 0`; `FechaActualizacion datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`. |
| `dbo.ReporteProductoVendido` | `Id bigint PK IDENTITY`; `Fecha date NOT NULL`; `ProductoId bigint NOT NULL`; `PresentacionId bigint NOT NULL`; `NombreProducto nvarchar(255) NOT NULL`; `TipoPresentacion nvarchar(20) NOT NULL`; `VolumenMl decimal(10,2) NOT NULL`; `CantidadVendida int NOT NULL DEFAULT 0`; `TotalVendido decimal(19,2) NOT NULL DEFAULT 0`; unique `(Fecha, PresentacionId)`. |
| `dbo.EventoVentaProcesado` | `Id bigint PK IDENTITY`; `VentaId bigint NOT NULL UNIQUE`; `FechaProcesado datetime2 NOT NULL DEFAULT SYSUTCDATETIME()`. |

These are reporting projections/idempotency records, not normalized copies with physical FKs back to `MYF_Venta_DB` or `MYF_Producto_DB`.

## Logical Data Model

The logical model adds application-level references across databases. These edges are not SQL Server foreign keys; their integrity depends on service calls, event payloads, and application logic.

<!-- mermaid-checked: every attribute is `<type> <name> [<key>] ["<description>"]` with at most one of PK/FK/UK, no \n in descriptions, no {} in descriptions, every relationship label is double-quoted -->
```mermaid
erDiagram
    Usuario ||--o{ Venta : "logical owner reference"
    Producto ||--o| Inventario : "logical product reference"
    Producto ||--o{ MovimientoInventario : "logical product reference"
    Producto ||--o{ AlertaStock : "logical product reference"
    Producto ||--o{ DetalleVenta : "logical product snapshot"
    PresentacionProducto ||--o{ DetalleVenta : "logical presentation snapshot"
    Venta ||--o{ DetalleVenta : "physical sale lines"
    Venta ||--o| EventoVentaProcesado : "logical event idempotency"
    ReporteVentaDiaria ||--o{ Venta : "logical daily aggregation"
    Producto ||--o{ ReporteProductoVendido : "logical product aggregation"
    PresentacionProducto ||--o{ ReporteProductoVendido : "logical presentation aggregation"
    Usuario ||--o{ MovimientoInventario : "logical operator reference"
    Usuario o|--o{ PedidoCompra : "logical operator reference"
    Producto o|--o{ DetallePedidoCompra : "logical product snapshot"
    PresentacionProducto o|--o{ DetallePedidoCompra : "logical presentation snapshot"
    PedidoCompra ||--o{ DetallePedidoCompra : "physical purchase lines"
    PedidoCompra o|--o{ MovimientoAtomizador : "physical purchase reference"
    StockAtomizador ||--o{ MovimientoAtomizador : "logical type match"
    Usuario {
        bigint Id PK
        string Usuario UK
        string DNI UK
        string Correo UK
    }
    Venta {
        bigint Id PK
        string NumeroVenta UK
        bigint UsuarioId
        datetime2 FechaVenta
        decimal Total
    }
    DetalleVenta {
        bigint Id PK
        bigint VentaId FK
        bigint ProductoId
        bigint PresentacionId
        int Cantidad
    }
    Producto {
        bigint Id PK
        string Codigo UK
        string Nombre
    }
    PresentacionProducto {
        bigint Id PK
        bigint ProductoId FK
        string Tipo
        decimal Precio
    }
    Inventario {
        bigint Id PK
        bigint ProductoId UK
        int StockActual
    }
    MovimientoInventario {
        bigint Id PK
        bigint ProductoId
        bigint ReferenciaVentaId
        bigint UsuarioId
    }
    StockAtomizador {
        bigint Id PK
        string Tipo UK
        int Cantidad
        bigint Version
    }
    PedidoCompra {
        bigint Id PK
        datetime2 FechaPedido
        decimal CostoEnvio
        decimal TotalCosto
        decimal MermaPorcentaje
        bigint UsuarioId
    }
    DetallePedidoCompra {
        bigint Id PK
        bigint PedidoCompraId FK
        string Tipo
        bigint ProductoId
        bigint PresentacionId
        int Cantidad
        decimal CostoUnitario
        decimal CostoEnvioAsignado
        decimal CostoTotal
    }
    MovimientoAtomizador {
        bigint Id PK
        string Tipo
        string TipoMovimiento
        int Cantidad
        decimal CostoUnitario
        bigint PedidoCompraId
        bigint UsuarioId
    }
    AlertaStock {
        bigint Id PK
        bigint ProductoId
        string Estado
    }
    EventoVentaProcesado {
        bigint Id PK
        bigint VentaId UK
    }
    ReporteVentaDiaria {
        bigint Id PK
        date Fecha UK
        decimal TotalVentas
    }
    ReporteProductoVendido {
        bigint Id PK
        date Fecha
        bigint ProductoId
        bigint PresentacionId
    }
```

### Data connection map

```mermaid
flowchart LR
    Auth[Auth runtime] --> AuthDB[(MYF_Auth_DB)]
    Product[Product runtime] --> ProductDB[(MYF_Producto_DB)]
    Inventory[Inventory runtime] --> InventoryDB[(MYF_Inventario_DB)]
    Inventory --> AlertDB[(MYF_Alerta_DB)]
    Sales[Sales runtime] --> SalesDB[(MYF_Venta_DB)]
    Sales --> ReportDB[(MYF_Reporte_DB)]
    Sales -->|HTTP product lookup| Product
    Sales -->|HTTP stock lookup and movements| Inventory
    Sales -->|sale created event| Rabbit[(RabbitMQ)]
    Rabbit --> Inventory
    Rabbit --> ReportData[Reporting persistence in Sales runtime]
    ReportData --> ReportDB
    Store[Browser] --> Frontend[Nginx frontend]
    Frontend --> Gateway[API Gateway]
    Gateway --> Auth
    Gateway --> Product
    Gateway --> Inventory
    Gateway --> Sales
```

The sales runtime uses one persistence unit for sales and a second for reporting. The inventory runtime similarly uses inventory and alert persistence units. These are separate data sources and transaction managers; there is no evidence of a distributed XA transaction spanning databases and RabbitMQ.

## Key Repository Methods

Standard CRUD operations inherited from `JpaRepository` are omitted.

| Service/package | Repository | Notable methods | Purpose |
|---|---|---|---|
| Auth | `UsuarioRepository` | `findByUsuarioIgnoreCase`, `findByCorreoIgnoreCase`, `findByDni`, `existsByUsuarioIgnoreCase`, `existsByCorreoIgnoreCase`, `existsByDni` | Locate accounts and check username/email/DNI uniqueness. |
| Auth | `UsuarioRepository` | `findForAuthenticationByUsuario`, `findForAuthenticationByCorreo` | Pessimistic-write JPQL lookups used during authentication to serialize account updates. |
| Auth | `RolRepository` | `findByNombreIgnoreCase` | Resolve a role by name. |
| Product | `ProductoRepository` | `findDistinctByEstadoOrderByNombreAsc`, `findAllByOrderByNombreAsc`, `findById` with `@EntityGraph`, `existsByCodigoIgnoreCase` | Catalogue/admin listing, eagerly fetch relations for product reads, and detect duplicate codes. |
| Product | `CategoriaRepository`, `MarcaRepository`, `PresentacionProductoRepository` | No custom finders found | CRUD only. |
| Inventory | `InventarioRepository` | `findByProductoId` | Resolve a stock record by logical product ID. |
| Inventory | `MovimientoRepository` | `findTop100ByOrderByFechaMovimientoDesc`, `findByProductoIdOrderByFechaMovimientoDesc` | Latest movements and movement history per product. |
| Inventory | `PedidoCompraRepository` | `findTop100ByOrderByFechaPedidoDesc` | Retrieve the 100 most recent purchase orders and their cost lines. |
| Inventory | `StockAtomizadorRepository` | `findByTipo` | Resolve the stock row for a 5 ml or 10 ml atomizer type. |
| Inventory | `MovimientoAtomizadorRepository` | No custom finders found | CRUD only; used to persist atomizer stock movements. |
| Alerts | `AlertaRepository` | `findByEstadoOrderByFechaAlertaDesc`, `findFirstByProductoIdAndUnidadAndEstadoAndTipoOrderByFechaAlertaDesc` | List alerts by state and find the latest matching alert. |
| Sales | `VentaRepository` | `findAllByOrderByFechaVentaDesc`, `findByUsuarioIdOrderByFechaVentaDesc` | List sales chronologically and list a customer's orders by logical user ID. |
| Reporting | `ReporteVentaRepository` | `findByFecha` | Find daily aggregate by date. |
| Reporting | `ReporteProductoRepository` | `findByFechaAndPresentacionId`, `findByFechaOrderByCantidadVendidaDesc`, `findTop10ByOrderByCantidadVendidaDesc` | Upsert/look up daily presentation aggregates and rank products. |
| Reporting | `EventoVentaProcesadoRepository` | `existsByVentaId` | Idempotency check for processed sale events. |

## Caching Strategy

No Redis, Caffeine, Ehcache, Spring Cache annotations, Hibernate second-level cache, or explicit query cache configuration was found. The product repository uses JPA `@EntityGraph` to fetch associated category, brand, and presentations for selected queries; this is a fetch-plan optimization, not a cache.

## Data Ownership Boundaries

Each domain has a separate SQL Server database. Physical foreign keys exist only within a database: Auth membership (`UsuarioRol`), Product catalogue relations (`Producto` to `Categoria`, `Marca`, and `PresentacionProducto`), Sales line ownership (`DetalleVenta` to `Venta`), and Inventory purchase lines and atomizer purchase movements. Other cross-domain references are plain numeric IDs, intentionally without cross-database constraints. `StockAtomizador.Tipo` is related to `MovimientoAtomizador.Tipo` by application-level matching; it is not declared as a database foreign key.

Cross-service access is through Gateway-to-service HTTP routing and internal Sales-to-Product / Sales-to-Inventory HTTP calls. RabbitMQ carries sale-created and stock-related events; Inventory persists alerts and stock changes, while the reporting package persists event-derived aggregates in its own database. Product and sales report line fields retain snapshots so historical summaries do not depend solely on the current catalogue record. No cross-service SQL join is represented in the application mappings.

### Data Classification & Sensitivity

| Entity/table | Sensitive fields | Classification | Controls evidenced in code/config |
|---|---|---|---|
| `Usuario` | `Nombre`, `Apellido`, `DNI`, `Correo`, `Telefono`, `Direccion` | PII | Password is stored as `PasswordHash`, not plaintext. App uses SQL Server JDBC encryption, but trusts the configured server certificate. No field-level encryption or masking was found. No TDE setting was established from the checked-in source. |
| `Venta` | Customer name, DNI, email, delivery/customer addresses, `ComprobanteUrl` | PII | These fields are stored in the Sales database; no column encryption or masking was found. Receipt files are stored under the uploads volume rather than as database binary columns. |
| `MovimientoInventario` | `UsuarioId` can identify an operator when correlated with Auth | PII reference | ID only; no physical FK to Auth. No field-level encryption/masking found. |
| `PedidoCompra`, `MovimientoAtomizador` | `UsuarioId` can identify an operator when correlated with Auth | PII reference | ID only; no physical FK to Auth. No field-level encryption/masking found. |
| `MetodoPago` and receipt reference | Payment method and receipt URL; no card number/CVV fields found | Payment metadata; no PCI card data detected | Do not put card data in free-text fields. No cardholder-data storage schema found. |
| Product, inventory, alert, report tables | No direct personal identifiers in the defined columns | None detected in these tables | Product/order aggregate identifiers may be linkable to PII through other databases. |
