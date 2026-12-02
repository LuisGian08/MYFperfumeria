package com.myf.inventory.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "Inventario")
public class Inventario {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "Id") private Long id;
    @Column(name = "ProductoId", nullable = false, unique = true) private Long productoId;
    @Column(name = "StockActual", nullable = false) private Integer stockActual = 0;
    @Column(name = "StockDecant10", nullable = false) private Integer stockDecant10 = 0;
    @Column(name = "StockDecant5", nullable = false) private Integer stockDecant5 = 0;
    @Column(name = "VolumenDecantMl", nullable = false) private Integer volumenDecantMl = 0;
    @Version @Column(name = "Version", nullable = false) private Long version = 0L;
    @Column(name = "FechaActualizacion", nullable = false) private LocalDateTime fechaActualizacion = LocalDateTime.now();
    @PreUpdate void update() { fechaActualizacion = LocalDateTime.now(); }
    public Long getId(){return id;} public Long getProductoId(){return productoId;} public void setProductoId(Long v){productoId=v;}
    public Integer getStockActual(){return stockActual;} public void setStockActual(Integer v){stockActual=v;}
    @Transient public Integer getStockMinimo(){return com.myf.inventory.service.InventoryThresholds.BOTTLE_MINIMUM;}
    public Integer getStockDecant10(){return stockDecant10;} public void setStockDecant10(Integer v){stockDecant10=v;}
    @Transient public Integer getStockDecant10Minimo(){return (com.myf.inventory.service.InventoryThresholds.DECANT_ML_MINIMUM + 9) / 10;}
    public Integer getStockDecant5(){return stockDecant5;} public void setStockDecant5(Integer v){stockDecant5=v;}
    @Transient public Integer getStockDecant5Minimo(){return (com.myf.inventory.service.InventoryThresholds.DECANT_ML_MINIMUM + 4) / 5;}
    public Integer getVolumenDecantMl(){return volumenDecantMl;} public void setVolumenDecantMl(Integer v){volumenDecantMl=v;}
    @Transient public Integer getVolumenDecantMinimoMl(){return com.myf.inventory.service.InventoryThresholds.DECANT_ML_MINIMUM;}
    public Long getVersion(){return version;}
    public LocalDateTime getFechaActualizacion(){return fechaActualizacion;}
}
