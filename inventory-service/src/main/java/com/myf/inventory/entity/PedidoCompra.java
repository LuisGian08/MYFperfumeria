package com.myf.inventory.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "PedidoCompra")
public class PedidoCompra {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @Column(name = "FechaPedido", nullable = false)
    private LocalDateTime fechaPedido = LocalDateTime.now();

    @Column(name = "CostoEnvio", nullable = false, precision = 12, scale = 2)
    private BigDecimal costoEnvio;

    @Column(name = "TotalCosto", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCosto;

    @Column(name = "MermaPorcentaje", nullable = false, precision = 5, scale = 2)
    private BigDecimal mermaPorcentaje = new BigDecimal("5.00");

    @Column(name = "Observacion", length = 1000)
    private String observacion;

    @Column(name = "UsuarioId")
    private Long usuarioId;

    @OneToMany(mappedBy = "pedidoCompra", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<DetallePedidoCompra> items = new ArrayList<>();

    public Long getId() { return id; }
    public LocalDateTime getFechaPedido() { return fechaPedido; }
    public BigDecimal getCostoEnvio() { return costoEnvio; }
    public void setCostoEnvio(BigDecimal costoEnvio) { this.costoEnvio = costoEnvio; }
    public BigDecimal getTotalCosto() { return totalCosto; }
    public void setTotalCosto(BigDecimal totalCosto) { this.totalCosto = totalCosto; }
    public BigDecimal getMermaPorcentaje() { return mermaPorcentaje; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public List<DetallePedidoCompra> getItems() { return items; }
    public void addItem(DetallePedidoCompra item) {
        items.add(item);
        item.setPedidoCompra(this);
    }
}
