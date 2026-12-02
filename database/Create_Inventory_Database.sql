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
GO


