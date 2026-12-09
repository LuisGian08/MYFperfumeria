USE master;
GO
IF DB_ID(N'MYF_Auth_DB') IS NULL CREATE DATABASE MYF_Auth_DB;
GO

USE MYF_Auth_DB;
GO

IF OBJECT_ID(N'dbo.Rol', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Rol (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Rol PRIMARY KEY,
        Nombre NVARCHAR(30) NOT NULL CONSTRAINT UQ_Rol_Nombre UNIQUE,
        Descripcion NVARCHAR(100) NULL
    );
END;
GO

IF OBJECT_ID(N'dbo.Usuario', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Usuario (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Usuario PRIMARY KEY,
        Nombre NVARCHAR(100) NOT NULL,
        Apellido NVARCHAR(100) NOT NULL,
        DNI NVARCHAR(8) NOT NULL CONSTRAINT UQ_Usuario_DNI UNIQUE,
        Correo NVARCHAR(150) NOT NULL CONSTRAINT UQ_Usuario_Correo UNIQUE,
        Telefono NVARCHAR(9) NULL,
        Direccion NVARCHAR(500) NULL,
        Usuario NVARCHAR(32) NOT NULL CONSTRAINT UQ_Usuario_Usuario UNIQUE,
        PasswordHash NVARCHAR(100) NOT NULL,
        CONSTRAINT CK_Usuario_DNI CHECK (LEN(DNI) = 8 AND DNI NOT LIKE '%[^0-9]%')
    );
END;
-- Compatibilidad con bases persistentes creadas antes del campo Apellido.
IF OBJECT_ID(N'dbo.Usuario', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Usuario', N'Apellido') IS NULL
    ALTER TABLE dbo.Usuario ADD Apellido NVARCHAR(100) NULL;
IF OBJECT_ID(N'dbo.Usuario', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Usuario', N'Telefono') IS NULL
    ALTER TABLE dbo.Usuario ADD Telefono NVARCHAR(9) NULL;
IF OBJECT_ID(N'dbo.Usuario', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Usuario', N'IntentosFallidos') IS NULL
    ALTER TABLE dbo.Usuario ADD IntentosFallidos INT NOT NULL
        CONSTRAINT DF_Usuario_IntentosFallidos DEFAULT 0;
IF OBJECT_ID(N'dbo.Usuario', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Usuario', N'BloqueadoHasta') IS NULL
    ALTER TABLE dbo.Usuario ADD BloqueadoHasta DATETIMEOFFSET(7) NULL;
ELSE IF OBJECT_ID(N'dbo.Usuario', N'U') IS NOT NULL AND EXISTS (
    SELECT 1
    FROM sys.columns
    WHERE object_id = OBJECT_ID(N'dbo.Usuario')
      AND name = N'BloqueadoHasta'
      AND TYPE_NAME(system_type_id) = N'datetime2'
)
    ALTER TABLE dbo.Usuario ALTER COLUMN BloqueadoHasta DATETIMEOFFSET(7) NULL;
GO

IF OBJECT_ID(N'dbo.UsuarioRol', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.UsuarioRol (
        UsuarioId BIGINT NOT NULL,
        RolId BIGINT NOT NULL,
        CONSTRAINT PK_UsuarioRol PRIMARY KEY (UsuarioId, RolId),
        CONSTRAINT FK_UsuarioRol_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuario(Id),
        CONSTRAINT FK_UsuarioRol_Rol FOREIGN KEY (RolId) REFERENCES dbo.Rol(Id)
    );
END;
GO

IF OBJECT_ID(N'dbo.PasswordResetCode', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.PasswordResetCode (
        Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_PasswordResetCode PRIMARY KEY,
        UsuarioId BIGINT NOT NULL,
        CodeHash NVARCHAR(100) NOT NULL,
        FechaCreacion DATETIMEOFFSET(7) NOT NULL,
        ExpiraEn DATETIMEOFFSET(7) NOT NULL,
        UsadoEn DATETIMEOFFSET(7) NULL,
        Intentos INT NOT NULL CONSTRAINT DF_PasswordResetCode_Intentos DEFAULT 0,
        CONSTRAINT FK_PasswordResetCode_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuario(Id)
    );
END;

IF OBJECT_ID(N'dbo.PasswordResetCode', N'U') IS NOT NULL
   AND NOT EXISTS (
       SELECT 1
       FROM sys.indexes
       WHERE object_id = OBJECT_ID(N'dbo.PasswordResetCode')
         AND name = N'IX_PasswordResetCode_Usuario_Activo'
   )
BEGIN
    CREATE INDEX IX_PasswordResetCode_Usuario_Activo
        ON dbo.PasswordResetCode(UsuarioId, UsadoEn, FechaCreacion DESC);
END;
GO

IF EXISTS (
    SELECT Telefono
    FROM dbo.Usuario
    WHERE Telefono IS NOT NULL AND Telefono <> N''
    GROUP BY Telefono
    HAVING COUNT(*) > 1
)
BEGIN
    ;THROW 51000, 'Hay teléfonos duplicados en dbo.Usuario. Corrígelos antes de activar la unicidad.', 1;
END;
GO

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO

IF NOT EXISTS (
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.Usuario')
      AND name = N'UX_Usuario_Telefono'
)
BEGIN
    CREATE UNIQUE INDEX UX_Usuario_Telefono
        ON dbo.Usuario(Telefono)
        WHERE Telefono IS NOT NULL AND Telefono <> N'';
END;
GO
