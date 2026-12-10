USE master;
GO
IF DB_ID(N'MYF_Venta_DB') IS NULL CREATE DATABASE MYF_Venta_DB;
GO
USE MYF_Venta_DB;
GO
IF OBJECT_ID(N'dbo.Venta',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.Venta(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Venta PRIMARY KEY,
  NumeroVenta NVARCHAR(255) NOT NULL CONSTRAINT UQ_Venta_Numero UNIQUE,
  UsuarioId BIGINT NOT NULL,
  ClienteNombre NVARCHAR(100) NULL,
  ClienteApellido NVARCHAR(100) NULL,
  ClienteDni NVARCHAR(8) NULL,
  ClienteCorreo NVARCHAR(150) NULL,
  ClienteTelefono NVARCHAR(9) NULL,
  ClienteDireccion NVARCHAR(500) NULL,
  FechaVenta DATETIME2 NOT NULL CONSTRAINT DF_Venta_Fecha DEFAULT SYSUTCDATETIME(),
  Subtotal DECIMAL(19,2) NOT NULL,
  Descuento DECIMAL(19,2) NOT NULL CONSTRAINT DF_Venta_Descuento DEFAULT 0,
  Total DECIMAL(19,2) NOT NULL,
  MetodoPago NVARCHAR(255) NOT NULL,
  EstadoPago NVARCHAR(255) NOT NULL CONSTRAINT DF_Venta_EstadoPago DEFAULT N'PENDIENTE',
  TipoEntrega NVARCHAR(255) NOT NULL CONSTRAINT DF_Venta_TipoEntrega DEFAULT N'RECOJO',
  DireccionEntrega NVARCHAR(500) NULL,
  ComprobanteUrl NVARCHAR(500) NULL,
  Estado NVARCHAR(255) NOT NULL CONSTRAINT DF_Venta_Estado DEFAULT N'REGISTRADA',
  Canal NVARCHAR(255) NOT NULL CONSTRAINT DF_Venta_Canal DEFAULT N'ADMIN',
  Observacion NVARCHAR(800) NULL,
  StockReintegrado BIT NOT NULL CONSTRAINT DF_Venta_StockReintegrado DEFAULT 0,
  FechaCreacion DATETIME2 NOT NULL CONSTRAINT DF_Venta_Creacion DEFAULT SYSUTCDATETIME(),
  CONSTRAINT CK_Venta_Importes CHECK(Subtotal>=0 AND Descuento>=0 AND Total>=0 AND Descuento<=Subtotal)
 );
 CREATE INDEX IX_Venta_Fecha ON dbo.Venta(FechaVenta DESC);
 CREATE INDEX IX_Venta_Usuario ON dbo.Venta(UsuarioId,FechaVenta DESC);
END;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteNombre') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteNombre NVARCHAR(100) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteApellido') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteApellido NVARCHAR(100) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteDni') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteDni NVARCHAR(8) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteCorreo') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteCorreo NVARCHAR(150) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteTelefono') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteTelefono NVARCHAR(9) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'ClienteDireccion') IS NULL
 ALTER TABLE dbo.Venta ADD ClienteDireccion NVARCHAR(500) NULL;
IF OBJECT_ID(N'dbo.Venta',N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Venta',N'DireccionEntrega') IS NULL
 ALTER TABLE dbo.Venta ADD DireccionEntrega NVARCHAR(500) NULL;
IF OBJECT_ID(N'dbo.DetalleVenta',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.DetalleVenta(
  Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_DetalleVenta PRIMARY KEY,
  VentaId BIGINT NOT NULL,
  ProductoId BIGINT NOT NULL,
  PresentacionId BIGINT NOT NULL,
  NombreProducto NVARCHAR(255) NOT NULL,
  TipoPresentacion NVARCHAR(20) NOT NULL,
  VolumenMl DECIMAL(10,2) NOT NULL,
  Cantidad INT NOT NULL,
  PrecioUnitario DECIMAL(19,2) NOT NULL,
  Subtotal DECIMAL(19,2) NOT NULL,
  CONSTRAINT FK_DetalleVenta_Venta FOREIGN KEY(VentaId) REFERENCES dbo.Venta(Id) ON DELETE CASCADE,
  CONSTRAINT CK_DetalleVenta_Tipo CHECK(TipoPresentacion IN(N'BOTELLA',N'DECANT_10ML',N'DECANT_5ML')),
  CONSTRAINT CK_DetalleVenta_Cantidad CHECK(Cantidad>0),
  CONSTRAINT CK_DetalleVenta_Volumen CHECK(VolumenMl>0),
  CONSTRAINT CK_DetalleVenta_Precio CHECK(PrecioUnitario>=0 AND Subtotal>=0)
 );
 CREATE INDEX IX_DetalleVenta_Venta ON dbo.DetalleVenta(VentaId);
 CREATE INDEX IX_DetalleVenta_Presentacion ON dbo.DetalleVenta(PresentacionId);
END;
GO


