IF DB_ID(N'MYF_Producto_DB') IS NULL CREATE DATABASE MYF_Producto_DB;
GO
USE MYF_Producto_DB;
GO
IF OBJECT_ID(N'dbo.PresentacionProducto', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PresentacionProducto (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_PresentacionProducto PRIMARY KEY,
        ProductoId BIGINT NOT NULL,
        Tipo NVARCHAR(20) NOT NULL,
        VolumenMl DECIMAL(10,2) NOT NULL,
        Precio DECIMAL(12,2) NOT NULL,
        CONSTRAINT CK_Presentacion_Tipo CHECK (Tipo IN (N'BOTELLA',N'DECANT_10ML',N'DECANT_5ML')),
        CONSTRAINT CK_Presentacion_Volumen CHECK ((Tipo=N'DECANT_10ML' AND VolumenMl=10) OR (Tipo=N'DECANT_5ML' AND VolumenMl=5) OR (Tipo=N'BOTELLA' AND VolumenMl>0)),
        CONSTRAINT CK_Presentacion_Precio CHECK (Precio>=0),
        CONSTRAINT UQ_Presentacion_Producto_Tipo UNIQUE (ProductoId,Tipo)
    );
END;
IF OBJECT_ID(N'dbo.Producto', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Producto (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Producto PRIMARY KEY,
        CategoriaId BIGINT NULL,
        MarcaId BIGINT NULL,
        Codigo NVARCHAR(80) NOT NULL CONSTRAINT UQ_Producto_Codigo UNIQUE,
        Nombre NVARCHAR(160) NOT NULL,
        Descripcion NVARCHAR(1200) NULL,
        NotasSalida NVARCHAR(1000) NULL,
        NotasCorazon NVARCHAR(1000) NULL,
        NotasFondo NVARCHAR(1000) NULL,
        Genero NVARCHAR(20) NOT NULL CONSTRAINT DF_Producto_Genero DEFAULT N'UNISEX',
        ImagenUrl NVARCHAR(1000) NULL,
        CostoBotella DECIMAL(12,2) NULL,
        Estado NVARCHAR(20) NOT NULL CONSTRAINT DF_Producto_Estado DEFAULT N'ACTIVO',
        CONSTRAINT CK_Producto_Genero CHECK (Genero IN (N'HOMBRE',N'MUJER',N'UNISEX')),
        CONSTRAINT CK_Producto_CostoBotella CHECK (CostoBotella IS NULL OR CostoBotella >= 0),
        CONSTRAINT CK_Producto_Estado CHECK (Estado IN (N'ACTIVO',N'INACTIVO'))
    );
    ALTER TABLE dbo.PresentacionProducto ADD CONSTRAINT FK_Presentacion_Producto FOREIGN KEY (ProductoId) REFERENCES dbo.Producto(Id) ON DELETE CASCADE;
END;
-- Completa el esquema de notas en bases persistentes sin eliminar productos existentes.
IF OBJECT_ID(N'dbo.Producto', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Producto', N'NotasSalida') IS NULL
    ALTER TABLE dbo.Producto ADD NotasSalida NVARCHAR(1000) NULL;
IF OBJECT_ID(N'dbo.Producto', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Producto', N'NotasCorazon') IS NULL
    ALTER TABLE dbo.Producto ADD NotasCorazon NVARCHAR(1000) NULL;
IF OBJECT_ID(N'dbo.Producto', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Producto', N'NotasFondo') IS NULL
    ALTER TABLE dbo.Producto ADD NotasFondo NVARCHAR(1000) NULL;
IF OBJECT_ID(N'dbo.Producto', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Producto', N'CostoBotella') IS NULL
    ALTER TABLE dbo.Producto ADD CostoBotella DECIMAL(12,2) NULL;
GO
IF OBJECT_ID(N'dbo.Producto', N'U') IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name=N'CK_Producto_CostoBotella')
    ALTER TABLE dbo.Producto ADD CONSTRAINT CK_Producto_CostoBotella CHECK (CostoBotella IS NULL OR CostoBotella >= 0);
IF OBJECT_ID(N'dbo.Categoria', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Categoria (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Categoria PRIMARY KEY,
        Nombre NVARCHAR(255) NOT NULL CONSTRAINT UQ_Categoria_Nombre UNIQUE,
        Descripcion NVARCHAR(255) NULL,
        Estado NVARCHAR(20) NOT NULL CONSTRAINT DF_Categoria_Estado DEFAULT N'ACTIVO'
    );
END;
IF OBJECT_ID(N'dbo.Marca', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Marca (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Marca PRIMARY KEY,
        Nombre NVARCHAR(255) NOT NULL CONSTRAINT UQ_Marca_Nombre UNIQUE,
        PaisOrigen NVARCHAR(255) NULL,
        Estado NVARCHAR(20) NOT NULL CONSTRAINT DF_Marca_Estado DEFAULT N'ACTIVO'
    );
END;
IF COL_LENGTH(N'dbo.Producto', N'CategoriaId') IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name=N'FK_Producto_Categoria')
    ALTER TABLE dbo.Producto ADD CONSTRAINT FK_Producto_Categoria FOREIGN KEY (CategoriaId) REFERENCES dbo.Categoria(Id);
IF COL_LENGTH(N'dbo.Producto', N'MarcaId') IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name=N'FK_Producto_Marca')
    ALTER TABLE dbo.Producto ADD CONSTRAINT FK_Producto_Marca FOREIGN KEY (MarcaId) REFERENCES dbo.Marca(Id);
GO
