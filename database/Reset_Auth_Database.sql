/*
  DESTRUCTIVE: drops MYF_Auth_DB and recreates it empty.
  This intentionally deletes every current account and role in that database.
  Run only when you are ready to reset Auth.
*/
USE master;
GO
IF DB_ID(N'MYF_Auth_DB') IS NOT NULL
BEGIN
    ALTER DATABASE MYF_Auth_DB SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
    DROP DATABASE MYF_Auth_DB;
END;
GO
CREATE DATABASE MYF_Auth_DB;
GO
USE MYF_Auth_DB;
GO
CREATE TABLE dbo.Rol (
    Id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Rol PRIMARY KEY,
    Nombre NVARCHAR(30) NOT NULL CONSTRAINT UQ_Rol_Nombre UNIQUE,
    Descripcion NVARCHAR(100) NULL
);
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
CREATE TABLE dbo.UsuarioRol (
    UsuarioId BIGINT NOT NULL,
    RolId BIGINT NOT NULL,
    CONSTRAINT PK_UsuarioRol PRIMARY KEY (UsuarioId, RolId),
    CONSTRAINT FK_UsuarioRol_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuario(Id),
    CONSTRAINT FK_UsuarioRol_Rol FOREIGN KEY (RolId) REFERENCES dbo.Rol(Id)
);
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
CREATE INDEX IX_PasswordResetCode_Usuario_Activo
    ON dbo.PasswordResetCode(UsuarioId, UsadoEn, FechaCreacion DESC);
GO
SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO
CREATE UNIQUE INDEX UX_Usuario_Telefono
    ON dbo.Usuario(Telefono)
    WHERE Telefono IS NOT NULL AND Telefono <> N'';
GO
