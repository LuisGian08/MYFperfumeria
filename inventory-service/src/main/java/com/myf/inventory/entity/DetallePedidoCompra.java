package com.myf.inventory.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "DetallePedidoCompra")
public class DetallePedidoCompra {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PedidoCompraId", nullable = false)
    private PedidoCompra pedidoCompra;

    @Column(name = "Tipo", nullable = false, length = 20)
    private String tipo;

    @Column(name = "ProductoId")
    private Long productoId;

    @Column(name = "NombreProducto", nullable = false, length = 160)
    private String nombreProducto;

    @Column(name = "PresentacionId")
    private Long presentacionId;

    @Column(name = "VolumenMl", precision = 8, scale = 2)
    private BigDecimal volumenMl;

    @Column(name = "Cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "CostoUnitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal costoUnitario;

    @Column(name = "CostoEnvioAsignado", nullable = false, precision = 12, scale = 2)
    private BigDecimal costoEnvioAsignado;

    @Column(name = "CostoTotal", nullable = false, precision = 14, scale = 2)
    private BigDecimal costoTotal;

    public Long getId() { return id; }
    public void setPedidoCompra(PedidoCompra pedidoCompra) { this.pedidoCompra = pedidoCompra; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public Long getProductoId() { return productoId; }
    public void setProductoId(Long productoId) { this.productoId = productoId; }
    public String getNombreProducto() { return nombreProducto; }
    public void setNombreProducto(String nombreProducto) { this.nombreProducto = nombreProducto; }
    public Long getPresentacionId() { return presentacionId; }
    public void setPresentacionId(Long presentacionId) { this.presentacionId = presentacionId; }
    public BigDecimal getVolumenMl() { return volumenMl; }
    public void setVolumenMl(BigDecimal volumenMl) { this.volumenMl = volumenMl; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public BigDecimal getCostoEnvioAsignado() { return costoEnvioAsignado; }
    public void setCostoEnvioAsignado(BigDecimal costoEnvioAsignado) { this.costoEnvioAsignado = costoEnvioAsignado; }
    public BigDecimal getCostoTotal() { return costoTotal; }
    public void setCostoTotal(BigDecimal costoTotal) { this.costoTotal = costoTotal; }
}
