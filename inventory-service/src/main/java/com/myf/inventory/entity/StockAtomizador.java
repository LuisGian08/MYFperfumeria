package com.myf.inventory.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "StockAtomizador")
public class StockAtomizador {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @Column(name = "Tipo", nullable = false, unique = true, length = 20)
    private String tipo;

    @Column(name = "Cantidad", nullable = false)
    private Integer cantidad = 0;

    @Version
    @Column(name = "Version", nullable = false)
    private Long version = 0L;

    public Long getId() { return id; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public Long getVersion() { return version; }
}
