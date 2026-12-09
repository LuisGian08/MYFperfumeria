package com.myf.inventory.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "MovimientoAtomizador")
public class MovimientoAtomizador {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @Column(name = "Tipo", nullable = false, length = 20)
    private String tipo;

    @Column(name = "TipoMovimiento", nullable = false, length = 30)
    private String tipoMovimiento;

    @Column(name = "Cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "CostoUnitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal costoUnitario;

    @Column(name = "PedidoCompraId")
    private Long pedidoCompraId;

    @Column(name = "UsuarioId")
    private Long usuarioId;

    @Column(name = "Motivo", nullable = false, length = 1000)
    private String motivo;

    @Column(name = "FechaMovimiento", nullable = false)
    private LocalDateTime fechaMovimiento = LocalDateTime.now();

    public Long getId() { return id; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getTipoMovimiento() { return tipoMovimiento; }
    public void setTipoMovimiento(String tipoMovimiento) { this.tipoMovimiento = tipoMovimiento; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public Long getPedidoCompraId() { return pedidoCompraId; }
    public void setPedidoCompraId(Long pedidoCompraId) { this.pedidoCompraId = pedidoCompraId; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public LocalDateTime getFechaMovimiento() { return fechaMovimiento; }
}
