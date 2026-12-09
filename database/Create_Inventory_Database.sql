USE master;
GO
IF DB_ID(N'MYF_Inventario_DB') IS NULL CREATE DATABASE MYF_Inventario_DB;
GO
USE MYF_Inventario_DB;
GO
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO
IF OBJECT_ID(N'dbo.Inventario',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.Inventario(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Inventario PRIMARY KEY,
  ProductoId BIGINT NOT NULL CONSTRAINT UQ_Inventario_Producto UNIQUE,
  StockActual INT NOT NULL CONSTRAINT DF_Inventario_Stock DEFAULT 0,
  StockDecant10 INT NOT NULL CONSTRAINT DF_Inventario_StockDecant10 DEFAULT 0,
  StockDecant5 INT NOT NULL CONSTRAINT DF_Inventario_StockDecant5 DEFAULT 0,
  VolumenDecantMl INT NOT NULL CONSTRAINT DF_Inventario_DecantMl DEFAULT 0,
  Version BIGINT NOT NULL CONSTRAINT DF_Inventario_Version DEFAULT 0,
  FechaActualizacion DATETIME2 NOT NULL CONSTRAINT DF_Inventario_Fecha DEFAULT SYSUTCDATETIME(),
  CONSTRAINT CK_Inventario_Stock CHECK(StockActual>=0),
  CONSTRAINT CK_Inventario_StockDecant10 CHECK(StockDecant10>=0),
  CONSTRAINT CK_Inventario_StockDecant5 CHECK(StockDecant5>=0),
  CONSTRAINT CK_Inventario_DecantMl CHECK(VolumenDecantMl>=0)
 );
END;
IF COL_LENGTH(N'dbo.Inventario',N'StockDecant10') IS NULL
 ALTER TABLE dbo.Inventario ADD StockDecant10 INT NOT NULL CONSTRAINT DF_Inventario_StockDecant10 DEFAULT 0 WITH VALUES;
IF COL_LENGTH(N'dbo.Inventario',N'StockDecant5') IS NULL
 ALTER TABLE dbo.Inventario ADD StockDecant5 INT NOT NULL CONSTRAINT DF_Inventario_StockDecant5 DEFAULT 0 WITH VALUES;
GO
IF NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE name=N'CK_Inventario_StockDecant10' AND parent_object_id=OBJECT_ID(N'dbo.Inventario'))
 ALTER TABLE dbo.Inventario ADD CONSTRAINT CK_Inventario_StockDecant10 CHECK(StockDecant10>=0);
IF NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE name=N'CK_Inventario_StockDecant5' AND parent_object_id=OBJECT_ID(N'dbo.Inventario'))
 ALTER TABLE dbo.Inventario ADD CONSTRAINT CK_Inventario_StockDecant5 CHECK(StockDecant5>=0);
IF OBJECT_ID(N'dbo.MovimientoInventario',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.MovimientoInventario(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_MovimientoInventario PRIMARY KEY,
  ProductoId BIGINT NOT NULL,
  TipoMovimiento NVARCHAR(30) NOT NULL,
  Cantidad INT NOT NULL,
  Unidad NVARCHAR(3) NOT NULL,
  CostoUnitario DECIMAL(12,2) NULL,
  PresentacionId BIGINT NULL,
  Motivo NVARCHAR(1000) NULL,
  ReferenciaVentaId BIGINT NULL,
  UsuarioId BIGINT NULL,
  FechaMovimiento DATETIME2 NOT NULL CONSTRAINT DF_Movimiento_Fecha DEFAULT SYSUTCDATETIME(),
  CONSTRAINT CK_Movimiento_Tipo CHECK(TipoMovimiento IN(N'ENTRADACOMPRA',N'SALIDAVENTA',N'APERTURABOTELLA',N'AJUSTEPOSITIVO',N'AJUSTENEGATIVO')),
  CONSTRAINT CK_Movimiento_Unidad CHECK(Unidad IN(N'UND',N'ML')),
  CONSTRAINT CK_Movimiento_Cantidad CHECK(Cantidad>0),
  CONSTRAINT CK_Movimiento_Costo CHECK(CostoUnitario IS NULL OR CostoUnitario>=0)
 );
END;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name=N'IX_Movimiento_Producto_Fecha' AND object_id=OBJECT_ID(N'dbo.MovimientoInventario'))
 CREATE INDEX IX_Movimiento_Producto_Fecha ON dbo.MovimientoInventario(ProductoId,FechaMovimiento DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name=N'IX_Movimiento_ReferenciaVenta' AND object_id=OBJECT_ID(N'dbo.MovimientoInventario'))
 CREATE INDEX IX_Movimiento_ReferenciaVenta ON dbo.MovimientoInventario(ReferenciaVentaId);
IF OBJECT_ID(N'dbo.StockAtomizador',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.StockAtomizador(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_StockAtomizador PRIMARY KEY,
  Tipo NVARCHAR(20) NOT NULL CONSTRAINT UQ_StockAtomizador_Tipo UNIQUE,
  Cantidad INT NOT NULL CONSTRAINT DF_StockAtomizador_Cantidad DEFAULT 0,
  Version BIGINT NOT NULL CONSTRAINT DF_StockAtomizador_Version DEFAULT 0,
  CONSTRAINT CK_StockAtomizador_Tipo CHECK(Tipo IN(N'FRASCO_5ML',N'FRASCO_10ML')),
  CONSTRAINT CK_StockAtomizador_Cantidad CHECK(Cantidad>=0)
 );
END;
IF OBJECT_ID(N'dbo.PedidoCompra',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.PedidoCompra(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_PedidoCompra PRIMARY KEY,
  FechaPedido DATETIME2 NOT NULL CONSTRAINT DF_PedidoCompra_Fecha DEFAULT SYSDATETIME(),
  CostoEnvio DECIMAL(12,2) NOT NULL,
  TotalCosto DECIMAL(14,2) NOT NULL,
  MermaPorcentaje DECIMAL(5,2) NOT NULL CONSTRAINT DF_PedidoCompra_Merma DEFAULT 5.00,
  Observacion NVARCHAR(1000) NULL,
  UsuarioId BIGINT NULL,
  CONSTRAINT CK_PedidoCompra_CostoEnvio CHECK(CostoEnvio>=0),
  CONSTRAINT CK_PedidoCompra_Total CHECK(TotalCosto>=0)
 );
END;
IF OBJECT_ID(N'dbo.DetallePedidoCompra',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.DetallePedidoCompra(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_DetallePedidoCompra PRIMARY KEY,
  PedidoCompraId BIGINT NOT NULL,
  Tipo NVARCHAR(20) NOT NULL,
  ProductoId BIGINT NULL,
  NombreProducto NVARCHAR(160) NOT NULL,
  PresentacionId BIGINT NULL,
  VolumenMl DECIMAL(8,2) NULL,
  Cantidad INT NOT NULL,
  CostoUnitario DECIMAL(12,2) NOT NULL,
  CostoEnvioAsignado DECIMAL(12,2) NOT NULL CONSTRAINT DF_DetallePedidoCompra_Envio DEFAULT 0,
  CostoTotal DECIMAL(14,2) NOT NULL,
  CONSTRAINT FK_DetallePedidoCompra_Pedido FOREIGN KEY(PedidoCompraId) REFERENCES dbo.PedidoCompra(Id),
  CONSTRAINT CK_DetallePedidoCompra_Tipo CHECK(Tipo IN(N'BOTELLA',N'FRASCO_5ML',N'FRASCO_10ML')),
  CONSTRAINT CK_DetallePedidoCompra_Cantidad CHECK(Cantidad>0),
  CONSTRAINT CK_DetallePedidoCompra_Costos CHECK(CostoUnitario>=0 AND CostoEnvioAsignado>=0 AND CostoTotal>=0)
 );
 CREATE INDEX IX_DetallePedidoCompra_Pedido ON dbo.DetallePedidoCompra(PedidoCompraId);
 CREATE INDEX IX_DetallePedidoCompra_Producto ON dbo.DetallePedidoCompra(ProductoId);
END;
IF OBJECT_ID(N'dbo.MovimientoAtomizador',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.MovimientoAtomizador(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_MovimientoAtomizador PRIMARY KEY,
  Tipo NVARCHAR(20) NOT NULL,
  TipoMovimiento NVARCHAR(30) NOT NULL,
  Cantidad INT NOT NULL,
  CostoUnitario DECIMAL(12,2) NOT NULL,
  PedidoCompraId BIGINT NULL,
  UsuarioId BIGINT NULL,
  Motivo NVARCHAR(1000) NOT NULL,
  FechaMovimiento DATETIME2 NOT NULL CONSTRAINT DF_MovimientoAtomizador_Fecha DEFAULT SYSDATETIME(),
  CONSTRAINT FK_MovimientoAtomizador_Pedido FOREIGN KEY(PedidoCompraId) REFERENCES dbo.PedidoCompra(Id),
  CONSTRAINT CK_MovimientoAtomizador_Tipo CHECK(Tipo IN(N'FRASCO_5ML',N'FRASCO_10ML')),
  CONSTRAINT CK_MovimientoAtomizador_Movimiento CHECK(TipoMovimiento IN(N'ENTRADA_PEDIDO',N'CONSUMO_PREPARACION')),
  CONSTRAINT CK_MovimientoAtomizador_Cantidad CHECK(Cantidad>0),
  CONSTRAINT CK_MovimientoAtomizador_Costo CHECK(CostoUnitario>=0)
 );
 CREATE INDEX IX_MovimientoAtomizador_Tipo_Fecha ON dbo.MovimientoAtomizador(Tipo,FechaMovimiento DESC);
END;
GO


